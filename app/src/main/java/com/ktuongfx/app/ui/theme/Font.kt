package com.ktuongfx.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.ktuongfx.app.R

/**
 * Font Be Vietnam Pro tải từ Google Fonts khi chạy (cần Google Play Services).
 * Lần đầu chưa tải xong hoặc máy không hỗ trợ thì tự dùng font hệ thống, không báo lỗi.
 */
private val fontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

private val beVietnamPro = GoogleFont("Be Vietnam Pro")

val AppFont = FontFamily(
    Font(googleFont = beVietnamPro, fontProvider = fontProvider, weight = FontWeight.Normal),
    Font(googleFont = beVietnamPro, fontProvider = fontProvider, weight = FontWeight.Medium),
    Font(googleFont = beVietnamPro, fontProvider = fontProvider, weight = FontWeight.SemiBold),
    Font(googleFont = beVietnamPro, fontProvider = fontProvider, weight = FontWeight.Bold),
    Font(googleFont = beVietnamPro, fontProvider = fontProvider, weight = FontWeight.ExtraBold)
)

private val bricolage = GoogleFont("Bricolage Grotesque")

/** Font tiêu đề. */
val DisplayFont = FontFamily(
    Font(googleFont = bricolage, fontProvider = fontProvider, weight = FontWeight.Bold),
    Font(googleFont = bricolage, fontProvider = fontProvider, weight = FontWeight.ExtraBold)
)

/** Typography mặc định của Material 3 nhưng đổi toàn bộ sang [AppFont]. */
val AppTypography: Typography = Typography().let { d ->
    Typography(
        displayLarge = d.displayLarge.copy(fontFamily = AppFont),
        displayMedium = d.displayMedium.copy(fontFamily = AppFont),
        displaySmall = d.displaySmall.copy(fontFamily = AppFont),
        headlineLarge = d.headlineLarge.copy(fontFamily = AppFont),
        headlineMedium = d.headlineMedium.copy(fontFamily = AppFont),
        headlineSmall = d.headlineSmall.copy(fontFamily = AppFont),
        titleLarge = d.titleLarge.copy(fontFamily = AppFont),
        titleMedium = d.titleMedium.copy(fontFamily = AppFont),
        titleSmall = d.titleSmall.copy(fontFamily = AppFont),
        bodyLarge = d.bodyLarge.copy(fontFamily = AppFont),
        bodyMedium = d.bodyMedium.copy(fontFamily = AppFont),
        bodySmall = d.bodySmall.copy(fontFamily = AppFont),
        labelLarge = d.labelLarge.copy(fontFamily = AppFont),
        labelMedium = d.labelMedium.copy(fontFamily = AppFont),
        labelSmall = d.labelSmall.copy(fontFamily = AppFont)
    )
}
