package com.ktuongfx.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

@Serializable
data class TmdbItem(
    val id: Long = 0,
    val media_type: String? = null,
    val title: String? = null,
    val name: String? = null,
    val original_title: String? = null,
    val original_name: String? = null,
    val release_date: String? = null,
    val first_air_date: String? = null,
    val original_language: String? = null,
    val vote_count: Int = 0,
    val vote_average: Double = 0.0,
    val poster_path: String? = null,
    val backdrop_path: String? = null
)

@Serializable
private data class TmdbSearch(val results: List<TmdbItem> = emptyList())

@Serializable
private data class TmdbLogo(val file_path: String = "", val iso_639_1: String? = null)

@Serializable
private data class TmdbArt(
    val file_path: String = "",
    val iso_639_1: String? = null,
    val vote_average: Double = 0.0,
    val width: Int = 0
)

@Serializable
private data class TmdbImages(
    val logos: List<TmdbLogo> = emptyList(),
    val posters: List<TmdbArt> = emptyList(),
    val backdrops: List<TmdbArt> = emptyList()
)

/** Ảnh cho tab Thư viện: đường dẫn ảnh cảnh phim (ngang) và poster (dọc). */
class Gallery(val backdrops: List<String>, val posters: List<String>)

/** Ảnh nền Hero không có chữ: poster dọc (nếu có) và backdrop ngang, đều là bản "textless". */
class TextlessArt(val poster: String?, val backdrop: String?)

/** Kết quả ghép 1 phim KKPhim với TMDB. */
data class TmdbMatch(
    val id: Long,
    val mediaType: String,
    val voteAverage: Double?,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseYear: String?,
    /** Season admin ghi đè (phim nhiều phần); null = mặc định season 1. */
    val season: Int? = null,
    /** true = admin ghi đè thủ công hoặc khớp thẳng theo tmdb.id của KKPhim -> không cần kiểm tra năm/loại. */
    val trusted: Boolean
)

/** Dữ liệu tối thiểu của 1 phim để ghép TMDB. */
data class MatchInput(
    val slug: String,
    val provider: String,
    val year: String,
    val name: String,
    val originName: String,
    val englishName: String?,
    val type: String,
    val countrySlugs: List<String>,
    val tmdbId: String?,
    val tmdbType: String?
)

fun MovieDetail.toMatchInput(provider: String = "KK") = MatchInput(
    slug = slug,
    provider = provider,
    year = year,
    name = name,
    originName = origin_name,
    englishName = null,
    type = type,
    countrySlugs = country.map { it.slug }.filter { it.isNotBlank() },
    tmdbId = tmdb?.id.asText(),
    tmdbType = tmdb?.type
)

fun Movie.toMatchInput(provider: String = "KK") = MatchInput(
    slug = slug,
    provider = provider,
    year = year,
    name = name,
    originName = origin_name,
    englishName = null,
    type = "",
    countrySlugs = emptyList(),
    tmdbId = tmdb?.id.asText(),
    tmdbType = tmdb?.type
)

/**
 * Ghép KKPhim <-> TMDB qua Worker (/tmdb, /tmdbimg). Port từ TMDB.resolveMatch / searchMovie trong app.js.
 * Thứ tự: ghi đè admin (/tmdb-override) -> tmdb.id của KKPhim -> tìm theo tên + năm + quốc gia.
 */
object TmdbRepository {
    private val COUNTRY_LANG = mapOf(
        "han-quoc" to "ko", "nhat-ban" to "ja", "trung-quoc" to "zh", "dai-loan" to "zh",
        "hong-kong" to "zh", "thai-lan" to "th", "au-my" to "en", "anh" to "en",
        "phap" to "fr", "an-do" to "hi", "my" to "en"
    )

    private const val MIN_CONFIDENT_SCORE = 60.0

    private class Override(val id: Long, val type: String, val season: Int?)

    private class MatchBox(val value: TmdbMatch?)

    private class LogoBox(val url: String?)

    private val resolveCache = ConcurrentHashMap<String, MatchBox>()
    private val basicCache = ConcurrentHashMap<String, TmdbItem>()
    private val logoCache = ConcurrentHashMap<String, LogoBox>()
    private val textlessCache = ConcurrentHashMap<String, TextlessArt>()

    @Volatile
    private var overrides: Map<String, Override>? = null

    /** Gọi khi người dùng kéo để tải lại: bỏ cache kết quả ghép + ghi đè để lấy cấu hình admin mới. */
    fun invalidate() {
        overrides = null
        resolveCache.clear()
        logoCache.clear()
        textlessCache.clear()
    }

