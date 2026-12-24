package com.ktuongfx.app.data

import android.text.Html

/** Bỏ thẻ HTML trong nội dung phim của KKPhim. */
fun stripHtml(s: String): String =
    Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().trim()

/** "5" -> "Tập 5"; "Full" giữ nguyên. */
fun epTitle(name: String): String {
    val n = name.trim()
    return if (n.isNotEmpty() && n.all { it.isDigit() }) "Tập $n" else n.ifBlank { "Tập" }
}

/** Số tập trong tên tập ("Tập 12" -> 12). */
fun epNumber(name: String): Int? = Regex("\\d+").find(name)?.value?.toIntOrNull()
