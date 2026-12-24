package com.ktuongfx.app.ui.cdn

import androidx.compose.foundation.border
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import kotlin.math.abs
import com.ktuongfx.app.ui.common.*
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
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp + LocalNavInset.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Server", color = Color(0xFFE4DEF5), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
                            Text("KTUONGFX", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(start = 10.dp).clip(ticketShape(6.dp, 10.dp)).background(BrandBrush)
                                    .padding(horizontal = 9.dp, vertical = 3.dp))
                        }
                        Text("${vm.items.size} phim trong kho riêng", color = TextDim, fontSize = 12.5.sp)
                    }
                    IconButton(
                        onClick = { searching = !searching; if (!searching) query = "" },
                        modifier = Modifier.size(44.dp).border(1.dp, AppLine, ticketShape(12.dp, 18.dp))
                    ) { Icon(Icons.Filled.Search, "Tìm kiếm", tint = Color.White) }
                }
            }
            if (searching) item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Tìm theo tên") })
            }
            val recent = vm.items.take(6)
            if (recent.isNotEmpty() && query.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                RecentStack(recent, onOpen, onPlay)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().clip(CtaShape).background(AppCardSoft).border(1.dp, AppLine, CtaShape).padding(4.dp)) {
                    listOf("Tất cả", "Phim lẻ", "Phim bộ").forEachIndexed { i, label ->
                        Text(
                            label, fontSize = 13.sp, textAlign = TextAlign.Center,
                            color = if (filter == i) AppBlack else TextMuted,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).clip(ticketShape(12.dp, 20.dp))
                                .background(if (filter == i) Color(0xFFF8F5FF) else Color.Transparent)
                                .clickable { filter = i }.padding(vertical = 9.dp)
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

/** Phim mới thêm xếp chồng: vuốt ngang, thẻ hai bên nghiêng và lùi ra sau. */
@Composable
private fun RecentStack(items: List<CdnTitle>, onOpen: (String) -> Unit, onPlay: (String) -> Unit) {
    val pager = rememberPagerState { items.size }
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardW = maxWidth * 0.54f
            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(cardW),
                contentPadding = PaddingValues(horizontal = (maxWidth - cardW) / 2),
                beyondViewportPageCount = 2,
                modifier = Modifier.height(cardW * 1.5f + 24.dp)
            ) { page ->
                val item = items[page]
                val off = ((page - pager.currentPage) - pager.currentPageOffsetFraction).coerceIn(-1.5f, 1.5f)
                Box(
                    Modifier
                        .zIndex(2f - abs(off))
                        .padding(vertical = 12.dp)
                        .graphicsLayer {
                            rotationZ = off * 9f
                            val sc = 1f - abs(off) * 0.12f
                            scaleX = sc
                            scaleY = sc
                            translationX = -off * size.width * 0.18f
                            alpha = 1f - abs(off) * 0.35f
                        }
                        .fillMaxSize()
                        .clip(ticketShape(20.dp, 40.dp))
                        .background(AppCard)
                        .border(1.5.dp, Color(0x55FFFFFF), ticketShape(20.dp, 40.dp))
                        .clickable { onOpen(item.key) }
                ) {
                    AsyncImage(item.poster, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xE60E0A1A))))
                    Text(item.name, color = Color.White, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold,
                        fontFamily = DisplayFont, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp))
                    if (page == 0) Text("✦ VỪA THÊM", color = AppBlack, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(ticketShape(7.dp, 12.dp))
                            .background(AppGreen).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
        Text(listOfNotNull(current.year, current.genres.firstOrNull(), current.quality).joinToString(" · "),
            color = TextMuted, fontSize = 12.5.sp)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.clip(CtaShape).background(AppGold).clickable { onPlay(current.episodes.first().id) }
                    .padding(horizontal = 32.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = TextOnGold, modifier = Modifier.size(20.dp))
                Text(" Phát ngay", color = TextOnGold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text("Chi tiết", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CtaShape).background(AppCardSoft).border(1.dp, AppLine, CtaShape)
                    .clickable { onOpen(current.key) }.padding(horizontal = 22.dp, vertical = 13.dp))
        }
    }
}

@Composable
private fun Poster(item: CdnTitle, onClick: () -> Unit) {
    PosterCard(
        title = item.name,
        originName = item.originalName,
        imageUrl = item.poster,
        episode = if (item.isSeries) "${item.episodes.size} tập" else null,
        subtitle = listOfNotNull(item.year, item.quality).joinToString(" · "),
        onClick = onClick
    )
}
