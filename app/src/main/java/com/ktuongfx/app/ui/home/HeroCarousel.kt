package com.ktuongfx.app.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ktuongfx.app.data.HeroCandidate
import com.ktuongfx.app.data.HeroSlide
import com.ktuongfx.app.ui.common.Badge
import com.ktuongfx.app.ui.common.ScoreBadge
import com.ktuongfx.app.ui.common.pulseBackground
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.BadgeEpisode
import com.ktuongfx.app.ui.theme.BadgeQuality
import com.ktuongfx.app.ui.theme.BadgeYear
import com.ktuongfx.app.ui.theme.TextOnGold
import com.ktuongfx.app.ui.theme.scoreColor
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.absoluteValue

/** Hero dọc kiểu poster: ảnh cao full chiều ngang, bên dưới là hàng chấm (có tiến độ tự chuyển) và nút "Xem ngay". */
private val PagerBarH = 32.dp
private val WatchBtnH = 48.dp
private const val AUTO_SLIDE_MS = 6000f

@Composable
private fun heroArtHeight(): Dp {
    val cfg = LocalConfiguration.current
    return minOf((cfg.screenWidthDp * 1.28f).dp, (cfg.screenHeightDp * 0.6f).dp)
}

/** Tổng chiều cao hero; dùng chung cho banner và màn chờ/lỗi để không giật layout. */
@Composable
fun heroHeight(): Dp = heroArtHeight() + PagerBarH + WatchBtnH + 12.dp

