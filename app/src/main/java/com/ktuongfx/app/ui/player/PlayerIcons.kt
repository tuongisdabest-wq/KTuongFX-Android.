package com.ktuongfx.app.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Icon vẽ bằng Canvas (material-icons-core không có Pause / Replay10). */
@Composable
fun PauseIcon(iconSize: Dp = 30.dp, color: Color = Color.White) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val bar = Size(w * 0.18f, w * 0.68f)
        val r = CornerRadius(w * 0.04f)
        drawRoundRect(color, topLeft = Offset(w * 0.24f, w * 0.16f), size = bar, cornerRadius = r)
        drawRoundRect(color, topLeft = Offset(w * 0.58f, w * 0.16f), size = bar, cornerRadius = r)
    }
}

@Composable
fun PlayIcon(iconSize: Dp = 30.dp, color: Color = Color.White) {
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        val p = Path().apply {
            moveTo(w * 0.30f, w * 0.18f)
            lineTo(w * 0.30f, w * 0.82f)
            lineTo(w * 0.84f, w * 0.50f)
            close()
        }
        drawPath(p, color)
    }
}

/** Vòng tròn hở có mũi tên và số 10: lùi (forward = false) hoặc tiến (forward = true) 10 giây. */
@Composable
fun Skip10Icon(forward: Boolean, iconSize: Dp = 58.dp, color: Color = Color.White) {
    Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = if (forward) -1f else 1f }
        ) {
            val k = size.width / 48f
            drawArc(
                color = color,
                startAngle = -95f,
                sweepAngle = 305f,
                useCenter = false,
                topLeft = Offset(7f * k, 7f * k),
                size = Size(34f * k, 34f * k),
                style = Stroke(width = 2.4f * k, cap = StrokeCap.Round)
            )
            val head = Path().apply {
                moveTo(16.6f * k, 7.1f * k)
                lineTo(23.4f * k, 2.6f * k)
                lineTo(23.4f * k, 11.6f * k)
                close()
            }
            drawPath(head, color)
        }
        Text("10", color = color, fontSize = (iconSize.value * 0.25f).sp, fontWeight = FontWeight.Bold)
    }
}

/** Sóng âm nhấp nhô cạnh tiêu đề bảng chọn âm thanh. */
@Composable
fun AudioWave(color: Color, iconSize: Dp = 18.dp) {
    val phase = rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "phase"
    )
    Canvas(Modifier.size(iconSize)) {
        val w = size.width
        for (i in 0 until 5) {
            val h = w * (0.25f + 0.7f * abs(sin(phase.value / 2f + i * 0.9f)))
            val x = w * (0.1f + i * 0.2f)
            drawLine(color, Offset(x, (w - h) / 2f), Offset(x, (w + h) / 2f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
        }
    }
}
