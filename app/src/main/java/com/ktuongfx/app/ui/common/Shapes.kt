package com.ktuongfx.app.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ktuongfx.app.ui.theme.AppOrchid
import com.ktuongfx.app.ui.theme.AppViolet

/** Kiểu "góc vé": hai góc chéo nhau bo nhỏ, hai góc còn lại bo lớn. */
fun ticketShape(small: Dp, big: Dp) = RoundedCornerShape(topStart = small, topEnd = big, bottomEnd = small, bottomStart = big)

val PosterShape = ticketShape(12.dp, 22.dp)
val CtaShape = ticketShape(16.dp, 24.dp)
val CardShape = ticketShape(18.dp, 30.dp)

val BrandBrush = Brush.linearGradient(listOf(AppViolet, AppOrchid))

/** Khoảng trống cuối danh sách để nội dung không bị thanh điều hướng nổi che. */
val LocalNavInset = compositionLocalOf { 0.dp }
