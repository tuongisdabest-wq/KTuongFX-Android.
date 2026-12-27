package com.ktuongfx.app.ui.detail

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.ktuongfx.app.ui.common.PulseLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ktuongfx.app.data.Episode
import com.ktuongfx.app.data.EpisodeInfo
import com.ktuongfx.app.data.MovieDetail
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.TMDB_IMG_W185
import com.ktuongfx.app.data.TMDB_IMG_W300
import com.ktuongfx.app.data.TMDB_IMG_W780
import com.ktuongfx.app.data.TMDB_IMG_W1280
import com.ktuongfx.app.data.epNumber
import com.ktuongfx.app.data.epTitle
import com.ktuongfx.app.data.stripHtml
import com.ktuongfx.app.ui.common.Badge
import com.ktuongfx.app.ui.common.ScoreBadge
import com.ktuongfx.app.ui.common.SnBadge
import com.ktuongfx.app.ui.common.rememberGlideFling
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.BadgeBilingual
import com.ktuongfx.app.ui.theme.BadgeEpisode
import com.ktuongfx.app.ui.theme.BadgeQuality
import com.ktuongfx.app.ui.theme.BadgeYear
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import com.ktuongfx.app.ui.theme.TextOnPurple
import com.ktuongfx.app.ui.theme.TextSoft
import com.ktuongfx.app.ui.theme.scoreColor
import java.util.Locale

private const val TAB_EPS = 0
private const val TAB_CAST = 1
private const val TAB_GALLERY = 2

private fun tabName(id: Int) = when (id) { TAB_EPS -> "Các tập"; TAB_CAST -> "Diễn viên"; else -> "Thư viện" }

private val YT_RE = Regex("(?:v=|youtu\\.be/|embed/)([A-Za-z0-9_-]{11})")

