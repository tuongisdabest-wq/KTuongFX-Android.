package com.ktuongfx.app.ui.person

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.ktuongfx.app.ui.common.PulseLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ktuongfx.app.data.TMDB_IMG_W185
import com.ktuongfx.app.data.TMDB_IMG_W342
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import com.ktuongfx.app.ui.theme.TextSoft

@Composable
fun PersonScreen(
    onBack: () -> Unit,
    onSearchTitle: (String) -> Unit,
    vm: PersonViewModel = viewModel()
) {
    Box(Modifier.fillMaxSize().background(AppBlack)) {
        val p = vm.person
        when {
            vm.loading -> PulseLoader(Modifier.align(Alignment.Center))
            p == null -> Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(vm.error ?: "Lỗi", color = TextMuted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.retry() },
                    colors = ButtonDefaults.buttonColors(containerColor = AppGold, contentColor = TextOnGold)
                ) { Text("Thử lại") }
            }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 56.dp, start = 16.dp, end = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(120.dp).clip(CircleShape).background(AppCard)) {
                            if (!p.profile_path.isNullOrBlank()) {
                                AsyncImage(
                                    model = "$TMDB_IMG_W185${p.profile_path}",
                                    contentDescription = p.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Text(p.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                        val dept = when (p.known_for_department) {
                            "Acting" -> "Diễn viên"
                            "Directing" -> "Đạo diễn"
                            "Writing" -> "Biên kịch"
                            "Production" -> "Sản xuất"
                            else -> null
                        }
                        val meta = listOfNotNull(dept, p.birthday?.takeIf { it.isNotBlank() }?.let { "Sinh: $it" }, p.place_of_birth?.takeIf { it.isNotBlank() })
                            .joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, color = TextMuted, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }

                item {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        if (vm.bio.isBlank()) {
                            Text("Chưa có tiểu sử.", color = TextMuted, fontSize = 13.sp)
                        } else {
                            Bio(vm.bio)
                        }
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (vm.canTranslate) PillButton(if (vm.translating) "Đang dịch…" else "Dịch sang tiếng Việt", !vm.translating) { vm.translate() }
                            if (vm.unsaved) PillButton("Lưu bản dịch", true) { vm.save() }
                            if (vm.translating) PulseLoader(Modifier.size(18.dp))
                        }
                        vm.message?.let { Text(it, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                    }
                }

                if (vm.checking || vm.credits.isEmpty()) {
                    item {
                        Text(
                            if (vm.checking) "Đang tìm phim xem được…" else "Chưa có phim nào xem được.",
                            color = TextMuted, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, bottom = 10.dp)
                        )
                    }
                }

                if (vm.credits.isNotEmpty()) {
                    item {
                        Text("Phim đã tham gia", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 10.dp))
                    }
                    val rows = vm.credits.chunked(3)
                    itemsIndexed(rows, key = { i, _ -> "credit-$i" }) { _, row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            row.forEach { c ->
                                val title = c.title ?: c.name ?: ""
                                Column(Modifier.weight(1f).clickable { onSearchTitle(title) }) {
                                    AsyncImage(
                                        model = "$TMDB_IMG_W342${c.poster_path}",
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(8.dp)).background(AppCard)
                                    )
                                    Text(title, color = TextSoft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                    if (!c.character.isNullOrBlank()) {
                                        Text(c.character, color = TextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }

        Box(
            Modifier
                .statusBarsPadding()
                .padding(12.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(0x80000000))
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White) }
    }
}

@Composable
private fun Bio(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    Column {
        Text(
            text,
            color = TextSoft,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow }
        )
        if (overflow || expanded) {
            Text(
                if (expanded) "Thu gọn" else "Xem thêm",
                color = AppGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp).clickable { expanded = !expanded }
            )
        }
    }
}

@Composable
private fun PillButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        text,
        color = TextOnGold,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(shape)
            .background(if (enabled) AppGold else Color(0x66FECF59))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

