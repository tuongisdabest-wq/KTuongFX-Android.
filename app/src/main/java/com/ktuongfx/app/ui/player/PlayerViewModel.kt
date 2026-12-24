package com.ktuongfx.app.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.CdnRepository
import com.ktuongfx.app.data.MatchInput
import com.ktuongfx.app.data.TmdbMatch
import com.ktuongfx.app.data.Episode
import com.ktuongfx.app.data.CustomSubItem
import com.ktuongfx.app.data.MovieDetail
import com.ktuongfx.app.data.Server
import com.ktuongfx.app.data.Session
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.SubTrack
import com.ktuongfx.app.data.Subs
import com.ktuongfx.app.data.TmdbRepository
import com.ktuongfx.app.data.VsmovRepository
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.data.asText
import com.ktuongfx.app.data.epTitle
import com.ktuongfx.app.data.soft
import com.ktuongfx.app.data.toMatchInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Một nguồn phát đã sẵn sàng: m3u8 (ExoPlayer) và/hoặc embed (WebView dự phòng). */
data class PlayItem(
    val key: String,
    val source: String,
    val server: Int,
    val ep: Int,
    val m3u8: String?,
    val embed: String?,
    val subs: List<SubTrack>,
    val startMs: Long,
    /** Có phụ đề do admin upload (ưu tiên chọn mặc định). */
    val adminSub: String? = null,
    /** Link dự phòng (qua Worker) dùng khi phát thẳng từ VSMOV bị lỗi. */
    val m3u8Fallback: String? = null,
    /** > 0: lần trước tập này lỗi nặng ở vị trí này (ms); phát lại từ đầu và hiện nút nhắc "Xem tiếp". */
    val resumeHintMs: Long = 0L
)

class PlayerViewModel(handle: SavedStateHandle) : ViewModel() {
    /** Phim CDN: slug ban đầu là "cdn:{id video}", sau khi tải xong đổi thành "cdn:{key ô phim}" để vị trí xem dùng chung cho cả bộ. */
    var slug: String = handle.get<String>("slug") ?: ""
        private set

    /** Nguồn của phim: "KK" hoặc "VS" (phim chỉ có trên VSMOV). */
    val provider: String = handle.get<String>("p") ?: "KK"

    /** Phim lấy từ Server (mini-video-cdn), không qua KK/VS/Worker. */
    val isCdn: Boolean = provider == "CDN"

    /** "KK", "VS", "SV" (bản trên Server của phim KK/VS) hoặc "CDN" */
    var source by mutableStateOf(handle.get<String>("source") ?: "KK")
        private set
    var serverIdx by mutableIntStateOf(handle.get<Int>("server") ?: 0)
        private set
    var epIdx by mutableIntStateOf(handle.get<Int>("ep") ?: 0)
        private set

    var title by mutableStateOf("")
        private set
    var kkServers by mutableStateOf<List<Server>>(emptyList())
        private set
    var vsServers by mutableStateOf<List<Server>>(emptyList())
        private set
    var item by mutableStateOf<PlayItem?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** true = bỏ qua m3u8, dùng WebView phát link_embed (khi m3u8 lỗi). */
    var forceEmbed by mutableStateOf(false)
        private set

    /** Đang tìm bản VSMOV theo yêu cầu của người xem. */
    var vsLoading by mutableStateOf(false)
        private set

    /** Đã tìm mà VSMOV không có phim này. */
    var vsMissing by mutableStateOf(false)
        private set

    /** Tìm VSMOV bị lỗi mạng (khác với "không có"). */
    var vsError by mutableStateOf(false)
        private set

    /** Ứng viên để hỏi "có phải phim bạn đang tìm không"; rỗng = không hỏi. */
    var vsAsk by mutableStateOf<List<VsmovRepository.VsCandidate>>(emptyList())
        private set

    private var kkMovie: MovieDetail? = null
    private var tmdbIdStr: String? = null

    var svServers by mutableStateOf<List<Server>>(emptyList())
        private set

    val servers: List<Server> get() = when (source) { "VS" -> vsServers; "SV" -> svServers; else -> kkServers }
    /** Server riêng có tập đang xem không. */
    val svHasEpisode: Boolean get() = svServers.firstOrNull()?.server_data?.getOrNull(epIdx)?.link_m3u8?.isNotBlank() == true
    val vsAvailable: Boolean get() = vsServers.isNotEmpty()
    val kkAvailable: Boolean get() = !isCdn && kkServers.isNotEmpty()

