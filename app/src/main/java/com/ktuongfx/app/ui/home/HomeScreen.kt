package com.ktuongfx.app.ui.home

import androidx.compose.material.icons.filled.PlayArrow
import com.ktuongfx.app.ui.common.BrandBrush
import com.ktuongfx.app.ui.common.CardShape
import com.ktuongfx.app.ui.common.PosterShape
import com.ktuongfx.app.ui.common.ticketShape
import com.ktuongfx.app.ui.common.LocalNavInset
import com.ktuongfx.app.ui.theme.DisplayFont
import com.ktuongfx.app.ui.theme.AppRed
import com.ktuongfx.app.ui.theme.AppViolet
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.ktuongfx.app.R
import com.ktuongfx.app.ui.common.GENRE_HEADER
import com.ktuongfx.app.ui.common.RowHeader
import com.ktuongfx.app.ui.common.RowStyle
import com.ktuongfx.app.ui.common.rowStyle
import com.ktuongfx.app.ui.theme.TextDim
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.FavActor
import com.ktuongfx.app.data.HeroSlide
import com.ktuongfx.app.data.Movie
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.TMDB_IMG_W185
import com.ktuongfx.app.data.asText
import com.ktuongfx.app.ui.browse.FilterPickerDialog
import com.ktuongfx.app.ui.common.LogoWordmark
import com.ktuongfx.app.ui.common.PosterCard
import com.ktuongfx.app.ui.common.PulseImage
import com.ktuongfx.app.ui.common.RowSkeleton
import com.ktuongfx.app.ui.common.StateMessage
import com.ktuongfx.app.ui.common.fadeInOnce
import com.ktuongfx.app.ui.common.pressClickable
import com.ktuongfx.app.ui.common.pulseBackground
import com.ktuongfx.app.ui.common.rememberGlideFling
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import com.ktuongfx.app.ui.theme.TextSoft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onMovieClick: (Movie) -> Unit,
    onHeroOpen: (HeroSlide) -> Unit,
    onContinue: (Store.HistEntry) -> Unit,
    onActorClick: (Long) -> Unit,
    onSearch: () -> Unit,
    onBrowse: (type: String, genre: String, country: String) -> Unit,
    vm: HomeViewModel = viewModel()
) {
    var picker by remember { mutableStateOf<Int?>(null) }
    // Các mục đã hiện hiệu ứng vào màn, để cuộn lên xuống không chạy lại hiệu ứng.
    val seen = remember { mutableSetOf<String>() }
    LifecycleResumeEffect(Unit) {
        vm.refreshContinue()
        onPauseOrDispose { }
    }

    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120 }
    }

    Box(Modifier.fillMaxSize().background(AppBlack)) {
        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = { vm.refresh() },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                flingBehavior = rememberGlideFling(),
                contentPadding = PaddingValues(bottom = 16.dp + LocalNavInset.current)
            ) {
                item(key = "hero") { HeroSection(vm, onHeroOpen) }

                if (vm.continueList.isNotEmpty()) {
                    item(key = "continue") {
                        ContinueRow(vm.continueList, onContinue)
                    }
                }

                item(key = "genre-shortcuts") {
                    Box(Modifier.fadeInOnce(seen, "genre-shortcuts")) { GenreShortcuts { slug -> onBrowse("", slug, "") } }
                }

                if (vm.rowsLoading && vm.sections.none { it.hasContent }) {
                    item(key = "loading") {
                        Column {
                            RowSkeleton()
                            RowSkeleton(horizontal = true)
                            RowSkeleton()
                        }
                    }
                }

                items(vm.sections, key = { it.key }) { section ->
                    val style = rowStyle(section.key, section.title, section.config?.slug.orEmpty())
                    when {
                        section.layout == "actors" && section.actors.isNotEmpty() ->
                            ActorRow(section.title, style, section.actors, onActorClick)
                        section.error != null && section.movies.isEmpty() ->
                            RowError(section.title, style, section.error) { vm.retryRow(section) }
                        section.movies.isNotEmpty() ->
                            MovieRow(section, style, moreOf(section, onBrowse), vm.posters, vm.backdrops, vm.resolved, vm.bilingual, seen, onMovieClick)
                    }
                }
            }
        }

        HomeTopBar(
            scrolled = scrolled,
            onSearch = onSearch,
            onType = { onBrowse(it, "", "") },
            onPicker = { picker = it },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        picker?.let { tab ->
            FilterPickerDialog(
                initialTab = tab,
                selectedGenre = "",
                selectedCountry = "",
                onPickGenre = { g -> picker = null; onBrowse("", g?.slug.orEmpty(), "") },
                onPickCountry = { c -> picker = null; onBrowse("", "", c?.slug.orEmpty()) },
                onDismiss = { picker = null }
            )
        }
    }
}

