package com.ktuongfx.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.net.URL

/** Link hub của mini-video-cdn, dạng https://ten.pages.dev (không có dấu / cuối). */
const val CDN_HUB = "https://mini-vcdn-ttt.pages.dev"

@Serializable
data class CdnGroup(val type: String = "", val id: String = "", val name: String = "")

@Serializable
data class CdnTmdbRef(val id: Long = 0, val type: String = "", val season: Int? = null)

@Serializable
data class CdnVideo(
    val master: String = "",
    val title: String = "",
    val year: JsonPrimitive? = null,
    val group: CdnGroup? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val cover: Boolean = false,
    val duration: Double = 0.0,
    val renditions: List<String> = emptyList(),
    val thumb: String? = null,
    val category: String = "normal",
    val added_at: String? = null,
    val status: String = "",
    val tmdb: CdnTmdbRef? = null
)

@Serializable
data class CdnCatalog(val videos: Map<String, CdnVideo> = emptyMap())

@Serializable
data class CdnGenre(val name: String = "")

@Serializable
data class CdnCountry(val iso_3166_1: String = "", val name: String = "")

@Serializable
data class CdnTranslationData(val title: String? = null, val name: String? = null)

@Serializable
data class CdnTranslation(val iso_639_1: String = "", val data: CdnTranslationData = CdnTranslationData())

@Serializable
data class CdnTranslations(val translations: List<CdnTranslation> = emptyList())

@Serializable
data class CdnTmdbInfo(
    val title: String? = null,
    val name: String? = null,
    val original_title: String? = null,
    val original_name: String? = null,
    val original_language: String? = null,
    val overview: String = "",
    val poster_path: String? = null,
    val backdrop_path: String? = null,
    val release_date: String? = null,
    val first_air_date: String? = null,
    val vote_average: Double = 0.0,
    val genres: List<CdnGenre> = emptyList(),
    val production_countries: List<CdnCountry> = emptyList(),
    val translations: CdnTranslations? = null
) {
    val englishTitle: String?
        get() {
            val en = translations?.translations?.firstOrNull { it.iso_639_1 == "en" }?.data
            return en?.title?.takeIf { it.isNotBlank() } ?: en?.name?.takeIf { it.isNotBlank() }
        }

    /** Tên tiếng Việt thật sự có trên TMDB; không có thì null (không lấy tên gốc chữ Hàn, Nhật…). */
    val vietnameseTitle: String?
        get() {
            val vi = translations?.translations?.firstOrNull { it.iso_639_1 == "vi" }?.data
            return (vi?.title?.takeIf { it.isNotBlank() } ?: vi?.name?.takeIf { it.isNotBlank() })
                ?: if (original_language == "vi") original_title ?: original_name else null
        }
}

/** Một phim được chọn ở tab "Server app" của dashboard. */
@Serializable
data class CdnPick(
    val name: String = "",
    val tmdb: CdnTmdbRef? = null,
    /** Bản chụp TMDB lúc lưu: hiện ngay trên lưới, trong lúc chờ (hoặc khi lỗi) TMDB. */
    val vi: String = "",
    val year: String = "",
    val genres: List<String> = emptyList(),
    val at: Long = 0
)

@Serializable
data class CdnPicks(val items: Map<String, CdnPick> = emptyMap())

@Serializable
private data class CdnCfg(val dash: String = "")

data class CdnEpisode(val id: String, val video: CdnVideo)

