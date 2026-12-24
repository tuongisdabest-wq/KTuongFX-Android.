package com.ktuongfx.app.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import com.ktuongfx.app.ui.theme.TextDim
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
    /** Tên gốc (thường là tiếng Anh). null = nơi gọi không có; chuỗi rỗng/trùng tên vẫn giữ một dòng trống cho hàng đều nhau. */
    originName: String? = null,
    onClick: () -> Unit
) {
    Column(modifier.pressClickable(onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (horizontal) 16f / 9f else 2f / 3f)
                .clip(PosterShape)
                .border(1.dp, Color(0x1FFFFFFF), PosterShape)
        ) {
            PulseImage(
                model = imageUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize()
            )
            if (!episode.isNullOrBlank()) {
                EpisodeChip(
                    episode,
                    Modifier.align(Alignment.BottomEnd).padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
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
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 22.dp)
                )
            }
            if (progress != null && progress > 0f) {
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x59FFFFFF))
                ) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(BrandBrush))
                }
            }
        }
        Text(
            title,
            color = TextSoft,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (originName != null) {
            Text(
                originName.takeUnless { it.equals(title, ignoreCase = true) }.orEmpty(),
                color = TextDim,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (imdb != null) {
            ScoreBadge(imdb, "IMDb", "imdb_logo", small = true, modifier = Modifier.padding(top = 3.dp))
        } else if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Nhãn tập gọn ở góc poster: "Full", "Tập 9", "Hoàn tất 10/10". */
@Composable
fun EpisodeChip(episode: String, modifier: Modifier = Modifier) {
    Text(
        episode.replace("Hoàn Tất", "Hoàn tất").replace("(", "").replace(")", ""),
        color = AppGold,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xD90E0A1A))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}