/**
 * Thanh trên cố định: logo KTuongFX, tìm kiếm và hàng phân loại (Phim bộ, Phim lẻ, Thể loại, Quốc gia).
 * Trong suốt khi ở đầu trang (nằm đè lên hero), đặc dần khi cuộn.
 */
@Composable
private fun HomeTopBar(
    scrolled: Boolean,
    onSearch: () -> Unit,
    onType: (String) -> Unit,
    onPicker: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val solid by animateFloatAsState(if (scrolled) 0.97f else 0f, label = "topbar")
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))
            )
        )
        Box(Modifier.matchParentSize().background(AppBlack.copy(alpha = solid)))
        Column(Modifier.statusBarsPadding()) {
            Row(
                Modifier.height(52.dp).fillMaxWidth().padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LogoWordmark()
                IconButton(onClick = onSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "Tìm kiếm", tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                item(key = "bo") { TopChip("Phim bộ") { onType("phim-bo") } }
                item(key = "le") { TopChip("Phim lẻ") { onType("phim-le") } }
                item(key = "the-loai") { TopChip("Thể loại", dropdown = true) { onPicker(0) } }
                item(key = "quoc-gia") { TopChip("Quốc gia", dropdown = true) { onPicker(1) } }
            }
        }
    }
}

@Composable
private fun TopChip(text: String, dropdown: Boolean = false, onClick: () -> Unit) {
    Surface(
        color = Color(0x59000000),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0x61FFFFFF)),
        modifier = Modifier.height(32.dp).pressClickable(onClick)
    ) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (dropdown) Icon(Icons.Filled.ArrowDropDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

private data class GenreShortcut(val name: String, val slug: String, val from: Color, val to: Color, val art: Int)

private val GENRE_SHORTCUTS = listOf(
    GenreShortcut("Hành Động", "hanh-dong", Color(0xFFFF5C8A), Color(0xFFA81E45), R.drawable.art_genre_action),
    GenreShortcut("Tình Cảm", "tinh-cam", Color(0xFF34D9A0), Color(0xFF0B7A55), R.drawable.art_genre_romance),
    GenreShortcut("Hài Hước", "hai-huoc", Color(0xFFFFA24C), Color(0xFFD2540F), R.drawable.art_genre_comedy),
    GenreShortcut("Kinh Dị", "kinh-di", Color(0xFF8B5CF6), Color(0xFF2E1065), R.drawable.art_genre_horror),
    GenreShortcut("Cổ Trang", "co-trang", Color(0xFF43C6FA), Color(0xFF15618F), R.drawable.art_genre_costume),
    GenreShortcut("Hoạt Hình", "hoat-hinh", Color(0xFFFF85C2), Color(0xFFA8206F), R.drawable.art_genre_cartoon)
)

/** Hàng "Bạn đang quan tâm gì?": thẻ thể loại có hình minh họa trôi nhẹ, bấm vào mở màn Khám phá đã lọc sẵn. */
@Composable
private fun GenreShortcuts(onPick: (String) -> Unit) {
    val drift = rememberInfiniteTransition(label = "genre").animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "drift"
    )
    Column(Modifier.padding(top = 16.dp)) {
        RowHeader("Bạn đang quan tâm gì?", GENRE_HEADER)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(GENRE_SHORTCUTS, key = { _, g -> g.slug }) { i, g ->
                Box(
                    Modifier
                        .width(156.dp)
                        .height(98.dp)
                        .pressClickable { onPick(g.slug) }
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 40.dp, bottomEnd = 16.dp, bottomStart = 40.dp))
                        .background(Brush.linearGradient(listOf(g.from, g.to)))
                        .drawBehind {
                            val c = Offset(size.width * 0.74f, size.height * 0.43f)
                            drawCircle(Color(0x14FFFFFF), size.height * 0.57f, c)
                            drawCircle(Color(0x1AFFFFFF), size.height * 0.41f, c)
                        }
                ) {
                    Image(
                        painterResource(g.art), null,
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 3.dp, end = 4.dp)
                            .size(80.dp)
                            .graphicsLayer {
                                // Ô chẵn/lẻ trôi ngược nhau cho đỡ đều tăm tắp.
                                val d = if (i % 2 == 0) drift.value else -drift.value
                                translationY = d * 3.dp.toPx()
                                rotationZ = 4f + d * 3f
                            }
                    )
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to g.to.copy(alpha = 0.6f))))
                    Text(
                        g.name,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(shadow = Shadow(Color(0x99000000), blurRadius = 8f)),
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSection(vm: HomeViewModel, onHeroOpen: (HeroSlide) -> Unit) {
    when {
        vm.heroCands.isNotEmpty() -> HeroCarousel(
            cands = vm.heroCands,
            slideOf = { slug -> vm.heroSlides[slug] },
            onPageChanged = { vm.ensureHero(it) },
            onOpen = onHeroOpen
        )
        vm.heroLoading -> Box(Modifier.fillMaxWidth().height(heroHeight()).pulseBackground())
        vm.heroError != null -> Box(Modifier.fillMaxWidth().height(heroHeight()), contentAlignment = Alignment.Center) {
            StateMessage(
                icon = Icons.Filled.Warning,
                title = "Chưa tải được banner",
                message = vm.heroError ?: "",
                actionLabel = "Thử lại",
                onAction = { vm.retryHero() }
            )
        }
        else -> Spacer(Modifier.statusBarsPadding().height(100.dp))
    }
}

@Composable
private fun RowError(title: String, style: RowStyle, message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        RowHeader(title, style)
        StateMessage(
            icon = Icons.Filled.Warning,
            title = "Chưa tải được dòng này",
            message = message,
            actionLabel = "Thử lại",
            onAction = onRetry
        )
    }
}

