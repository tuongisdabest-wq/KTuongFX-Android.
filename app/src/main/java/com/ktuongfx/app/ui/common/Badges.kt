package com.ktuongfx.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppLine
import com.ktuongfx.app.ui.theme.BadgeBilingual
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnPurple
import com.ktuongfx.app.ui.theme.scoreColor
import java.util.Locale

/**
 * Badge Song ngữ: biểu tượng "A 文" + chữ SN. [small] = bản nhỏ cho poster.
 */
@Composable
fun SnBadge(modifier: Modifier = Modifier, small: Boolean = false) {
    val corner = if (small) 5.dp else 8.dp
    val box = if (small) 11.dp else 16.dp
    val boxCorner = if (small) 3.dp else 4.dp
    val offX = if (small) 8.dp else 12.dp
    val offY = if (small) 5.dp else 8.dp
    Row(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(BadgeBilingual)
            .padding(
                start = if (small) 3.dp else 6.dp,
                end = if (small) 5.dp else 10.dp,
                top = if (small) 2.dp else 4.dp,
                bottom = if (small) 2.dp else 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (small) 4.dp else 7.dp)
    ) {
        Box(Modifier.width(if (small) 19.dp else 28.dp).height(if (small) 16.dp else 24.dp)) {
            Box(
                Modifier.size(box).clip(RoundedCornerShape(boxCorner)).background(TextOnPurple),
                contentAlignment = Alignment.Center
            ) {
                Text("A", color = BadgeBilingual, fontSize = if (small) 8.sp else 11.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                Modifier
                    .offset(offX, offY)
                    .size(box)
                    .clip(RoundedCornerShape(boxCorner))
                    .background(Color.White)
                    .border(if (small) 1.dp else 1.5.dp, TextOnPurple, RoundedCornerShape(boxCorner)),
                contentAlignment = Alignment.Center
            ) {
                Text("文", color = TextOnPurple, fontSize = if (small) 7.sp else 10.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text("SN", color = TextOnPurple, fontSize = if (small) 9.sp else 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/**
 * Badge điểm: vòng tròn tô theo điểm (màu theo mức điểm) + logo thương hiệu.
 *
 * Logo: file PNG nền trong suốt trong app/src/main/res/drawable/ với tên [logoName] (tmdb_logo.png / imdb_logo.png).
 * Chưa có file thì hiện chữ [label] thay tạm, build không lỗi.
 */
@Composable
fun ScoreBadge(
    score: Double,
    label: String,
    logoName: String,
    modifier: Modifier = Modifier,
    small: Boolean = false
) {
    val shape = RoundedCornerShape(if (small) 8.dp else 10.dp)
    Row(
        modifier
            .clip(shape)
            .background(AppCard)
            .border(1.dp, AppLine, shape)
            .padding(
                start = if (small) 3.dp else 4.dp,
                end = if (small) 7.dp else 10.dp,
                top = if (small) 2.dp else 3.dp,
                bottom = if (small) 2.dp else 3.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 8.dp)
    ) {
        ScoreRing(score, small)
        BrandMark(label, logoName, small)
    }
}

@Composable
private fun ScoreRing(score: Double, small: Boolean) {
    val color = scoreColor(score)
    val frac = (score / 10.0).toFloat().coerceIn(0f, 1f)
    val dia = if (small) 25.dp else 32.dp
    val strokeW = if (small) 2.5.dp else 3.dp
    Box(Modifier.size(dia), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(dia)) {
            val stroke = strokeW.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = color.copy(alpha = 0.25f),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke)
            )
            drawArc(
                color = color,
                startAngle = -90f, sweepAngle = 360f * frac, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            String.format(Locale.US, "%.1f", score),
            color = color,
            fontSize = if (small) 8.sp else 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

/** Logo từ drawable (nếu đã thả file vào repo), không có thì hiện chữ. Tra theo tên nên thiếu file cũng không lỗi build. */
@Composable
private fun BrandMark(label: String, logoName: String, small: Boolean) {
    val ctx = LocalContext.current
    val resId = remember(logoName) { ctx.resources.getIdentifier(logoName, "drawable", ctx.packageName) }
    if (resId != 0) {
        val painter = painterResource(resId)
        val sz = painter.intrinsicSize
        val ratio = if (sz.isSpecified && sz.height > 0f && sz.width > 0f) sz.width / sz.height else 3f
        Image(
            painter, label,
            Modifier.height(if (small) 11.dp else 14.dp).aspectRatio(ratio),
            contentScale = ContentScale.Fit
        )
    } else {
        Text(
            label,
            color = TextMuted,
            fontSize = if (small) 10.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
