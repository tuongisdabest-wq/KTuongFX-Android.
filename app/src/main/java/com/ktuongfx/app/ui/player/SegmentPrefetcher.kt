package com.ktuongfx.app.ui.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UriUtil
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import com.ktuongfx.app.data.Store
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Tải trước song song các đoạn HLS phía trước vị trí đang xem vào cache đĩa ([PlayerHttp]).
 *
 * ExoPlayer tự tải tuần tự từng đoạn trên một kết nối; server lại bóp theo từng kết nối nên với phim bitrate
 * cao một kết nối không đủ. Bộ này tải thêm các đoạn kế tiếp trên nhiều kết nối cùng lúc, ExoPlayer đọc lại
 * từ cache nên không phải chờ mạng.
 *
 * Gọi [tick] đều đặn (~500 ms) trên luồng chính. Việc tải chạy ở các luồng riêng; khi một luồng xong nó tự
 * nhận đoạn kế tiếp ngay ([fill]), không chờ tick.
 *
 * Chế độ [aggressive] (đặt cho VSMOV): canh đoạn kẹt theo byte, tăng/giảm số luồng theo đệm và tốc độ,
 * khi đệm thấp chỉ tải vài đoạn sát vị trí đang xem. Tắt thì chạy như bản cũ (4 luồng, vùng 90 giây).
 * Mọi con số bên dưới là điểm xuất phát, cần chỉnh theo số liệu mạng thật.
 */
class SegmentPrefetcher(private val context: Context) {
    private companion object {
        /** Số đoạn tải cùng lúc mặc định (chưa tính đoạn ExoPlayer tự tải). */
        const val PARALLEL_DEFAULT = 4

        /** Số luồng tải trước tối đa trong lúc khởi động (chưa READY lần nào), để đoạn đầu của player không bị tranh băng thông. */
        const val STARTUP_THREADS = 2

        /** Trần số luồng khi tăng thích ứng. */
        const val PARALLEL_MAX = 8

        /** Chỉ tải trước trong vòng 90 giây phía trước vị trí đang xem (nguồn thường, KKPhim). */
        const val AHEAD_US = 90_000_000L

        /** VSMOV: vùng tải trước mặc định 120 giây, để mạng khỏe thì đệm luôn cao. */
        const val AHEAD_VS_US = 120_000_000L

        /** Bỏ qua đoạn bắt đầu sát mép đệm: đó là đoạn ExoPlayer đang tải, tải trùng chỉ tốn băng thông. */
        const val SKIP_NEAR_BUFFER_US = 500_000L

        /** Đoạn không nhận được byte nào trong chừng này thì coi là kẹt: hủy và tải lại trên kết nối mới. */
        const val STUCK_MS = 5_000L

        /** Đoạn lỗi: thử lại sau 1s, 2s, 3s... tối đa 5s. */
        const val RETRY_STEP_MS = 1_000L
        const val RETRY_MAX_MS = 5_000L

        /** Đoạn lỗi liên tiếp từng này lần thì xóa mảnh dở trong cache trước khi thử lại. */
        const val EVICT_AFTER_FAILS = 3

        /** Cửa sổ đo tốc độ để quyết định thêm/bớt luồng. */
        const val ADAPT_WINDOW_MS = 4_000L

        /** Đệm dưới mức này là "thấp": tăng luồng và chỉ tải vài đoạn sát vị trí xem. */
        const val LOW_BUF_US = 20_000_000L

        /** Đệm trên mức này là thoải mái: được giảm dần số luồng về mặc định. */
        const val OK_BUF_US = 60_000_000L

        /** Thêm 1 luồng mà tổng tốc độ tăng hơn mức này thì giữ và có thể thêm tiếp; không thì lùi 1. */
        const val GAIN_KEEP = 1.15

        /** Sau một lần thêm luồng không có lợi, chờ chừng này mới thử thêm lại. */
        const val NO_GROW_MS = 15_000L

        // ---- Công tắc (đặt false rồi build lại để tắt riêng từng bộ khi cần khoanh vùng lỗi) ----
        const val ENABLE_DIP_BOOST = true
        const val ENABLE_SEG_BUDGET = true
        const val ENABLE_SEEK_HINT = true
        const val ENABLE_BANK = true
        const val ENABLE_HELPERS = true
        const val ENABLE_AHEAD_120 = true      // vùng tải trước VSMOV 120s thay vì 90s
        const val ENABLE_KEEP_THREADS = true   // không bớt luồng chỉ vì đệm đã đầy (luôn sẵn sàng)
        const val ENABLE_TRIM = true           // dọn đoạn đã xem khỏi cache đĩa
        const val ENABLE_DISK_GUARD = true     // canh dung lượng trống của máy

        // ---- Dọn đoạn đã xem khỏi cache đĩa (VSMOV) ----
        /** Giữ lại chừng này phía sau vị trí đang xem (player giữ 30s trong RAM, dư ra để tua lùi ngắn). */
        const val KEEP_BEHIND_US = 60_000_000L

        /** Máy sắp hết chỗ thì chỉ giữ bằng đệm sau của player. */
        const val KEEP_BEHIND_LOW_DISK_US = 30_000_000L

        /** Bao lâu xét dọn một lần, và mỗi lần dọn tối đa bao nhiêu đoạn. */
        const val TRIM_EVERY_MS = 3_000L
        const val TRIM_BATCH = 40

        // ---- Canh dung lượng trống ----
        /** Dưới mức này: tắt đệm xa, giữ ít đoạn đã xem hơn. Dưới mức CRIT: dừng tải trước. */
        const val DISK_LOW_BYTES = 400L * 1024 * 1024
        const val DISK_CRIT_BYTES = 150L * 1024 * 1024
        const val DISK_CHECK_MS = 10_000L

        // ---- Đệm xa (tích trữ khi mạng tốt, chỉ nguồn VSMOV + mạng không tính phí) ----
        /** Đệm phía trước phải đạt mức này mới bật đệm xa; dưới BANK_OFF_BUF_US thì tắt ngay. */
        const val BANK_OFF_BUF_US = 40_000_000L

        /** Tải trước tới 3 phút khi tốc độ tải >= 2 lần bitrate, 5 phút khi >= 3 lần. */
        const val BANK_LEVEL1_US = 180_000_000L
        const val BANK_LEVEL2_US = 300_000_000L

        /** Tỉ lệ bật/giữ từng mức (giữ thấp hơn bật để khỏi nhảy lên xuống). */
        const val BANK_UP1 = 2.0
        const val BANK_KEEP1 = 1.6
        const val BANK_UP2 = 3.0
        const val BANK_KEEP2 = 2.4

        /** Số mẫu tốc độ (cửa sổ 4s, đang tải đủ luồng) tối thiểu và độ tươi tối đa của số đo. */
        const val BANK_MIN_SAMPLES = 3
        const val BANK_FRESH_MS = 120_000L

        /** Sau khi đệm xa bị tắt, chờ chừng này mới thử bật lại. */
        const val BANK_COOLDOWN_MS = 60_000L

        /** Phần tích trữ không vượt tỉ lệ này của dung lượng cache đĩa. */
        const val BANK_CACHE_SHARE = 0.6

        // ---- Luồng hỗ trợ khi đệm cạn nặng ----
        /** Đệm dưới mức này thì thêm luồng hỗ trợ (rút khi đệm >= RECOVER_BUF_US). */
        const val HELPER_ON_US = 10_000_000L

        /** Số luồng hỗ trợ thêm, vượt trần PARALLEL_MAX (tối đa 8 + 2 = 10). */
        const val HELPER_MAX = 2

        /** Thấy HTTP 429 mới trong chừng này thì không cho luồng hỗ trợ (tránh bị chặn). */
        const val HELPER_BLOCK_MS = 30_000L

        // ---- Bộ nhắc đệm tụt / vừa tua (chỉ tăng luồng, không hủy đoạn nào) ----
        /** Đo đỉnh đệm trong cửa sổ này. */
        const val DIP_PEAK_WINDOW_MS = 25_000L

        /** Đỉnh đệm phải đạt ít nhất mức này thì mới xét "tụt" (tránh báo oan lúc mới vào phim). */
        const val DIP_MIN_PEAK_US = 20_000_000L

        /** Đệm hiện tại dưới tỉ lệ này của đỉnh là tụt. */
        const val DIP_RATIO = 0.7

        /** Đệm không nhích lên trong chừng này mới tính là "chưa lên". */
        const val DIP_FLAT_MS = 5_000L

        /** Chờ giữa hai lần kích hoạt. */
        const val DIP_COOLDOWN_MS = 10_000L

        /** Số luồng thêm ngay khi kích hoạt. */
        const val DIP_BOOST = 2

        /** Đệm đạt mức này thì thoát chế độ tăng tốc. */
        const val RECOVER_BUF_US = 20_000_000L

        /** Chế độ tăng tốc tối đa chừng này rồi tự thoát. */
        const val DIP_MAX_MS = 30_000L

        /** Vị trí nhảy quá mức này (ngoài thời gian trôi qua) thì coi là vừa tua. */
        const val SEEK_JUMP_US = 2_000_000L

        // ---- Ngân sách thời gian cho từng đoạn ----
        const val BUDGET_FLOOR_MS = 8_000L
        const val BUDGET_FACTOR = 1.8

        /** Nới ngân sách khi đang ở chế độ tăng tốc (nhiều đoạn tranh băng thông). */
        const val BUDGET_RELAX = 1.5

        /** Tối đa số lần hủy do quá ngân sách cho mỗi đoạn. */
        const val BUDGET_MAX_RETRY = 2

        /** Chỉ hủy khi tốc độ đoạn này dưới tỉ lệ này của trung vị các đoạn khác. */
        const val BUDGET_SLOW_RATIO = 0.5

        /** Đã nhận quá tỉ lệ này của kích thước ước tính thì để yên cho xong. */
        const val BUDGET_NEAR_DONE = 0.8

        // ---- Gợi ý vị trí khi kéo thanh tua ----
        /** Số đoạn đầu tải sẵn tại vị trí gợi ý. */
        const val HINT_SEGMENTS = 2

        /** Gợi ý được giữ (không bị hủy vì nằm ngoài vùng tải) trong chừng này. */
        const val HINT_TTL_MS = 15_000L

        /** Khớp với BackBuffer 30s của player: vị trí tua nằm trong đó thì player tự có. */
        const val BACK_BUFFER_US = 30_000_000L
    }

