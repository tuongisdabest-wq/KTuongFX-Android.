package com.ktuongfx.app.ui.player

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.cronet.CronetDataSource
import androidx.media3.datasource.cronet.CronetUtil
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.chromium.net.CronetEngine
import com.ktuongfx.app.data.Store
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.ReentrantLock
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Tầng mạng riêng của trình phát: OkHttp (HTTP/2, tái dùng kết nối) thay cho HTTP mặc định của Android.
 */
object PlayerHttp {
    /**
     * Bật khi đang phát VSMOV trực tiếp: mỗi yêu cầu kèm Referer/Origin bằng chính origin của nó,
     * giống hệt những gì Worker /hlsproxy đang gửi tới VSMOV.
     */
    @Volatile
    var vsDirect: Boolean = false

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Mobile Safari/537.36"

    /** Ưu tiên IPv4 (không loại IPv6): một số nhà mạng định tuyến IPv6 tới CDN rất chậm. */
    private val ipv4First = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4First)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS) // trước là 20s: kết nối treo phải bị bỏ sớm để thử lại
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            // Mặc định OkHttp chỉ cho 5 yêu cầu/host; tải trước song song cần nhiều hơn (chỉ ảnh hưởng đường lùi OkHttp).
            .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 16 })
            .addInterceptor { chain ->
                var req = chain.request()
                if (vsDirect) {
                    val u = req.url
                    val port = if (u.port != HttpUrl.defaultPort(u.scheme)) ":${u.port}" else ""
                    val origin = "${u.scheme}://${u.host}$port"
                    req = req.newBuilder()
                        .header("Referer", origin)
                        .header("Origin", origin)
                        .header("User-Agent", BROWSER_UA) // OkHttp mặc định "okhttp/x.y" dễ bị CDN bóp băng thông
                        .build()
                }
                chain.proceed(req)
            }
            .build()
    }

    internal val okFactory: HttpDataSource.Factory by lazy { OkHttpDataSource.Factory(client) }

    // ===================== Xoay vòng "ống" kết nối (Cronet) =====================
    // Mỗi "ống" là một CronetEngine riêng (kết nối, phiên HTTP/2 và QUIC riêng). Ống chỉ sống vài phút (hoặc tới một lượng
    // dữ liệu nhất định) rồi nghỉ: chạy nốt các đoạn đang dở, đóng, và một ống mới đã được dựng thay. Nhờ vậy không còn một
    // kết nối già (bị CDN bóp / nghẽn) gánh mọi đoạn tải như trước, và không cần bật tắt Wi-Fi để có kết nối mới.

    internal class Pipe(val engine: CronetEngine, val born: Long, val ageOffsetMs: Long) {
        val inflight = AtomicInteger(0)
        val bytes = AtomicLong(0)
        val factory: DataSource.Factory by lazy {
            CronetDataSource.Factory(engine, cronetExecutor).setFallbackFactory(okFactory)
        }
        @Volatile var retiring = false
        @Volatile var closing = false
        @Volatile var dead = false
        fun ageMs(now: Long) = now - born + ageOffsetMs
    }

    private const val PIPE_COUNT = 2
    private const val PIPE_MAX_AGE_MS = 4 * 60_000L          // tuổi tối đa của một ống
    private const val PIPE_MAX_BYTES = 400L * 1024 * 1024    // hoặc lượng dữ liệu tối đa qua một ống, cái nào tới trước
    private const val PIPE_FRESH_MS = 20_000L                // rotateNow() không đụng ống mới hơn mức này
    private const val PIPE_WAIT_MS = 1_500L                  // chờ ống mới dựng xong tối đa bấy lâu rồi mới dùng tạm ống cũ
    private const val PIPE_BUILD_RETRY_MS = 30_000L          // dựng ống lỗi thì nghỉ bấy lâu mới thử lại

    private val pipeLock = ReentrantLock()
    private val pipeCond = pipeLock.newCondition()
    private val pipes = CopyOnWriteArrayList<Pipe>()          // ghi dưới pipeLock, đọc tự do
    private var pipeBuilding = false
    private var everBuilt = false
    private var cronetUnavailable = false
    private var buildFailedAt = 0L
    private var rr = 0
    private var rotations = 0
    private var lastBuildMs = -1L
    private var lastOkEvict = 0L
    @Volatile private var appCtx: Context? = null

    private val pipeExec by lazy {
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "pipe-mgr").apply { isDaemon = true }
        }
    }

    /**
     * Bật khi muốn bỏ hẳn Cronet, dùng OkHttp cho các kết nối MỚI. Giữ tới khi app mở lại.
     */
    @Volatile
    var cronetDisabled: Boolean = false

    /** True nếu đang dùng Cronet (để hiện trong bảng thống kê). */
    val usingCronet: Boolean get() = !cronetDisabled && !cronetUnavailable && pipes.any { !it.dead }

    private fun targetCount(): Int = if (Store.pipeRotate) PIPE_COUNT else 1

    /** Gọi khi đang giữ pipeLock. Dựng thêm ống (ở luồng nền) nếu số ống khỏe chưa đủ. */
    private fun ensureLocked() {
        val ctx = appCtx ?: return
        if (cronetUnavailable || cronetDisabled || pipeBuilding) return
        val now = SystemClock.elapsedRealtime()
        if (buildFailedAt != 0L && now - buildFailedAt < PIPE_BUILD_RETRY_MS) return
        val active = pipes.filter { !it.retiring && !it.dead }
        if (active.size >= targetCount()) return
        // Hai ống đầu tiên (hoặc cùng lúc) thì cho ống sau "già trước" nửa đời để không hết hạn cùng một lúc.
        val youngest = active.minOfOrNull { it.ageMs(now) } ?: Long.MAX_VALUE
        val offset = if (active.isNotEmpty() && youngest < PIPE_MAX_AGE_MS / 4) PIPE_MAX_AGE_MS / 2 else 0L
        pipeBuilding = true
        try {
            pipeExec.execute { buildPipe(ctx, offset) }
        } catch (e: Throwable) {
            pipeBuilding = false
        }
    }

    private fun buildPipe(ctx: Context, offset: Long) {
        val t0 = SystemClock.elapsedRealtime()
        val eng = try {
            CronetUtil.buildCronetEngine(ctx, BROWSER_UA, true)
        } catch (e: Throwable) {
            null
        }
        val took = SystemClock.elapsedRealtime() - t0
        pipeLock.lock()
        try {
            lastBuildMs = took
            if (eng != null) {
                pipes.add(Pipe(eng, SystemClock.elapsedRealtime(), offset))
                everBuilt = true
                buildFailedAt = 0L
            } else {
                buildFailedAt = SystemClock.elapsedRealtime()
                if (!everBuilt) cronetUnavailable = true // máy không có Cronet: dùng OkHttp như trước
            }
            pipeBuilding = false
            pipeCond.signalAll()
            ensureLocked() // còn thiếu ống thì dựng tiếp
        } finally {
            pipeLock.unlock()
        }
        android.util.Log.i("KTPipe", "dựng ống mất ${took}ms · ${if (eng != null) "ok" else "không có Cronet"}")
    }

    /** Gọi khi đang giữ pipeLock. Cho ống quá tuổi / quá dung lượng nghỉ, rồi dựng ống thay. */
    private fun retireExpiredLocked(now: Long) {
        if (!Store.pipeRotate) return
        for (p in pipes) {
            if (!p.retiring && !p.dead && (p.ageMs(now) > PIPE_MAX_AGE_MS || p.bytes.get() > PIPE_MAX_BYTES)) {
                markRetiringLocked(p)
            }
        }
        ensureLocked()
    }

    private fun markRetiringLocked(p: Pipe) {
        p.retiring = true
        rotations++
        if (p.inflight.get() == 0) scheduleShutdown(p, 2_000L, 0)
    }

    private fun scheduleShutdown(p: Pipe, delayMs: Long, tries: Int) {
        try {
            pipeExec.schedule({ tryShutdown(p, tries) }, delayMs, TimeUnit.MILLISECONDS)
        } catch (e: Throwable) { }
    }

    private fun tryShutdown(p: Pipe, tries: Int) {
        var go = false
        pipeLock.lock()
        try {
            if (!p.dead && !p.closing && p.inflight.get() == 0) {
                p.closing = true
                go = true
            }
        } finally {
            pipeLock.unlock()
        }
        if (!go) return // còn đoạn đang chạy: release() sẽ hẹn lại khi nó xong
        var done = false
        try {
            p.engine.shutdown() // ném lỗi nếu còn yêu cầu đang hủy dở: thử lại sau
            done = true
        } catch (e: Throwable) { }
        pipeLock.lock()
        try {
            if (done || tries >= 10) {
                p.dead = true
                pipes.remove(p)
            } else {
                p.closing = false
            }
        } finally {
            pipeLock.unlock()
        }
        if (!done && tries < 10) scheduleShutdown(p, 3_000L, tries + 1)
    }

    /** Lấy một ống cho yêu cầu kế tiếp (đã cộng inflight). null = dùng OkHttp. */
    internal fun acquire(context: Context): Pipe? {
        if (cronetDisabled) {
            maybeEvictOk()
            return null
        }
        pipeLock.lock()
        try {
            if (appCtx == null) appCtx = context.applicationContext
            val deadline = SystemClock.elapsedRealtime() + PIPE_WAIT_MS
            while (true) {
                if (cronetUnavailable) break
                val now = SystemClock.elapsedRealtime()
                retireExpiredLocked(now)
                val active = pipes.filter { !it.retiring && !it.dead && !it.closing }
                if (active.isNotEmpty()) {
                    val p = if (Store.pipeRotate) active[(rr++ and Int.MAX_VALUE) % active.size] else active[0]
                    p.inflight.incrementAndGet()
                    return p
                }
                // Chưa có ống khỏe: chờ ống mới dựng xong một chút.
                ensureLocked()
                val remain = deadline - now
                if (pipeBuilding && remain > 0) {
                    pipeCond.await(minOf(remain, 100L), TimeUnit.MILLISECONDS)
                    continue
                }
                // Hết chờ: dùng tạm ống đang nghỉ nếu còn, không thì OkHttp.
                val old = pipes.firstOrNull { !it.dead && !it.closing }
                if (old != null) {
                    old.inflight.incrementAndGet()
                    return old
                }
                break
            }
        } finally {
            pipeLock.unlock()
        }
        maybeEvictOk()
        return null
    }

    internal fun release(p: Pipe) {
        if (p.inflight.decrementAndGet() <= 0 && p.retiring) scheduleShutdown(p, 2_000L, 0)
    }

    /** Đường lùi OkHttp: định kỳ bỏ các kết nối nhàn rỗi trong pool để lần sau mở kết nối mới. */
    private fun maybeEvictOk() {
        if (!Store.pipeRotate) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastOkEvict < PIPE_MAX_AGE_MS / 2) return
        lastOkEvict = now
        try { client.connectionPool.evictAll() } catch (e: Throwable) { }
    }

    /**
     * Gọi khi phát hiện đứng thật (bước hủy đoạn): cho các ống không còn mới nghỉ ngay, ống thay thế dựng lại từ đầu.
     * Đây là bản "bật tắt Wi-Fi" nhưng chỉ cho kết nối của app.
     */
    fun rotateNow() {
        if (!Store.pipeRotate) return
        pipeLock.lock()
        try {
            val now = SystemClock.elapsedRealtime()
            for (p in pipes) {
                if (!p.retiring && !p.dead && now - p.born > PIPE_FRESH_MS) markRetiringLocked(p)
            }
            ensureLocked()
        } finally {
            pipeLock.unlock()
        }
        try { client.connectionPool.evictAll() } catch (e: Throwable) { }
    }

    /** Dòng cho bảng thống kê: mỗi ống còn sống bao lâu, đã tải bao nhiêu MB và đang chạy mấy đoạn. Ống sắp nghỉ xếp trước. */
    fun pipeStatus(): String {
        if (!Store.pipeRotate) return "Ống: tắt xoay vòng"
        if (cronetDisabled || cronetUnavailable) return "Ống: OkHttp (xoay pool định kỳ)"
        val now = SystemClock.elapsedRealtime()
        val list = pipes.filter { !it.dead }.sortedBy { PIPE_MAX_AGE_MS - it.ageMs(now) }
        if (list.isEmpty()) return "Ống: đang dựng…"
        val sb = StringBuilder("Ống: ")
        list.forEachIndexed { i, p ->
            if (i > 0) sb.append(" | ")
            sb.append(i + 1).append(' ')
            if (p.retiring) {
                sb.append("nghỉ")
            } else {
                val sec = (PIPE_MAX_AGE_MS - p.ageMs(now)).coerceAtLeast(0L) / 1000
                sb.append("còn ").append(sec / 60).append(':').append(String.format(java.util.Locale.US, "%02d", sec % 60))
            }
            sb.append(" · ").append(p.bytes.get() / (1024 * 1024)).append(" MB · ").append(p.inflight.get()).append(" đoạn")
        }
        sb.append(" · đã xoay ").append(rotations).append(" lần")
        if (lastBuildMs >= 0) sb.append(" · dựng ").append(lastBuildMs).append("ms")
        return sb.toString()
    }

    /** DataSource chọn ống ở mỗi lần open(), nên cả player lẫn bộ tải trước đều được chia đều qua các ống. */
    private class PipeDataSource(private val context: Context) : DataSource {
        private val listeners = ArrayList<TransferListener>()
        @Volatile private var delegate: DataSource? = null
        @Volatile private var pipe: Pipe? = null
        @Volatile private var lastUri: Uri? = null

        override fun addTransferListener(transferListener: TransferListener) {
            listeners.add(transferListener)
            delegate?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            lastUri = dataSpec.uri
            val p = acquire(context)
            val ds = if (p != null) p.factory.createDataSource() else okFactory.createDataSource()
            for (l in listeners) ds.addTransferListener(l)
            synchronized(this) {
                delegate = ds
                pipe = p
            }
            try {
                return ds.open(dataSpec)
            } catch (e: Throwable) {
                close()
                throw e
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val d = delegate ?: throw IOException("closed")
            val n = d.read(buffer, offset, length)
            if (n > 0) pipe?.bytes?.addAndGet(n.toLong())
            return n
        }

        override fun getUri(): Uri? = delegate?.uri ?: lastUri

        override fun getResponseHeaders(): Map<String, List<String>> = delegate?.responseHeaders ?: emptyMap()

        override fun close() {
            val d: DataSource?
            val p: Pipe?
            synchronized(this) {
                d = delegate
                p = pipe
                delegate = null
                pipe = null
            }
            try {
                d?.close()
            } finally {
                if (p != null) release(p)
            }
        }
    }

    // Tổng byte đã nhận qua tầng mạng của trình phát + bộ tải trước (để đo tốc độ và nhận biết "đứng thật").
    private val netBytesCounter = AtomicLong(0)
    private val http403 = AtomicInteger(0)
    private val http429 = AtomicInteger(0)

    fun netBytes(): Long = netBytesCounter.get()
    fun addBytes(n: Int) { netBytesCounter.addAndGet(n.toLong()) }

    /** Ghi nhận mã HTTP lỗi để hiện trong bảng thống kê (chỉ đếm 403 và 429). */
    fun noteHttp(code: Int) {
        if (code == 403) http403.incrementAndGet() else if (code == 429) http429.incrementAndGet()
    }

    val count403: Int get() = http403.get()
    val count429: Int get() = http429.get()

    // TTFB (ms) của yêu cầu gần nhất theo URL, để bảng thống kê ghép với từng đoạn video.
    private val ttfbMap = ConcurrentHashMap<String, Long>()

    fun noteTtfb(url: String, ms: Long) {
        if (ttfbMap.size > 64) ttfbMap.clear()
        ttfbMap[url] = ms
    }

    /** Lấy (và xóa) TTFB đã ghi cho URL này; -1 nếu không có. */
    fun takeTtfb(url: String): Long = ttfbMap.remove(url) ?: -1L

    /** Luồng xử lý callback của Cronet, dùng chung cho trình phát và bộ tải trước. */
    internal val cronetExecutor by lazy { Executors.newFixedThreadPool(8) }

    /** Tầng mạng thô (Cronet theo ống xoay vòng, lùi về OkHttp), chưa có header, đo hay cache. */
    private fun upstreamFactory(context: Context): DataSource.Factory {
        val app = context.applicationContext
        return DataSource.Factory { PipeDataSource(app) }
    }

    /** Referer/Origin theo từng yêu cầu khi phát thẳng VSMOV (áp dụng cho cả Cronet lẫn OkHttp). */
    private fun withHeaders(inner: DataSource.Factory): DataSource.Factory =
        ResolvingDataSource.Factory(inner) { spec ->
            if (!vsDirect) {
                spec
            } else {
                val u = Uri.parse(spec.uri.toString())
                val port = if (u.port != -1) ":${u.port}" else ""
                val origin = "${u.scheme}://${u.host}$port"
                spec.withAdditionalHeaders(
                    mapOf("Referer" to origin, "Origin" to origin, "User-Agent" to BROWSER_UA)
                )
            }
        }

    /** Chuỗi mạng KHÔNG cache (có đo TTFB). SpeedTest dùng chuỗi này nên số đo luôn là tải thật. */
    fun dataSourceFactory(context: Context): DataSource.Factory {
        val upstream = upstreamFactory(context)
        // Bọc đo thời gian chờ phản hồi (TTFB) của từng yêu cầu, chỉ để hiện trong bảng thống kê.
        val timed = DataSource.Factory { TimingDataSource(upstream.createDataSource()) }
        return withHeaders(timed)
    }

    /** Dung lượng tối đa của cache đĩa (đoạn video). 1 GB đủ chứa ~5 phút phim cả ở bitrate cao. */
    const val CACHE_MAX_BYTES = 1024L * 1024 * 1024
    private var segCache: SimpleCache? = null

    /** Cache đoạn video trên đĩa: một đối tượng duy nhất cho cả tiến trình, dọn sạch khi app mở lại. */
    @Synchronized
    private fun segmentCache(context: Context): SimpleCache? {
        segCache?.let { return it }
        return try {
            val app = context.applicationContext
            val dir = File(app.cacheDir, "seg_cache")
            val provider = StandaloneDatabaseProvider(app)
            try { SimpleCache.delete(dir, provider) } catch (e: Throwable) { }
            SimpleCache(dir, LeastRecentlyUsedCacheEvictor(CACHE_MAX_BYTES), provider).also { segCache = it }
        } catch (e: Throwable) {
            null
        }
    }

    /** Dung lượng trống của máy (byte) ở nơi đặt cache; -1 nếu không đo được. */
    fun freeBytes(context: Context): Long = try {
        android.os.StatFs(context.applicationContext.cacheDir.path).availableBytes
    } catch (e: Throwable) {
        -1L
    }

    /**
     * Đóng cache đĩa; lần dùng kế tiếp tự dựng lại từ đầu (xóa sạch thư mục). Chỉ gọi khi player đã dừng và
     * bộ tải trước đã thoát, vì đọc cache đã đóng sẽ ném IllegalStateException.
     */
    @Synchronized
    fun resetCache() {
        val old = segCache
        segCache = null
        try { old?.release() } catch (e: Throwable) { }
    }

    /** Dung lượng cache đang dùng (byte), để hiện trong bảng thống kê. */
    fun cacheBytes(): Long = try { segCache?.cacheSpace ?: 0L } catch (e: Throwable) { 0L }

    private val recovered416Count = java.util.concurrent.atomic.AtomicInteger(0)

    /** Số lần lỗi HTTP 416 đã tự sửa bằng cách xóa đoạn dở khỏi cache (hiện trong bảng thống kê). */
    val recovered416: Int get() = recovered416Count.get()

    /** Số byte của tài nguyên (khóa = địa chỉ đoạn) đang nằm trong cache. */
    fun cachedBytes(key: String): Long =
        try { segCache?.getCachedBytes(key, 0L, C.LENGTH_UNSET.toLong()) ?: 0L } catch (e: Throwable) { 0L }

    /** Xóa một đoạn (khóa = địa chỉ đoạn) khỏi cache, thường là mảnh tải dở. Lỗi thì bỏ qua. */
    fun evictCached(key: String, countAs416: Boolean = false) {
        try {
            segCache?.removeResource(key)
            if (countAs416) recovered416Count.incrementAndGet()
        } catch (e: Throwable) {
        }
    }

    /**
     * Nguồn dữ liệu cho ExoPlayer: bật "Tải trước song song" thì đọc qua cache (đoạn nào đang được tải trước
     * thì chờ nó xong thay vì tải trùng), tắt thì dùng chuỗi mạng cũ không cache. Công tắc có hiệu lực ngay
     * ở yêu cầu kế tiếp.
     */
    fun playerDataSourceFactory(context: Context): DataSource.Factory {
        val plain = dataSourceFactory(context)
        // Lấy cache MỚI NHẤT mỗi lần tạo DataSource (không giữ cứng một SimpleCache), để sau resetCache()
        // player không còn đọc vào cache đã đóng (gây IllegalStateException).
        return DataSource.Factory {
            val cache = if (Store.prefetch) segmentCache(context) else null
            if (cache == null) {
                plain.createDataSource()
            } else {
                CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(plain)
                    .setFlags(CacheDataSource.FLAG_BLOCK_ON_CACHE or CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
            }
        }
    }

    /** Nguồn dữ liệu ghi vào cache cho bộ tải trước (không đo TTFB để khỏi lẫn với số của trình phát). */
    fun prefetchCacheFactory(context: Context): CacheDataSource.Factory? {
        val cache = segmentCache(context) ?: return null
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(withHeaders(upstreamFactory(context)))
    }

    /** Một kết nối tải trước có thể hủy từ luồng khác ([abort]), kèm đếm byte. */
    class PrefetchHandle internal constructor(val source: CacheDataSource, private val ab: AbortableSource) {
        fun abort() = ab.abort()
    }

    /**
     * Tạo nguồn ghi cache MỚI cho từng đoạn tải trước (mỗi đoạn một kết nối riêng), để bộ tải trước có thể
     * hủy hẳn kết nối đang kẹt và tải lại trên kết nối mới. [onBytes] được gọi mỗi khi nhận thêm byte.
     */
    fun newPrefetchHandle(context: Context, onBytes: (Int) -> Unit): PrefetchHandle? {
        val cache = segmentCache(context) ?: return null
        val upstream = withHeaders(upstreamFactory(context))
        var ab: AbortableSource? = null
        val src = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(DataSource.Factory {
                AbortableSource(upstream.createDataSource(), onBytes).also { ab = it }
            })
            .createDataSource()
        return PrefetchHandle(src, ab ?: return null)
    }

    /**
     * Worker trả link VSMOV dạng ".../hlsproxy/m3u8?url=<link gốc>" (bọc qua Worker cho trình duyệt).
     * App không cần CORS nên lấy link gốc ra để phát thẳng từ VSMOV, đỡ một chặng cho từng đoạn video.
     */
    fun directUrlOf(proxyUrl: String): String? {
        val u = Uri.parse(proxyUrl)
        if (u.path?.contains("/hlsproxy/") != true) return null
        val raw = u.getQueryParameter("url") ?: return null
        return raw.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }
}

/** DataSource chỉ chuyển tiếp, thêm việc đo thời gian từ lúc gửi yêu cầu đến lúc có phản hồi (open() trả về). */
private class TimingDataSource(private val upstream: DataSource) : DataSource {
    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val t0 = SystemClock.elapsedRealtime()
        val n = try {
            upstream.open(dataSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            PlayerHttp.noteHttp(e.responseCode)
            throw e
        }
        PlayerHttp.noteTtfb(dataSpec.uri.toString(), SystemClock.elapsedRealtime() - t0)
        return n
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = upstream.read(buffer, offset, length)
        if (n > 0) PlayerHttp.addBytes(n)
        return n
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()
}

/**
 * Bọc tầng mạng của bộ tải trước: đếm byte (để canh đoạn kẹt) và cho phép hủy từ luồng khác.
 * [abort] đánh dấu hủy rồi đóng kết nối bên dưới, nên lệnh đọc đang treo sẽ ném IOException thay vì chờ hết timeout.
 */
internal class AbortableSource(
    private val upstream: DataSource,
    private val onBytes: (Int) -> Unit,
) : DataSource {
    @Volatile private var aborted = false

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        if (aborted) throw IOException("aborted")
        try {
            return upstream.open(dataSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            PlayerHttp.noteHttp(e.responseCode)
            throw e
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (aborted) throw IOException("aborted")
        val n = upstream.read(buffer, offset, length)
        if (n > 0) {
            PlayerHttp.addBytes(n)
            onBytes(n)
        }
        return n
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    fun abort() {
        aborted = true
        try { upstream.close() } catch (e: Throwable) { }
    }
}