    /** Còn tập kế tiếp trong server hiện tại. */
    val hasNext: Boolean get() = servers.getOrNull(serverIdx)?.server_data?.getOrNull(epIdx + 1)
        ?.let { source != "SV" || it.link_m3u8.isNotBlank() } == true

    private var playJob: Job? = null
    private var customSubs: List<CustomSubItem> = emptyList()
    private var poster = ""
    private var lastSyncAt = 0L

    init {
        start()
    }

    fun currentEpisodeLabel(): String {
        val ep = servers.getOrNull(serverIdx)?.server_data?.getOrNull(epIdx) ?: return ""
        return epTitle(ep.name)
    }

    private fun start() {
        viewModelScope.launch {
            if (isCdn) {
                startCdn()
                return@launch
            }
            val res = soft { Api.detailBy(provider, slug) }
            val m = res?.movie
            if (res == null || !res.status || m == null) {
                error = "Không tải được thông tin phim."
                return@launch
            }
            title = m.name
            poster = Api.image(m.thumb_url.ifBlank { m.poster_url })
            val servers = res.episodes.filter { it.server_data.isNotEmpty() }
            customSubs = WorkerApi.customSubtitles(slug)

            if (provider == "VS") {
                vsServers = servers
                val input = m.toMatchInput(provider)
                if (source == "SV") {
                    loadSv(m, input, soft { TmdbRepository.resolveMatch(input) }, servers)
                    if (svServers.isEmpty()) source = "VS"
                    play()
                } else {
                    source = "VS"
                    play()
                    loadSv(m, input, soft { TmdbRepository.resolveMatch(input) }, servers)
                }
                return@launch
            }
            kkServers = servers

            val input = m.toMatchInput()
            val match = soft { TmdbRepository.resolveMatch(input) }
            val tid = if (match != null && TmdbRepository.isConfident(input, match)) match.id.toString()
            else m.tmdb?.id.asText()
            kkMovie = m
            tmdbIdStr = tid

            // Đang xem tiếp bằng Server riêng: phải có danh sách trước khi phát. Còn lại tìm song song, không làm chậm phim.
            if (source == "SV") {
                loadSv(m, input, match, servers)
                if (svServers.isEmpty()) source = "KK"
            } else {
                launch { loadSv(m, input, match, servers) }
            }

            if (source == "VS") {
                // Người xem đã chủ động chọn VSMOV: tìm thẳng (có dùng lại kết quả/lựa chọn đã lưu), không qua cổng song ngữ.
                vsServers = soft { VsmovRepository.find(m, tid) }?.servers ?: emptyList()
                if (vsServers.isEmpty()) source = "KK"
                play()
            } else if (source == "SV") {
                play()
                vsServers = soft { VsmovRepository.findGated(m, tid) }?.servers ?: emptyList()
            } else {
                play()
                vsServers = soft { VsmovRepository.findGated(m, tid) }?.servers ?: emptyList()
            }
        }
    }

    private suspend fun loadSv(m: MovieDetail, input: MatchInput, match: TmdbMatch?, base: List<Server>) {
        if (match == null || !TmdbRepository.isConfident(input, match)) return
        val season = CdnRepository.seasonOf(match.season, m.name, m.origin_name)
        val list = base.firstOrNull()?.server_data.orEmpty()
        svServers = listOfNotNull(soft { CdnRepository.serverFor(match.id, match.mediaType, season, list) })
    }

    /** Nguồn CDN: một server duy nhất gồm các tập của ô phim; master resolve theo CDN_HUB. */
    private suspend fun startCdn() {
        // slug là key của ô phim (mở từ màn chi tiết, kèm số tập) hoặc id của một video (nút "Phát ngay").
        val wanted = slug.removePrefix("cdn:")
        val titles = soft { CdnRepository.titles() }
        val byKey = titles?.firstOrNull { it.key == wanted }
        val found = byKey ?: titles?.firstOrNull { t -> t.episodes.any { it.id == wanted } }
        if (found == null) {
            error = "Không tải được phim từ Server."
            return
        }
        val t = CdnRepository.withTmdb(found)
        slug = "cdn:${t.key}"
        title = t.name
        poster = t.poster.orEmpty()
        kkServers = listOf(Server("Server", t.playerEpisodes()))
        serverIdx = 0
        epIdx = if (byKey != null) epIdx.coerceIn(0, t.episodes.lastIndex)
        else t.episodes.indexOfFirst { it.id == wanted }.coerceAtLeast(0)
        play()
    }

    /** true = lần phát kế tiếp phải lấy link mới (người xem bấm "Thử lại"), không dùng link đã lưu. */
    private var freshNext = false

