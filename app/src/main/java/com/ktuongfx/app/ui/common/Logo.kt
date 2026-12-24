package com.ktuongfx.app.ui.common

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathOperation
import com.ktuongfx.app.ui.theme.AppViolet
import com.ktuongfx.app.ui.theme.AppOrchid
import com.ktuongfx.app.ui.theme.AppRed
import com.ktuongfx.app.ui.theme.DisplayFont
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppGold

/** Biểu tượng cuống vé gradient, tam giác phát trắng và chấm sáng. */
@Composable
fun LogoIcon(iconSize: Dp = 27.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(iconSize)) {
        val u = size.minDimension / 100f
        val ticket = Path().apply {
            addRoundRect(RoundRect(Rect(6 * u, 6 * u, 94 * u, 94 * u), CornerRadius(24 * u)))
        }
        val notches = Path().apply {
            addOval(Rect(Offset(6 * u, 50 * u), 12 * u))
            addOval(Rect(Offset(94 * u, 50 * u), 12 * u))
        }
        val body = Path().apply { op(ticket, notches, PathOperation.Difference) }
        drawPath(body, Brush.linearGradient(listOf(AppViolet, AppOrchid, AppRed), Offset.Zero, Offset(size.width, size.height)))
        val tri = Path().apply {
            moveTo(38 * u, 31 * u); lineTo(73 * u, 50 * u); lineTo(38 * u, 69 * u); close()
        }
        drawPath(tri, Color.White)
        drawCircle(AppGold, 8 * u, Offset(74 * u, 25 * u))
    }
}

@Composable
fun LogoWordmark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LogoIcon(30.dp)
        Spacer(Modifier.width(8.dp))
        Text("KTuong", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont, letterSpacing = (-0.4).sp)
        Text("FX", color = AppGold, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
    }
}

@Suppress("unused")
private val keepColor = Color.Unspecified
