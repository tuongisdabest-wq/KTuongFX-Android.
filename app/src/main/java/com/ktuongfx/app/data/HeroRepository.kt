package com.ktuongfx.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

@Serializable
private data class HeroOverrideItem(
    val slug: String = "",
    val sourceProvider: String = "",
    val customBackdrop: String? = null
)

@Serializable
private data class HeroOverrideResponse(val items: List<HeroOverrideItem> = emptyList())

/** Một phim trong Hero (mới có slug + nhãn; dữ liệu đầy đủ tải dần khi người dùng lướt tới). */
class HeroCandidate(val slug: String, val tag: String, val customBackdrop: String?)

/**
 * Hero banner. Port từ AppHandlers.loadHome (heroTask) trong app.js:
 * 1) /hero-override (phim admin chọn, đúng thứ tự) -> 2) nếu < 8 phim thì tự lấp bằng phim hot + phim mới.
 * Mỗi slide: chi tiết KKPhim + ghép TMDB (điểm, logo, backdrop).
 */
object HeroRepository {
    private const val TARGET = 8
    
    /** Số phim admin chọn nhưng thuộc nguồn chưa hỗ trợ (NguonC) nên tạm bị bỏ qua. */
    @Volatile
    var skippedUnsupported: Int = 0
        private set

    /**
     * Danh sách phim trong Hero (rất nhẹ, chỉ gọi /hero-override + vài danh sách để tự lấp).
     * Ném lỗi nếu rỗng và có lỗi mạng ở bước tự lấp.
     */
    suspend fun candidates(): List<HeroCandidate> = coroutineScope {
        val overrideItems = try {
            Net.decode<HeroOverrideResponse>(Net.get("$WORKER/hero-override", 120_000, swr = true)).items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList() // giống web: không đọc được ghi đè thì rơi về chế độ tự chọn
        }

        val seen = HashSet<String>()
        val candidates = mutableListOf<HeroCandidate>()
        var skipped = 0
        for (item in overrideItems) {
            if (item.slug.isBlank() || !seen.add(item.slug)) continue
            if (item.sourceProvider == "NG") { skipped++; continue }
            candidates.add(HeroCandidate(item.slug, "MỚI", item.customBackdrop?.takeIf { u -> u.isNotBlank() }))
        }
        skippedUnsupported = skipped

        var autoError: Exception? = null
        if (candidates.size < TARGET) {
            suspend fun <T> safe(block: suspend () -> T): T? = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                autoError = e
                null
            }

            val kr = async { safe { Api.phimLeByCountry("han-quoc", 15) } }
            val us = async { safe { Api.phimLeByCountry("au-my", 15) } }
            val eu = async { safe { Api.phimLeByCountry("chau-au", 10) } }
            val fresh = async { safe { Api.newlyUpdated() } }

            fun dedupe(list: List<Movie>?) = (list ?: emptyList()).filter { m -> m.slug.isNotBlank() && seen.add(m.slug) }

            val hotPool = dedupe(kr.await()) + dedupe(us.await()) + dedupe(eu.await())
            val hotPicked = sortByPopularity(hotPool).take(6)
            val newPicked = dedupe(fresh.await()).take(2)

            hotPicked.forEach { m -> candidates.add(HeroCandidate(m.slug, "HOT", null)) }
            newPicked.forEach { m -> candidates.add(HeroCandidate(m.slug, "MỚI", null)) }
        }

        if (candidates.isEmpty()) {
            val err = autoError
            if (err != null) throw err
        }
        candidates
    }

    suspend fun buildSlide(c: HeroCandidate): HeroSlide? {
        val detail = Api.detail(c.slug)
        val m = detail.movie
        if (!detail.status || m == null) return null

        val input = m.toMatchInput()
        val match = TmdbRepository.resolveMatch(input)
        val confident = match != null && TmdbRepository.isConfident(input, match)

        // Điểm: ưu tiên điểm từ TMDB đã ghép (chính xác hơn), không có thì lấy điểm KKPhim trả sẵn.
        val score = (if (confident) match?.voteAverage else null)
            ?: m.tmdb?.vote_average.asDouble()?.takeIf { it > 0 }

        val logo = if (confident && match != null) {
            TmdbRepository.getLogo(match.id, match.mediaType)?.replace("/tmdbimg/original/", "/tmdbimg/w500/")
        } else null

        // Ảnh nền: admin chọn riêng > backdrop TMDB (w1280) > ảnh KKPhim.
        val tmdbBackdrop: String? = if (confident && match != null && !match.backdropPath.isNullOrBlank()) {
            "$TMDB_IMG_W1280${match.backdropPath}"
        } else null
        val backdrop: String = c.customBackdrop
            ?: tmdbBackdrop
            ?: Api.image(m.poster_url.ifBlank { m.thumb_url })

        // Ảnh Hero phải là ảnh KHÔNG chữ (Hero đã tự đè logo/tên lên). Ưu tiên: admin chọn > poster textless (dọc)
        // > backdrop textless (ngang, crop giữa) > backdrop mặc định của TMDB > ảnh KKPhim.
        // Tuyệt đối không dùng poster có ngôn ngữ vì tên phim bị in sẵn trên ảnh.
        val textless = if (confident && match != null) TmdbRepository.getTextlessArt(match.id, match.mediaType) else null
        val art: String = c.customBackdrop
            ?: textless?.poster
            ?: textless?.backdrop
            ?: tmdbBackdrop
            ?: Api.image(m.poster_url.ifBlank { m.thumb_url })

        val genreLine = listOfNotNull(
            m.category.firstOrNull()?.name?.takeIf { it.isNotBlank() },
            m.country.firstOrNull()?.name?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")

        return HeroSlide(
            slug = m.slug.ifBlank { c.slug },
            title = m.name,
            originName = m.origin_name,
            genreLine = genreLine,
            year = m.year,
            quality = m.quality,
            episode = m.episode_current,
            tmdbScore = score,
            tag = c.tag,
            backdropUrl = backdrop,
            artUrl = art,
            logoUrl = logo
        )
    }
}
