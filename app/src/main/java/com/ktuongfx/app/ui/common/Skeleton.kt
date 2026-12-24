package com.ktuongfx.app.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold

// Hiệu ứng chờ tải: khung mờ nhấp nháy nhẹ (không dùng vòng xoay), ảnh tải xong thì hiện dần (Coil crossfade).

/** Độ trong suốt dao động chậm 0.35 ↔ 0.85, chu kỳ ~1,1 giây. */
@Composable
fun rememberPulseAlpha(): State<Float> {
    val t = rememberInfiniteTransition(label = "pulse")
    return t.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseAlpha"
    )
}

/** Nền nhấp nháy nhẹ; chỉ vẽ lại phần nền nên không làm recompose nội dung. */
fun Modifier.pulseBackground(color: Color = AppCard): Modifier = composed {
    val a by rememberPulseAlpha()
    drawBehind { drawRect(color.copy(alpha = a)) }
}

@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(8.dp)) {
    Box(modifier.clip(shape).pulseBackground())
}

/**
 * Ảnh có khung chờ nhấp nháy. [model] = null nghĩa là chưa có địa chỉ ảnh (đang chờ ghép TMDB) -> vẫn nhấp nháy.
 * Ảnh lỗi hẳn thì dừng nhấp nháy, để nền tĩnh.
 */
@Composable
fun PulseImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center
) {
    var settled by remember(model) { mutableStateOf(false) }
    Box(modifier.then(if (settled) Modifier.background(AppCard) else Modifier.pulseBackground())) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = alignment,
            onSuccess = { settled = true },
            onError = { settled = true },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Một hàng phim giả (tiêu đề + vài thẻ) cho lúc trang chủ đang tải. */
@Composable
fun RowSkeleton(horizontal: Boolean = false) {
    Column(Modifier.padding(top = 16.dp)) {
        SkeletonBox(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).width(150.dp).height(16.dp),
            RoundedCornerShape(4.dp)
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(if (horizontal) 2 else 3) {
                Column(Modifier.width(if (horizontal) 200.dp else 110.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth().aspectRatio(if (horizontal) 16f / 9f else 2f / 3f))
                    SkeletonBox(Modifier.padding(top = 6.dp).width(80.dp).height(10.dp), RoundedCornerShape(4.dp))
                }
            }
        }
    }
}

/** Khối chờ tải chung cho các màn có nội dung dạng danh sách (tìm kiếm, lịch chiếu, diễn viên...). */
@Composable
fun ListSkeleton(modifier: Modifier = Modifier, rows: Int = 4) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBox(Modifier.width(90.dp).height(60.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBox(Modifier.width(180.dp).height(12.dp), RoundedCornerShape(4.dp))
                    SkeletonBox(Modifier.width(110.dp).height(10.dp), RoundedCornerShape(4.dp))
                }
            }
        }
    }
}

/** Chữ nhấp nháy nhẹ dùng trong nút khi đang xử lý (thay cho vòng xoay nhỏ). */
@Composable
fun rememberPulseTextAlpha(): Float {
    val a by rememberPulseAlpha()
    return 0.5f + a * 0.5f
}

/** Thay cho vòng xoay: chấm tròn mờ nhấp nháy nhẹ (dùng cho tác vụ ngắn trong nút hoặc giữa màn hình). */
@Composable
fun PulseLoader(modifier: Modifier = Modifier, color: Color = AppGold, size: Dp = 32.dp) {
    val a by rememberPulseAlpha()
    Box(modifier.size(size).clip(CircleShape).background(color.copy(alpha = a * 0.7f)))
}