/**
 * Hero: vuốt được toàn bộ phim admin chọn nhưng chỉ tải dữ liệu slide hiện tại + 2 slide kế
 * ([onPageChanged] báo trang đang xem để ViewModel tải dần). Nút "Xem ngay" và cú chạm vào ảnh luôn mở
 * đúng phim đang hiển thị.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeroCarousel(
    cands: List<HeroCandidate>,
    slideOf: (String) -> HeroSlide?,
    onPageChanged: (Int) -> Unit,
    onOpen: (HeroSlide) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestCands by rememberUpdatedState(cands)
    val pagerState = rememberPagerState { latestCands.size }
    val artH = heroArtHeight()
    val scope = rememberCoroutineScope()
    val latestSlideOf by rememberUpdatedState(slideOf)
    val latestPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnOpen by rememberUpdatedState(onOpen)
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { latestPageChanged(it) }
    }

    // Tự chuyển slide sau 6 giây (chấm hiện tiến độ); tạm dừng khi đang vuốt, và chỉ sang slide đã tải xong.
    LaunchedEffect(pagerState.settledPage) {
        while (true) {
            progress = 0f
            var last = withFrameNanos { it }
            while (progress < 1f) {
                val now = withFrameNanos { it }
                val dt = (now - last) / 1_000_000f
                last = now
                if (!pagerState.isScrollInProgress) progress = (progress + dt / AUTO_SLIDE_MS).coerceAtMost(1f)
            }
            val n = latestCands.size
            if (n >= 2) {
                val next = (pagerState.settledPage + 1) % n
                val c = latestCands.getOrNull(next)
                if (c != null && latestSlideOf(c.slug) != null) {
                    pagerState.animateScrollToPage(next, animationSpec = tween(700))
                    return@LaunchedEffect
                }
            }
        }
    }

    fun openCurrent() {
        val c = latestCands.getOrNull(pagerState.currentPage)
        val slide = c?.let { latestSlideOf(it.slug) }
        if (slide != null) latestOnOpen(slide)
    }

    Column(modifier.fillMaxWidth().background(AppBlack)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(artH)
                .clipToBounds() // ảnh phóng to (Ken Burns + parallax) không được tràn xuống thanh chấm
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { openCurrent() }
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                key = { cands.getOrNull(it)?.slug ?: it },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val c = cands.getOrNull(page)
                val slide = if (c != null) slideOf(c.slug) else null
                if (slide != null) HeroPage(slide, page, pagerState)
                else Box(Modifier.fillMaxSize().pulseBackground())
            }
        }

        PagerBar(
            pagerState = pagerState,
            count = cands.size,
            progress = { progress },
            onPrev = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1 + cands.size) % cands.size) } },
            onNext = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1) % cands.size) } }
        )

        Button(
            onClick = { openCurrent() },
            shape = com.ktuongfx.app.ui.common.CtaShape,
            colors = ButtonDefaults.buttonColors(containerColor = AppGold, contentColor = TextOnGold),
            modifier = Modifier.padding(horizontal = 20.dp).padding(top = 8.dp).fillMaxWidth().height(WatchBtnH)
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text("Xem ngay", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Mũi tên trái/phải + tối đa 7 chấm; chấm đang chọn dài ra và tô vàng dần theo thời gian tự chuyển. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagerBar(
    pagerState: PagerState,
    count: Int,
    progress: () -> Float,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().height(PagerBarH),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (count < 2) return@Row
        Box(Modifier.size(32.dp).clip(CircleShape).clickable { onPrev() }, contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Phim trước", tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(8.dp))
        val page = pagerState.currentPage
        val start = (page - 3).coerceIn(0, maxOf(0, count - 7))
        val end = minOf(count, start + 7)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in start until end) {
                val active = i == page
                val w by animateDpAsState(if (active) 30.dp else 6.dp, tween(350), label = "dot")
                Box(
                    Modifier
                        .width(w)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color(0x40FFFFFF))
                        .drawBehind {
                            if (active) drawRect(AppGold, size = Size(size.width * progress().coerceIn(0f, 1f), size.height))
                        }
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(32.dp).clip(CircleShape).clickable { onNext() }, contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Phim sau", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroPage(slide: HeroSlide, page: Int, pagerState: PagerState) {
    val settled = pagerState.settledPage == page
    // Ảnh phóng to chậm khi đang hiển thị; chữ hiện dần khi trang vừa dừng lại.
    val zoom by animateFloatAsState(if (settled) 1.08f else 1f, tween(9000, easing = LinearEasing), label = "kenburns")
    val enter by animateFloatAsState(if (settled) 1f else 0f, tween(550), label = "enter")
    fun offset() = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction

    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(slide.artUrl)
                .crossfade(400)
                .build(),
            contentDescription = slide.title,
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Parallax: ảnh trượt chậm hơn trang khi vuốt.
                    translationX = -offset() * size.width * 0.25f
                    val s = 1.1f * zoom
                    scaleX = s
                    scaleY = s
                }
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0xB3000000),
                    0.26f to Color.Transparent,
                    0.55f to Color.Transparent,
                    0.86f to Color(0xE60A0A0D),
                    1f to AppBlack
                )
            )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                .graphicsLayer {
                    alpha = enter * (1f - offset().absoluteValue * 1.6f).coerceIn(0f, 1f)
                    translationY = (1f - enter) * 40f
                }
        ) {
            var logoFailed by remember(slide.logoUrl) { mutableStateOf(false) }
            val hasLogo = slide.logoUrl != null && !logoFailed
            val title = slide.title.substringBefore(" / ").trim()

            if (hasLogo) {
                // Logo TMDB nhiều cái chữ đen/xám đậm -> chìm trên nền tối. Đo độ sáng, logo tối thì tô trắng.
                var darkLogo by remember(slide.logoUrl) { mutableStateOf(false) }
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(slide.logoUrl)
                        .allowHardware(false) // cần bitmap phần mềm để đọc pixel
                        .build(),
                    contentDescription = slide.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    colorFilter = if (darkLogo) ColorFilter.tint(Color.White, BlendMode.SrcIn) else null,
                    onSuccess = { darkLogo = isDarkLogo(it.result.drawable) },
                    onError = { logoFailed = true },
                    modifier = Modifier.height(56.dp).widthIn(max = 250.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                // Không có logo: tên Việt cỡ lớn (1 dòng), tên gốc màu vàng bên dưới.
                Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (slide.originName.isNotBlank() && !slide.originName.equals(slide.title, ignoreCase = true)) {
                    Text(slide.originName, color = AppGold, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(8.dp))

            // Một hàng duy nhất; điểm TMDB chỉ hiện khi nhãn tập đủ ngắn để không tràn dòng.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (slide.tag == "HOT") Badge("HOT", Color(0xFFFB7185), Color(0xFF3F0A15))
                else Badge("MỚI", Color(0xFF34D399), Color(0xFF052E1F))
                if (slide.year.isNotBlank()) Badge(slide.year, BadgeYear)
                if (slide.quality.isNotBlank()) Badge(slide.quality, BadgeQuality)
                if (slide.episode.isNotBlank()) Badge(slide.episode, BadgeEpisode)
                if (slide.episode.length <= 9) slide.tmdbScore?.let { ScoreBadge(it, "TMDB", "tmdb_logo", small = true) }
            }
        }
    }
}

/** true nếu phần nhìn thấy của logo (có trọng số theo alpha) có độ sáng trung bình thấp -> cần tô trắng. */
private fun isDarkLogo(d: Drawable): Boolean {
    val w = 64
    val h = (w * d.intrinsicHeight.coerceAtLeast(1) / d.intrinsicWidth.coerceAtLeast(1)).coerceIn(8, 256)
    val bmp = try { d.toBitmap(w, h) } catch (e: Exception) { return false }
    val px = IntArray(w * h)
    bmp.getPixels(px, 0, w, 0, 0, w, h)
    var sum = 0.0
    var satSum = 0.0
    var weight = 0.0
    for (c in px) {
        val a = (c ushr 24) and 0xFF
        if (a < 40) continue
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        val sat = if (mx == 0) 0.0 else (mx - mn).toDouble() / mx
        sum += lum * a
        satSum += sat * a
        weight += a
    }
    if (weight <= 0) return false
    // Chỉ tô trắng logo tối VÀ gần như đơn sắc (chữ đen/xám). Logo nhiều màu (Minions...) mà tô trắng
    // sẽ thành một mảng trắng chói, nên để nguyên.
    return sum / weight < 0.45 && satSum / weight < 0.25
}
