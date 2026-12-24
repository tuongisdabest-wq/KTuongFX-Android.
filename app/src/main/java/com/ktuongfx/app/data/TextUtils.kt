package com.ktuongfx.app.data

import java.text.Normalizer
import java.util.Calendar
import kotlin.math.max

// Port từ Utils.sanitizeTitle / normCmp / textSimilarity / sortByPopularity trong app.js.

private val RE_PAREN = Regex("\\(.*?\\)")
private val RE_BRACKET = Regex("\\[.*?\\]")
private val RE_NOISE = Regex(
    "(Phim|Bộ|Lẻ|Thuyết Minh|Vietsub|Trọn Bộ|SS\\d+|Phần\\s+\\d+|Season\\s+\\d+)",
    RegexOption.IGNORE_CASE
)
private val RE_PUNCT = Regex("[:\\-–]")
private val RE_SPACES = Regex("\\s+")
private val RE_DIACRITICS = Regex("[\\u0300-\\u036f]")
private val RE_NON_ALNUM = Regex("[^a-z0-9]")

fun sanitizeTitle(s: String?): String = (s ?: "")
    .replace(RE_PAREN, "")
    .replace(RE_BRACKET, "")
    .replace(RE_NOISE, "")
    .replace(RE_PUNCT, " ")
    .replace(RE_SPACES, " ")
    .trim()

fun normCmp(s: String?): String {
    val lower = (s ?: "").lowercase()
    val noMarks = Normalizer.normalize(lower, Normalizer.Form.NFD).replace(RE_DIACRITICS, "")
    return noMarks.replace("đ", "d").replace(RE_NON_ALNUM, "")
}

fun textSimilarity(s1: String?, s2: String?): Double {
    val n1 = normCmp(s1)
    val n2 = normCmp(s2)
    if (n1.isEmpty() || n2.isEmpty()) return 0.0
    if (n1 == n2) return 1.0

    if (n1.contains(n2) || n2.contains(n1)) {
        val shorter = if (n1.length <= n2.length) n1 else n2
        val longer = if (n1.length <= n2.length) n2 else n1
        if (shorter.length < 4) return 0.0
        return 0.6 + 0.35 * (shorter.length.toDouble() / longer.length)
    }

    fun bigrams(str: String): Set<String> {
        val set = HashSet<String>()
        for (i in 0 until str.length - 1) set.add(str.substring(i, i + 2))
        return set
    }

    val b1 = bigrams(n1)
    val b2 = bigrams(n2)
    if (b1.size + b2.size == 0) return 0.0
    val inter = b1.count { it in b2 }
    return (2.0 * inter) / (b1.size + b2.size)
}

/** Sắp xếp theo "độ hot" như web: vote_count + vote_average*20 + điểm phim mới. Ổn định theo thứ tự gốc. */
fun sortByPopularity(items: List<Movie>): List<Movie> {
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)

    fun recency(m: Movie): Double {
        val y = m.year.toIntOrNull() ?: return 0.0
        if (y > currentYear) return 0.0
        return max(0, 30 - (currentYear - y) * 10).toDouble()
    }

    fun score(m: Movie): Double =
        (m.tmdb?.vote_count.asDouble() ?: 0.0) +
            (m.tmdb?.vote_average.asDouble() ?: 0.0) * 20 +
            recency(m)

    return items.withIndex()
        .sortedWith(compareByDescending<IndexedValue<Movie>> { score(it.value) }.thenBy { it.index })
        .map { it.value }
}

// ---------------------------------------------------------------------------
// Gộp các phần của cùng một bộ phim (Phần 1, Phần 2, Season 2...) thành một mục.
// ---------------------------------------------------------------------------

private val RE_SEASON_TAIL = Regex(
    "(\\s*[-:–]?\\s*)((?<![\\p{L}\\p{N}])\\(?\\s*(phần|phan|season|mùa|mua|part|ss)\\s*\\.?\\s*\\d+\\s*\\)?|\\d+(st|nd|rd|th)\\s+season|phần\\s+(cuối|hai|ba|bốn)|final\\s+season|\\s+\\d{1,2})\\s*$",
    RegexOption.IGNORE_CASE
)
private val RE_SEASON_MID = Regex(
    "\\s*[-:–]?\\s*(?<![\\p{L}\\p{N}])\\(?\\s*(phần|phan|season|mùa|mua|part|ss)\\s*\\.?\\s*\\d+\\s*\\)?",
    RegexOption.IGNORE_CASE
)