@Composable
private fun ContinueRow(list: List<Store.HistEntry>, onContinue: (Store.HistEntry) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        RowHeader("Đang xem dở", rowStyle("continue", "Đang xem dở"))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(list, key = { it.slug }) { e -> ContinueCard(e) { onContinue(e) } }
        }
    }
}

/** Thẻ ngang "Đang xem dở": tên, tập, nút phát và thanh tiến độ. */
@Composable
private fun ContinueCard(e: Store.HistEntry, onClick: () -> Unit) {
    Box(Modifier.width(232.dp).height(132.dp).pressClickable(onClick).clip(CardShape)) {
        PulseImage(model = e.poster, contentDescription = e.name, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xF20E0A1A))))
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 14.dp, end = 10.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(e.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(e.epLabel, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(34.dp).clip(ticketShape(10.dp, 16.dp)).background(AppGold), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, "Xem tiếp", tint = TextOnGold)
            }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(3.dp).background(BrandBrush))
    }
}

@Composable
private fun MovieRow(
    section: HomeSection,
    style: RowStyle,
    onMore: (() -> Unit)?,
    posters: Map<String, String>,
    backdrops: Map<String, String>,
    resolved: Map<String, Boolean>,
    bilingual: Set<String>,
    seen: MutableSet<String>,
    onClick: (Movie) -> Unit
) {
    val horizontal = section.layout == "horizontal"
    Column(Modifier.padding(top = 16.dp).fadeInOnce(seen, section.key)) {
        RowHeader(section.title, style, onMore)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Hàng xếp hạng chỉ hiện 10 phim đầu.
            itemsIndexed(if (section.rank) section.movies.take(10) else section.movies, key = { _, m -> m.slug }) { index, m ->
                // Ngang: ảnh nền ngang TMDB (chờ ghép xong; không ghép được thì dùng ảnh 16:9 của KKPhim).
                // Dọc: poster TMDB (nếu ghép xong) hoặc ảnh KKPhim.
                val url: String? = if (horizontal) {
                    backdrops[m.slug] ?: if (resolved[m.slug] == true) {
                        Api.image(m.poster_url.ifBlank { m.thumb_url }).ifBlank { null }
                    } else null
                } else {
                    posters[m.slug] ?: Api.image(m.thumb_url.ifBlank { m.poster_url })
                }
                if (section.rank) {
                    RankedItem(index + 1, m.name, m.origin_name, url, m.episode_current) { onClick(m) }
                } else PosterCard(
                    title = m.name,
                    originName = m.origin_name,
                    imageUrl = url,
                    modifier = Modifier.width(if (horizontal) 200.dp else 110.dp),
                    horizontal = horizontal,
                    episode = m.episode_current,
                    bilingual = m.slug in bilingual,
                    onClick = { onClick(m) }
                )
            }
        }
    }
}

