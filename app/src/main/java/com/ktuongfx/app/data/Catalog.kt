package com.ktuongfx.app.data

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** Danh sách thể loại / quốc gia để lọc phim (lấy từ KKPhim, có danh sách dự phòng nếu mạng lỗi). */
object Catalog {
    /** Quốc gia xem nhiều nhất, ghim lên đầu danh sách chọn. */
    val PINNED_COUNTRIES = listOf("Hàn Quốc", "Trung Quốc", "Nhật Bản", "Âu Mỹ", "Thái Lan", "Việt Nam", "Đài Loan", "Hồng Kông")

    private val FALLBACK_GENRES = listOf(
        "Bí Ẩn", "Chiến Tranh", "Chính Kịch", "Cổ Trang", "Gia Đình", "Hài Hước", "Hành Động", "Hình Sự", "Học Đường",
        "Hoạt Hình", "Khoa Học", "Kinh Dị", "Kinh Điển", "Lịch Sử", "Miền Tây", "Phim 18+", "Phim Ngắn", "Phiêu Lưu",
        "Thần Thoại", "Thể Thao", "Trẻ Em", "Tài Liệu", "Tâm Lý", "Tình Cảm", "Viễn Tưởng", "Võ Thuật", "Âm Nhạc"
    )

    private val FALLBACK_COUNTRIES = listOf(
        "Anh", "Ba Lan", "Brazil", "Bồ Đào Nha", "Canada", "Châu Phi", "Hà Lan", "Hàn Quốc", "Hồng Kông", "Indonesia",
        "Malaysia", "Mexico", "Na Uy", "Nam Phi", "Nga", "Nhật Bản", "Philippines", "Pháp", "Quốc Gia Khác", "Thái Lan",
        "Thổ Nhĩ Kỳ", "Thụy Sĩ", "Thụy Điển", "Trung Quốc", "Tây Ban Nha", "UAE", "Ukraina", "Việt Nam", "Âu Mỹ", "Úc",
        "Ý", "Đan Mạch", "Đài Loan", "Đức", "Ả Rập Xê Út", "Ấn Độ"
    )

    private val RE_MARKS = Regex("\\p{Mn}+")
    private val RE_NON_ALNUM = Regex("[^a-z0-9]+")

    /** "Hành Động" -> "hanh-dong" (dùng khi KKPhim không trả được slug). */
    fun slugify(name: String): String {
        val d = Normalizer.normalize(name, Normalizer.Form.NFD).replace(RE_MARKS, "")
            .replace('đ', 'd').replace('Đ', 'D').lowercase(Locale.ROOT)
        return d.replace(RE_NON_ALNUM, "-").trim('-')
    }

    private val viCollator: Collator by lazy { Collator.getInstance(Locale("vi", "VN")) }

    private var genresCache: List<NamedSlug>? = null
    private var countriesCache: List<NamedSlug>? = null

    private suspend fun fetch(path: String): List<NamedSlug>? = soft {
        Net.decode<List<NamedSlug>>(Net.get("$API_KK$path", 24 * 3_600_000L, swr = true))
            .filter { it.name.isNotBlank() && it.slug.isNotBlank() }
            .takeIf { it.isNotEmpty() }
    }

    suspend fun genres(): List<NamedSlug> {
        genresCache?.let { return it }
        val list = fetch("/the-loai")
            ?: FALLBACK_GENRES.map { NamedSlug(it, slugify(it)) }
        val sorted = list.sortedWith { a, b -> viCollator.compare(a.name, b.name) }
        genresCache = sorted
        return sorted
    }

    /** Quốc gia: nhóm phổ biến (đúng thứ tự [PINNED_COUNTRIES]) rồi tới các nước còn lại theo chữ cái. */
    suspend fun countries(): List<NamedSlug> {
        countriesCache?.let { return it }
        val list = fetch("/quoc-gia")
            ?: FALLBACK_COUNTRIES.map { NamedSlug(it, slugify(it)) }
        val pinned = PINNED_COUNTRIES.mapNotNull { p -> list.firstOrNull { it.name.equals(p, ignoreCase = true) } }
        val rest = list.filter { c -> pinned.none { it.slug == c.slug } }.sortedWith { a, b -> viCollator.compare(a.name, b.name) }
        val all = pinned + rest
        countriesCache = all
        return all
    }
}