    private class Task(val key: String, val startUs: Long, val endUs: Long, val hint: Boolean = false) {
        @Volatile var cancelled = false
        val startedAt = SystemClock.elapsedRealtime()

        /** Byte nhận được ở lần tải này, và byte đã có sẵn trong cache lúc bắt đầu (mảnh dở lần trước). */
        @Volatile var bytes = 0L
        @Volatile var baseBytes = 0L

        /** Bị canh kẹt/đổi mạng hủy để tải lại: không tính là lỗi, không chờ thử lại. */
        @Volatile var restarted = false
        @Volatile var writer: CacheWriter? = null
        @Volatile var handle: PlayerHttp.PrefetchHandle? = null
        @Volatile var thread: Thread? = null
        @Volatile var lastByteAt = SystemClock.elapsedRealtime()
    }

    private class Snap(val pl: HlsMediaPlaylist, val curUs: Long, val bufUs: Long, val endUs: Long)

    /** true = chế độ VSMOV (canh kẹt + tăng luồng thích ứng). Đặt từ màn hình phát. */
    @Volatile var aggressive = false

    /** true = đang khởi động (player chưa READY lần nào): chỉ chạy [STARTUP_THREADS] luồng. Đặt từ màn hình phát. */
    @Volatile var startupLimited = false

    @Volatile private var parallel = PARALLEL_DEFAULT
    @Volatile private var snap: Snap? = null
    @Volatile private var released = false

    // Bộ nhắc đệm tụt / vừa tua: chỉ đụng từ luồng chính, trong tick.
    private val bufSamples = ArrayDeque<LongArray>() // [thời điểm ms, đệm phía trước µs]
    private var boostActive = false
    private var boostUntil = 0L
    private var dipCooldownUntil = 0L
    private var lastCurUs = 0L
    private var lastTickAt = 0L

