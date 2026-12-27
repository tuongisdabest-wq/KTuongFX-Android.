package com.ktuongfx.app.data

/** Sắp xếp, dọn tên và tự chọn phụ đề. Nhận diện theo mã ngôn ngữ trước, không có thì theo tên. */
object Subs {
    private val PREFIX = Regex("""^\s*\d+\s*[_.\-]\s*""")
    private val GENERIC = Regex("""Phụ đề(-\d+)?""")
    private val SPLIT = Regex("""[^\p{L}]+""")

    /** "13_German" -> "German". */
    fun cleanLabel(label: String): String = label.replace(PREFIX, "").trim().ifEmpty { label.trim() }

    /** Khóa ngôn ngữ để so và để nhớ lựa chọn giữa các phim: "vi", "en", hoặc mã/tên viết thường. */
    fun key(t: SubTrack): String {
        // Mã "xaa", "xcb"... chỉ là số thứ tự do app đặt, không phải ngôn ngữ.
        val lang = t.lang.ifBlank { if (t.code.startsWith("x")) "" else t.code }.lowercase()
        val label = cleanLabel(t.label).lowercase()
        val words = label.split(SPLIT)
        val base = lang.substringBefore('-')
        return when {
            base == "vi" || base == "vie" || "việt" in label || "viet" in label || words.any { it == "vi" || it == "vie" || it == "vn" } -> "vi"
            base == "en" || base == "eng" || "english" in label || "tiếng anh" in label || words.any { it == "eng" } -> "en"
            base.isNotEmpty() && base != "und" -> base
            else -> label
        }
    }

    /** Tên chung chung "Phụ đề" (mini CDN đặt khi không nhập tên) -> tên theo ngôn ngữ. */
    private fun displayLabel(t: SubTrack): String {
        val label = cleanLabel(t.label)
        if (!GENERIC.matches(label)) return label
        return when (key(t)) { "vi" -> "Tiếng Việt"; "en" -> "Tiếng Anh"; else -> label }
    }

    /** Tiếng Việt lên đầu, rồi tiếng Anh, còn lại giữ thứ tự nguồn. Tên đã dọn. */
    fun arrange(list: List<SubTrack>): List<SubTrack> =
        list.map { it.copy(label = displayLabel(it)) }
            .sortedBy { when (key(it)) { "vi" -> 0; "en" -> 1; else -> 2 } }

    /**
     * Mã phụ đề bật sẵn ("off" = không bật). [saved]: "" chưa chọn, "off" đã tắt, hoặc khóa ngôn ngữ đã chọn.
     * Thứ tự: tôn trọng "tắt" và ngôn ngữ đã chọn; phim không có ngôn ngữ đó thì bật tiếng Việt;
     * không có tiếng Việt thì dùng phụ đề admin (nếu có).
     */
    fun pick(list: List<SubTrack>, saved: String, adminCode: String?): String {
        if (list.isEmpty() || saved == "off") return "off"
        val want = if (saved == "vie") "vi" else if (saved == "eng") "en" else saved
        val hit = list.firstOrNull { want.isNotEmpty() && key(it) == want }
            ?: list.firstOrNull { key(it) == "vi" }
        return hit?.code ?: adminCode ?: "off"
    }
}
