package com.ktuongfx.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.BadgeBilingual
import com.ktuongfx.app.ui.theme.BadgeTextDark
import com.ktuongfx.app.ui.theme.TextOnPurple
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextSoft

/** Thẻ phim dùng chung (trang chủ, tìm kiếm, lịch chiếu, tài khoản). Chiều rộng do [modifier] quyết định. */
@Composable
fun PosterCard(
    title: String,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    episode: String? = null,
    rank: Int? = null,
    bilingual: Boolean = false,
    progress: Float? = null,
    subtitle: String? = null,
    imdb: Double? = null,
    onClick: () -> Unit
) {
    Column(modifier.pressClickable(onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (horizontal) 16f / 9f else 2f / 3f)
                .clip(RoundedCornerShape(8.dp))
        ) {
            PulseImage(
                model = imageUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize()
            )
            if (!episode.isNullOrBlank()) {
                Text(
                    episode,
                    color = BadgeTextDark,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(AppGold)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            if (bilingual) {
                SnBadge(small = true, modifier = Modifier.align(Alignment.TopStart).padding(5.dp))
            }
            if (rank != null) {
                Text(
                    "$rank",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(Color.Black, blurRadius = 10f)
                    ),
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                )
            }
            if (progress != null && progress > 0f) {
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x59FFFFFF))
                ) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(AppGold))
                }
            }
        }
        Text(
            title,
            color = TextSoft,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (imdb != null) {
            ScoreBadge(imdb, "IMDb", "imdb_logo", small = true, modifier = Modifier.padding(top = 3.dp))
        } else if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
