package com.ktuongfx.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktuongfx.app.R
import com.ktuongfx.app.ui.theme.DisplayFont
import com.ktuongfx.app.ui.theme.TextDim
import com.ktuongfx.app.ui.theme.TextSoft
import com.ktuongfx.app.ui.theme.VioletCard
import com.ktuongfx.app.ui.theme.VioletLine

/** Icon (bộ Phosphor, giấy phép MIT), màu nhấn và dòng mô tả của một hàng phim. */
data class RowStyle(val icon: Int, val tint: Color, val note: String? = null)

private val CLOCK = RowStyle(R.drawable.ic_row_clock_countdown, Color(0xFFB9A4FF), "Tiếp tục từ chỗ đã dừng")
private val NEW = RowStyle(R.drawable.ic_row_sparkle, Color(0xFFFFC857), "Vừa cập nhật")
private val PICK = RowStyle(R.drawable.ic_row_crown_simple, Color(0xFFFFD166), "Chọn lọc hôm nay")
private val BILINGUAL = RowStyle(R.drawable.ic_row_translate, Color(0xFF8EA2FF), "Có phụ đề đi kèm")
private val ACTORS = RowStyle(R.drawable.ic_row_star, Color(0xFFFF8FB8), "Xem phim theo diễn viên")
private val WEST = RowStyle(R.drawable.ic_row_globe_hemisphere_west, Color(0xFF6CB6FF), "Điện ảnh phương Tây")
private val KOREA = RowStyle(R.drawable.ic_row_flower_lotus, Color(0xFFFF8A9A), "Đang được xem nhiều")
private val ROMANCE = RowStyle(R.drawable.ic_row_heart, Color(0xFFFF7A9C), "Chuyện tình nhẹ nhàng")
private val TEARS = RowStyle(R.drawable.ic_row_drop, Color(0xFF6FD3FF), "Chuẩn bị khăn giấy")
private val ACTION = RowStyle(R.drawable.ic_row_lightning, Color(0xFFFF6B8F), "Nhịp nhanh, nghẹt thở")
private val CARTOON = RowStyle(R.drawable.ic_row_cat, Color(0xFFFF9BD0), "Cho mọi lứa tuổi")
private val HORROR = RowStyle(R.drawable.ic_row_ghost, Color(0xFFB08CFF), "Đừng xem một mình")
private val COMEDY = RowStyle(R.drawable.ic_row_mask_happy, Color(0xFFFFAE66), "Cười thả ga")
private val SINGLE = RowStyle(R.drawable.ic_row_film_slate, Color(0xFF62E6C8), "Trọn vẹn một tập")
private val OTHER = RowStyle(R.drawable.ic_row_film_reel, Color(0xFFB9A4FF))
val GENRE_HEADER = RowStyle(R.drawable.ic_row_compass, Color(0xFF62E6C8), "Chọn nhanh theo thể loại")

/**
 * Chọn kiểu theo key hàng, slug và tên (admin đặt tên tự do nên dò theo từ khóa). Không khớp thì dùng cuộn phim.
 * Thứ tự quan trọng: từ khóa hẹp xét trước ("anime tốn nước mắt" phải ra giọt nước, không ra mèo).
 */
fun rowStyle(key: String, title: String, slug: String = ""): RowStyle {
    val s = "$slug ${title.lowercase()}"
    fun has(vararg words: String) = words.any { it in s }
    return when {
        key == "continue" -> CLOCK
        key == "rec" -> PICK
        key == "bilingual" || has("song ngữ") -> BILINGUAL
        key.startsWith("actors") || has("diễn viên") -> ACTORS
        has("nước mắt", "cảm động") -> TEARS
        has("hoat-hinh", "hoạt hình", "anime") -> CARTOON
        has("kinh-di", "kinh dị") -> HORROR
        has("hai-huoc", "hài") -> COMEDY
        has("hanh-dong", "hành động") -> ACTION
        has("tinh-cam", "tình cảm", "lãng mạn") -> ROMANCE
        has("han-quoc", "phim hàn", "hàn quốc") -> KOREA
        has("au-my", "âu mỹ", "âu - mỹ") -> WEST
        has("phim-moi", "phim mới") -> NEW
        has("phim-le", "phim lẻ") -> SINGLE
        has("đề xuất") -> PICK
        else -> OTHER
    }
}

/** Tiêu đề hàng: ô icon viền chuyển sắc, tên, mô tả; [onMore] != null thì có nút mũi tên "xem tất cả". */
@Composable
fun RowHeader(title: String, style: RowStyle, onMore: (() -> Unit)? = null) {
    // Icon nảy nhẹ một lần khi hàng xuất hiện; cuộn lại không chạy nữa.
    var played by rememberSaveable(title) { mutableStateOf(false) }
    val pop = remember { Animatable(if (played) 1f else 0.4f) }
    LaunchedEffect(Unit) {
        played = true
        pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 300f))
    }
    val tile = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth()
            .then(if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(tile)
                .background(Brush.linearGradient(listOf(style.tint.copy(alpha = 0.22f), style.tint.copy(alpha = 0.04f))))
                .border(1.dp, Brush.linearGradient(listOf(style.tint.copy(alpha = 0.75f), style.tint.copy(alpha = 0.12f))), tile),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(style.icon), null, tint = style.tint,
                modifier = Modifier.size(26.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
            style.note?.let { Text(it, color = TextDim, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (onMore != null) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(VioletCard).border(1.dp, VioletLine, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Xem tất cả", tint = TextSoft, modifier = Modifier.size(20.dp))
            }
        }
    }
}
