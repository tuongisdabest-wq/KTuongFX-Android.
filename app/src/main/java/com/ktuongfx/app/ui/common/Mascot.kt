package com.ktuongfx.app.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Đom đóm "Đóm": bay lơ lửng và thỉnh thoảng chớp mắt. */
@Composable
fun Mascot(mascotSize: Dp = 96.dp) {
    val t = rememberInfiniteTransition(label = "dom")
    val bob by t.animateFloat(-4f, 4f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "bob")
    val blink by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "blink")
    Canvas(Modifier.size(mascotSize)) {
        val u = size.minDimension / 200f
        val dy = bob * u
        fun p(x: Float, y: Float) = Offset(x * u, y * u + dy)
        fun oval(c: Color, x: Float, y: Float, w: Float, h: Float) = drawOval(c, p(x - w / 2, y - h / 2), Size(w * u, h * u))
        drawCircle(Color(0x33FFD166), 52 * u, p(100f, 156f))
        rotate(-38f, p(44f, 90f)) { oval(Color(0x8C6CC6FF), 44f, 90f, 44f, 76f) }
        rotate(38f, p(156f, 90f)) { oval(Color(0x8C6CC6FF), 156f, 90f, 44f, 76f) }
        drawLine(Color(0xFFB9A4FF), p(82f, 52f), p(56f, 28f), 6 * u)
        drawLine(Color(0xFFB9A4FF), p(118f, 52f), p(144f, 28f), 6 * u)
        drawCircle(Color(0xFFFF7D8A), 8 * u, p(56f, 28f))
        drawCircle(Color(0xFFFF7D8A), 8 * u, p(144f, 28f))
        oval(Color(0xFFFFD166), 100f, 154f, 48f, 40f)
        oval(Color(0xFF9B7CF8), 100f, 100f, 112f, 110f)
        oval(Color(0xBFFF7D8A), 66f, 120f, 20f, 12f)
        oval(Color(0xBFFF7D8A), 134f, 120f, 20f, 12f)
        val eyeH = if (blink > 0.94f) 3f else 24f
        oval(Color(0xFF1B1033), 82f, 102f, 18f, eyeH)
        oval(Color(0xFF1B1033), 118f, 102f, 18f, eyeH)
        if (eyeH > 10f) {
            drawCircle(Color.White, 4 * u, p(85f, 97f))
            drawCircle(Color.White, 4 * u, p(121f, 97f))
        }
        drawArc(Color(0xFF1B1033), 20f, 140f, false, p(90f, 112f), Size(20 * u, 14 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(5 * u))
    }
}