/** Một ô trên lưới: phim lẻ, hoặc cả bộ/album. */
data class CdnTitle(
    val key: String,
    val episodes: List<CdnEpisode>,
    val pick: CdnPick = CdnPick(),
    val info: CdnTmdbInfo? = null
) {
    private val first get() = episodes.first().video
    val isSeries get() = first.group?.type == "series"
    val tmdb get() = pick.tmdb ?: episodes.firstNotNullOfOrNull { it.video.tmdb }

    /** Tên TMDB: Việt > Anh > gốc. Chỉ dùng tên server khi phim chưa gắn TMDB. */
    val name: String
        get() = listOf(info?.vietnameseTitle, info?.englishTitle, info?.original_title, info?.original_name, pick.vi)
            .firstOrNull { !it.isNullOrBlank() }
            ?: if (tmdb != null) "Chưa lấy được tên" else first.group?.name?.ifBlank { null } ?: first.title
    val originalName get() = info?.original_title ?: info?.original_name ?: ""
    val genres get() = info?.genres?.map { it.name }?.filter { it.isNotBlank() } ?: pick.genres
    val year get() = (info?.release_date ?: info?.first_air_date)?.take(4)?.takeIf { it.isNotBlank() }
        ?: pick.year.ifBlank { null } ?: first.year?.contentOrNull
    val quality get() = first.renditions.firstOrNull()?.let(::qualityLabel)
    private val thumb get() = (episodes.firstOrNull { it.video.cover } ?: episodes.first())
        .video.thumb?.let { CdnRepository.resolve(it) }
    val poster get() = info?.poster_path?.let { "$TMDB_IMG_W342$it" } ?: thumb
    val backdrop get() = info?.backdrop_path?.let { "$TMDB_IMG_W1280$it" } ?: thumb

    val seasons get() = episodes.map { it.video.season ?: 1 }.distinct().sorted()

    /** Season bên TMDB của một tập. Phim chỉ có một season thì theo season chọn ở dashboard. */
    fun tmdbSeason(ep: CdnEpisode): Int =
        (if (seasons.size == 1) tmdb?.season else null) ?: ep.video.tmdb?.season ?: ep.video.season ?: 1

    fun episodeName(ep: CdnEpisode): String {
        val n = ep.video.episode
            ?: return if (episodes.size == 1) "Full" else "Tập ${episodes.indexOf(ep) + 1}"
        return if (seasons.size > 1) "Mùa ${ep.video.season ?: 1} · Tập $n" else "Tập $n"
    }

    /** Danh sách tập cho player và màn chi tiết (thứ tự giống nhau để vị trí xem khớp). */
    fun playerEpisodes(): List<Episode> = episodes.map { e ->
        Episode(name = episodeName(e), slug = e.id, link_m3u8 = CdnRepository.resolve(e.video.master))
    }
}

object CdnRepository {
    fun resolve(path: String): String = URI.create("$CDN_HUB/").resolve(path).toString()

    @Volatile
    private var dashUrl: String? = null

    /** Địa chỉ dashboard do trang chính công bố ở catalog/cfg.json. */
    private suspend fun dashboard(): String = dashUrl ?: run {
        val cfg = Net.decode<CdnCfg>(Net.get("$CDN_HUB/catalog/cfg.json", ttlMs = 300_000))
        check(cfg.dash.isNotBlank()) { "Trang CDN chưa công bố địa chỉ dashboard" }
        cfg.dash.trimEnd('/').also { dashUrl = it }
    }

    private suspend fun picks(force: Boolean): Map<String, CdnPick> {
        val url = "${dashboard()}/api/public/server" + if (force) "?t=${System.currentTimeMillis()}" else ""
        return Net.decode<CdnPicks>(Net.get(url, ttlMs = if (force) 0 else 30_000)).items
    }

    /** Chỉ trả những phim đã chọn ở dashboard, theo thứ tự xếp ở đó (mới đưa lên trước). */
    suspend fun titles(force: Boolean = false): List<CdnTitle> {
        check(CDN_HUB.isNotBlank()) { "Chưa điền CDN_HUB trong CdnRepository.kt" }
        val chosen = picks(force)
        if (chosen.isEmpty()) return emptyList()
        val url = "$CDN_HUB/catalog/index.json" + if (force) "?t=${System.currentTimeMillis()}" else ""
        val catalog = Net.decode<CdnCatalog>(Net.get(url, ttlMs = if (force) 0 else 60_000, swr = !force))
        return catalog.videos
            .filter { (_, v) -> v.master.isNotBlank() && v.category != "sensitive" }
            .map { (id, v) -> CdnEpisode(id, v) }
            .groupBy { it.video.group?.id?.takeIf { g -> g.isNotBlank() } ?: it.id }
            .mapNotNull { (key, list) ->
                val pick = chosen[key] ?: return@mapNotNull null
                CdnTitle(key, list.sortedWith(compareBy({ it.video.season ?: 1 }, { it.video.episode ?: 0 }, { it.video.title })), pick)
            }
            .sortedByDescending { it.pick.at }
    }

