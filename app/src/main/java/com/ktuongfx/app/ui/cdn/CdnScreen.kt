package com.ktuongfx.app.ui.cdn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ktuongfx.app.data.CdnTitle
import com.ktuongfx.app.ui.common.StateMessage
import com.ktuongfx.app.ui.theme.*

/** onOpen nhận key (mở chi tiết), onPlay nhận id video (phát ngay). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CdnScreen(onOpen: (String) -> Unit, onPlay: (String) -> Unit, vm: CdnViewModel = viewModel()) {
    var filter by rememberSaveable { mutableStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    val genres = vm.items.flatMap { it.genres }.distinct().sorted()
    val activeGenre = genre.takeIf { it in genres }.orEmpty()
    val shown = vm.items.filter {
        (filter == 0 || (filter == 1 && it.episodes.first().video.group == null) || (filter == 2 && it.isSeries)) &&
            it.name.contains(query.trim(), ignoreCase = true) &&
            (activeGenre.isEmpty() || activeGenre in it.genres)
    }
    PullToRefreshBox(
        isRefreshing = vm.refreshing,
        onRefresh = { vm.refresh() },
        modifier = Modifier.fillMaxSize().background(AppBlack).statusBarsPadding()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("KTuongFX", color = AppGold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(" Server", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { searching = !searching; if (!searching) query = "" },
                        modifier = Modifier.size(38.dp).background(AppCard, CircleShape)
                    ) { Icon(Icons.Filled.Search, "Tìm kiếm", tint = Color.White) }
                }
            }
            if (searching) item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Tìm theo tên") })
            }
            val hero = vm.items.firstOrNull()
            if (hero != null && query.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                Hero(hero, { onOpen(hero.key) }, { onPlay(hero.episodes.first().id) })
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tất cả", "Phim lẻ", "Phim bộ").forEachIndexed { i, label ->
                        Text(
                            label, fontSize = 13.sp,
                            color = if (filter == i) TextOnGold else TextSoft,
                            fontWeight = if (filter == i) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.clip(CircleShape).background(if (filter == i) AppGold else AppCard)
                                .clickable { filter = i }.padding(horizontal = 16.dp, vertical = 7.dp)
                        )
                    }
                }
            }
            if (genres.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genres) { g ->
                        val on = g == activeGenre
                        Text(
                            g, fontSize = 12.sp,
                            color = if (on) TextOnGold else TextSoft,
                            modifier = Modifier.clip(CircleShape).background(if (on) AppGold else AppCard)
                                .clickable { genre = if (on) "" else g }.padding(horizontal = 13.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                when {
                    vm.loading -> Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) {
                        CircularProgressIndicator(color = AppGold)
                    }
                    vm.error != null -> StateMessage(Icons.Filled.Warning, "Lỗi tải", vm.error.orEmpty(),
                        actionLabel = "Thử lại", onAction = { vm.refresh() })
                    else -> StateMessage(Icons.Filled.Info, "Chưa có phim", if (vm.items.isEmpty()) "Chọn phim ở tab Server app trên dashboard." else "Không có phim phù hợp.")
                }
            }
            items(shown, key = { it.key }) { Poster(it) { onOpen(it.key) } }
        }
    }
}

@Composable
private fun Hero(item: CdnTitle, onOpen: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(20.dp)).background(AppCard).clickable(onClick = onOpen)) {
        AsyncImage(item.backdrop, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black)))
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(item.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(item.year, item.genres.firstOrNull(), item.quality).joinToString(" · "),
                color = TextSoft, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(AppGold).clickable(onClick = onPlay)
                    .padding(horizontal = 20.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = TextOnGold, modifier = Modifier.size(18.dp))
                Text(" Phát ngay", color = TextOnGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Poster(item: CdnTitle, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        AsyncImage(item.poster, item.name,
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(AppCard),
            contentScale = ContentScale.Crop)
        Spacer(Modifier.height(6.dp))
        Text(item.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(item.year, item.quality).joinToString(" · "), color = TextDim, fontSize = 11.sp)
    }
}