    private fun play() {
        val freshReq = freshNext
        freshNext = false
        playJob?.cancel()
        playJob = viewModelScope.launch {
            error = null
            forceEmbed = false
            val src = source
            val s = serverIdx
            val e = epIdx
            // Tập này lần trước lỗi nặng: dọn cache, lấy link mới, phát từ đầu (nút nhắc cho người xem chọn xem tiếp).
            val badPos = Store.takeBad(slug, src, s, e)
            if (badPos >= 0) {
                item = null // gỡ player cũ (nếu đang chạy) trước khi đóng cache
                delay(300)
                withContext(Dispatchers.IO) { PlayerHttp.resetCache() }
            }
            val ep = servers.getOrNull(s)?.server_data?.getOrNull(e)
            if (ep == null) {
                error = "Không tìm thấy tập phim."
                return@launch
            }
            val fresh = freshReq || badPos >= 0
            val embed = ep.link_embed.takeIf { it.isNotBlank() }
            var m3u8: String? = null
            var m3u8Fallback: String? = null
            var subs = emptyList<SubTrack>()
            if (src == "VS") {
                val r = soft { VsmovRepository.resolve(ep.link_embed, fresh) }
                if (r != null) {
                    // Ưu tiên phát thẳng từ VSMOV; lỗi thì player tự lùi về link qua Worker.
                    val direct = PlayerHttp.directUrlOf(r.m3u8)
                    if (direct != null) {
                        m3u8 = direct
                        m3u8Fallback = r.m3u8
                    } else {
                        m3u8 = r.m3u8
                    }
                    subs = r.subtitles.filter { it.url.isNotBlank() }
                }
            } else {
                m3u8 = ep.link_m3u8.takeIf { it.isNotBlank() }
                if ((isCdn || src == "SV") && m3u8 != null) subs = CdnRepository.subtitles(m3u8)
            }
            // Phụ đề admin upload theo từng tập (mã 3 chữ cái "xaa", "xab"… để ExoPlayer chọn được).
            val adm = customSubs.filter { src != "SV" && it.url.isNotBlank() && it.ep_idx == e }
                .mapIndexed { i, c -> SubTrack("xa$i", c.lang_label.ifBlank { "Phụ đề" }, c.url) }
            // Phụ đề admin đứng trước để khi cùng ngôn ngữ thì được ưu tiên.
            subs = Subs.arrange(adm + subs)
            if (m3u8 == null) {
                error = if (src == "VS" && embed != null) {
                    "Không lấy được link phát từ VSMOV. Kiểm tra mạng rồi thử lại."
                } else {
                    "Tập này chưa có nguồn phát."
                }
                return@launch
            }
            var start = Store.getPosition(slug, src, s, e)
            if (Store.getProgress(slug, src, s, e) > 0.95f) start = 0L
            if (badPos >= 0) start = 0L
            Store.saveLast(slug, src, s, e)
            item = PlayItem("$src|$s|$e", src, s, e, m3u8, embed, subs, start, adminSub = adm.firstOrNull()?.code, m3u8Fallback = m3u8Fallback,
                resumeHintMs = if (badPos >= 10_000L) badPos else 0L)
        }
    }

    /** Lưu "Đang xem dở" cục bộ và (nếu đã đăng nhập) đồng bộ lên server mỗi ~30 giây. */
    fun saveHistory(posMs: Long, durMs: Long, force: Boolean = false) {
        if (isCdn) return // chưa đưa phim CDN vào Lịch sử/Xem tiếp ở Trang chủ (vị trí xem vẫn lưu theo slug cdn:)
        if (durMs <= 0 || posMs < 3000) return
        val it = item ?: return
        Store.touchHistory(
            Store.HistEntry(slug, title, poster, provider, it.source, it.server, it.ep, currentEpisodeLabel(), posMs, durMs, 0L)
        )
        val token = Session.token
        val now = System.currentTimeMillis()
        if (token.isBlank() || (!force && now - lastSyncAt < 30_000)) return
        lastSyncAt = now
        val label = currentEpisodeLabel()
        val epIdxNow = it.ep
        viewModelScope.launch {
            try {
                WorkerApi.postHistory(token, slug, title, poster, if (provider == "VS") "VS" else "KK", posMs / 1000.0, epIdxNow, label)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Session.onUnauthorized(e)
            }
        }
    }

    fun select(server: Int, ep: Int) {
        serverIdx = server
        epIdx = ep
        resetRecovery()
        play()
    }

    /** @return false nếu đã là tập cuối. */
    fun next(): Boolean {
        val list = servers.getOrNull(serverIdx)?.server_data ?: return false
        if (epIdx + 1 >= list.size || !hasNext) return false
        epIdx += 1
        resetRecovery()
        play()
        return true
    }