    // Gợi ý tua: hintAt = thời điểm gợi ý gần nhất (0 = không có gợi ý đang giữ).
    @Volatile private var hintAt = 0L

    // Đang xóa sạch cache của tập (sau lỗi phát): không giao đoạn mới cho tới khi xóa xong.
    @Volatile private var wiping = false

    // Dọn đoạn đã xem: mọi đoạn kết thúc trước mốc này đã được dọn (chỉ đụng từ luồng chính, trong tick).
    private var trimmedUs = 0L
    @Volatile private var trimAt = 0L
    private val trimBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val trimCount = AtomicInteger(0)
    private val trimBytes = AtomicLong(0)

    // Dung lượng trống của máy (chỉ đụng từ luồng chính, trong tick).
    @Volatile private var diskLow = false
    @Volatile private var diskCrit = false
    @Volatile private var freeMb = -1L
    private var diskAt = 0L
    private val diskLowCount = AtomicInteger(0)
    private val cacheResetCount = AtomicInteger(0)

    // Đệm xa: 0 = tắt (tải trong 90s như thường), 1 = 3 phút, 2 = 5 phút.
    @Volatile private var bankLevel = 0
    @Volatile private var bankAheadUs = AHEAD_US
    private var bankCooldownUntil = 0L
    private var capBps = 0.0
    private var capSamples = 0
    private var capAt = 0L

