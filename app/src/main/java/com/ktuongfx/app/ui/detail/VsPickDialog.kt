package com.ktuongfx.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ktuongfx.app.data.VsmovRepository
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextSoft

/** Hộp "Có phải phim bạn đang tìm không?": chạm một ứng viên để chọn, hoặc "Không phải phim nào". */
@Composable
fun VsPickDialog(
    candidates: List<VsmovRepository.VsCandidate>,
    onPick: (VsmovRepository.VsCandidate) -> Unit,
    onNone: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppCard,
        title = {
            Text("Có phải phim bạn đang tìm không?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("VSMOV có vài phim giống, chạm vào đúng phim nhé.", color = TextMuted, fontSize = 12.5.sp)
                candidates.forEach { c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x14FFFFFF))
                            .clickable { onPick(c) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = c.poster,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.width(52.dp).height(76.dp).clip(RoundedCornerShape(6.dp)).background(AppCard)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (c.originName.isNotBlank()) {
                                Text(c.originName, color = AppGold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                            }
                            val meta = listOf(c.year, c.country, c.episodes).filter { it.isNotBlank() }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(meta, color = TextSoft, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng", color = TextSoft) } },
        dismissButton = { TextButton(onClick = onNone) { Text("Không phải phim nào", color = TextMuted) } }
    )
}