    fun switchSource(src: String) {
        if (src == source) return
        if (src == "VS" && vsServers.isEmpty()) return
        if (src == "KK" && kkServers.isEmpty()) return
        if (src == "SV" && !svHasEpisode) return
        source = src
        serverIdx = 0
        val size = servers.firstOrNull()?.server_data?.size ?: 1
        epIdx = epIdx.coerceAtMost(size - 1).coerceAtLeast(0)
        resetRecovery()
        // Lô 1A: quay lại VSMOV từ nguồn khác thì luôn lấy link mới (link lưu 1 giờ có thể đã hết hạn).
        if (src == "VS") freshNext = true
        play()
    }

    /**
     * Người xem chọn VSMOV. Nếu chưa có dữ liệu VSMOV (lúc mở phim chỉ tự tìm khi Worker báo có sub rời)
     * thì tìm ngay bây giờ, không phụ thuộc danh sách song ngữ.
     */
    fun requestVs() {
        if (source == "VS") return
        if (vsServers.isNotEmpty()) {
            switchSource("VS")
            return
        }
        val m = kkMovie ?: return
        if (vsLoading) return
        vsLoading = true
        vsMissing = false
        vsError = false
        viewModelScope.launch {
            applyVs(soft { VsmovRepository.search(m, tmdbIdStr) } ?: VsmovRepository.VsFind.Error)
        }
    }

    private fun applyVs(r: VsmovRepository.VsFind) {
        vsLoading = false
        when (r) {
            is VsmovRepository.VsFind.Found -> {
                vsServers = r.info.servers
                switchSource("VS")
            }
            is VsmovRepository.VsFind.Ask -> vsAsk = r.candidates
            VsmovRepository.VsFind.None -> vsMissing = true
            VsmovRepository.VsFind.Error -> vsError = true
        }
    }

    fun pickVs(c: VsmovRepository.VsCandidate) {
        val m = kkMovie ?: return
        vsAsk = emptyList()
        vsLoading = true
        viewModelScope.launch {
            applyVs(soft { VsmovRepository.confirm(m, c) } ?: VsmovRepository.VsFind.Error)
        }
    }

    fun rejectVs() {
        val m = kkMovie ?: return
        VsmovRepository.rejectAll(m, vsAsk)
        vsAsk = emptyList()
        vsMissing = true
    }

    fun dismissAsk() {
        vsAsk = emptyList()
    }

    private var prefetchedKey: String? = null

    /** Xem được khoảng 70% tập VSMOV thì đổi sẵn link của tập kế tiếp, để bấm "tập sau" không phải chờ. */
    fun prefetchNext() {
        val cur = item ?: return
        if (cur.source != "VS" || prefetchedKey == cur.key) return
        prefetchedKey = cur.key
        val next = servers.getOrNull(cur.server)?.server_data?.getOrNull(cur.ep + 1) ?: return
        viewModelScope.launch { soft { VsmovRepository.resolve(next.link_embed) } }
    }

    /** Có lỗi nặng trong phiên xem này (để dọn cache khi thoát). */
    private var hadSevereError = false

    /**
     * ExoPlayer lỗi (đã hết lượt tự thử lại): báo lỗi, không còn lùi về WebView.
     * [posMs] = vị trí đang xem lúc lỗi: lưu dấu "tập hỏng" để lần vào sau phát sạch từ đầu.
     */
    fun onPlaybackError(message: String, posMs: Long = -1L) {
        val cur = item
        if (cur != null && posMs >= 0) {
            Store.markBad(slug, cur.source, cur.server, cur.ep, (posMs - 5_000L).coerceAtLeast(0L))
        }
        hadSevereError = true
        error = message
    }

    override fun onCleared() {
        super.onCleared()
        // Thoát khi vẫn đang ở màn hình lỗi: dọn cache (chờ chút cho player/bộ tải trước thoát hẳn rồi mới đóng).
        if (hadSevereError) {
            Thread({
                try {
                    Thread.sleep(600)
                    PlayerHttp.resetCache()
                } catch (e: Throwable) {
                }
            }, "KTCleanup").start()
        }
    }

    /** Khóa (địa chỉ) các đoạn của tập vừa lỗi phát; bấm "Thử lại" xóa sạch cache các đoạn này trước. */
    var errorKeys: List<String> = emptyList()

