package com.ktuongfx.app.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.CastMember
import com.ktuongfx.app.data.CdnRepository
import com.ktuongfx.app.data.CdnTitle
import com.ktuongfx.app.data.DetailResponse
import com.ktuongfx.app.data.MovieDetail
import com.ktuongfx.app.data.Tag
import com.ktuongfx.app.data.TMDB_IMG_W300
import com.ktuongfx.app.data.CrewMember
import com.ktuongfx.app.data.EpisodeInfo
import com.ktuongfx.app.data.LastWatch
import com.ktuongfx.app.data.Server
import com.ktuongfx.app.data.Session
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.TMDB_IMG_W1280
import com.ktuongfx.app.data.TmdbMatch
import com.ktuongfx.app.data.Gallery
import com.ktuongfx.app.data.TmdbRepository
import com.ktuongfx.app.data.TmdbVideo
import com.ktuongfx.app.data.VsmovRepository
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.data.asDouble
import com.ktuongfx.app.data.asText
import com.ktuongfx.app.data.hasLatin
import com.ktuongfx.app.data.soft
import com.ktuongfx.app.data.toMatchInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class DetailViewModel(handle: SavedStateHandle) : ViewModel() {
    val slug: String = handle.get<String>("slug") ?: ""

    /** Nguồn của phim đang mở: "KK" (mặc định) hoặc "VS" (phim chỉ có trên VSMOV, vd từ lịch chiếu). */
    val provider: String = handle.get<String>("p") ?: "KK"

    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var movie by mutableStateOf<MovieDetail?>(null)
        private set
    var kkServers by mutableStateOf<List<Server>>(emptyList())
        private set
    var vsServers by mutableStateOf<List<Server>>(emptyList())
        private set

    /** "KK", "VS" hoặc "CDN" (phim ở tab Server) */
    var source by mutableStateOf(if (provider == "VS" || provider == "CDN") provider else "KK")
    var serverIdx by mutableIntStateOf(0)

    // ---- Phim ở tab Server ----
    val isCdn = provider == "CDN"
    var cdn by mutableStateOf<CdnTitle?>(null)
        private set
    /** Season đang xem trong tab Các tập (phim Server nhiều mùa). */
    var cdnSeason by mutableIntStateOf(1)
        private set
    private var cdnInfo: Map<Int, Map<Int, EpisodeInfo>> = emptyMap()
    private val pendingBySeason = mutableMapOf<Int, Map<Int, String>>()

    var backdrop by mutableStateOf("")
        private set
    var logo by mutableStateOf<String?>(null)
        private set
    var score by mutableStateOf<Double?>(null)
        private set
    var episodeInfo by mutableStateOf<Map<Int, EpisodeInfo>>(emptyMap())
        private set
    var bilingual by mutableStateOf(false)
        private set

    // ---- TMDB mở rộng ----
    var tmdbId by mutableStateOf<Long?>(null)
        private set
    var tmdbType by mutableStateOf<String?>(null)
        private set
    var season by mutableIntStateOf(1)
        private set
    var cast by mutableStateOf<List<CastMember>>(emptyList())
        private set
    var crew by mutableStateOf<List<CrewMember>>(emptyList())
        private set
    var videos by mutableStateOf<List<TmdbVideo>>(emptyList())
        private set
    var stills by mutableStateOf<List<String>>(emptyList())
        private set
    var posterArts by mutableStateOf<List<String>>(emptyList())
        private set
    var nextAirText by mutableStateOf<String?>(null)
        private set
    var extrasLoaded by mutableStateOf(false)
        private set

    // ---- Dịch overview từng tập ----
    /** Tập đã dịch (chưa lưu): số tập -> bản tiếng Việt. */
    var pending by mutableStateOf<Map<Int, String>>(emptyMap())
        private set
    var translating by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var translateMsg by mutableStateOf<String?>(null)

    var last by mutableStateOf<LastWatch?>(null)
        private set

    /** Tăng mỗi lần quay lại màn hình để thanh tiến độ vẽ lại. */
    var progressTick by mutableIntStateOf(0)
        private set

    /** Bản của phim này trên Server riêng (nguồn "SV"); rỗng = không có. */
    var svServers by mutableStateOf<List<Server>>(emptyList())
        private set

    val servers: List<Server> get() = serversOf(source)

    fun serversOf(s: String): List<Server> = when (s) { "VS" -> vsServers; "SV" -> svServers; else -> kkServers }

    val isFavorite: Boolean get() = slug in Session.favorites

    /** Số tập có overview tiếng Anh nhưng chưa có bản tiếng Việt (và chưa dịch trong phiên này). */
    val missingCount: Int
        get() = episodeInfo.values.count {
            it.overview_vi.isNullOrBlank() && it.overview_en.isNotBlank() && !pending.containsKey(it.episode_number)
        }

    fun refreshProgress() {
        last = Store.getLast(slug)
        progressTick++
    }

    fun retry() {
        loading = true
        error = null
        load()
    }

    // ---- Tìm bản VSMOV (chạm nút VSMOV ở màn chi tiết) ----
    /** idle / loading / found / none / error / ask. */
    var vsState by mutableStateOf("idle")
        private set

    /** Ứng viên để hỏi "có phải phim bạn đang tìm không"; rỗng = không hỏi. */
    var vsAsk by mutableStateOf<List<VsmovRepository.VsCandidate>>(emptyList())
        private set

    private var tmdbIdStr: String? = null

    // Phải đặt SAU mọi biến trạng thái: load() có thể chạy đồng bộ (dữ liệu đã có trong bộ nhớ đệm)
    // và ghi vsState/tmdbIdStr; nếu init đứng trước thì các biến này còn null -> NullPointerException.
    init {
        load()
        viewModelScope.launch { Session.awaitReady(); if (Session.loggedIn) Session.loadFavorites() }
    }

    val vsLabel: String
        get() = when {
            vsServers.isNotEmpty() -> if (bilingual) "VSMOV · Song ngữ" else "VSMOV"
            vsState == "loading" -> "VSMOV · đang tìm…"
            vsState == "none" -> "VSMOV · không có"
            vsState == "error" -> "VSMOV · lỗi mạng, thử lại"
            else -> "VSMOV"
        }

    fun requestVs() {
        if (provider != "KK") return
        if (vsServers.isNotEmpty()) {
            switchSource("VS")
            return
        }
        val m = movie ?: return
        if (vsState == "loading") return
        vsState = "loading"
        viewModelScope.launch {
            applyVs(soft { VsmovRepository.search(m, tmdbIdStr) } ?: VsmovRepository.VsFind.Error)
        }
    }

    private fun applyVs(r: VsmovRepository.VsFind) {
        when (r) {
            is VsmovRepository.VsFind.Found -> {
                vsServers = r.info.servers
                vsState = "found"
                switchSource("VS")
            }
            is VsmovRepository.VsFind.Ask -> {
                vsAsk = r.candidates
                vsState = "ask"
            }
            VsmovRepository.VsFind.None -> vsState = "none"
            VsmovRepository.VsFind.Error -> vsState = "error"
        }
    }

    fun pickVs(c: VsmovRepository.VsCandidate) {
        val m = movie ?: return
        vsAsk = emptyList()
        vsState = "loading"
        viewModelScope.launch {
            applyVs(soft { VsmovRepository.confirm(m, c) } ?: VsmovRepository.VsFind.Error)
        }
    }

    fun rejectVs() {
        val m = movie ?: return
        VsmovRepository.rejectAll(m, vsAsk)
        vsAsk = emptyList()
        vsState = "none"
    }

    fun dismissAsk() {
        vsAsk = emptyList()
        vsState = "idle"
    }

    fun switchSource(s: String) {
        if (serversOf(s).isEmpty()) return
        source = s
        serverIdx = 0
    }

    fun selectSeason(s: Int) {
        val title = cdn ?: return
        if (s == cdnSeason || translating || saving) return
        pendingBySeason[season] = pending
        cdnSeason = s
        season = title.episodes.firstOrNull { (it.video.season ?: 1) == s }?.let { title.tmdbSeason(it) } ?: s
        pending = pendingBySeason[season].orEmpty()
        episodeInfo = cdnInfo[season].orEmpty()
        translateMsg = null
    }

    /** Phim Server: dựng cùng kiểu dữ liệu với phim thường để dùng chung màn chi tiết. */
    private fun loadCdn() {
        viewModelScope.launch {
            val titles = soft { CdnRepository.titles() }
            val base = titles?.firstOrNull { "cdn:${it.key}" == slug }
            if (base == null) {
                error = if (titles == null) "Không tải được phim. Kiểm tra mạng rồi thử lại." else "Phim này không còn trên Server."
                loading = false
                return@launch
            }
            val t = CdnRepository.withTmdb(base)
            val overview = t.info?.overview.orEmpty().ifBlank { CdnRepository.overviewEn(t) }
            val first = t.episodes.first().video
            val minutes = first.duration.takeIf { it > 0 && !t.isSeries && t.episodes.size == 1 }?.let { (it / 60).toInt() }
            val res = DetailResponse(
                status = true,
                movie = MovieDetail(
                    name = t.name,
                    slug = slug,
                    origin_name = t.originalName,
                    content = overview,
                    year = t.year.orEmpty(),
                    quality = t.quality.orEmpty(),
                    episode_current = if (t.episodes.size > 1) "${t.episodes.size} tập" else "",
                    time = minutes?.let { "$it phút" }.orEmpty(),
                    category = t.genres.map { Tag(it, "cdn") },
                    country = t.info?.production_countries.orEmpty().map { Tag(countryName(it.iso_3166_1, it.name), "cdn") }
                ),
                episodes = listOf(Server("Server", t.playerEpisodes()))
            )
            cdn = t
            kkServers = res.episodes
            backdrop = t.backdrop.orEmpty()
            score = t.info?.vote_average?.takeIf { it > 0 }
            last = Store.getLast(slug)
            val current = t.episodes.getOrNull(last?.ep ?: 0) ?: t.episodes.first()
            cdnSeason = current.video.season ?: 1
            season = t.tmdbSeason(current)
            movie = res.movie
            loading = false

            val ref = t.tmdb
            if (ref == null) {
                extrasLoaded = true
            } else {
                tmdbId = ref.id
                tmdbType = ref.type
                tmdbIdStr = ref.id.toString()
                val match = TmdbMatch(
                    id = ref.id, mediaType = ref.type, voteAverage = score, posterPath = t.info?.poster_path,
                    backdropPath = t.info?.backdrop_path, releaseYear = t.year, season = season, trusted = true
                )
                launch {
                    logo = soft { TmdbRepository.getLogo(ref.id, ref.type) }?.replace("/tmdbimg/original/", "/tmdbimg/w500/")
                }
                launch { loadExtras(match) }
                if (ref.type == "tv") {
                    for (s in t.episodes.map { t.tmdbSeason(it) }.distinct()) launch {
                        val data = soft { Api.episodeOverview(ref.id, s) } ?: emptyMap()
                        cdnInfo = cdnInfo + (s to data)
                        if (s == season) episodeInfo = data
                    }
                }
            }
            bilingual = CdnRepository.hasSubtitles(first.master)
        }
    }

    /** Ảnh của một tập Server: ảnh TMDB, không có thì ảnh chụp từ video. */
    fun cdnThumb(i: Int): String {
        val title = cdn ?: return backdrop
        val ep = title.episodes.getOrNull(i) ?: return backdrop
        val number = ep.video.episode
        val still = number?.let { cdnInfo[title.tmdbSeason(ep)]?.get(it) }?.still_path?.takeIf { it.isNotBlank() }
        return still?.let { "$TMDB_IMG_W300$it" } ?: ep.video.thumb?.let { CdnRepository.resolve(it) } ?: backdrop
    }

    private fun countryName(code: String, fallback: String) = when (code) {
        "VN" -> "Việt Nam"; "US" -> "Mỹ"; "GB" -> "Anh"; "KR" -> "Hàn Quốc"; "JP" -> "Nhật Bản"
        "CN" -> "Trung Quốc"; "HK" -> "Hồng Kông"; "TW" -> "Đài Loan"; "TH" -> "Thái Lan"
        "FR" -> "Pháp"; "IN" -> "Ấn Độ"; else -> fallback
    }

    fun posterUrl(): String {
        val m = movie ?: return ""
        return Api.image(m.thumb_url.ifBlank { m.poster_url })
    }

    /** @return false nếu chưa đăng nhập (UI nhắc đăng nhập). */
    fun toggleFavorite(): Boolean {
        val m = movie ?: return true
        if (!Session.loggedIn) return false
        viewModelScope.launch { Session.toggleFavorite(slug, m.name, posterUrl(), provider) }
        return true
    }

    private fun load() {
        if (isCdn) {
            loadCdn()
            return
        }
        viewModelScope.launch {
            val res = soft { Api.detailBy(provider, slug) }
            val m = res?.movie
            if (res == null || !res.status || m == null) {
                error = if (res == null) "Không tải được phim. Kiểm tra mạng rồi thử lại." else "Không tìm thấy phim."
                loading = false
                return@launch
            }
            movie = m
            val servers = res.episodes.filter { it.server_data.isNotEmpty() }
            if (provider == "VS") vsServers = servers else kkServers = servers
            backdrop = Api.image(m.poster_url.ifBlank { m.thumb_url })
            score = m.tmdb?.vote_average.asDouble()?.takeIf { it > 0 }
            last = Store.getLast(slug)
            loading = false

            // Ghép TMDB (có admin override): backdrop, logo, điểm, diễn viên, ảnh/overview từng tập.
            val input = m.toMatchInput(provider)
            val match = soft { TmdbRepository.resolveMatch(input) }
            val confident = match != null && TmdbRepository.isConfident(input, match)
            if (confident && match != null) launch {
                val base = servers.firstOrNull()?.server_data.orEmpty()
                val wanted = CdnRepository.seasonOf(match.season, m.name, m.origin_name)
                svServers = listOfNotNull(soft { CdnRepository.serverFor(match.id, match.mediaType, wanted, base) })
            }
            if (confident && match != null) {
                tmdbId = match.id
                tmdbType = match.mediaType
                season = match.season ?: 1
                match.voteAverage?.takeIf { it > 0 }?.let { score = it }
                match.backdropPath?.takeIf { it.isNotBlank() }?.let { backdrop = "$TMDB_IMG_W1280$it" }
                launch {
                    logo = soft { TmdbRepository.getLogo(match.id, match.mediaType) }
                        ?.replace("/tmdbimg/original/", "/tmdbimg/w500/")
                }
                launch { loadExtras(match) }
                if (match.mediaType == "tv") {
                    launch { episodeInfo = soft { Api.episodeOverview(match.id, season) } ?: emptyMap() }
                }
            } else {
                extrasLoaded = true
            }

            // Song ngữ + VSMOV: chỉ tìm bên VSMOV khi Worker đã quét thấy phim có sub rời.
            val tid = if (confident && match != null) match.id.toString() else m.tmdb?.id.asText()
            tmdbIdStr = tid
            val b = WorkerApi.bilingual()
            bilingual = provider == "VS" || (b != null && (m.slug in b.slugs || (tid != null && tid in b.tmdbIds)))
            if (provider != "VS") {
                if (VsmovRepository.noneFresh(m.slug)) vsState = "none"
                vsServers = soft { VsmovRepository.findGated(m, tid) }?.servers ?: emptyList()
                if (vsServers.isNotEmpty()) vsState = "found"
            }
        }
    }

    private suspend fun loadExtras(match: TmdbMatch) {
        // Tải song song: dữ liệu đầy đủ (vi-VN) + tên người bằng chữ Latin (en-US).
        var gallery: Gallery? = null
        val (full, enNames) = coroutineScope {
            val f = async { soft { TmdbRepository.getFull(match.id, match.mediaType) } }
            val n = async { soft { TmdbRepository.getEnglishNames(match.id, match.mediaType) } }
            val g = async { soft { TmdbRepository.getGallery(match.id, match.mediaType) } }
            gallery = g.await()
            f.await() to (n.await() ?: emptyMap())
        }
        if (full == null) {
            extrasLoaded = true
            return
        }
        fun latinName(id: Long, fallback: String) = enNames[id]?.takeIf { hasLatin(it) } ?: fallback
        cast = full.credits?.cast.orEmpty().filter { it.name.isNotBlank() }.take(30)
            .map { it.copy(name = latinName(it.id, it.name)) }
        val jobs = setOf("Director", "Writer", "Screenplay", "Creator")
        crew = full.credits?.crew.orEmpty().filter { it.job in jobs }.distinctBy { it.id }.take(6)
            .map { it.copy(name = latinName(it.id, it.name)) }

        fun typeRank(t: String) = when (t) { "Trailer" -> 0; "Teaser" -> 1; else -> 2 }
        fun langRank(l: String?) = when (l) { "vi" -> 0; "en" -> 1; else -> 2 }
        videos = full.videos?.results.orEmpty()
            .filter { it.site == "YouTube" && it.key.isNotBlank() }
            .sortedWith(compareBy({ typeRank(it.type) }, { langRank(it.iso_639_1) }))
            .take(8)
        stills = gallery?.backdrops?.takeIf { it.isNotEmpty() }
            ?: full.images?.backdrops.orEmpty().map { it.file_path }.filter { it.isNotBlank() }
        posterArts = gallery?.posters.orEmpty()

        full.next_episode_to_air?.let { ne ->
            val p = ne.air_date.orEmpty().split("-")
            if (p.size == 3 && ne.episode_number > 0) {
                nextAirText = "Tập ${ne.episode_number} sẽ phát sóng ngày ${p[2]}/${p[1]}/${p[0]}"
            }
        }
        extrasLoaded = true
    }

    /** Dịch các tập chưa có tiếng Việt, mỗi lượt 15 tập. Kết quả giữ tạm, bấm Lưu mới ghi lên Worker. */
    fun translateMissing() {
        val tid = tmdbId ?: return
        if (translating) return
        translating = true
        translateMsg = null
        viewModelScope.launch {
            val targets = episodeInfo.values
                .filter { it.overview_vi.isNullOrBlank() && it.overview_en.isNotBlank() && !pending.containsKey(it.episode_number) }
                .map { it.episode_number }
                .sorted()
            val acc = pending.toMutableMap()
            var someFailed = false
            for (chunk in targets.chunked(15)) {
                val req = chunk.map { n -> n to (episodeInfo[n]?.overview_en ?: "") }
                val results = try {
                    WorkerApi.translateBatch(tid, season, req)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    translateMsg = WorkerApi.friendly(e)
                    someFailed = true
                    break
                }
                results.filter { !it.fallback && it.overview_vi.isNotBlank() }.forEach { acc[it.episode_number] = it.overview_vi }
                if (results.any { it.fallback }) someFailed = true
                pending = acc.toMap()
            }
            if (someFailed && translateMsg == null) translateMsg = "Một số tập chưa dịch được, thử lại sau."
            translating = false
        }
    }

    fun savePending() {
        val tid = tmdbId ?: return
        if (pending.isEmpty() || saving) return
        saving = true
        translateMsg = null
        viewModelScope.launch {
            val triples = pending.map { (n, vi) -> Triple(n, episodeInfo[n]?.overview_en ?: "", vi) }
                .filter { it.second.isNotBlank() }
            val ok = try {
                WorkerApi.saveEpisodeTranslations(tid, season, triples)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (ok) {
                pending = emptyMap()
                episodeInfo = soft { Api.episodeOverview(tid, season, fresh = true) } ?: episodeInfo
                translateMsg = "Đã lưu bản dịch."
            } else {
                translateMsg = "Lưu chưa được, thử lại sau."
            }
            saving = false
        }
    }
}
