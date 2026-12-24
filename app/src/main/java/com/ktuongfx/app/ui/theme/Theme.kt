package com.ktuongfx.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

// Bảng màu gốc của KTuongFX (đen + vàng), giá trị lấy từ tailwind.config + style.css của web.
val AppBlack = Color(0xFF0E0A1A)
val AppGold = Color(0xFFFFD166)
val AppCard = Color(0xFF241C3D)
val AppCardSoft = Color(0xFF19132B)
val AppLine = Color(0xFF342A55)
val AppGreen = Color(0xFF62E6C8)
val AppRed = Color(0xFFFF7D8A)
val TextOnGold = Color(0xFF2B1B00)
val TextMuted = Color(0xFFB7AED1)
val TextSoft = Color(0xFFE4DEF5)
val TextDim = Color(0xFF8A80A8)

// Màu badge (theo mockup)
val BadgeYear = Color(0xFF6CC6FF)
val BadgeQuality = Color(0xFFFFD166)
val BadgeEpisode = Color(0xFFFF7D8A)
val BadgeScoreHigh = Color(0xFF62E6C8)
val BadgeScoreMid = Color(0xFFFFD166)
val BadgeScoreLow = Color(0xFFFF7D8A)
val BadgeTextDark = Color(0xFF0E0A1A)
val BadgeBilingual = Color(0xFFB9A4FF)
val TextOnPurple = Color(0xFF1E1B4B)

val AppViolet = Color(0xFF8B6CFF)
val AppOrchid = Color(0xFFD960C4)

fun scoreColor(score: Double): Color = when {
    score >= 7.0 -> BadgeScoreHigh
    score >= 5.0 -> BadgeScoreMid
    else -> BadgeScoreLow
}

@Composable
fun KTuongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AppGold, onPrimary = TextOnGold, secondary = AppViolet, tertiary = AppOrchid,
            background = AppBlack, surface = AppBlack, surfaceVariant = AppCard, surfaceContainer = AppCardSoft
        ),
        typography = AppTypography
    ) {
        // Đảm bảo mọi Text (kể cả khi không đặt style) đều dùng font của app.
        ProvideTextStyle(TextStyle(fontFamily = AppFont), content = content)
    }
}