@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onPlay: (slug: String, source: String, server: Int, ep: Int, provider: String) -> Unit,
    onPerson: (Long) -> Unit,
    onBrowse: (type: String, genre: String, country: String) -> Unit = { _, _, _ -> },
    vm: DetailViewModel = viewModel()
) {
    LifecycleResumeEffect(Unit) {
        vm.refreshProgress()
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize().background(AppBlack)) {
        val m = vm.movie
        when {
            vm.loading -> {
                PulseLoader(Modifier.align(Alignment.Center))
                RoundIconButton(onBack, Modifier.statusBarsPadding().padding(12.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White)
                }
            }
            m == null -> {
                Column(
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
                RoundIconButton(onBack, Modifier.statusBarsPadding().padding(12.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White)
                }
            }
            else -> DetailContent(vm, m, onBack, onPlay, onPerson, onBrowse)
        }
    }
}

@Composable
private fun RoundIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0x80000000))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun DetailContent(
    vm: DetailViewModel,
    m: MovieDetail,
    onBack: () -> Unit,
    onPlay: (slug: String, source: String, server: Int, ep: Int, provider: String) -> Unit,
    onPerson: (Long) -> Unit,
    onBrowse: (type: String, genre: String, country: String) -> Unit
) {
    val context = LocalContext.current
    val servers = vm.servers
    val server = servers.getOrNull(vm.serverIdx)
    val eps = server?.server_data ?: emptyList()
    val hasEpisodes = eps.size > 1 || servers.size > 1 || vm.vsServers.isNotEmpty() || vm.cdn?.isSeries == true
    val tabIds = buildList { if (hasEpisodes) add(TAB_EPS); add(TAB_CAST); add(TAB_GALLERY) }
    var tabSel by rememberSaveable { mutableIntStateOf(-1) }
    val tab = if (tabSel in tabIds) tabSel else tabIds.first()
    val tick = vm.progressTick
    val listState = rememberLazyListState()
    val stuck by remember { derivedStateOf { listState.firstVisibleItemIndex >= 2 } }
    var viewerUrl by remember { mutableStateOf<String?>(null) }

    // Nút Phát/Xem tiếp
    val last = vm.last
    val lastName = last?.let {
        val list = vm.serversOf(it.source)
        list.getOrNull(it.server)?.server_data?.getOrNull(it.ep)?.name
    }
    // Chỉ "Xem tiếp" khi nguồn của lần xem trước trùng nguồn đang chọn. Đã đổi sang nguồn khác (vd VSMOV) thì phát
    // đúng nguồn đang chọn, cùng số tập (nếu có), và mang thời điểm đang xem sang nếu nguồn này chưa xem tập đó.
    val srcName = when (vm.source) { "VS" -> "VSMOV"; "SV" -> "KTuongFX"; else -> "KKPhim" }
    val sameSrc = last != null && lastName != null && last.source == vm.source
    val switched = last != null && last.source != vm.source
    // Server riêng có thể chỉ có một số tập: không có tập đang xem thì lấy tập đầu tiên đã có.
    val firstEp = if (vm.source == "SV") eps.indexOfFirst { it.link_m3u8.isNotBlank() }.coerceAtLeast(0) else 0
    val hasLast = last != null && eps.getOrNull(last.ep) != null && (vm.source != "SV" || eps[last.ep].link_m3u8.isNotBlank())
    val swEp = if (switched && hasLast) last!!.ep else firstEp
    val swName = vm.servers.getOrNull(vm.serverIdx)?.server_data?.getOrNull(swEp)?.name
    val carryMs = if (switched && swEp == last!!.ep &&
        Store.getPosition(vm.slug, vm.source, vm.serverIdx, swEp) <= 0L
    ) Store.getPosition(vm.slug, last.source, last.server, last.ep) else 0L
    val playLabel = when {
        sameSrc -> if (eps.size == 1) "Xem tiếp" else "Xem tiếp ${epTitle(lastName!!).lowercase()}"
        switched && swName != null -> (if (carryMs > 0L) "Xem tiếp" else "Phát") +
            (if (eps.size == 1) "" else " " + epTitle(swName).lowercase()) + " · " + srcName
        else -> "Phát"
    }
    val playAction = {
        when {
            sameSrc -> onPlay(vm.slug, last!!.source, last.server, last.ep, vm.provider)
            switched -> {
                if (carryMs > 0L) {
                    val dur = Store.getDuration(vm.slug, last!!.source, last.server, last.ep)
                    Store.savePosition(vm.slug, vm.source, vm.serverIdx, swEp, carryMs, dur)
                }
                onPlay(vm.slug, vm.source, vm.serverIdx, swEp, vm.provider)
            }
            else -> onPlay(vm.slug, vm.source, vm.serverIdx, firstEp, vm.provider)
        }
    }

    if (vm.vsAsk.isNotEmpty()) {
        VsPickDialog(
            candidates = vm.vsAsk,
            onPick = { vm.pickVs(it) },
            onNone = { vm.rejectVs() },
            onDismiss = { vm.dismissAsk() }
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, flingBehavior = rememberGlideFling()) {
            // ---- Ảnh nền 16:9 + logo ----
            item(key = "backdrop") {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                    AsyncImage(
                        model = vm.backdrop,
                        contentDescription = m.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().background(AppCard)
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color(0x99000000),
                                0.35f to Color.Transparent,
                                0.75f to Color(0xB30A0A0D),
                                1f to AppBlack
                            )
                        )
                    )
                    vm.logo?.let { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = m.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp)
                                .height(54.dp)
                                .widthIn(max = 240.dp)
                        )
                    }
                }
            }

            // ---- Thông tin ----
            item(key = "info") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(m.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 28.sp)
                    if (vm.logo == null && m.origin_name.isNotBlank() && !m.origin_name.equals(m.name, ignoreCase = true)) {
                        Text(m.origin_name, color = AppGold, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 10.dp)
                    ) {
                        if (m.year.isNotBlank()) Badge(m.year, BadgeYear)
                        if (m.quality.isNotBlank()) Badge(m.quality, BadgeQuality)
                        if (m.episode_current.isNotBlank()) Badge(m.episode_current, BadgeEpisode)
                        vm.score?.let { ScoreBadge(it, "TMDB", "tmdb_logo") }
                        if (vm.bilingual) SnBadge()
                    }

                    vm.nextAirText?.let { t ->
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.DateRange, null, tint = AppGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t, color = AppGold, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    val meta = listOfNotNull(
                        m.episode_total.takeIf { it.isNotBlank() }?.let { if (it.all { c -> c.isDigit() }) "$it tập" else it },
                        m.time.takeIf { it.isNotBlank() },
                        m.lang.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(meta, color = TextMuted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 10.dp))
                    }

                    val countries = m.country.filter { it.name.isNotBlank() && it.slug.isNotBlank() }
                    val cats = m.category.filter { it.name.isNotBlank() && it.slug.isNotBlank() }
                    if (countries.isNotEmpty() || cats.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 10.dp)
                        ) {
                            // Quốc gia và thể loại bấm được: mở màn Khám phá đã lọc sẵn.
                            countries.forEach { c ->
                                Text(
                                    c.name,
                                    color = AppGold,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(AppCard)
                                        .clickable(enabled = !vm.isCdn) { onBrowse("", "", c.slug) }
                                        .padding(horizontal = 11.dp, vertical = 4.dp)
                                )
                            }
                            cats.forEach { c ->
                                Text(
                                    c.name,
                                    color = TextSoft,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(AppCard)
                                        .clickable(enabled = !vm.isCdn) { onBrowse("", c.slug, "") }
                                        .padding(horizontal = 11.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { playAction() },
                        shape = com.ktuongfx.app.ui.common.CtaShape,
                        colors = ButtonDefaults.buttonColors(containerColor = AppGold, contentColor = TextOnGold),
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp),
                        enabled = servers.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(playLabel, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }

                    // Nguồn phát: nút VSMOV luôn hiện (phim KKPhim); chạm để tìm bản VSMOV, không tìm ngầm.
                    if (vm.provider == "KK" || vm.svServers.isNotEmpty()) {
                        FlowRow(
                            Modifier.padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (vm.provider == "KK") {
                                Chip("KKPhim", vm.source == "KK") { vm.switchSource("KK") }
                                Chip(vm.vsLabel, vm.source == "VS") { vm.requestVs() }
                            } else {
                                Chip("VSMOV", vm.source == "VS") { vm.switchSource("VS") }
                            }
                            if (vm.svServers.isNotEmpty()) Chip("KTuongFX", vm.source == "SV") { vm.switchSource("SV") }
                        }
                    }

                    val overview = stripHtml(m.content)
                    if (overview.isNotBlank()) {
                        Box(Modifier.padding(top = 16.dp)) { ExpandableText(overview) }
                    }
                }
            }

            // ---- Tab (dính đầu màn hình khi cuộn) ----
            stickyHeader(key = "tabs") {
                Column(Modifier.fillMaxWidth().background(AppBlack)) {
                    if (stuck) Spacer(Modifier.statusBarsPadding().height(52.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp, start = 16.dp, end = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        tabIds.forEach { id ->
                            val on = id == tab
                            Column(Modifier.width(IntrinsicSize.Max).clickable { tabSel = id }) {
                                Text(
                                    tabName(id),
                                    color = if (on) Color.White else TextMuted,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Box(
                                    Modifier
                                        .height(2.5.dp)
                                        .fillMaxWidth()
                                        .background(if (on) AppGold else Color.Transparent)
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF24242D)))
                }
            }

            when (tab) {
                TAB_EPS -> episodesTab(vm, m, eps, tick) { i -> onPlay(vm.slug, vm.source, vm.serverIdx, i, vm.provider) }
                TAB_CAST -> castTab(vm, m, onPerson)
                else -> galleryTab(vm, m, context) { viewerUrl = it }
            }
            item(key = "end") { Spacer(Modifier.height(32.dp)) }
        }

        // ---- Thanh trên cố định (quay lại / tên phim khi cuộn / yêu thích) ----
        Box(
            Modifier
                .fillMaxWidth()
                .background(if (stuck) AppBlack else Color.Transparent)
        ) {
            Row(
                Modifier.statusBarsPadding().height(52.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White) }
                Text(
                    if (stuck) m.name else "",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                if (vm.isCdn) Spacer(Modifier.size(38.dp)) else {
                    val fav = vm.isFavorite
                    RoundIconButton({
                        if (!vm.toggleFavorite()) {
                            Toast.makeText(context, "Đăng nhập ở tab Tài khoản để lưu phim yêu thích", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(
                            if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Yêu thích",
                            tint = if (fav) AppGold else Color.White
                        )
                    }
                }
            }
        }
    }

    viewerUrl?.let { url ->
        Dialog(onDismissRequest = { viewerUrl = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { viewerUrl = null }, contentAlignment = Alignment.Center) {
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ExpandableText(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    Column {
        Text(
            text,
            color = TextSoft,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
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

// ============================ Tab: Các tập ============================

@OptIn(ExperimentalLayoutApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.episodesTab(
    vm: DetailViewModel,
    m: MovieDetail,
    eps: List<Episode>,
    tick: Int,
    onEpisode: (Int) -> Unit
) {
    item(key = "eps-head") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (vm.servers.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    vm.servers.forEachIndexed { i, s ->
                        Chip(s.server_name.ifBlank { "Server ${i + 1}" }, vm.serverIdx == i) { vm.serverIdx = i }
                    }
                }
            }
            val seasons = vm.cdn?.seasons.orEmpty()
            if (seasons.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    seasons.forEach { s -> Chip("Mùa $s", vm.cdnSeason == s) { vm.selectSeason(s) } }
                }
            }
            TranslateBar(vm)
        }
    }
    // Giữ chỉ số gốc i (dùng để phát và lưu vị trí), chỉ lọc theo mùa đang chọn.
    val cdn = vm.cdn
    val shown = eps.indices.filter {
        (cdn == null || (cdn.episodes.getOrNull(it)?.video?.season ?: 1) == vm.cdnSeason) &&
            (vm.source != "SV" || eps[it].link_m3u8.isNotBlank())
    }
    items(shown, key = { i -> "${vm.source}-${vm.serverIdx}-$i" }) { i ->
        val ep = eps[i]
        val cdnEp = cdn?.episodes?.getOrNull(i)
        val n = if (cdnEp != null) cdnEp.video.episode else epNumber(ep.name)
        val info = n?.let { vm.episodeInfo[it] }
        val viText = n?.let { vm.pending[it] }
        val progress = remember(tick, vm.source, vm.serverIdx, i) {
            Store.getProgress(vm.slug, vm.source, vm.serverIdx, i)
        }
        EpisodeRow(
            number = if (cdnEp != null) n ?: (i + 1) else i + 1,
            ep = if (cdnEp != null && n != null) ep.copy(name = "Tập $n") else ep,
            info = info,
            translated = viText,
            fallbackThumb = if (cdnEp != null) vm.cdnThumb(i) else vm.backdrop,
            movieTime = cdnEp?.video?.duration?.takeIf { it > 0 }?.let { "${(it / 60).toInt()} phút" } ?: m.time,
            progress = progress,
            onClick = { onEpisode(i) }
        )
    }
}

@Composable
private fun TranslateBar(vm: DetailViewModel) {
    val missing = vm.missingCount
    val pending = vm.pending.size
    if (missing == 0 && pending == 0 && vm.translateMsg == null) return
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AppCard)
            .padding(12.dp)
    ) {
        if (pending > 0) {
            Text("Đã dịch $pending tập, chưa lưu.", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallButton(if (vm.saving) "Đang lưu…" else "Lưu bản dịch", enabled = !vm.saving) { vm.savePending() }
                if (missing > 0) SmallButton("Dịch tiếp $missing tập", enabled = !vm.translating, outlined = true) { vm.translateMissing() }
            }
        } else if (missing > 0) {
            Text("$missing tập chưa có bản dịch tiếng Việt.", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallButton(if (vm.translating) "Đang dịch…" else "Dịch bằng AI", enabled = !vm.translating) { vm.translateMissing() }
                if (vm.translating) {
                    Spacer(Modifier.width(10.dp))
                    PulseLoader(Modifier.size(18.dp))
                }
            }
        }
        vm.translateMsg?.let { Text(it, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun SmallButton(text: String, enabled: Boolean = true, outlined: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        text,
        color = if (outlined) AppGold else TextOnGold,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(shape)
            .then(if (outlined) Modifier.border(1.dp, AppGold, shape) else Modifier.background(if (enabled) AppGold else Color(0x66FECF59)))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) TextOnGold else TextSoft,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) AppGold else AppCard)
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 7.dp)
    )
}

@Composable
private fun EpisodeRow(
    number: Int,
    ep: Episode,
    info: EpisodeInfo?,
    translated: String?,
    fallbackThumb: String,
    movieTime: String,
    progress: Float,
    onClick: () -> Unit
) {
    val thumb = info?.still_path?.takeIf { it.isNotBlank() }?.let { "$TMDB_IMG_W300$it" } ?: fallbackThumb
    val vi = translated ?: info?.overview_vi?.takeIf { it.isNotBlank() }
    val overview = vi ?: info?.overview_en?.takeIf { it.isNotBlank() }
    val runtime = info?.runtime?.takeIf { it > 0 }?.let { "$it phút" } ?: movieTime
    val title = info?.name?.takeIf { it.isNotBlank() }?.let { "${epTitle(ep.name)} · $it" } ?: epTitle(ep.name)

    Column(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$number",
                color = if (progress > 0f && progress < 0.95f) AppGold else TextMuted,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(24.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(136.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(7.dp)).background(AppCard)) {
                AsyncImage(
                    model = thumb,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0x8C000000))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                if (progress > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x40FFFFFF))) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(AppGold))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (runtime.isNotBlank()) {
                    Text(runtime, color = TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        if (overview != null) {
            Text(
                overview,
                // Chưa có bản dịch tiếng Việt: hiện bản gốc, màu tối hơn một chút.
                color = if (vi != null) TextMuted else Color(0xFF6E6E7C),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

// ============================ Tab: Diễn viên ============================

private fun androidx.compose.foundation.lazy.LazyListScope.castTab(
    vm: DetailViewModel,
    m: MovieDetail,
    onPerson: (Long) -> Unit
) {
    val latin = Regex("[A-Za-zÀ-ỹ]")
    fun shownName(c: com.ktuongfx.app.data.CastMember): String =
        if (latin.containsMatchIn(c.name)) c.name
        else if (latin.containsMatchIn(c.original_name)) c.original_name else c.name

    if (!vm.extrasLoaded) {
        item(key = "cast-loading") {
            Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                PulseLoader()
            }
        }
        return
    }
    if (vm.cast.isEmpty()) {
        item(key = "cast-empty") {
            val names = m.actor.filter { it.isNotBlank() && it != "Đang cập nhật" }
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (names.isEmpty()) "Chưa có thông tin diễn viên." else "Diễn viên: " + names.joinToString(", "),
                    color = TextMuted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }
        return
    }

    item(key = "cast-title") {
        Text("Diễn viên", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 10.dp))
    }
    val rows = vm.cast.chunked(3)
    itemsIndexed(rows, key = { i, _ -> "cast-row-$i" }) { _, row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            row.forEach { c ->
                Column(Modifier.weight(1f).clickable { onPerson(c.id) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(104f / 124f).clip(RoundedCornerShape(9.dp)).background(AppCard)) {
                        if (!c.profile_path.isNullOrBlank()) {
                            AsyncImage(
                                model = "$TMDB_IMG_W185${c.profile_path}",
                                contentDescription = c.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(shownName(c), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    if (c.character.isNotBlank()) {
                        Text(c.character, color = TextMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    if (vm.crew.isNotEmpty()) {
        item(key = "crew") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Đoàn làm phim", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
                vm.crew.forEach { p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AppCard)
                            .clickable { onPerson(p.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF2A2D40))) {
                            if (!p.profile_path.isNullOrBlank()) {
                                AsyncImage(model = "$TMDB_IMG_W185${p.profile_path}", contentDescription = p.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(p.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                when (p.job) { "Director" -> "Đạo diễn"; "Writer", "Screenplay" -> "Biên kịch"; "Creator" -> "Tác giả"; else -> p.job },
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================ Tab: Thư viện ============================

private fun androidx.compose.foundation.lazy.LazyListScope.galleryTab(
    vm: DetailViewModel,
    m: MovieDetail,
    context: android.content.Context,
    onImage: (String) -> Unit
) {
    if (!vm.extrasLoaded) {
        item(key = "gal-loading") {
            Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                PulseLoader()
            }
        }
        return
    }
    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(context, "Không mở được liên kết.", Toast.LENGTH_SHORT).show()
        }
    }

    val kkTrailer = m.trailer_url.takeIf { it.startsWith("http") }
    val main = vm.videos.firstOrNull()
    val trailerUrl = kkTrailer ?: main?.let { "https://www.youtube.com/watch?v=${it.key}" }
    val trailerId = kkTrailer?.let { YT_RE.find(it)?.groupValues?.get(1) } ?: main?.key
    val others = vm.videos.drop(if (kkTrailer == null && main != null) 1 else 0)

    if (trailerUrl == null && vm.stills.isEmpty() && vm.posterArts.isEmpty()) {
        item(key = "gal-empty") {
            Text("Chưa có trailer hay ảnh cho phim này.", color = TextMuted, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        }
        return
    }

    if (trailerUrl != null) {
        item(key = "trailer") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Trailer", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
                Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(AppCard)
                        .clickable { open(trailerUrl) }
                ) {
                    AsyncImage(
                        model = trailerId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" } ?: vm.backdrop,
                        contentDescription = "Trailer",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.fillMaxSize().background(Color(0x40000000)))
                    Box(
                        Modifier.align(Alignment.Center).size(54.dp).clip(CircleShape).background(Color(0x8C000000)).border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    Text(
                        "Trailer chính thức · mở bằng YouTube",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                    )
                }
            }
        }
    }

    if (others.isNotEmpty()) {
        item(key = "teasers") {
            Column {
                Text("Teaser & hậu trường", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp))
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(others, key = { it.key }) { v ->
                        Box(
                            Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(AppCard)
                                .clickable { open("https://www.youtube.com/watch?v=${v.key}") }
                        ) {
                            AsyncImage(model = "https://img.youtube.com/vi/${v.key}/mqdefault.jpg", contentDescription = v.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Color(0x40000000)))
                            Box(
                                Modifier.align(Alignment.Center).size(26.dp).clip(CircleShape).background(Color(0x8C000000)).border(1.5.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
                            Text(
                                if (v.type == "Teaser") "Teaser" else v.type.ifBlank { "Clip" },
                                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (vm.stills.isNotEmpty()) {
        item(key = "stills-title") {
            Row(Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ảnh phim", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("  ${vm.stills.size} ảnh", color = TextMuted, fontSize = 11.5.sp)
            }
        }
        val rows = vm.stills.chunked(2)
        itemsIndexed(rows, key = { i, _ -> "still-row-$i" }) { _, row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { p ->
                    AsyncImage(
                        model = "$TMDB_IMG_W780$p",
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppCard)
                            .clickable { onImage("$TMDB_IMG_W1280$p") }
                    )
                }
                if (row.size < 2) Spacer(Modifier.weight(1f))
            }
        }
    }

    if (vm.posterArts.isNotEmpty()) {
        item(key = "posters-title") {
            Row(Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Poster", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("  ${vm.posterArts.size} ảnh", color = TextMuted, fontSize = 11.5.sp)
            }
        }
        itemsIndexed(vm.posterArts.chunked(3), key = { i, _ -> "poster-row-$i" }) { _, row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { p ->
                    AsyncImage(
                        model = "$TMDB_IMG_W300$p",
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppCard)
                            .clickable { onImage("$TMDB_IMG_W780$p") }
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