/** Nút "xem tất cả" chỉ có ở hàng mà màn Khám phá lọc được đúng nội dung. */
private fun moreOf(section: HomeSection, onBrowse: (String, String, String) -> Unit): (() -> Unit)? {
    val c = section.config ?: return null
    return when {
        c.type == "the-loai" -> ({ onBrowse("", c.slug, "") })
        c.type == "quoc-gia" -> ({ onBrowse("", "", c.slug) })
        c.type == "danh-sach" && (c.slug == "phim-le" || c.slug == "phim-bo") -> ({ onBrowse(c.slug, "", "") })
        else -> null
    }
}

/** Mục trong hàng xếp hạng kiểu Netflix: số viền rỗng cỡ lớn bên trái, poster đè lên mép phải của số. */
@Composable
private fun RankedItem(rank: Int, title: String, originName: String, imageUrl: String?, episode: String?, onClick: () -> Unit) {
    val numberW = if (rank >= 10) 150.dp else 78.dp
    Row(Modifier.pressClickable(onClick)) {
        RankNumber(rank, Modifier.width(numberW).height(150.dp))
        Column(Modifier.width(100.dp).offset(x = (-22).dp)) {
            Box(Modifier.width(100.dp).height(150.dp).clip(PosterShape)) {
                PulseImage(model = imageUrl, contentDescription = title, modifier = Modifier.fillMaxSize())
                if (!episode.isNullOrBlank()) {
                    Text(
                        episode,
                        color = TextOnGold,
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
            }
            Text(title, color = TextSoft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Text(
                originName.takeUnless { it.equals(title, ignoreCase = true) }.orEmpty(),
                color = TextDim, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Số xếp hạng: viền xám, ruột cùng màu nền (vẽ chữ viền rồi chồng chữ đặc lên trên). */
@Composable
private fun RankNumber(rank: Int, modifier: Modifier = Modifier) {
    val base = TextStyle(
        fontSize = 150.sp,
        lineHeight = 150.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-8).sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
    )
    Box(modifier, contentAlignment = Alignment.BottomEnd) {
        Text(
            "$rank",
            style = base.copy(brush = Brush.verticalGradient(listOf(AppGold, AppRed, AppViolet)), drawStyle = Stroke(width = 9f, join = StrokeJoin.Round)),
            softWrap = false,
            modifier = Modifier.wrapContentWidth(align = Alignment.End, unbounded = true)
        )
        Text(
            "$rank",
            style = base.copy(color = AppBlack),
            softWrap = false,
            modifier = Modifier.wrapContentWidth(align = Alignment.End, unbounded = true)
        )
    }
}

@Composable
private fun ActorRow(title: String, style: RowStyle, actors: List<FavActor>, onActorClick: (Long) -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        RowHeader(title, style)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(actors, key = { (it.id.asText() ?: it.name) + it.name }) { a ->
                val photo = if (a.photo.startsWith("http")) a.photo else if (a.photo.isNotBlank()) "$TMDB_IMG_W185${a.photo}" else ""
                Column(
                    Modifier.width(78.dp).clickable(enabled = a.tmdbId.asText()?.toLongOrNull() != null) { a.tmdbId.asText()?.toLongOrNull()?.let(onActorClick) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PulseImage(
                        model = photo,
                        contentDescription = a.name,
                        modifier = Modifier.size(72.dp).clip(CircleShape)
                    )
                    Text(
                        a.name,
                        color = TextSoft,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }
            }
        }
    }
}
