package com.ktuongfx.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Lọc danh sách phim của diễn viên: bỏ gameshow và phim không nguồn nào có. */
object Availability {
    /** Thể loại TV của TMDB: 10763 tin tức, 10764 truyền hình thực tế (gameshow), 10767 trò chuyện. */
    private val SHOW_GENRES = setOf(10763, 10764, 10767)
    private val SELF = Regex("""\b(self|himself|herself)\b""", RegexOption.IGNORE_CASE)

    fun isShow(c: CreditItem): Boolean =
        c.genre_ids.any { it in SHOW_GENRES } || SELF.containsMatchIn(c.character.orEmpty())

    /**
     * Giữ phim có trên mini CDN, KKPhim hoặc VSMOV, đúng thứ tự cũ. [enTitles]: id TMDB -> tên tiếng Anh.
     * Nguồn lỗi mạng nên không kiểm tra được thì giữ phim lại, tránh trang bị trống vì rớt mạng.
     */
    suspend fun filter(list: List<CreditItem>, enTitles: Map<Long, String>): List<CreditItem> = coroutineScope {
        val cdn = soft { CdnRepository.titles() }.orEmpty()
            .mapNotNull { t -> t.tmdb?.let { it.type to it.id } }
            .toSet()
        val gate = Semaphore(4)
        list.map { c ->
            async {
                val type = if (c.media_type == "tv") "tv" else "movie"
                c.takeIf { (type to c.id) in cdn || gate.withPermit { onWeb(c, type, enTitles[c.id]) } }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun onWeb(c: CreditItem, type: String, en: String?): Boolean {
        val titles = listOfNotNull(c.title ?: c.name, en, c.original_title ?: c.original_name)
            .filter { it.isNotBlank() }
        val keys = titles.map(::seriesKeyOf).filter { it.isNotEmpty() }.toSet()
        fun same(m: Movie): Boolean {
            val id = m.tmdb?.id.asText()?.toLongOrNull()
            // Có mã TMDB thì tin mã; không có mới so tên.
            if (id != null) return id == c.id && (m.tmdb?.type == null || m.tmdb.type == type)
            return seriesKeyOf(m.name) in keys || seriesKeyOf(m.origin_name) in keys
        }
        var failed = false
        for (q in titles.filter(::hasLatin).distinct()) {
            val kk = soft { Api.searchKK(q) }
            if (kk?.any(::same) == true) return true
            val vs = soft { Api.searchVS(q) }
            if (vs?.any(::same) == true) return true
            if (kk == null || vs == null) failed = true
        }
        return failed
    }
}
