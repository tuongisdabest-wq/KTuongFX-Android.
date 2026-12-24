package com.ktuongfx.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

// Bảng màu gốc của KTuongFX (đen + vàng), giá trị lấy từ tailwind.config + style.css của web.
val AppBlack = Color(0xFF0A0A0D)
val AppGold = Color(0xFFFECF59)
val AppCard = Color(0xFF1C1F2E)
val AppCardSoft = Color(0xFF16171F)
val AppLine = Color(0xFF262833)
val AppGreen = Color(0xFF34D399)
val AppRed = Color(0xFFFB7185)
val TextOnGold = Color(0xFF412402)
val TextMuted = Color(0xFFA0A0B0)
val TextSoft = Color(0xFFD0D0D8)
val TextDim = Color(0xFF8A8A99)

// Màu badge (theo mockup)
val BadgeYear = Color(0xFF38BDF8)
val BadgeQuality = Color(0xFFFECF59)
val BadgeEpisode = Color(0xFFF472B6)
val BadgeScoreHigh = Color(0xFF22C55E)
val BadgeScoreMid = Color(0xFFFECF59)
val BadgeScoreLow = Color(0xFFF87171)
val BadgeTextDark = Color(0xFF0A0A0D)
val BadgeBilingual = Color(0xFFA78BFA)
val TextOnPurple = Color(0xFF1E1B4B)

fun scoreColor(score: Double): Color = when {
    score >= 7.0 -> BadgeScoreHigh
    score >= 5.0 -> BadgeScoreMid
    else -> BadgeScoreLow
}

@Composable
fun KTuongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = AppGold, background = AppBlack, surface = AppBlack),
        typography = AppTypography
    ) {
        // Đảm bảo mọi Text (kể cả khi không đặt style) đều dùng font của app.
        ProvideTextStyle(TextStyle(fontFamily = AppFont), content = content)
    }
}