    suspend fun withTmdb(item: CdnTitle): CdnTitle {
        val ref = item.tmdb ?: return item
        return try {
            val url = "$TMDB_BASE/${ref.type}/${ref.id}?language=vi-VN&append_to_response=translations"
            item.copy(info = Net.decode<CdnTmdbInfo>(Net.get(url, ttlMs = 86_400_000, swr = true)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            item // lỗi TMDB: vẫn hiện bằng dữ liệu CDN
        }
    }

    /**
     * Server "KTuongFX" cho một phim KKPhim/VSMOV: ghép bằng TMDB id, season và SỐ TẬP.
     * Danh sách giữ đúng thứ tự và độ dài của [base] nên chỉ số tập dùng chung giữa các nguồn;
     * tập chưa có trên Server thì link_m3u8 rỗng. Không ghép được tập nào thì trả null.
     */
    suspend fun serverFor(tmdbId: Long, type: String, season: Int, base: List<Episode>): Server? {
        val found = titles().filter { it.tmdb?.id == tmdbId && it.tmdb?.type == type }
        if (found.isEmpty()) return null
        val videos = found.flatMap { t -> t.episodes.map { t to it } }
        val list = base.map { e ->
            val match = if (type == "movie") {
                videos.firstOrNull().takeIf { base.size == 1 }
            } else {
                val n = epNumber(e.name)
                videos.firstOrNull { (t, v) -> n != null && v.video.episode == n && t.tmdbSeason(v) == season }
            }
            Episode(name = e.name, slug = e.slug, link_m3u8 = match?.let { resolve(it.second.video.master) }.orEmpty())
        }
        return if (list.any { it.link_m3u8.isNotBlank() }) Server("KTuongFX", list) else null
    }

    /** Season của phim bộ KKPhim: admin ghi đè, không thì đọc "Phần 2", "Season 2" trong tên. */
    fun seasonOf(override: Int?, vararg names: String): Int = override
        ?: names.firstNotNullOfOrNull {
            Regex("""(?:phần|season|mùa)\s*(\d{1,2})""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.toIntOrNull()
        }
        ?: 1

    /** Mô tả tiếng Anh, dùng khi TMDB không có bản tiếng Việt. */
    suspend fun overviewEn(item: CdnTitle): String {
        val ref = item.tmdb ?: return ""
        return try {
            val url = "$TMDB_BASE/${ref.type}/${ref.id}?language=en-US"
            Net.decode<CdnTmdbInfo>(Net.get(url, ttlMs = 86_400_000, swr = true)).overview
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Phụ đề của một master: mỗi EXT-X-MEDIA TYPE=SUBTITLES trỏ tới playlist, còn file phụ đề thật là
     * subtitles.vtt nằm cùng thư mục với playlist đó (do hls.py đặt). [master] là link đã resolve.
     */
    suspend fun subtitles(master: String): List<SubTrack> {
        val text = try {
            Net.get(master, ttlMs = 300_000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return emptyList()
        }
        val attr = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")
        val out = ArrayList<SubTrack>()
        for (line in text.lineSequence()) {
            if (!line.startsWith("#EXT-X-MEDIA") || "TYPE=SUBTITLES" !in line) continue
            val a = attr.findAll(line).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
            val uri = a["URI"]?.takeIf { it.isNotBlank() } ?: continue
            val playlist = try {
                URI.create(master).resolve(uri).toString()
            } catch (e: Exception) {
                continue
            }
            val vtt = playlist.substringBeforeLast('/') + "/subtitles.vtt"
            val label = (a["NAME"] ?: a["LANGUAGE"])?.takeIf { it.isNotBlank() } ?: "Phụ đề"
            // Lấy hết, không giới hạn số lượng: tiếng Việt có thể nằm cuối danh sách.
            out += SubTrack("xc${out.size}", label, vtt, a["LANGUAGE"].orEmpty())
        }
        return out
    }

    /** Master có track phụ đề thì coi là Song ngữ. */
    suspend fun hasSubtitles(master: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = URL(resolve(master)).openConnection()
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.getInputStream().bufferedReader().use { "TYPE=SUBTITLES" in it.readText() }
        } catch (e: Exception) {
            false
        }
    }
}

/**
 * "800p", "900p"... -> "Full HD". Kho chỉ ghi chiều cao, mà phim màn ảnh rộng (1920x800) thấp hơn 1080
 * nên mỗi mức lấy một khoảng chiều cao. Chuỗi không phải dạng số + "p" thì giữ nguyên.
 */
internal fun qualityLabel(raw: String): String {
    val h = raw.trim().removeSuffix("p").removeSuffix("P").toIntOrNull() ?: return raw
    return when {
        h >= 1600 -> "4K"
        h >= 1200 -> "2K"
        h >= 780 -> "Full HD"
        h >= 480 -> "HD"
        else -> "SD"
    }
}