    // Luồng hỗ trợ khi đệm cạn nặng (cộng thêm vào số luồng thường).
    @Volatile private var helpers = 0
    private var last429 = 0
    private var last429At = 0L

    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "seg-prefetch").apply { isDaemon = true }
    }

    // Hủy kết nối (đóng socket) chạy ở luồng riêng, không làm trên luồng chính.
    private val abortExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "seg-abort").apply { isDaemon = true }
    }

    // Xóa file cache (IO đĩa) chạy ở luồng riêng, không làm trên luồng chính.
    private val trimExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "seg-trim").apply { isDaemon = true }
    }

    private val running = ConcurrentHashMap<String, Task>()
    private val finished = ConcurrentHashMap.newKeySet<String>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val failN = ConcurrentHashMap<String, Int>()
    private val doneCount = AtomicInteger(0)
    private val failCount = AtomicInteger(0)
    private val stuckCount = AtomicInteger(0)
    private val netResetCount = AtomicInteger(0)
    private val dipCount = AtomicInteger(0)
    private val seekModeCount = AtomicInteger(0)
    private val budgetCount = AtomicInteger(0)
    private val hintCount = AtomicInteger(0)
    private val hintHit = AtomicInteger(0)
    private val wipeCount = AtomicInteger(0)
    private val helperOnCount = AtomicInteger(0)
    private val sizedCount = AtomicInteger(0)
    private val budgetN = ConcurrentHashMap<String, Int>()
    private val hintedKeys = ConcurrentHashMap.newKeySet<String>()
    private val segBytes = AtomicLong(0)
    private val segDurUs = AtomicLong(0)
    private var baseUri: String? = null

    // Trạng thái tăng luồng thích ứng (chỉ đụng từ luồng chính, trong tick).
    private var winStartAt = 0L
    private var winStartBytes = 0L
    private var probing = false
    private var speedBefore = 0.0
    private var noGrowUntil = 0L

    private val cm: ConnectivityManager? =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onNetworkChanged()
        }
    }

    init {
        try { cm?.registerDefaultNetworkCallback(netCallback) } catch (e: Throwable) { }
    }

    /** Mạng đổi (Wi-Fi <-> 4G...): xóa trạng thái lỗi, bỏ các kết nối cũ và tải lại ngay trên mạng mới. */
    private fun onNetworkChanged() {
        if (released) return
        bankLevel = 0
        capSamples = 0
        failedAt.clear()
        failN.clear()
        var n = 0
        for (t in running.values) {
            if (!t.cancelled) {
                t.restarted = true
                hardCancel(t)
                n++
            }
        }
        if (n > 0) netResetCount.incrementAndGet()
        fill()
    }

    fun tick(player: ExoPlayer) {
        try {
            doTick(player)
        } catch (e: Throwable) {
            // Lỗi ở đây không được ảnh hưởng việc phát.
        }
    }

    private fun doTick(player: ExoPlayer) {
        val pl = (player.currentManifest as? HlsManifest)?.mediaPlaylist
        val st = player.playbackState
        if (!Store.prefetch || pl == null || !pl.hasEndTag || pl.segments.isEmpty() ||
            st == Player.STATE_IDLE || st == Player.STATE_ENDED
        ) {
            snap = null
            lastTickAt = 0L
            resetWatch()
            cancelAll()
            return
        }
        if (pl.baseUri != baseUri) { // đổi tập/nguồn: danh sách đoạn khác hẳn
            cancelAll()
            finished.clear()
            failedAt.clear()
            failN.clear()
            segBytes.set(0)
            segDurUs.set(0)
            parallel = PARALLEL_DEFAULT
            probing = false
            winStartAt = 0L
            budgetN.clear()
            sizedCount.set(0)
            hintedKeys.clear()
            hintAt = 0L
            lastTickAt = 0L
            capBps = 0.0
            capSamples = 0
            capAt = 0L
            bankCooldownUntil = 0L
            trimmedUs = 0L
            trimAt = 0L
            resetWatch()
            baseUri = pl.baseUri
        }

        val now = SystemClock.elapsedRealtime()
        val curUs = player.currentPosition.coerceAtLeast(0L) * 1000L
        val bufUs = player.bufferedPosition.coerceAtLeast(0L) * 1000L
        val bufAheadUs = (bufUs - curUs).coerceAtLeast(0L)
        if (aggressive) checkDisk(now)
        if (aggressive) watchBuffer(now, pl, curUs, bufUs, bufAheadUs) else resetWatch()
        lastCurUs = curUs
        lastTickAt = now

        // Vùng tải: 90s phía trước (không co hẹp khi đệm thấp: luồng nào rảnh là lấy ngay đoạn kế, tải không dừng),
        // nới ra 3-5 phút khi đệm xa đang bật (mạng tốt + đệm đầy).
        val aheadUs = when {
            !aggressive -> AHEAD_US
            bankLevel > 0 -> bankAheadUs
            ENABLE_AHEAD_120 -> AHEAD_VS_US
            else -> AHEAD_US
        }
        val endUs = curUs + aheadUs

        // Tua: bỏ các đoạn đã nằm sau lưng hoặc quá xa phía trước vị trí mới.
        // Đoạn do gợi ý tua tải sẵn (ở xa vị trí đang xem) được giữ trong HINT_TTL_MS.
        val hintHeld = hintAt != 0L && now - hintAt <= HINT_TTL_MS
        for (t in running.values) {
            if (t.cancelled || (t.hint && hintHeld)) continue
            if (t.endUs <= curUs || t.startUs > endUs) cancelTask(t)
        }

        if (aggressive) {
            // Canh kẹt theo TIẾN ĐỘ byte, không theo tổng thời gian: còn nhận byte thì để yên.
            for (t in running.values) {
                if (!t.cancelled && now - t.lastByteAt > STUCK_MS) {
                    t.restarted = true
                    stuckCount.incrementAndGet()
                    hardCancel(t)
                }
            }
            if (ENABLE_SEG_BUDGET) checkBudget(now)
            updateHelpers(now, bufAheadUs)
            adapt(now, bufAheadUs)
            trimPlayed(now, pl, curUs)
        } else {
            parallel = PARALLEL_DEFAULT
        }

        snap = Snap(pl, curUs, bufUs, endUs)
        fill()
    }

    /** Đo dung lượng trống của máy (10s một lần). Ít chỗ thì tắt đệm xa và giữ ít đoạn đã xem hơn; cạn hẳn thì dừng tải trước. */
    private fun checkDisk(now: Long) {
        if (!ENABLE_DISK_GUARD) {
            diskLow = false
            diskCrit = false
            return
        }
        if (now - diskAt < DISK_CHECK_MS) return
        diskAt = now
        val free = PlayerHttp.freeBytes(context)
        if (free < 0L) return
        freeMb = free / (1024 * 1024)
        val wasLow = diskLow
        diskCrit = free < DISK_CRIT_BYTES
        diskLow = free < DISK_LOW_BYTES
        if (diskLow && !wasLow) diskLowCount.incrementAndGet()
    }

    /**
     * Dọn đoạn đã xem khỏi cache đĩa: chỉ giữ [KEEP_BEHIND_US] phía sau vị trí đang xem, nên cache chỉ còn
     * "đã xem 60s + đoạn tải trước" và không bao giờ chạm trần LRU (LRU tự xóa lúc đầy dễ làm nghẽn IO).
     * Việc xóa chạy ở luồng riêng. Tua lùi thì đoạn được tải lại sẽ được dọn khi đi qua. Bỏ qua kiểu byte-range
     * (nhiều đoạn chung một file, xóa khóa là mất cả file).
     */
    private fun trimPlayed(now: Long, pl: HlsMediaPlaylist, curUs: Long) {
        if (!ENABLE_TRIM || now - trimAt < TRIM_EVERY_MS) return
        trimAt = now
        val keep = if (diskLow) KEEP_BEHIND_LOW_DISK_US else KEEP_BEHIND_US
        val cutoff = curUs - keep
        if (cutoff <= 0L) return
        if (cutoff < trimmedUs) trimmedUs = cutoff // tua lùi: các đoạn tải lại phía sau mốc mới sẽ được dọn khi đi qua
        if (trimBusy.get()) return
        val keys = ArrayList<String>()
        var mark = trimmedUs
        for (seg in pl.segments) {
            val end = seg.relativeStartTimeUs + seg.durationUs
            if (end > cutoff) break
            if (end <= trimmedUs) continue
            if (keys.size >= TRIM_BATCH) break
            mark = end
            if (seg.byteRangeLength != C.LENGTH_UNSET.toLong()) continue
            keys.add(UriUtil.resolveToUri(pl.baseUri, seg.url).toString())
        }
        trimmedUs = mark
        if (keys.isEmpty()) return
        trimBusy.set(true)
        try {
            trimExec.execute {
                try {
                    for (k in keys) {
                        if (released) break
                        val b = PlayerHttp.cachedBytes(k)
                        finished.remove(k)
                        failedAt.remove(k)
                        failN.remove(k)
                        budgetN.remove(k)
                        if (b > 0L) {
                            PlayerHttp.evictCached(k)
                            trimBytes.addAndGet(b)
                            trimCount.incrementAndGet()
                        }
                    }
                } catch (e: Throwable) {
                } finally {
                    trimAt = 0L // còn đoạn thì dọn tiếp ở tick kế, không đợi hết chu kỳ
                    trimBusy.set(false)
                }
            }
        } catch (e: Exception) { // pool đã đóng
            trimBusy.set(false)
        }
    }

    /** Byte tối thiểu mỗi 0,5s để coi là "còn chạy" khi chờ đệm: 15% bitrate phim (tối thiểu 16 KB, tối đa 150 KB). */
    fun minMovingBytes(): Long {
        val need = bitrateBps()
        if (need <= 0.0) return 16_384L
        return (need / 8.0 * 0.5 * 0.15).toLong().coerceIn(16_384L, 150_000L)
    }

    /** Thêm 1 luồng mỗi cửa sổ khi đệm thấp/tốc độ không đủ bitrate; tổng tốc độ không tăng đủ thì lùi lại. */
    private fun adapt(now: Long, bufAheadUs: Long) {
        val nowBytes = PlayerHttp.netBytes()
        if (winStartAt == 0L) {
            winStartAt = now
            winStartBytes = nowBytes
            return
        }
        val dt = now - winStartAt
        if (dt < ADAPT_WINDOW_MS) return
        val speedBps = (nowBytes - winStartBytes) * 8000.0 / dt
        winStartAt = now
        winStartBytes = nowBytes

        // Đệm xa: tốc độ đo khi đang tải đủ luồng chính là "sức tải" của mạng lúc này.
        updateBank(now, bufAheadUs, speedBps, running.values.count { !it.cancelled && !it.hint } >= PARALLEL_DEFAULT)

        // Đang tăng tốc do đệm tụt / vừa tua: giữ nguyên số luồng, không dò và không lùi.
        if (boostActive) {
            probing = false
            return
        }

        if (probing) {
            probing = false
            if (speedBps <= speedBefore * GAIN_KEEP) {
                parallel = (parallel - 1).coerceAtLeast(PARALLEL_DEFAULT)
                noGrowUntil = now + NO_GROW_MS
            }
            return
        }

        val need = bitrateBps()
        val bufLow = bufAheadUs < LOW_BUF_US
        val tooSlow = need > 0 && speedBps < need * 1.2 && bufAheadUs < OK_BUF_US
        val struggling = bufLow || tooSlow
        if (struggling && parallel < PARALLEL_MAX && now >= noGrowUntil && running.values.count { !it.cancelled && !it.hint } >= parallel - 1) {
            speedBefore = speedBps
            parallel += 1
            probing = true
        } else if (!ENABLE_KEEP_THREADS && !struggling && bufAheadUs > OK_BUF_US && parallel > PARALLEL_DEFAULT) {
            // Bản cũ: đệm đầy thì bớt luồng. Giờ giữ nguyên để mạng biến động là có sẵn luồng bù ngay
            // (luồng rảnh không tốn gì: hết đoạn để tải thì nó tự nghỉ). Vẫn lùi khi thêm luồng không có lợi (nhánh probing).
            parallel -= 1
        }
    }

    /** Bitrate ước tính của luồng (bit/s) từ các đoạn đã tải xong; 0 nếu chưa có số liệu. */
    private fun bitrateBps(): Double {
        val us = segDurUs.get()
        if (us <= 0L) return 0.0
        return segBytes.get() * 8.0 * 1_000_000.0 / us
    }

    private fun resetWatch() {
        boostActive = false
        bufSamples.clear()
        bankLevel = 0
        helpers = 0
    }

    /**
     * Luồng hỗ trợ: đệm dưới 10s thì thêm tối đa 2 luồng (vượt trần 8, tức tối đa 10) kéo liên tục; rút khi đệm
     * lên lại 20s. Thấy HTTP 429 mới trong 30s gần nhất thì không dùng, tránh bị server chặn.
     */
    private fun updateHelpers(now: Long, bufAheadUs: Long) {
        if (!ENABLE_HELPERS) {
            helpers = 0
            return
        }
        val c = PlayerHttp.count429
        if (c != last429) {
            last429 = c
            last429At = now
        }
        val blocked = last429At != 0L && now - last429At < HELPER_BLOCK_MS
        if (blocked || bufAheadUs >= RECOVER_BUF_US) {
            helpers = 0
        } else if (bufAheadUs < HELPER_ON_US && helpers == 0) {
            helpers = HELPER_MAX
            helperOnCount.incrementAndGet()
        }
    }

    /**
     * Đệm xa: mạng tốt (tốc độ tải >= 2-3 lần bitrate), đệm đầy (>= 60s), Wi-Fi/không tính phí thì tải trước
     * tới 3-5 phút để lỡ nghẽn có vốn dự trữ. Có dấu hiệu xấu (đệm < 40s, đang tăng tốc, mạng tính phí...) thì
     * về 90s ngay. Phần tích trữ không vượt 60% dung lượng cache nên phim bitrate cao tự ngắn lại.
     */
    private fun updateBank(now: Long, bufAheadUs: Long, speedBps: Double, saturating: Boolean) {
        if (!ENABLE_BANK) {
            bankLevel = 0
            return
        }
        val need = bitrateBps()
        val metered = cm?.isActiveNetworkMetered ?: true
        if (boostActive || metered || need <= 0.0 || bufAheadUs < BANK_OFF_BUF_US || (ENABLE_DISK_GUARD && diskLow)) {
            if (bankLevel != 0) bankCooldownUntil = now + BANK_COOLDOWN_MS
            bankLevel = 0
            return
        }
        if (saturating) {
            capBps = if (capSamples == 0) speedBps else capBps * 0.7 + speedBps * 0.3
            capSamples++
            capAt = now
        }
        val ratio = capBps / need
        val fresh = capSamples >= BANK_MIN_SAMPLES && now - capAt < BANK_FRESH_MS
        val ready = bufAheadUs >= OK_BUF_US && now >= bankCooldownUntil
        val before = bankLevel
        if (!fresh) {
            // Chưa có số đo: thăm dò bằng mức 1 (cửa sổ rộng ra sẽ làm các luồng tải đủ để có số đo).
            if (bankLevel == 0 && ready) bankLevel = 1
        } else {
            bankLevel = when (bankLevel) {
                2 -> if (ratio >= BANK_KEEP2) 2 else if (ratio >= BANK_KEEP1) 1 else 0
                1 -> if (ratio >= BANK_UP2) 2 else if (ratio >= BANK_KEEP1) 1 else 0
                else -> if (!ready) 0 else if (ratio >= BANK_UP2) 2 else if (ratio >= BANK_UP1) 1 else 0
            }
        }
        if (before != 0 && bankLevel == 0) bankCooldownUntil = now + BANK_COOLDOWN_MS
        if (bankLevel > 0) {
            val want = if (bankLevel >= 2) BANK_LEVEL2_US else BANK_LEVEL1_US
            // Trần theo dung lượng: tích trữ tối đa 60% cache, tính theo bitrate thật của phim.
            val diskUs = (PlayerHttp.CACHE_MAX_BYTES * BANK_CACHE_SHARE * 8.0 / need * 1_000_000.0).toLong()
            bankAheadUs = minOf(want, diskUs).coerceAtLeast(if (ENABLE_AHEAD_120) AHEAD_VS_US else AHEAD_US)
        }
    }

    /**
     * Bộ nhắc đệm tụt / vừa tua (chỉ tăng luồng, không hủy đoạn nào):
     *  - vừa tua mà đệm trống: tăng luồng ngay, chỉ tải 15s sát mép đệm;
     *  - đệm tụt dưới 70% đỉnh 25s gần nhất mà 5s chưa nhích lên: tăng luồng ngay như trên.
     * Thoát khi đệm đủ 20s hoặc sau 30s; chờ 10s mới kích hoạt lại.
     */
    private fun watchBuffer(now: Long, pl: HlsMediaPlaylist, curUs: Long, bufUs: Long, bufAheadUs: Long) {
        if (lastTickAt != 0L) {
            val elapsedUs = (now - lastTickAt) * 1000L
            val jumped = curUs < lastCurUs - 1_000_000L || curUs > lastCurUs + elapsedUs * 2 + SEEK_JUMP_US
            if (jumped) onSeekDetected(now, pl, curUs, bufAheadUs)
        }

        bufSamples.addLast(longArrayOf(now, bufAheadUs))
        while (bufSamples.isNotEmpty() && now - bufSamples.first()[0] > DIP_PEAK_WINDOW_MS) bufSamples.removeFirst()

        if (boostActive) {
            if (bufAheadUs >= RECOVER_BUF_US || now >= boostUntil) {
                boostActive = false
                dipCooldownUntil = now + DIP_COOLDOWN_MS
                bufSamples.clear()
            }
            return
        }
        if (!ENABLE_DIP_BOOST || now < dipCooldownUntil) return
        if (pl.durationUs - bufUs < 10_000_000L) return // gần hết phim: đệm tụt là do hết đoạn để tải

        var peak = 0L
        for (smp in bufSamples) if (smp[1] > peak) peak = smp[1]
        if (peak < DIP_MIN_PEAK_US || bufAheadUs >= peak * DIP_RATIO) return

        // Mẫu gần nhất cách đây ít nhất DIP_FLAT_MS: đệm hiện tại không cao hơn nó thì là "chưa lên".
        var ref = -1L
        for (smp in bufSamples) {
            if (now - smp[0] >= DIP_FLAT_MS) ref = smp[1] else break
        }
        if (ref < 0 || bufAheadUs > ref + 500_000L) return

        startBoost(now)
        dipCount.incrementAndGet()
    }

    private fun onSeekDetected(now: Long, pl: HlsMediaPlaylist, curUs: Long, bufAheadUs: Long) {
        bufSamples.clear()
        if (hintedKeys.isNotEmpty()) {
            // Tua trúng đoạn đã được gợi ý và tải xong chưa?
            for (seg in pl.segments) {
                if (seg.relativeStartTimeUs + seg.durationUs > curUs) {
                    val key = UriUtil.resolveToUri(pl.baseUri, seg.url).toString()
                    if (hintedKeys.contains(key) && finished.contains(key)) hintHit.incrementAndGet()
                    break
                }
            }
            hintedKeys.clear()
        }
        hintAt = 0L // gợi ý đã dùng xong; các đoạn còn chạy trở lại luật vùng tải bình thường
        if (ENABLE_DIP_BOOST && !boostActive && bufAheadUs < RECOVER_BUF_US) {
            startBoost(now)
            seekModeCount.incrementAndGet()
        }
    }

    private fun startBoost(now: Long) {
        boostActive = true
        boostUntil = now + DIP_MAX_MS
        parallel = (parallel + DIP_BOOST).coerceAtMost(PARALLEL_MAX)
        probing = false
    }

    /**
     * Ngân sách thời gian cho từng đoạn (bắt đoạn nhỏ giọt mà canh kẹt 5s không bắt được).
     * Hủy cứng và tải lại (giữ mảnh dở) khi đủ cả: quá ngân sách, chậm hơn nửa trung vị các đoạn khác,
     * chưa gần xong, và chưa bị hủy kiểu này quá BUDGET_MAX_RETRY lần.
     */
    private fun checkBudget(now: Long) {
        val active = running.values.filter { !it.cancelled && !it.hint }
        if (active.size < 3) return // cần ít nhất 2 đoạn khác để so sánh
        val avgBytes = if (sizedCount.get() >= 3) segBytes.get() / sizedCount.get() else 0L
        for (t in active) {
            val age = now - t.startedAt
            val segMs = (t.endUs - t.startUs) / 1000L
            var budget = maxOf(BUDGET_FLOOR_MS.toDouble(), segMs * BUDGET_FACTOR)
            if (boostActive) budget *= BUDGET_RELAX
            if (age <= budget) continue
            if ((budgetN[t.key] ?: 0) >= BUDGET_MAX_RETRY) continue
            if (avgBytes > 0L && (t.baseBytes + t.bytes).toDouble() >= avgBytes * BUDGET_NEAR_DONE) continue
            val peers = active
                .filter { it !== t && now - it.startedAt >= 2_000L }
                .map { it.bytes * 8000.0 / (now - it.startedAt) }
                .sorted()
            if (peers.size < 2) continue
            val median = peers[peers.size / 2]
            val mine = t.bytes * 8000.0 / age
            if (mine >= median * BUDGET_SLOW_RATIO) continue
            budgetN[t.key] = (budgetN[t.key] ?: 0) + 1
            t.restarted = true
            budgetCount.incrementAndGet()
            hardCancel(t)
        }
    }

    /**
     * Gợi ý tua: bro đang kéo thanh tua và dừng một chút ở [posMs]. Tải sẵn vài đoạn đầu tại đó vào cache,
     * thả tay là ExoPlayer đọc từ cache (đoạn nào còn đang tải thì chờ nó xong, không tải trùng).
     * Khe riêng, không tính vào số luồng. Chỉ chạy ở chế độ VSMOV.
     */
    @Synchronized
    fun hintSeek(posMs: Long) {
        if (!ENABLE_SEEK_HINT || !aggressive || released || !Store.prefetch) return
        val s = snap ?: return
        val now = SystemClock.elapsedRealtime()
        val posUs = posMs.coerceAtLeast(0L) * 1000L
        val keep = HashSet<String>()
        // Vị trí đã nằm trong vùng đệm (kể cả đệm phía sau): player tự có, không cần gợi ý.
        val inBuffer = posUs >= s.curUs - BACK_BUFFER_US && posUs <= s.bufUs
        if (!inBuffer) {
            val pl = s.pl
            var n = 0
            var launched = 0
            for (seg in pl.segments) {
                if (seg.relativeStartTimeUs + seg.durationUs <= posUs) continue
                val uri = UriUtil.resolveToUri(pl.baseUri, seg.url)
                val key = uri.toString()
                keep.add(key)
                if (!finished.contains(key) && !running.containsKey(key)) {
                    val failed = failedAt[key]
                    val waiting = failed != null && now - failed < retryDelay(key)
                    if (!waiting && launch(key, uri, seg, true)) launched++
                }
                if (++n >= HINT_SEGMENTS) break
            }
            if (launched > 0) hintCount.incrementAndGet()
        }
        hintedKeys.clear()
        hintedKeys.addAll(keep)
        hintAt = if (keep.isEmpty()) 0L else now
        // Hủy nhẹ gợi ý cũ không còn dùng (đổi chỗ kéo): giữ mảnh dở trong cache.
        for (t in running.values) {
            if (t.hint && !t.cancelled && !keep.contains(t.key)) cancelTask(t)
        }
    }

    /** Giao các đoạn kế tiếp cho các luồng còn trống. Gọi từ tick và từ luồng tải vừa xong. */
    @Synchronized
    private fun fill() {
        if (released || wiping || (ENABLE_DISK_GUARD && diskCrit)) return
        val s = snap ?: return
        // Đoạn đã bị hủy (đang thoát) không chiếm luồng, nhưng khóa của nó vẫn giữ tới khi thoát hẳn.
        val cap = if (startupLimited) STARTUP_THREADS else parallel + helpers
        var slots = cap - running.values.count { !it.cancelled && !it.hint }
        if (slots <= 0) return
        val pl = s.pl
        val now = SystemClock.elapsedRealtime()
        for (seg in pl.segments) {
            if (slots <= 0) break
            val start = seg.relativeStartTimeUs
            if (start + seg.durationUs <= s.curUs) continue
            if (start <= s.bufUs + SKIP_NEAR_BUFFER_US) continue
            if (start > s.endUs) break
            val uri = UriUtil.resolveToUri(pl.baseUri, seg.url)
            val key = uri.toString()
            if (finished.contains(key) || running.containsKey(key)) continue
            val failed = failedAt[key]
            if (failed != null && now - failed < retryDelay(key)) continue
            if (launch(key, uri, seg)) slots--
        }
    }

    private fun retryDelay(key: String): Long {
        val n = failN[key] ?: 1
        return (RETRY_STEP_MS * n).coerceAtMost(RETRY_MAX_MS)
    }

    private fun launch(key: String, uri: Uri, seg: HlsMediaPlaylist.Segment, hint: Boolean = false): Boolean {
        val task = Task(key, seg.relativeStartTimeUs, seg.relativeStartTimeUs + seg.durationUs, hint)
        val h = PlayerHttp.newPrefetchHandle(context) { n ->
            task.lastByteAt = SystemClock.elapsedRealtime()
            task.bytes += n
        } ?: return false
        task.handle = h
        running[key] = task
        try {
            pool.execute {
                var ok = false
                task.thread = Thread.currentThread()
                try {
                    if (task.cancelled) return@execute
                    task.baseBytes = PlayerHttp.cachedBytes(key)
                    val b = DataSpec.Builder().setUri(uri)
                    if (seg.byteRangeLength != C.LENGTH_UNSET.toLong()) {
                        b.setPosition(seg.byteRangeOffset).setLength(seg.byteRangeLength)
                    }
                    val writer = CacheWriter(h.source, b.build(), null, null)
                    task.writer = writer
                    if (task.cancelled) writer.cancel()
                    writer.cache() // chặn tới khi xong; đoạn nào đã có trong cache thì được bỏ qua
                    ok = true
                } catch (e: IOException) {
                    // Bị hủy (InterruptedIOException) hoặc lỗi mạng: xử lý ở finally.
                } catch (e: Throwable) {
                } finally {
                    task.thread = null
                    Thread.interrupted() // xóa cờ ngắt nếu bị hủy cứng, để luồng này dùng lại sạch
                    running.remove(key, task)
                    if (ok) {
                        finished.add(key)
                        failedAt.remove(key)
                        failN.remove(key)
                        budgetN.remove(key)
                        doneCount.incrementAndGet()
                        val got = PlayerHttp.cachedBytes(key)
                        if (got > 0) {
                            segBytes.addAndGet(got)
                            segDurUs.addAndGet(task.endUs - task.startUs)
                            sizedCount.incrementAndGet()
                        }
                    } else if (task.restarted) {
                        // Hủy để tải lại: giữ mảnh dở (tải tiếp), không tính lỗi, tải lại ngay ở fill() bên dưới.
                    } else if (!task.cancelled) {
                        failCount.incrementAndGet()
                        val n = (failN[key] ?: 0) + 1
                        failN[key] = n
                        failedAt[key] = SystemClock.elapsedRealtime()
                        if (n >= EVICT_AFTER_FAILS) PlayerHttp.evictCached(key) // nghi mảnh dở hỏng
                    }
                    fill() // giao đoạn kế ngay, không chờ tick
                }
            }
            return true
        } catch (e: Exception) { // pool đã đóng
            running.remove(key, task)
            return false
        }
    }

    /** Hủy nhẹ (tua đi chỗ khác): dừng sau khối dữ liệu hiện tại. */
    private fun cancelTask(t: Task) {
        t.cancelled = true
        t.writer?.cancel()
    }

    /** Hủy cứng (kẹt, đổi mạng): đóng kết nối đang treo và ngắt luồng, để đoạn được tải lại trên kết nối mới. */
    private fun hardCancel(t: Task) {
        t.cancelled = true
        t.writer?.cancel()
        val h = t.handle
        val th = t.thread
        try {
            abortExec.execute {
                h?.abort()
                th?.interrupt()
            }
        } catch (e: Exception) {
        }
    }

    private fun cancelAll() {
        for (t in running.values) if (!t.cancelled) cancelTask(t)
    }

    /** Thang biện pháp cứng, bậc 1: hủy hết các đoạn đang tải và tải lại trên kết nối mới. */
    fun abortAll() {
        PlayerHttp.rotateNow() // kết nối đang đứng: thay luôn "ống", đừng tải lại trên kết nối cũ
        for (t in running.values) {
            if (!t.cancelled) {
                t.restarted = true
                stuckCount.incrementAndGet()
                hardCancel(t)
            }
        }
    }

    /** Thang biện pháp cứng, bậc 2: xóa mảnh dở của vài đoạn sát mép đệm khỏi cache. */
    fun evictPartialNearBuffer(player: ExoPlayer) {
        try {
            val pl = (player.currentManifest as? HlsManifest)?.mediaPlaylist ?: return
            val bufUs = player.bufferedPosition.coerceAtLeast(0L) * 1000L
            var n = 0
            for (seg in pl.segments) {
                if (seg.relativeStartTimeUs + seg.durationUs <= bufUs) continue
                val key = UriUtil.resolveToUri(pl.baseUri, seg.url).toString()
                finished.remove(key)
                PlayerHttp.evictCached(key)
                if (++n >= 2) break
            }
        } catch (e: Throwable) {
        }
    }

    /**
     * Khóa (địa chỉ) mọi thứ của tập đang phát có thể nằm trong cache: các đoạn, đoạn khởi tạo (nếu có)
     * và các playlist. Lấy từ playlist đang phát của player; không có thì trả danh sách rỗng.
     */
    fun currentEpisodeKeys(player: ExoPlayer): List<String> {
        val keys = LinkedHashSet<String>()
        try {
            val m = player.currentManifest as? HlsManifest ?: return emptyList()
            val pl = m.mediaPlaylist
            keys.add(pl.baseUri)
            keys.add(m.multivariantPlaylist.baseUri)
            for (seg in pl.segments) {
                keys.add(UriUtil.resolveToUri(pl.baseUri, seg.url).toString())
                val init = seg.initializationSegment
                if (init != null) keys.add(UriUtil.resolveToUri(pl.baseUri, init.url).toString())
            }
        } catch (e: Throwable) {
        }
        return keys.toList()
    }

    /**
     * Xóa sạch cache của [keys] (thường là cả tập đang xem) và quên mọi trạng thái đã nhớ về chúng
     * (đã xong, số lần lỗi, thời điểm lỗi, số lần hủy do quá ngân sách). Hủy các đoạn đang tải, chờ chúng
     * thoát (tối đa 1,5s) rồi xóa ở luồng riêng; trong lúc đó không giao đoạn mới. Xong thì gọi [onDone]
     * (ở luồng xóa), sau đó bộ tải trước tự tải lại từ vị trí đang xem.
     */
    fun wipeEpisode(keys: List<String>, onDone: () -> Unit) {
        wiping = true
        for (t in running.values) {
            if (!t.cancelled) {
                t.restarted = true
                hardCancel(t)
            }
        }
        Thread({
            try {
                val t0 = SystemClock.elapsedRealtime()
                while (running.isNotEmpty() && SystemClock.elapsedRealtime() - t0 < 1_500L) Thread.sleep(50)
                for (k in keys) {
                    finished.remove(k)
                    failedAt.remove(k)
                    failN.remove(k)
                    budgetN.remove(k)
                    PlayerHttp.evictCached(k)
                }
                hintedKeys.clear()
                wipeCount.incrementAndGet()
            } catch (e: Throwable) {
            } finally {
                wiping = false
                try { onDone() } catch (e: Throwable) { }
            }
        }, "KTWipe").start()
    }

    /**
     * Lỗi nội bộ lặp lại (IllegalStateException trong lúc tải đoạn): hủy hết đoạn đang tải, chờ chúng thoát,
     * rồi bỏ hẳn cache đĩa (đóng và dựng lại từ đầu). Gọi [onDone] (ở luồng riêng) khi xong; người gọi dựng lại player.
     * Người gọi nên dừng player trước (player.stop()) để không còn ai đọc cache lúc nó bị đóng.
     */
    fun resetCache(onDone: () -> Unit) {
        wiping = true
        for (t in running.values) {
            if (!t.cancelled) {
                t.restarted = true
                hardCancel(t)
            }
        }
        Thread({
            try {
                val t0 = SystemClock.elapsedRealtime()
                while (running.isNotEmpty() && SystemClock.elapsedRealtime() - t0 < 1_500L) Thread.sleep(50)
                Thread.sleep(300) // để player kịp hủy các lần tải của nó
                finished.clear()
                failedAt.clear()
                failN.clear()
                budgetN.clear()
                hintedKeys.clear()
                trimmedUs = 0L
                PlayerHttp.resetCache()
                cacheResetCount.incrementAndGet()
            } catch (e: Throwable) {
            } finally {
                wiping = false
                try { onDone() } catch (e: Throwable) { }
            }
        }, "KTReset").start()
    }

    /** Một dòng trạng thái cho bảng thống kê. */
    fun status(): String {
        if (!Store.prefetch) return "Tải trước: tắt"
        val mb = PlayerHttp.cacheBytes() / (1024 * 1024)
        return "Tải trước: ${running.values.count { !it.cancelled && !it.hint }}/${parallel + helpers} luồng${if (boostActive) " (tăng tốc)" else ""}${if (helpers > 0) " (+$helpers hỗ trợ)" else ""} · ${doneCount.get()} xong · ${failCount.get()} lỗi · " +
            "kẹt tải lại ${stuckCount.get()} · đổi mạng ${netResetCount.get()}\n" +
            "tụt đệm ${dipCount.get()} (tua ${seekModeCount.get()}) · quá hạn ${budgetCount.get()} · gợi ý tua ${hintCount.get()} trúng ${hintHit.get()} · xóa cache ${wipeCount.get()}\n" +
            "đệm xa ${if (bankLevel > 0) "${bankAheadUs / 60_000_000L} phút" else "tắt"} · luồng hỗ trợ ×${helperOnCount.get()}\n" +
            "dọn đã xem ${trimCount.get()} đoạn (${trimBytes.get() / (1024 * 1024)} MB) · máy trống ${if (freeMb >= 0) "$freeMb MB" else "?"}${if (diskLow) " (ÍT)" else ""} · đĩa ít ×${diskLowCount.get()} · reset cache ×${cacheResetCount.get()}\n" +
            "HTTP 403: ${PlayerHttp.count403} · 429: ${PlayerHttp.count429} · cache $mb MB"
    }

    fun release() {
        released = true
        snap = null
        try { cm?.unregisterNetworkCallback(netCallback) } catch (e: Throwable) { }
        for (t in running.values) {
            t.restarted = true
            hardCancel(t)
        }
        pool.shutdownNow()
        abortExec.shutdown()
        trimExec.shutdown()
    }
}
