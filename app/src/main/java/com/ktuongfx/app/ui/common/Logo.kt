package com.ktuongfx.app.ui.common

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

/** Biểu tượng cuộn phim: ô vàng, hai hàng lỗ kéo phim và tam giác phát ở giữa. */
@Composable
fun LogoIcon(iconSize: Dp = 27.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(iconSize)) {
        val s = size.minDimension
        drawRoundRect(AppGold, size = Size(s, s), cornerRadius = CornerRadius(s * 0.25f))
        val hw = s * 0.10f
        val hh = s * 0.11f
        for (i in 0..3) {
            val y = s * (0.16f + i * 0.19f)
            drawRoundRect(AppBlack, topLeft = Offset(s * 0.11f, y), size = Size(hw, hh), cornerRadius = CornerRadius(hw * 0.28f))
            drawRoundRect(AppBlack, topLeft = Offset(s * 0.79f, y), size = Size(hw, hh), cornerRadius = CornerRadius(hw * 0.28f))
        }
        val tri = Path().apply {
            moveTo(s * 0.41f, s * 0.31f)
            lineTo(s * 0.41f, s * 0.69f)
            lineTo(s * 0.73f, s * 0.50f)
            close()
        }
        drawPath(tri, AppBlack)
    }
}

@Composable
fun LogoWordmark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LogoIcon(27.dp)
        Spacer(Modifier.width(7.dp))
        Text("KTuongFX", color = AppGold, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
    }
}

@Suppress("unused")
private val keepColor = Color.Unspecified