    /** Nút "Thử lại": xóa sạch cache của tập vừa lỗi, lấy link mới rồi phát tiếp từ vị trí đã lưu. */
    fun retry() {
        val keys = errorKeys
        errorKeys = emptyList()
        // Người xem ở lại thử tiếp: không cần dấu "hỏng" nữa (phát tiếp từ vị trí đã lưu như cũ).
        item?.let { Store.takeBad(slug, it.source, it.server, it.ep) }
        hadSevereError = false
        viewModelScope.launch {
            // Màn hình lỗi đang hiện nên player và bộ tải trước đã thoát; xóa các đoạn lỗi rồi dựng lại cả cache.
            withContext(Dispatchers.IO) {
                for (k in keys) PlayerHttp.evictCached(k)
                delay(300)
                PlayerHttp.resetCache()
            }
            resetRecovery()
            freshNext = true
            item = null
            play()
        }
    }

    // ---- Tự phục hồi (Lô 1B + thang biện pháp cứng của Lô 2) ----

    /** Tập (key) đã được tự lấy link mới một lần; lỗi tiếp theo của tập đó mới báo như cũ. */
    private var refreshedKey: String? = null
    private var refreshedAt = 0L

    /** Mốc (elapsedRealtime) bắt đầu đứng thật, 0 = không đứng. Giữ ở đây để không mất khi player được dựng lại. */
    var stallSince = 0L

    /** Bậc đã leo trong thang biện pháp cứng (0 = chưa làm gì). */
    var stallStep = 0

    private fun resetRecovery() {
        errorKeys = emptyList()
        refreshedKey = null
        stallSince = 0L
        stallStep = 0
        refreshTimes.clear()
        firstErr = null
    }

    /** Lần lỗi phát ĐẦU TIÊN của tập hiện tại (mã lỗi, máy chủ, đã đệm bao lâu...), hiện trong bảng thống kê để chẩn đoán. */
    var firstErr: String? = null

    /** Các lần dựng lại player + lấy link mới trong 2 phút gần nhất của tập này. */
    private val refreshTimes = ArrayDeque<Long>()

    /**
     * Chặn vòng lặp "lỗi -> lấy link mới -> lỗi": mỗi tập chỉ được dựng lại + lấy link mới tối đa 2 lần trong 2 phút.
     * Gọi hàm này = xin phép (được phép thì tự ghi nhận một lần).
     */
    fun allowHardRefresh(): Boolean {
        val now = System.currentTimeMillis()
        while (refreshTimes.isNotEmpty() && now - refreshTimes.first() > 120_000L) refreshTimes.removeFirst()
        if (refreshTimes.size >= 2) return false
        refreshTimes.addLast(now)
        return true
    }

    /**
     * Lô 1B: VSMOV báo IO_UNSPECIFIED hoặc 403 thì lấy link mới MỘT lần rồi phát tiếp từ vị trí cũ.
     * @return true nếu đã bắt đầu lấy link mới (người gọi không xử lý lỗi tiếp); false nếu đã làm rồi / không phải VSMOV.
     */
    fun refreshLinkOnce(): Boolean {
        val cur = item ?: return false
        if (cur.source != "VS" || refreshedKey == cur.key) return false
        if (!allowHardRefresh()) return false
        refreshedKey = cur.key
        refreshedAt = System.currentTimeMillis()
        hardRefresh()
        return true
    }

    /** Lấy link mới và dựng lại player (vị trí xem đã được màn hình lưu trước khi gọi). */
    fun hardRefresh() {
        freshNext = true
        item = null
        play()
    }

    /** Thời điểm các lần lỗi nội bộ (IllegalStateException khi tải đoạn) trong 3 phút gần nhất. */
    private val iseTimes = ArrayDeque<Long>()

    /**
     * Thang xử lý lỗi nội bộ lặp lại: lần 1 trong 3 phút = 1 (đóng cache, dựng lại player);
     * lần 2 = 2 (thêm bỏ Cronet dùng OkHttp); từ lần 3 = 0 (để thang cũ lo: link mới, đổi đường, thử lại, xóa tập).
     */
    fun iseStep(): Int {
        val now = System.currentTimeMillis()
        while (iseTimes.isNotEmpty() && now - iseTimes.first() > 180_000L) iseTimes.removeFirst()
        iseTimes.addLast(now)
        return when (iseTimes.size) {
            1 -> 1
            2 -> 2
            else -> 0
        }
    }

    /** Đang phát bình thường: xóa trạng thái đứng; phát ổn định hơn 1 phút sau lần làm mới thì cho phép làm mới lại. */
    fun markHealthy() {
        stallSince = 0L
        stallStep = 0
        if (refreshedKey != null && System.currentTimeMillis() - refreshedAt > 60_000L) refreshedKey = null
    }
}