/** Tên rút gọn để so khớp "cùng một bộ": bỏ chú thích phần/mùa/năm, dấu, ký tự đặc biệt. */
fun seriesKeyOf(raw: String?): String {
    var t = (raw ?: "").trim()
    if (t.isEmpty()) return ""
    // "A / B" (tên Việt / tên gốc) chỉ lấy vế đầu.
    t = t.substringBefore(" / ")
    repeat(2) { t = t.replace(RE_SEASON_TAIL, "") }
    t = t.replace(RE_SEASON_MID, "").replace(RE_PAREN, "").replace(RE_BRACKET, "")
    return normCmp(t)
}

/**
 * Mỗi bộ chỉ giữ 1 mục. Giữ phần MỚI nhất (năm lớn hơn; bằng nhau thì mục đứng trước trong danh sách,
 * vì danh sách API đã xếp theo thời gian cập nhật giảm dần). Thứ tự các mục còn lại giữ nguyên.
 */
fun dedupeSeries(items: List<Movie>): List<Movie> {
    if (items.size < 2) return items
    // Gom nhóm bằng union-find trên cả tên Việt lẫn tên gốc để bắt được cả khi chỉ một trong hai khớp.
    val parent = IntArray(items.size) { it }
    fun find(x: Int): Int { var a = x; while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a] }; return a }
    fun union(a: Int, b: Int) { val ra = find(a); val rb = find(b); if (ra != rb) parent[maxOf(ra, rb)] = minOf(ra, rb) }
    val owner = HashMap<String, Int>()
    items.forEachIndexed { i, m ->
        for (k in listOf(seriesKeyOf(m.name), seriesKeyOf(m.origin_name))) {
            if (k.length < 3) continue
            val o = owner[k]
            if (o == null) owner[k] = i else union(i, o)
        }
    }
    val bestOfGroup = HashMap<Int, Int>()
    items.forEachIndexed { i, m ->
        val g = find(i)
        val cur = bestOfGroup[g]
        if (cur == null) { bestOfGroup[g] = i; return@forEachIndexed }
        val y1 = m.year.toIntOrNull() ?: 0
        val y0 = items[cur].year.toIntOrNull() ?: 0
        if (y1 > y0) bestOfGroup[g] = i
    }
    val keep = bestOfGroup.values.toSet()
    return items.filterIndexed { i, _ -> i in keep }
}

private val RE_LATIN = Regex("[A-Za-zÀ-ỹ]")

/** Có chữ Latin (kể cả tiếng Việt có dấu) hay không; tên toàn Hangul/Kana/Hán tự thì false. */
fun hasLatin(s: String?): Boolean = !s.isNullOrBlank() && RE_LATIN.containsMatchIn(s)


/** Số phim hoạt hình tối đa ở mỗi hàng trang chủ (trừ hàng hoạt hình). Muốn nhiều/ít hơn thì đổi số này. */
const val MAX_ANIMATION_PER_ROW = 2

/** Phim hoạt hình/anime/donghua: KKPhim ghi type "hoathinh" (nhiều bộ không có thể loại "Hoạt Hình"). */
fun Movie.isAnimation(): Boolean =
    type.equals("hoathinh", ignoreCase = true) || category.any { it.slug == "hoat-hinh" }

/** Giữ nguyên thứ tự, nhưng chỉ giữ tối đa [max] phim hoạt hình đầu tiên; phim người đóng giữ hết. */
fun limitAnimation(items: List<Movie>, max: Int = MAX_ANIMATION_PER_ROW): List<Movie> {
    if (items.count { it.isAnimation() } <= max) return items
    var kept = 0
    return items.filter { m -> !m.isAnimation() || (kept++ < max) }
}