    private fun url(endpoint: String, lang: String?): String {
        val glue = if (endpoint.contains('?')) "&" else "?"
        return "$TMDB_BASE$endpoint" + if (lang != null) "${glue}language=$lang" else ""
    }

    /** Giống TMDB.fetchJSON: gọi vi-VN, lỗi thì thử lại en-US; lỗi mạng -> null. */
    private suspend fun tmdbGet(endpoint: String, lang: String? = "vi-VN"): String? {
        return try {
            Net.get(url(endpoint, lang))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (lang == "vi-VN") {
                try {
                    Net.get(url(endpoint, "en-US"))
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: IOException) {
                    null
                }
            } else null
        }
    }

    private suspend fun getOverrides(): Map<String, Override> {
        overrides?.let { return it }
        val map = HashMap<String, Override>()
        try {
            val text = Net.get("$WORKER/tmdb-override")
            val items: JsonArray = Net.json.parseToJsonElement(text).jsonObject["items"]?.jsonArray ?: JsonArray(emptyList())
            for (el in items) {
                val o: JsonObject = (el as? JsonObject) ?: continue
                val slug = o["slug"]?.jsonPrimitive?.contentOrNull ?: continue
                val id = o["tmdb_id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: continue
                val type = if (o["media_type"]?.jsonPrimitive?.contentOrNull == "tv") "tv" else "movie"
                val season = (o["season"] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
                map[slug] = Override(id, type, season)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Không lấy được ghi đè thì bỏ qua, vẫn ghép theo tmdb.id / tên như web.
        }
        overrides = map
        return map
    }

    private suspend fun getBasic(id: Long, type: String): TmdbItem? {
        val key = "${type}_$id"
        basicCache[key]?.let { return it }
        val text = tmdbGet("/$type/$id") ?: return null
        val item = try {
            Net.decode<TmdbItem>(text)
        } catch (e: Exception) {
            return null
        }
        if (item.id == 0L) return null
        basicCache[key] = item
        return item
    }

    private fun TmdbItem.toMatch(mediaType: String, trusted: Boolean, season: Int? = null) = TmdbMatch(
        id = id,
        mediaType = mediaType,
        voteAverage = vote_average.takeIf { it > 0 },
        posterPath = poster_path,
        backdropPath = backdrop_path,
        releaseYear = (release_date ?: first_air_date ?: "").take(4).ifBlank { null },
        season = season,
        trusted = trusted
    )

    suspend fun resolveMatch(m: MatchInput): TmdbMatch? {
        val cacheKey = "${m.provider}_${m.slug}_${m.year}"
        resolveCache[cacheKey]?.let { return it.value }

        fun store(r: TmdbMatch?): TmdbMatch? {
            resolveCache[cacheKey] = MatchBox(r)
            return r
        }

        // 1) Ghi đè thủ công của admin (ưu tiên cao nhất vì KKPhim có thể gắn sai tmdb.id).
        getOverrides()[m.slug]?.let { ov ->
            getBasic(ov.id, ov.type)?.let { return store(it.toMatch(ov.type, trusted = true, season = ov.season)) }
        }

        // 2) tmdb.id có sẵn từ KKPhim.
        val kkId = m.tmdbId?.toLongOrNull()
        if (kkId != null) {
            val mediaType = if (m.tmdbType == "tv") "tv" else "movie"
            getBasic(kkId, mediaType)?.let { return store(it.toMatch(mediaType, trusted = true)) }
        }

        // 3) Dò theo tên. english_name chứa chữ Hán/Nhật/Hàn thì coi như rỗng (giống web).
        val nonLatin = Regex("[\\u3040-\\u30ff\\u3400-\\u4dbf\\u4e00-\\u9fff\\uac00-\\ud7af]")
        val english = m.englishName?.takeIf { it.isNotBlank() && !nonLatin.containsMatchIn(it) }
        val origin = m.originName.ifBlank { null }
        val viet = m.name.ifBlank { null }
        val primary = english ?: origin ?: viet ?: return store(null)
        val secondary = if (english != null) origin else null

        val result = searchMovie(primary, m.year, m.countrySlugs, m.type.ifBlank { null }, secondary, viet)
        return store(result)
    }

    /** Kiểm tra "chắc chắn" trước khi dùng ảnh/điểm TMDB (giống TMDBEnhancer.processQueue). */
    fun isConfident(m: MatchInput, match: TmdbMatch): Boolean {
        if (match.trusted) return true
        val yearOk = m.year.isBlank() || match.releaseYear == null || m.year == match.releaseYear
        val typeOk = m.type.isBlank() ||
            ((if (m.type == "single") "movie" else "tv") == match.mediaType)
        return yearOk && typeOk
    }

    private suspend fun searchRaw(query: String): List<TmdbItem> {
        val text = tmdbGet("/search/multi?query=${URLEncoder.encode(query, "UTF-8")}", "en-US") ?: return emptyList()
        return try {
            Net.decode<TmdbSearch>(text).results
        } catch (e: Exception) {
            emptyList()
        }
    }

    private class Candidate(val text: String, val priority: Int)

    private suspend fun searchMovie(
        query: String,
        year: String?,
        countrySlugs: List<String>,
        expectedType: String?,
        altQuery: String?,
        altQuery2: String?
    ): TmdbMatch? {
        val expectedLangs = countrySlugs.mapNotNull { COUNTRY_LANG[it] }.toSet()
        val cleanQuery = sanitizeTitle(query)

        val candidates = mutableListOf<Candidate>()
        val seenNorms = HashSet<String>()
        fun push(text: String?, priority: Int) {
            if (text.isNullOrBlank()) return
            val clean = sanitizeTitle(text)
            val norm = normCmp(clean)
            if (clean.isEmpty() || norm.isEmpty() || !seenNorms.add(norm)) return
            candidates.add(Candidate(clean, priority))
        }
        push(query, 2)
        push(altQuery, 1)
        push(altQuery2, 0)

        var best: TmdbItem? = null
        var highest = -1.0
        val expectedYear = year?.toIntOrNull()

        for (cand in candidates) {
            var data = searchRaw(cand.text)
            if (data.isEmpty()) {
                val short = cand.text.split(Regex("\\s+\\d+"))[0].trim()
                if (short.isNotEmpty() && short != cand.text) data = searchRaw(short)
            }
            if (data.isEmpty()) continue

            val searchNorm = normCmp(cand.text)
            val queryIsOriginalName = cand.text == cleanQuery

            for (item in data) {
                if (item.media_type != "movie" && item.media_type != "tv") continue

                val tmdbTitle = item.title ?: item.name ?: ""
                val tmdbOriginal = item.original_title ?: item.original_name ?: ""
                val maxSim = maxOf(textSimilarity(cand.text, tmdbOriginal), textSimilarity(cand.text, tmdbTitle))
                if (maxSim < 0.5) continue

                val releaseDate = item.release_date ?: item.first_air_date ?: ""
                val itemYear = releaseDate.take(4).toIntOrNull()

                var yearBonus = 0.0
                var yearConfirmed = false
                if (expectedYear != null && itemYear != null) {
                    val diff = kotlin.math.abs(expectedYear - itemYear)
                    when (diff) {
                        0 -> { yearBonus = 60.0; yearConfirmed = true }
                        1 -> yearBonus = 10.0
                        else -> continue
                    }
                }

                var langBonus = 0.0
                var langConfirmed = false
                if (expectedLangs.isNotEmpty() && !item.original_language.isNullOrEmpty()) {
                    if (item.original_language in expectedLangs) { langBonus = 50.0; langConfirmed = true }
                    else continue
                }

                if (maxSim < 0.75 && !yearConfirmed && !langConfirmed) continue

                var score = maxSim * 100
                score += cand.priority * 6
                if (queryIsOriginalName && normCmp(tmdbOriginal) == searchNorm) score += 50
                score += yearBonus + langBonus

                if (expectedType != null) {
                    val tmdbType = if (item.media_type == "movie") "single" else "series"
                    score += if (tmdbType == expectedType) 20 else -40
                }
                if (item.vote_count > 0) score += min(item.vote_count / 150.0, 10.0)

                if (score > highest) {
                    highest = score
                    best = item
                }
            }
            if (highest >= MIN_CONFIDENT_SCORE) break
        }

        val b = best
        return if (b != null && highest >= MIN_CONFIDENT_SCORE) b.toMatch(b.media_type ?: "movie", trusted = false) else null
    }

    /** Logo PNG của phim: ưu tiên tiếng Việt, rồi tiếng Anh. Không có cả hai -> null (màn hình hiện tên chữ, không dùng logo chữ Hàn/Nhật...). */
    suspend fun getLogo(tmdbId: Long, mediaType: String): String? {
        val key = "${mediaType}_$tmdbId"
        logoCache[key]?.let { return it.url }
        val text = tmdbGet("/$mediaType/$tmdbId/images?include_image_language=vi,en", null)
        val logos = try {
            if (text == null) emptyList() else Net.decode<TmdbImages>(text).logos
        } catch (e: Exception) {
            emptyList()
        }
        val pick = logos.firstOrNull { it.iso_639_1 == "vi" }
            ?: logos.firstOrNull { it.iso_639_1 == "en" }
        val url = pick?.file_path?.takeIf { it.isNotBlank() }?.let { "$TMDB_IMG_ORIGINAL$it" }
        // Lỗi mạng (text == null) thì không cache để lần sau thử lại.
        if (text != null) logoCache[key] = LogoBox(url)
        return url
    }

    /**
     * Ảnh KHÔNG có chữ (iso_639_1 = null) để làm nền Hero: poster dọc và backdrop ngang, chọn ảnh điểm cao nhất.
     * Poster/backdrop có ngôn ngữ thường in sẵn tên phim nên không dùng được (Hero đã có logo/tên đè lên).
     */
    suspend fun getTextlessArt(tmdbId: Long, mediaType: String): TextlessArt {
        val key = "${mediaType}_$tmdbId"
        textlessCache[key]?.let { return it }
        val text = tmdbGet("/$mediaType/$tmdbId/images?include_image_language=null", null)
        val imgs = try {
            if (text == null) null else Net.decode<TmdbImages>(text)
        } catch (e: Exception) {
            null
        } ?: return TextlessArt(null, null)

        fun best(list: List<TmdbArt>, minWidth: Int) = list
            .filter { it.iso_639_1 == null && it.file_path.isNotBlank() && it.width >= minWidth }
            .maxByOrNull { it.vote_average }
            ?.file_path
        val result = TextlessArt(
            poster = best(imgs.posters, 500)?.let { "$TMDB_IMG_W780$it" },
            backdrop = best(imgs.backdrops, 1000)?.let { "$TMDB_IMG_W1280$it" }
        )
        textlessCache[key] = result
        return result
    }

    /** Mọi ảnh của phim, không lọc ngôn ngữ (getFull chỉ lấy vi/en/không chữ nên rất ít ảnh). Lỗi -> null. */
    suspend fun getGallery(tmdbId: Long, mediaType: String): Gallery? {
        val text = tmdbGet("/$mediaType/$tmdbId/images", null) ?: return null
        val imgs = try {
            Net.decode<TmdbImages>(text)
        } catch (e: Exception) {
            return null
        }
        fun paths(list: List<TmdbArt>, max: Int) = list.map { it.file_path }.filter { it.isNotBlank() }.distinct().take(max)
        return Gallery(paths(imgs.backdrops, 60), paths(imgs.posters, 30))
    }

    // ---- Diễn viên, trailer, ảnh phim, người ----

    /** Credits + videos + images + tập sắp chiếu trong 1 lần gọi (giống getMovieFull trên web). */
    suspend fun getFull(id: Long, mediaType: String): TmdbFull? {
        val text = tmdbGet(
            "/$mediaType/$id?append_to_response=credits,videos,images" +
                "&include_image_language=vi,en,null&include_video_language=vi,en,null"
        ) ?: return null
        return try {
            Net.decode<TmdbFull>(text)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Tên diễn viên/đạo diễn bằng chữ Latin (gọi credits tiếng Anh), key = id người.
     * Gọi vi-VN thì một số người bị trả tên Hangul/Kana/Hán tự khó đọc.
     */
    suspend fun getEnglishNames(id: Long, mediaType: String): Map<Long, String> {
        val text = tmdbGet("/$mediaType/$id/credits", "en-US") ?: return emptyMap()
        return try {
            val c = Net.decode<TmdbCredits>(text)
            (c.cast.map { it.id to it.name } + c.crew.map { it.id to it.name })
                .filter { it.second.isNotBlank() }
                .toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    suspend fun getPerson(id: Long, lang: String = "vi-VN"): PersonDetail? {
        val text = tmdbGet("/person/$id?append_to_response=combined_credits", lang) ?: return null
        return try {
            Net.decode<PersonDetail>(text)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun searchPeople(query: String): List<PersonHit> {
        val text = tmdbGet("/search/person?query=${URLEncoder.encode(query, "UTF-8")}", "en-US") ?: return emptyList()
        return try {
            Net.decode<PersonSearch>(text).results
        } catch (e: Exception) {
            emptyList()
        }
    }
}
