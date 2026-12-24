package com.ktuongfx.app.ui.player

import androidx.media3.common.TrackSelectionOverride
import com.ktuongfx.app.ui.common.ticketShape
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.ui.res.painterResource
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.media3.common.VideoSize
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.SystemClock
import android.view.LayoutInflater
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.ktuongfx.app.ui.common.PulseLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.C
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.ktuongfx.app.R
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.epTitle
import com.ktuongfx.app.ui.detail.VsPickDialog
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import kotlinx.coroutines.delay

private enum class Panel { None, Episodes, Settings, Source, Subs, Audio }

private val RESIZE_NAMES = listOf("Vừa màn hình", "Lấp đầy", "Kéo giãn")
private val SUB_COLORS = listOf(0xFFFFFFFF.toInt(), 0xFFFFE45C.toInt(), 0xFF67E8F9.toInt(), 0xFF86EFAC.toInt())
private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun subStyle(color: Int, bg: Int, edge: Int, bold: Boolean) = CaptionStyleCompat(
    SUB_COLORS[color.coerceIn(0, SUB_COLORS.size - 1)],
    when (bg) {
        1 -> android.graphics.Color.argb(150, 0, 0, 0)
        2 -> android.graphics.Color.argb(235, 0, 0, 0)
        else -> android.graphics.Color.TRANSPARENT
    },
    android.graphics.Color.TRANSPARENT,
    when (edge) {
        1 -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        2 -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        else -> CaptionStyleCompat.EDGE_TYPE_NONE
    },
    android.graphics.Color.BLACK,
    if (bold) android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) else null
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%02d:%02d", m, sec)
}

private fun applySub(player: ExoPlayer, code: String) {
    val b = player.trackSelectionParameters.buildUpon()
    if (code == "off") {
        b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
    } else {
        b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(code)
    }
    player.trackSelectionParameters = b.build()
}

/** Giới hạn chiều cao video (0 = tự động). Chỉ có tác dụng khi danh sách phát có nhiều mức chất lượng. */
private fun applyQuality(player: ExoPlayer, maxHeight: Int) {
    val b = player.trackSelectionParameters.buildUpon()
    if (maxHeight <= 0) b.clearVideoSizeConstraints() else b.setMaxVideoSize(Int.MAX_VALUE, maxHeight)
    player.trackSelectionParameters = b.build()
}

// Công tắc cho đợt "đệm 30 phút" (đặt false rồi build lại để tắt riêng từng bộ).
private const val ENABLE_ISE_RECOVERY = true   // lỗi nội bộ lặp: đóng cache + dựng lại player (rồi bỏ Cronet)
private const val ENABLE_BITRATE_STALL = true  // ngưỡng "còn chạy" khi chờ đệm theo bitrate thật

/** Có IllegalStateException ở đâu đó trong chuỗi nguyên nhân (media3 bọc thành "Unexpected IllegalStateException"). */
private fun hasIllegalState(t: Throwable?): Boolean {
    var x = t
    var n = 0
    while (x != null && n < 8) {
        if (x is IllegalStateException) return true
        x = if (x.cause === x) null else x.cause
        n++
    }
    return false
}

/** Mô tả ngắn nguyên nhân gốc: loại lỗi, thông điệp và 2 dòng stack trên cùng (để biết lỗi từ đâu). */
private fun errBrief(t: Throwable?): String {
    if (t == null) return "?"
    var root: Throwable = t
    var n = 0
    while (root.cause != null && root.cause !== root && n < 8) {
        root = root.cause!!
        n++
    }
    val where = root.stackTrace.take(2).joinToString(" < ") {
        it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber
    }
    val msg = root.message?.take(60)?.let { ": $it" } ?: ""
    return root.javaClass.simpleName + msg + if (where.isNotEmpty()) " @ $where" else ""
}

// Thang biện pháp cứng khi đứng thật (không có byte mới, đệm không nhích). Chỉ là điểm xuất phát.
private const val STALL_ABORT_MS = 5_000L     // hủy đoạn đang tải, tải lại trên kết nối mới
private const val STALL_REFRESH_MS = 15_000L  // xóa mảnh dở, lấy link mới, dựng lại player từ vị trí cũ
private const val STALL_ROUTE_MS = 30_000L    // đổi đường phát (trực tiếp <-> Worker)
private const val STALL_FAIL_MS = 45_000L     // báo lỗi kèm nút "Thử lại" và ghi số liệu

// Giai đoạn KHỞI ĐỘNG (chưa READY lần nào): tải playlist + đoạn đầu + bộ tải trước tranh nhau nên chậm là bình thường,
// nới ngưỡng để không dựng lại player / lấy link mới / hủy kết nối quá sớm.
private const val START_STALL_ABORT_MS = 15_000L
private const val START_STALL_REFRESH_MS = 40_000L
private const val START_STALL_ROUTE_MS = 55_000L
private const val START_STALL_FAIL_MS = 75_000L
private const val START_PREFETCH_LIMIT_MS = 30_000L  // quá lâu vẫn chưa READY thì mở lại đủ luồng tải trước
private const val ABORT_COOLDOWN_MS = 30_000L        // hủy toàn bộ kết nối tải trước tối đa 1 lần / 30s

@Composable
fun PlayerScreen(onBack: () -> Unit, vm: PlayerViewModel = viewModel()) {
    val context = LocalContext.current
    val view = LocalView.current

    // Toàn màn hình + xoay ngang khi vào player; khôi phục khi thoát.
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val item = vm.item
        val err = vm.error
        when {
            err != null -> ErrorView(err, onRetry = { vm.retry() }, onBack = onBack)
            item != null && item.m3u8 != null -> ExoSurface(vm, item, onBack)
            else -> PulseLoader(Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun ErrorView(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = AppGold, contentColor = TextOnGold)
                ) { Text("Thử lại") }
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF), contentColor = Color.White)
                ) { Text("Quay lại") }
            }
        }
    }
}

@Composable
private fun RoundBtn(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Color(0x59000000)).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun ExoSurface(vm: PlayerViewModel, item: PlayItem, onBack: () -> Unit) {
    val context = LocalContext.current
    val currentItem by rememberUpdatedState(item)
    val player = remember {
        // Bộ đệm sâu hơn mặc định: bắt đầu sau 1,5s dữ liệu, đứng hình thì đệm đủ 8s mới chạy lại,
        // giữ 30s đã xem phía sau để tua lùi không phải tải lại.
        // Đệm tối đa 120s nhưng chặn ở 128 MB RAM để phim bitrate cao không bị tràn bộ nhớ.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(50_000, 120_000, 1_500, 8_000)
            .setTargetBufferBytes(128 * 1024 * 1024)
            .setBackBuffer(30_000, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(PlayerHttp.playerDataSourceFactory(context)))
            .setLoadControl(loadControl)
            // Đang phát thì giữ Wi-Fi hiệu năng cao + CPU không ngủ (hết phát tự nhả), đỡ chập chờn do tiết kiệm pin.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { applyQuality(it, Store.maxHeight) }
    }

    // Tải trước song song các đoạn phía trước vào cache (bật/tắt trong Cài đặt > Nâng cao).
    val prefetcher = remember { SegmentPrefetcher(context) }
    DisposableEffect(prefetcher) { onDispose { prefetcher.release() } }
    // Đã READY (phát được) ít nhất một lần chưa. Chưa thì đang ở giai đoạn khởi động.
    var startedOnce by remember { mutableStateOf(false) }
    val startAt = remember { SystemClock.elapsedRealtime() }
    LaunchedEffect(player, prefetcher) {
        while (true) {
            // VSMOV: canh đoạn kẹt + tăng luồng thích ứng; KKPhim giữ như cũ.
            prefetcher.aggressive = currentItem.source == "VS"
            // Khởi động VSMOV: nhường băng thông cho đoạn đầu của player (tối đa START_PREFETCH_LIMIT_MS).
            prefetcher.startupLimited = currentItem.source == "VS" && !startedOnce &&
                SystemClock.elapsedRealtime() - startAt < START_PREFETCH_LIMIT_MS
            prefetcher.tick(player)
            delay(500)
        }
    }

    // Cửa sổ nổi (PiP): bấm Home khi đang phát thì phim thu nhỏ; trong cửa sổ nhỏ chỉ còn hình và phụ đề.
    val pipHost = context.findActivity() as? ComponentActivity
    var inPip by remember { mutableStateOf(pipHost?.isInPictureInPictureMode == true) }
    DisposableEffect(pipHost, player) {
        val host = pipHost
        if (host == null || !host.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            return@DisposableEffect onDispose { }
        }
        fun params(autoEnter: Boolean): PictureInPictureParams {
            val v = player.videoSize
            val ratio = if (v.width > 0 && v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else 16f / 9f
            val b = PictureInPictureParams.Builder()
                // Android chỉ nhận tỉ lệ trong khoảng 1:2,39 đến 2,39:1.
                .setAspectRatio(Rational((ratio.coerceIn(0.42f, 2.39f) * 1000).toInt(), 1000))
            if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(autoEnter)
            return b.build()
        }
        fun refresh() { runCatching { host.setPictureInPictureParams(params(player.isPlaying)) } }
        val playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
            override fun onVideoSizeChanged(videoSize: VideoSize) = refresh()
        }
        // Android 11 trở xuống không tự vào PiP nên phải gọi khi người dùng rời app.
        val leave = Runnable {
            if (Build.VERSION.SDK_INT < 31 && player.isPlaying) runCatching { host.enterPictureInPictureMode(params(false)) }
        }
        val mode = Consumer<PictureInPictureModeChangedInfo> { inPip = it.isInPictureInPictureMode }
        player.addListener(playerListener)
        host.addOnUserLeaveHintListener(leave)
        host.addOnPictureInPictureModeChangedListener(mode)
        refresh()
        onDispose {
            player.removeListener(playerListener)
            host.removeOnUserLeaveHintListener(leave)
            host.removeOnPictureInPictureModeChangedListener(mode)
            // Rời trình phát thì không để các màn khác tự thu thành cửa sổ nổi.
            runCatching { host.setPictureInPictureParams(params(false)) }
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    // Đệm cần để phát lại: 1,5s lúc vào phim / sau tua, 8s sau khi đứng giữa chừng (khớp setBufferDurationsMs).
    var bufTargetMs by remember { mutableLongStateOf(1_500L) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf(Panel.None) }
    var resizeMode by remember { mutableIntStateOf(Store.resizeMode) }
    var subSizePct by remember { mutableIntStateOf(Store.subSizePct) }
    var subColor by remember { mutableIntStateOf(Store.subColor) }
    var subBg by remember { mutableIntStateOf(Store.subBg) }
    var subEdge by remember { mutableIntStateOf(Store.subEdge) }
    var subBottom by remember { mutableIntStateOf(Store.subBottomPct) }
    var subBold by remember { mutableStateOf(Store.subBold) }
    var speed by remember { mutableFloatStateOf(1f) }
    var subOffsetMs by remember { mutableLongStateOf(0L) }
    var softSubs by remember { mutableStateOf<List<SoftCue>>(emptyList()) }
    var useFallback by remember(item.key) { mutableStateOf(false) }
    var maxHeight by remember { mutableIntStateOf(Store.maxHeight) }
    var vsRoute by remember { mutableIntStateOf(Store.vsRoute) }
    val routeNow by rememberUpdatedState(vsRoute)
    var showStats by remember { mutableStateOf(Store.debugStats) }
    var showSpeed by remember { mutableStateOf(false) }
    var speedResumeAfter by remember { mutableStateOf(false) }
    var speedOrigDirect by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf("") }
    var droppedFrames by remember { mutableIntStateOf(0) }
    var stalls by remember { mutableIntStateOf(0) }
    var lastSeekMs by remember { mutableLongStateOf(-1L) }
    var segInfo by remember { mutableStateOf("chưa có") }
    val recentSegs = remember { ArrayDeque<String>() }
    var segErrors by remember { mutableIntStateOf(0) }
    var segCancels by remember { mutableIntStateOf(0) }
    var subView by remember { mutableStateOf<SubtitleView?>(null) }
    var loadedKey by remember { mutableStateOf("") }
    var subSel by remember { mutableStateOf("off") }
    var tapFx by remember { mutableIntStateOf(0) }
    var tapFxKey by remember { mutableIntStateOf(0) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }

    // Gợi ý tua: kéo thanh tua rồi dừng ~0,4s thì báo bộ tải trước tải sẵn vài đoạn tại vị trí đó.
    // Đổi chỗ kéo thì LaunchedEffect khởi động lại (tự debounce); thả tay (dragging = false) thì không gợi ý.
    LaunchedEffect(dragging, dragFrac) {
        if (dragging && duration > 0L) {
            delay(400)
            prefetcher.hintSeek((dragFrac * duration).toLong())
        }
    }

    fun pushSeg(line: String) {
        recentSegs.addLast(line)
        while (recentSegs.size > 5) recentSegs.removeFirst()
    }

    fun save(force: Boolean = false) {
        val it = currentItem
        val d = player.duration
        if (d > 0) {
            Store.savePosition(vm.slug, it.source, it.server, it.ep, player.currentPosition, d)
            vm.saveHistory(player.currentPosition, d, force)
        }
    }

    /** Ghi vị trí ngay khi có lỗi phát (mọi nguồn), lùi 3s để mở lại/thử lại là về đúng chỗ. */
    fun saveErrorPos() {
        val it = currentItem
        val d = player.duration
        if (d > 0) {
            val p = (player.currentPosition - 3000L).coerceAtLeast(0L)
            Store.savePosition(vm.slug, it.source, it.server, it.ep, p, d)
            vm.saveHistory(p, d, true)
        }
    }

    fun seekBy(deltaMs: Long) {
        val d = player.duration
        var target = player.currentPosition + deltaMs
        if (d > 0) target = target.coerceAtMost(d)
        player.seekTo(target.coerceAtLeast(0L))
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
    }

    // Canh "đứng thật": đang chờ đệm mà không có byte mới và đệm không nhích. Còn nhận byte (dù chậm) thì để yên,
    // việc tăng luồng do bộ tải trước lo. Đứng thật thì leo thang (mốc giây là điểm xuất phát, chỉnh theo số liệu thật).
    LaunchedEffect(player, prefetcher) {
        var lastBuf = -1L
        var lastBytes = PlayerHttp.netBytes()
        var lastAbortAt = -ABORT_COOLDOWN_MS
        while (true) {
            delay(500)
            if (player.playbackState != Player.STATE_BUFFERING || !player.playWhenReady) {
                lastBuf = -1L
                continue
            }
            val now = SystemClock.elapsedRealtime()
            val buf = player.bufferedPosition
            val nb = PlayerHttp.netBytes()
            // Nhận byte nhỏ giọt dưới 15% bitrate phim thì không còn là "chạy" (trước chỉ cần trên 16 KB mỗi 0,5s).
            val minMove = if (ENABLE_BITRATE_STALL && currentItem.source == "VS") prefetcher.minMovingBytes() else 16_384L
            val moving = (lastBuf >= 0 && buf > lastBuf) || nb - lastBytes > minMove
            lastBuf = buf
            lastBytes = nb
            if (moving) {
                vm.stallSince = 0L
                vm.stallStep = 0
                continue
            }
            if (vm.stallSince == 0L) vm.stallSince = now
            val stalled = now - vm.stallSince
            val cur = currentItem
            val isVs = cur.source == "VS"
            val starting = !startedOnce
            val tAbort = if (starting) START_STALL_ABORT_MS else STALL_ABORT_MS
            val tRefresh = if (starting) START_STALL_REFRESH_MS else STALL_REFRESH_MS
            val tRoute = if (starting) START_STALL_ROUTE_MS else STALL_ROUTE_MS
            val tFail = if (starting) START_STALL_FAIL_MS else STALL_FAIL_MS
            when {
                vm.stallStep < 1 && stalled >= tAbort -> {
                    vm.stallStep = 1
                    if (now - lastAbortAt >= ABORT_COOLDOWN_MS) {
                        lastAbortAt = now
                        prefetcher.abortAll() // hủy các đoạn đang tải (kể cả đoạn giữ khóa cache) rồi tải lại
                    }
                }
                vm.stallStep < 2 && stalled >= tRefresh -> {
                    vm.stallStep = 2
                    if (now - lastAbortAt >= ABORT_COOLDOWN_MS) {
                        lastAbortAt = now
                        prefetcher.abortAll()
                    }
                    prefetcher.evictPartialNearBuffer(player)
                    if (isVs) {
                        // Mỗi tập tối đa 2 lần dựng lại + lấy link mới / 2 phút; hết phép thì để các bậc sau (đổi đường, báo lỗi) lo.
                        if (vm.allowHardRefresh()) {
                            save(force = true)
                            Toast.makeText(context, "Mạng đứng, đang lấy link mới…", Toast.LENGTH_SHORT).show()
                            vm.hardRefresh()
                        }
                    } else if (player.playbackState != Player.STATE_IDLE) {
                        player.prepare()
                    }
                }
                vm.stallStep < 3 && stalled >= tRoute -> {
                    vm.stallStep = 3
                    if (isVs && cur.m3u8Fallback != null) {
                        // Đổi đường phát (chỉ cho phiên này, không ghi vào Cài đặt): đang proxy thì sang trực tiếp, và ngược lại.
                        val proxyNow = vsRoute == 2 || useFallback
                        if (proxyNow) {
                            useFallback = false
                            vsRoute = 1
                        } else {
                            vsRoute = 2
                        }
                        Toast.makeText(context, "Mạng đứng, đổi đường phát…", Toast.LENGTH_SHORT).show()
                    }
                }
                vm.stallStep < 4 && stalled >= tFail -> {
                    vm.stallStep = 4
                    val line = "Đứng ${stalled / 1000}s không nhận được dữ liệu. ${prefetcher.status().replace('\n', ' ')}"
                    android.util.Log.w("KTStall", line)
                    vm.onPlaybackError("Video không tải được. $line", player.currentPosition)
                }
            }
        }
    }

    DisposableEffect(player) {
        // Tự thử lại tại chỗ khi ExoPlayer báo lỗi (tối đa 3 lần), rồi mới hiện màn hình lỗi.
        val retryHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var playRetries = 0
        var startupRetries = 0
        var retryBasePos = -1L
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying = isPlayingNow
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0L)
                    startedOnce = true
                    startupRetries = 0
                }
                if (playbackState == Player.STATE_ENDED) {
                    val d = player.duration
                    val it = currentItem
                    if (d > 0) Store.savePosition(vm.slug, it.source, it.server, it.ep, d, d)
                    if (!vm.next()) Toast.makeText(context, "Đã hết tập", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                // Bỏ vị trí/kích thước riêng ghi trong file sub (hay đặt sát đáy) để mức "Cách đáy"
                // do người xem chọn luôn có tác dụng.
                val cues = cueGroup.cues.map { c ->
                    if (c.bitmap != null) c else c.buildUpon()
                        .setLine(Cue.DIMEN_UNSET, Cue.TYPE_UNSET)
                        .setLineAnchor(Cue.TYPE_UNSET)
                        .setPosition(Cue.DIMEN_UNSET)
                        .setPositionAnchor(Cue.TYPE_UNSET)
                        .setSize(Cue.DIMEN_UNSET)
                        .build()
                }
                subView?.setCues(cues)
            }

            override fun onPlayerError(error: PlaybackException) {
                val cur = currentItem
                val http = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                android.util.Log.w("KTErr", "onPlayerError ${error.errorCodeName}", error)
                if (vm.firstErr == null) {
                    // Ghi lại lần lỗi đầu tiên để chẩn đoán (không kèm token trong URL).
                    val u = player.currentMediaItem?.localConfiguration?.uri
                    val bufS = ((player.bufferedPosition - player.currentPosition) / 1000.0).coerceAtLeast(0.0)
                    vm.firstErr = "${error.errorCodeName}" + (if (http != null) " · HTTP $http" else "") +
                        " · sau ${(SystemClock.elapsedRealtime() - startAt) / 1000}s" +
                        " · " + (if (startedOnce) "đang phát" else "lúc khởi động") +
                        " · đệm ${bufS.toInt()}s · pos ${player.currentPosition / 1000}s" +
                        " · ${u?.host ?: "?"}${u?.path?.take(40) ?: ""}" +
                        (error.cause?.let { " · " + errBrief(it).take(80) } ?: "")
                    android.util.Log.w("KTFirstErr", vm.firstErr ?: "")
                }
                // Lỗi nội bộ (IllegalStateException khi tải đoạn) kéo dài qua cả việc dựng lại player nghĩa là thứ dùng chung
                // (cache đĩa, Cronet) đang hỏng. Lần 1: đóng cache rồi dựng lại player; lần 2: thêm bỏ Cronet dùng OkHttp;
                // từ lần 3 trong 3 phút thì để thang cũ bên dưới xử lý.
                if (ENABLE_ISE_RECOVERY && hasIllegalState(error)) {
                    val step = vm.iseStep()
                    if (step > 0) {
                        saveErrorPos()
                        Toast.makeText(
                            context,
                            "Lỗi nội bộ, đang làm mới bộ nhớ đệm và dựng lại player…",
                            Toast.LENGTH_SHORT
                        ).show()
                        try { player.stop() } catch (e: Exception) { }
                        prefetcher.resetCache {
                            retryHandler.post { vm.hardRefresh() }
                        }
                        return
                    }
                }
                // Lô 1B: VSMOV báo IO_UNSPECIFIED (không mã HTTP) hoặc 403 thường là link đã lưu bị cũ:
                // lấy link mới MỘT lần rồi phát tiếp từ vị trí cũ; vẫn lỗi thì xử lý như bên dưới.
                if (cur.source == "VS" &&
                    (http == 403 || (http == null && error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED))
                ) {
                    // Lúc khởi động mà lỗi không có mã HTTP (thường là hết thời gian chờ do mạng/CDN chậm): link vẫn tốt,
                    // thử lại cùng link vài lần thay vì lấy link mới và dựng lại từ đầu.
                    if (http == null && !startedOnce && startupRetries < 2) {
                        startupRetries++
                        Toast.makeText(context, "Mạng chậm, đang thử lại $startupRetries/2…", Toast.LENGTH_SHORT).show()
                        retryHandler.postDelayed({
                            try {
                                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                            } catch (e: Exception) {
                            }
                        }, startupRetries * 1500L)
                        return
                    }
                    save(force = true)
                    if (vm.refreshLinkOnce()) {
                        Toast.makeText(context, "Link VSMOV có thể đã cũ, đang lấy link mới…", Toast.LENGTH_SHORT).show()
                        return
                    }
                }
                // Phát thẳng từ VSMOV lỗi (chặn Referer, hết hạn link...) thì lùi về link qua Worker, giữ nguyên vị trí.
                if (routeNow == 0 && !useFallback && cur.m3u8Fallback != null) {
                    useFallback = true
                    return
                }
                val detail = error.errorCodeName + (if (http != null) " · HTTP $http" else "") +
                    (error.cause?.let { " · " + errBrief(it).take(90) } ?: "")
                // Link hết hạn hoặc bị chặn (4xx, trừ 408 và 429): thử lại cùng link vô ích, báo lỗi ngay để bấm "Thử lại" lấy link mới.
                val retryable = http == null || http >= 500 || http == 408 || http == 429
                // Đã phát được thêm một đoạn dài kể từ lần thử lại trước (hoặc đã tua) thì tính là lỗi mới.
                if (retryBasePos >= 0 && Math.abs(player.currentPosition - retryBasePos) > 15_000L) playRetries = 0
                if (retryable && playRetries < 3) {
                    playRetries++
                    retryBasePos = player.currentPosition
                    saveErrorPos()
                    if (playRetries >= 3) {
                        // Đã thử lại 2 lần mà vẫn lỗi: nghi cache của tập này bị hỏng. Xóa sạch cache của tập
                        // (kèm trạng thái bộ tải trước), rồi thử lần cuối từ vị trí cũ lùi 3s.
                        Toast.makeText(context, "Lỗi phát ($detail), đang xóa bộ nhớ đệm tập này rồi thử lần cuối…", Toast.LENGTH_SHORT).show()
                        val back = (player.currentPosition - 3000L).coerceAtLeast(0L)
                        prefetcher.wipeEpisode(prefetcher.currentEpisodeKeys(player)) {
                            retryHandler.post {
                                try {
                                    player.seekTo(back)
                                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                                } catch (e: Exception) {
                                }
                            }
                        }
                        return
                    }
                    Toast.makeText(context, "Lỗi phát ($detail), đang thử lại $playRetries/3…", Toast.LENGTH_SHORT).show()
                    retryHandler.postDelayed({
                        try {
                            if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        } catch (e: Exception) {
                        }
                    }, playRetries * 1000L)
                    return
                }
                saveErrorPos()
                // Bấm "Thử lại" sẽ xóa sạch cache các đoạn này trước khi phát lại.
                vm.errorKeys = prefetcher.currentEpisodeKeys(player)
                vm.onPlaybackError("Không phát được video ($detail).", player.currentPosition)
            }
        }
        player.addListener(l)
        onDispose {
            retryHandler.removeCallbacksAndMessages(null)
            save(force = true)
            player.removeListener(l)
            player.release()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        save(force = true)
    }
    // Dừng ở ON_STOP chứ không ở ON_PAUSE: vào cửa sổ nổi chỉ pause activity, còn đóng cửa sổ hay tắt màn hình mới stop.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        save(force = true)
        player.pause()
    }

    // Nạp tập mới (kèm phụ đề rời nếu có). Đổi độ lệch phụ đề thì nạp lại tại đúng vị trí đang xem.
    LaunchedEffect(item.key, useFallback, vsRoute) {
        val reload = loadedKey == item.key
        val resumeAt = if (reload) player.currentPosition.coerceAtLeast(0L) else item.startMs
        val keepPlaying = if (reload) player.playWhenReady else true
        // Đường phát VSMOV theo cài đặt: 2 = luôn qua proxy (Worker), còn lại = gốc (0 tự lùi về proxy khi lỗi).
        val viaProxy = item.source == "VS" && (vsRoute == 2 || useFallback)
        val url = if (viaProxy) item.m3u8Fallback ?: item.m3u8 else item.m3u8
        PlayerHttp.vsDirect = item.source == "VS" && !viaProxy && item.m3u8Fallback != null
        // Phụ đề rời không đưa vào MediaItem (xem SoftSubs) nên việc bắt đầu phát không phải chờ file sub.
        val mi = MediaItem.Builder()
            .setUri(url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        if (!reload) {
            val saved = Store.subLang
            // Có sub admin upload thì ưu tiên làm mặc định (trừ khi người xem đã tắt hoặc tự chọn sub khác).
            val sel = when {
                item.subs.isEmpty() -> "off"
                saved == "off" -> "off"
                item.subs.any { it.code == saved } -> saved
                item.hasAdminSub -> item.subs.first().code
                saved.isEmpty() -> if (item.subs.any { it.code == "vie" }) "vie" else "off"
                else -> "off"
            }
            subSel = sel
        }
        applySub(player, subSel)
        player.setMediaItem(mi, resumeAt)
        player.prepare()
        player.playWhenReady = keepPlaying
        if (!reload) {
            position = item.startMs
            duration = 0L
            controls = true
        }
        loadedKey = item.key
    }

    // Tải và phân tích phụ đề đang chọn (chạy nền, không chặn việc phát hình).
    LaunchedEffect(item.key, subSel) {
        softSubs = emptyList()
        val track = item.subs.firstOrNull { it.code == subSel } ?: return@LaunchedEffect
        softSubs = SoftSubs.load(track.url)
    }

    // Hiển thị phụ đề theo vị trí phát; độ lệch thời gian áp dụng ngay, không phải nạp lại video.
    LaunchedEffect(softSubs, subOffsetMs) {
        var last: String? = null
        subView?.setCues(emptyList())
        while (true) {
            val txt = SoftSubs.textAt(softSubs, player.currentPosition - subOffsetMs)
            if (txt != last) {
                last = txt
                subView?.setCues(if (txt == null) emptyList() else listOf(Cue.Builder().setText(txt).build()))
            }
            delay(150)
        }
    }

    // Số liệu kỹ thuật để đo lag: rơi khung, số lần đứng hình, thời gian tua.
    DisposableEffect(player) {
        var seekAt = 0L
        var playedOnce = false
        val listener = object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, dropped: Int, elapsedMs: Long) {
                droppedFrames += dropped
            }

            // Đo thật tốc độ tải từng đoạn video: cho biết server chậm hay luồng quá nặng so với mạng.
            override fun onLoadCompleted(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData
            ) {
                if (mediaLoadData.dataType != C.DATA_TYPE_MEDIA || loadEventInfo.loadDurationMs <= 0) return
                val mbps = loadEventInfo.bytesLoaded * 8.0 / 1_000_000 / (loadEventInfo.loadDurationMs / 1000.0)
                val segSec = (mediaLoadData.mediaEndTimeMs - mediaLoadData.mediaStartTimeMs) / 1000.0
                segInfo = String.format(java.util.Locale.US, "%d KB / %d ms = %.1f Mbps (đoạn %.0fs)",
                    loadEventInfo.bytesLoaded / 1024, loadEventInfo.loadDurationMs, mbps, segSec)
                val ttfb = PlayerHttp.takeTtfb(loadEventInfo.dataSpec.uri.toString())
                pushSeg(String.format(java.util.Locale.US, "@%ds chờ %s · tổng %d ms · %d KB · %.1f Mbps",
                    mediaLoadData.mediaStartTimeMs / 1000, if (ttfb >= 0) "$ttfb ms" else if (Store.prefetch) "cache" else "?",
                    loadEventInfo.loadDurationMs, loadEventInfo.bytesLoaded / 1024, mbps))
            }

            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                error: java.io.IOException,
                wasCanceled: Boolean
            ) {
                if (mediaLoadData.dataType != C.DATA_TYPE_MEDIA) return
                segErrors++
                // Ghi cả nguyên nhân gốc (lỗi nội bộ của media3 chỉ có chữ "Unexpected IllegalStateException", không nói từ đâu ra).
                android.util.Log.w("KTLoadErr", "load @${mediaLoadData.mediaStartTimeMs / 1000}s", error)
                pushSeg("LỖI @${mediaLoadData.mediaStartTimeMs / 1000}s sau ${loadEventInfo.loadDurationMs} ms: ${error.message ?: error.javaClass.simpleName} ⇐ ${errBrief(error)}")
            }

            override fun onLoadCanceled(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: androidx.media3.exoplayer.source.LoadEventInfo,
                mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData
            ) {
                if (mediaLoadData.dataType != C.DATA_TYPE_MEDIA) return
                segCancels++
                pushSeg("HỦY @${mediaLoadData.mediaStartTimeMs / 1000}s sau ${loadEventInfo.loadDurationMs} ms (${loadEventInfo.bytesLoaded / 1024} KB)")
            }

            override fun onPositionDiscontinuity(
                eventTime: AnalyticsListener.EventTime,
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) seekAt = SystemClock.elapsedRealtime()
            }

            override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
                if (state == Player.STATE_BUFFERING) bufTargetMs = if (playedOnce && seekAt == 0L) 8_000L else 1_500L
                if (state == Player.STATE_READY) {
                    if (seekAt > 0L) {
                        lastSeekMs = SystemClock.elapsedRealtime() - seekAt
                        seekAt = 0L
                    }
                    playedOnce = true
                } else if (state == Player.STATE_BUFFERING && playedOnce && seekAt == 0L) {
                    stalls++
                    // Phát thẳng VSMOV mà đứng hình từ 3 lần thì tự lùi về đường qua Worker, giữ nguyên vị trí.
                    if (routeNow == 0 && stalls >= 3 && !useFallback && currentItem.m3u8Fallback != null) useFallback = true
                }
            }
        }
        player.addAnalyticsListener(listener)
        onDispose { player.removeAnalyticsListener(listener) }
    }

    // Làm mới bảng thông tin kỹ thuật mỗi giây (chỉ chạy khi bật).
    LaunchedEffect(showStats) {
        while (showStats) {
            val uri = player.currentMediaItem?.localConfiguration?.uri
            val route = when {
                currentItem.source == "SV" -> "KTuongFX (CDN riêng)"
                currentItem.source != "VS" -> "KKPhim (trực tiếp)"
                uri?.path?.contains("/hlsproxy/") == true -> "VSMOV qua Worker"
                else -> "VSMOV trực tiếp"
            }
            val f = player.videoFormat
            val mbps = DefaultBandwidthMeter.getSingletonInstance(context).bitrateEstimate / 1_000_000.0
            val bufS = ((player.bufferedPosition - player.currentPosition) / 1000.0).coerceAtLeast(0.0)
            stats = buildString {
                append("Nguồn: ").append(route).append(if (PlayerHttp.usingCronet) " · Cronet" else " · OkHttp").append('\n')
                append("Máy chủ: ").append(uri?.host ?: "?").append('\n')
                if (f != null && f.height > 0) {
                    append("Hình: ").append(f.width).append('x').append(f.height)
                    if (f.bitrate > 0) append(" · ").append(f.bitrate / 1000).append(" kbps")
                    append('\n')
                }
                append("Mạng ước tính: ").append(String.format(java.util.Locale.US, "%.1f", mbps)).append(" Mbps\n")
                append("Đã đệm: ").append(String.format(java.util.Locale.US, "%.0f", bufS)).append(" giây\n")
                append("Đứng hình: ").append(stalls).append(" lần · Rơi khung: ").append(droppedFrames).append('\n')
                append("Đoạn gần nhất: ").append(segInfo).append('\n')
                append("Lỗi tải: ").append(segErrors).append(" · Hủy: ").append(segCancels).append('\n')
                append(prefetcher.status()).append('\n')
                append(PlayerHttp.pipeStatus()).append('\n')
                if (recentSegs.isNotEmpty()) {
                    append("5 đoạn gần nhất:\n")
                    recentSegs.forEach { append(it).append('\n') }
                }
                append("Tua gần nhất: ").append(if (lastSeekMs >= 0) "$lastSeekMs ms" else "chưa có")
                vm.firstErr?.let { append("\nLỗi đầu tiên: ").append(it) }
            }
            delay(1000)
        }
    }

    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }

    // Cập nhật vị trí + lưu định kỳ.
    LaunchedEffect(player) {
        var tick = 0
        while (true) {
            delay(500)
            position = player.currentPosition.coerceAtLeast(0L)
            val d = player.duration
            if (d > 0) duration = d
            if (d > 0 && position > d * 0.7) vm.prefetchNext()
            if (player.isPlaying) vm.markHealthy()
            tick++
            if (tick % 10 == 0 && player.isPlaying) save()
        }
    }

    // Tự ẩn điều khiển.
    LaunchedEffect(controls, isPlaying, interaction, panel) {
        if (controls && isPlaying && panel == Panel.None) {
            delay(3500)
            controls = false
        }
    }
    LaunchedEffect(tapFxKey) {
        delay(500)
        tapFx = 0
    }

    BackHandler(enabled = panel != Panel.None) { panel = Panel.None }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                val exo = player
                (LayoutInflater.from(ctx).inflate(R.layout.player_texture, null) as PlayerView).apply {
                    this.player = exo
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { pv ->
                pv.resizeMode = when (resizeMode) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                // Phụ đề vẽ ở lớp riêng bên dưới (không bị phóng to/cắt cùng video).
                pv.subtitleView?.visibility = android.view.View.GONE
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = if (inPip) 1f else scale
                    scaleY = if (inPip) 1f else scale
                    translationX = if (inPip) 0f else offset.x
                    translationY = if (inPip) 0f else offset.y
                }
        )

        if (showSpeed && !inPip) {
            SpeedTestDialog(
                context = context,
                item = item,
                origVsDirect = speedOrigDirect,
                onDismiss = {
                    showSpeed = false
                    PlayerHttp.vsDirect = speedOrigDirect
                    if (speedResumeAfter) player.play()
                }
            )
        }

        if (showStats && stats.isNotEmpty() && !inPip) {
            Text(
                stats,
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 64.dp, start = 16.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        // Lớp phụ đề riêng, phủ toàn màn hình: luôn nằm trong khung nhìn dù video đang "Lấp đầy"/phóng to.
        AndroidView(
            factory = { ctx -> SubtitleView(ctx).also { subView = it } },
            update = { sv ->
                sv.setApplyEmbeddedStyles(false)
                sv.setApplyEmbeddedFontSizes(false)
                sv.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * (subSizePct / 100f))
                sv.setBottomPaddingFraction(subBottom / 100f)
                sv.setStyle(subStyle(subColor, subBg, subEdge, subBold))
            },
            modifier = Modifier.fillMaxSize()
        )

        // Lớp cử chỉ: chụm 2 ngón để phóng to, chạm đúp trái/phải tua 10 giây, chạm để ẩn/hiện điều khiển.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f || scale > 1f) {
                            val ns = (scale * zoom).coerceIn(1f, 4f)
                            scale = ns
                            offset = if (ns > 1f) {
                                val mx = size.width * (ns - 1f) / 2f
                                val my = size.height * (ns - 1f) / 2f
                                Offset((offset.x + pan.x).coerceIn(-mx, mx), (offset.y + pan.y).coerceIn(-my, my))
                            } else Offset.Zero
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            controls = !controls
                            interaction++
                        },
                        onDoubleTap = { o ->
                            val w = size.width
                            when {
                                o.x < w * 0.4f -> { seekBy(-10_000); tapFx = -1; tapFxKey++ }
                                o.x > w * 0.6f -> { seekBy(10_000); tapFx = 1; tapFxKey++ }
                                else -> togglePlay()
                            }
                            interaction++
                        }
                    )
                }
        )

        // Hiệu ứng chạm đúp.
        if (tapFx != 0 && !inPip) {
            val left = tapFx < 0
            Box(
                Modifier
                    .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(220.dp)
                    .background(
                        Color(0x33FFFFFF),
                        if (left) RoundedCornerShape(topEnd = 200.dp, bottomEnd = 200.dp)
                        else RoundedCornerShape(topStart = 200.dp, bottomStart = 200.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (left) "◀ ◀ ◀" else "▶ ▶ ▶", color = Color.White, fontSize = 22.sp)
                    Text("10 giây", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Ở 20 giây cuối của tập: nút "Tập tiếp theo" kiểu Netflix.
        val remaining = duration - position
        if (vm.hasNext && duration > 0 && remaining in 1L..20_000L && panel == Panel.None && !inPip) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = 92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xF2FECF59))
                    .clickable { vm.next() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = TextOnGold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tập tiếp theo · ${remaining / 1000}s", color = TextOnGold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Nhắc xem tiếp: lần trước tập này lỗi nặng nên đang phát lại từ đầu; bấm để nhảy tới chỗ đang xem dở.
        var hintMs by remember(item.key) { mutableLongStateOf(item.resumeHintMs) }
        LaunchedEffect(item.key) {
            if (hintMs > 0L) {
                delay(15_000)
                hintMs = 0L
            }
        }
        if (hintMs > 0L && panel == Panel.None && !inPip) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 28.dp, bottom = 92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xF2FECF59))
                    .clickable {
                        player.seekTo(hintMs)
                        hintMs = 0L
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = TextOnGold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Lần trước bạn xem tới ${fmt(hintMs)} · Xem tiếp", color = TextOnGold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // ---- Điều khiển ----
        AnimatedVisibility(visible = controls && !inPip, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color(0xB3000000),
                            0.3f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1f to Color(0xCC000000)
                        )
                    )
                )

                // Thanh trên
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RoundBtn(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(vm.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(vm.currentEpisodeLabel(), color = Color(0xFFD0D0D8), fontSize = 12.5.sp, maxLines = 1)
                    }
                    SourceChip(vm) { panel = Panel.Source }
                    RoundBtn({ panel = Panel.Subs }) {
                        Icon(
                            painterResource(R.drawable.ic_subtitles), "Phụ đề",
                            tint = if (item.subs.isNotEmpty() && subSel != "off") AppGold else Color.White
                        )
                    }
                    RoundBtn({ panel = Panel.Audio }) { Icon(painterResource(R.drawable.ic_audio_wave), "Âm thanh", tint = Color.White) }
                    RoundBtn({ panel = Panel.Settings }) { Icon(Icons.Filled.Settings, "Cài đặt", tint = Color.White) }
                }

                // Giữa: tua 10s, phát/dừng
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(40.dp)
                ) {
                    Box(
                        Modifier.clip(CircleShape).clickable { seekBy(-10_000); interaction++ },
                        contentAlignment = Alignment.Center
                    ) { Skip10Icon(forward = false) }
                    Box(
                        Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0x73000000))
                            .border(2.dp, Color.White, CircleShape)
                            .clickable { togglePlay(); interaction++ },
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            buffering -> PulseLoader(Modifier.size(30.dp))
                            isPlaying -> PauseIcon()
                            else -> PlayIcon()
                        }
                    }
                    Box(
                        Modifier.clip(CircleShape).clickable { seekBy(10_000); interaction++ },
                        contentAlignment = Alignment.Center
                    ) { Skip10Icon(forward = true) }
                }

                // Dưới: thanh tua + nút
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val frac = if (dragging) dragFrac else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                        Text(fmt(if (dragging) (dragFrac * duration).toLong() else position), color = Color.White, fontSize = 12.sp)
                        Slider(
                            value = frac,
                            onValueChange = {
                                dragging = true
                                dragFrac = it
                                interaction++
                            },
                            onValueChangeFinished = {
                                if (duration > 0) player.seekTo((dragFrac * duration).toLong())
                                dragging = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = AppGold,
                                activeTrackColor = AppGold,
                                inactiveTrackColor = Color(0x47FFFFFF)
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Text("-" + fmt((duration - position).coerceAtLeast(0L)), color = Color.White, fontSize = 12.sp)
                    }
                    val hasNext = vm.servers.getOrNull(vm.serverIdx)?.server_data?.let { vm.epIdx + 1 < it.size } == true
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.clickable { panel = Panel.Episodes }, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.List, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Danh sách tập", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (hasNext) {
                                Row(
                                    Modifier.clickable { vm.next() },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tập tiếp theo", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Text(
                            RESIZE_NAMES[resizeMode.coerceIn(0, 2)] + if (scale > 1.01f) " · ${"%.1f".format(scale)}x" else "",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                resizeMode = (resizeMode + 1) % 3
                                Store.resizeMode = resizeMode
                                scale = 1f
                                offset = Offset.Zero
                            }
                        )
                    }
                }
            }
        }

        // Mèo pixel chạy theo đệm thật; hết chờ là biến mất. Vẽ SAU lớp điều khiển để không bị che
        // (trước đây chỉ hiện khi điều khiển ẩn, mà lúc đang đệm điều khiển không tự ẩn nên mèo không bao giờ lên).
        BufferNotice(
            active = buffering && panel == Panel.None && !inPip,
            player = player,
            targetMs = bufTargetMs,
            modifier = Modifier.align(Alignment.Center)
        )

        // ---- Bảng bên phải ----
        when (if (inPip) Panel.None else panel) {
            Panel.Episodes -> PanelContainer(onClose = { panel = Panel.None }) {
                EpisodesPanel(vm) { panel = Panel.None }
            }
            Panel.Source -> PanelContainer(onClose = { panel = Panel.None }) {
                SourcePanel(vm) { panel = Panel.None }
            }
            Panel.Settings -> PanelContainer(onClose = { panel = Panel.None }) {
                SettingsPanel(
                    vm = vm,
                    item = item,
                    subSel = subSel,
                    subSizePct = subSizePct,
                    subColor = subColor,
                    subBg = subBg,
                    subEdge = subEdge,
                    subBottom = subBottom,
                    subBold = subBold,
                    subOffsetMs = subOffsetMs,
                    speed = speed,
                    resizeMode = resizeMode,
                    maxHeight = maxHeight,
                    showStats = showStats,
                    onMaxHeight = {
                        maxHeight = it
                        Store.maxHeight = it
                        applyQuality(player, it)
                    },
                    onShowStats = { showStats = it; Store.debugStats = it },
                    onSpeedTest = {
                        speedResumeAfter = player.playWhenReady
                        speedOrigDirect = PlayerHttp.vsDirect
                        player.pause()
                        panel = Panel.None
                        showSpeed = true
                    },
                    onCopyLink = { raw ->
                        val cur = player.currentMediaItem?.localConfiguration?.uri?.toString()
                        if (cur.isNullOrBlank()) {
                            Toast.makeText(context, "Chưa có link để sao chép", Toast.LENGTH_SHORT).show()
                        } else {
                            val text = if (raw) PlayerHttp.directUrlOf(cur) ?: cur else cur
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("m3u8", text))
                            Toast.makeText(context, "Đã sao chép link m3u8", Toast.LENGTH_SHORT).show()
                        }
                    },
                    vsRoute = vsRoute,
                    onVsRoute = { vsRoute = it; Store.vsRoute = it; useFallback = false },
                    onSub = {
                        subSel = it
                        Store.subLang = it
                        applySub(player, it)
                    },
                    onSubSize = { subSizePct = it; Store.subSizePct = it },
                    onSubColor = { subColor = it; Store.subColor = it },
                    onSubBg = { subBg = it; Store.subBg = it },
                    onSubEdge = { subEdge = it; Store.subEdge = it },
                    onSubBottom = { subBottom = it; Store.subBottomPct = it },
                    onSubBold = { subBold = it; Store.subBold = it },
                    onSubOffset = { subOffsetMs = it },
                    onSpeed = { speed = it },
                    onResize = {
                        resizeMode = it
                        Store.resizeMode = it
                        scale = 1f
                        offset = Offset.Zero
                    },
                    onClose = { panel = Panel.None }
                )
            }
            Panel.Subs -> PanelContainer(onClose = { panel = Panel.None }) {
                SectionLabel("Phụ đề")
                if (item.subs.isEmpty()) {
                    Text("Tập này không có phụ đề rời.", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                } else {
                    val pick: (String) -> Unit = { subSel = it; Store.subLang = it; applySub(player, it); panel = Panel.None }
                    OptionRow("Tắt", subSel == "off") { pick("off") }
                    item.subs.forEach { sb -> OptionRow(sb.label.ifBlank { sb.code }, subSel == sb.code) { pick(sb.code) } }
                }
                OptionRow("Kiểu phụ đề và chỉnh thời gian", false) { panel = Panel.Settings }
            }
            Panel.Audio -> PanelContainer(onClose = { panel = Panel.None }) {
                AudioPanel(player) { panel = Panel.None }
            }
            Panel.None -> Unit
        }
    }
}

/** Dự phòng khi tập chỉ có link_embed (hoặc m3u8 lỗi): phát trong WebView, không có điều khiển riêng. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbedSurface(vm: PlayerViewModel, item: PlayItem, onBack: () -> Unit) {
    var panel by remember { mutableStateOf(Panel.None) }
    BackHandler(enabled = panel != Panel.None) { panel = Panel.None }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    setBackgroundColor(android.graphics.Color.BLACK)
                    tag = item.key
                    loadUrl(item.embed ?: "about:blank")
                }
            },
            update = { wv ->
                if (wv.tag != item.key) {
                    wv.tag = item.key
                    wv.loadUrl(item.embed ?: "about:blank")
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            Modifier.align(Alignment.TopStart).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoundBtn(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White) }
            SourceChip(vm) { panel = Panel.Source }
            Text(
                "Danh sách tập",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x99000000))
                    .clickable { panel = Panel.Episodes }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        if (panel == Panel.Episodes) {
            PanelContainer(onClose = { panel = Panel.None }) {
                EpisodesPanel(vm) { panel = Panel.None }
            }
        }
        if (panel == Panel.Source) {
            PanelContainer(onClose = { panel = Panel.None }) {
                SourcePanel(vm) { panel = Panel.None }
            }
        }
    }
}

/** Nút nguồn trên thanh trên: "KKPhim · Server 1 ▾". Bấm để mở bảng đổi nguồn/server. */
@Composable
private fun SourceChip(vm: PlayerViewModel, onClick: () -> Unit) {
    if (vm.isCdn) return // Server CDN chỉ có một nguồn và một server
    val src = when (vm.source) { "VS" -> "VSMOV"; "SV" -> "KTuongFX"; else -> "KKPhim" }
    val sv = vm.servers
    val serverName = sv.getOrNull(vm.serverIdx)?.server_name?.takeIf { it.isNotBlank() && sv.size > 1 }
    Text(
        listOfNotNull(src, serverName).joinToString(" · ") + "  ▾",
        color = AppGold,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 190.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x99FECF59), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/** Bảng chọn nguồn phát (KKPhim / VSMOV) và server trong nguồn đó. */
@Composable
private fun SourcePanel(vm: PlayerViewModel, onClose: () -> Unit) {
    // Đổi nguồn thành công (kể cả sau khi tìm VSMOV xong) thì tự đóng bảng.
    val startSource = remember { vm.source }
    LaunchedEffect(vm.source) { if (vm.source != startSource) onClose() }

    if (vm.vsAsk.isNotEmpty()) {
        VsPickDialog(
            candidates = vm.vsAsk,
            onPick = { vm.pickVs(it) },
            onNone = { vm.rejectVs() },
            onDismiss = { vm.dismissAsk() }
        )
    }

    SectionLabel("Nguồn phát")
    if (vm.kkAvailable) {
        OptionRow("KKPhim", vm.source == "KK", "sub nằm trong hình") {
            if (vm.source != "KK") vm.switchSource("KK") else onClose()
        }
    }
    if (vm.provider == "VS") {
        OptionRow("VSMOV", vm.source == "VS", "sub rời") { if (vm.source == "VS") onClose() else vm.switchSource("VS") }
    } else {
        OptionRow(
            "VSMOV",
            vm.source == "VS",
            when {
                vm.vsLoading -> "đang tìm…"
                vm.vsError -> "lỗi mạng, chạm thử lại"
                vm.vsMissing -> "không có"
                vm.vsAvailable -> "sub rời"
                else -> "chạm để tìm"
            }
        ) { if (vm.source == "VS") onClose() else vm.requestVs() }
        if (vm.vsMissing) {
            Text(
                "Chưa có bản VSMOV cho phim này, bạn xem tiếp bằng KKPhim nhé.",
                color = TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
    }

    if (vm.svServers.isNotEmpty()) {
        OptionRow("KTuongFX", vm.source == "SV", if (vm.svHasEpisode) "CDN riêng" else "chưa có tập này") {
            if (vm.source == "SV") onClose() else vm.switchSource("SV")
        }
    }

    val servers = vm.servers
    if (servers.size > 1) {
        SectionLabel("Server")
        servers.forEachIndexed { i, s ->
            OptionRow(s.server_name.ifBlank { "Server ${i + 1}" }, vm.serverIdx == i, "${s.server_data.size} tập") {
                vm.select(i, vm.epIdx.coerceAtMost((s.server_data.size - 1).coerceAtLeast(0)))
                onClose()
            }
        }
    }
    Text(
        "Đổi nguồn hoặc server giữ nguyên tập đang xem. Nếu một server bị lỗi, thử server còn lại.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
}

/** Chọn audio track có trong luồng đang phát. */
@Composable
private fun AudioPanel(player: ExoPlayer, onPicked: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Âm thanh")
        AudioWave(AppGold)
    }
    val groups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    if (groups.isEmpty()) {
        Text("Chưa đọc được audio track.", color = TextMuted, fontSize = 12.sp)
        return
    }
    var n = 0
    groups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            n++
            val f = group.getTrackFormat(i)
            val lang = f.language?.takeIf { it != "und" }?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.forLanguageTag("vi")) }
            val label = f.label?.takeIf { it.isNotBlank() } ?: lang ?: "Track $n"
            val hint = if (f.channelCount > 0) "${f.channelCount} kênh" else null
            OptionRow(label, group.isTrackSelected(i), hint) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                    .build()
                onPicked()
            }
        }
    }
}

@Composable
private fun PanelContainer(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x8C000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(330.dp)
                .fillMaxHeight()
                .background(Color(0xF719132B))
                .pointerInput(Unit) { detectTapGestures { } }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            content = content
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
}

@Composable
private fun OptionRow(label: String, selected: Boolean, hint: String? = null, onClick: () -> Unit) {
    val shape = ticketShape(9.dp, 16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(shape)
            .background(AppCard)
            .then(if (selected) Modifier.border(1.dp, AppGold, shape) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (selected) AppGold else Color.White,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (hint != null) Text(hint, color = TextMuted, fontSize = 11.sp)
        if (selected) Text("  ✓", color = AppGold, fontSize = 13.sp)
    }
}

@Composable
private fun EpisodesPanel(vm: PlayerViewModel, onPicked: () -> Unit) {
    val servers = vm.servers
    SectionLabel("Danh sách tập")
    if (servers.size > 1) {
        servers.forEachIndexed { i, s ->
            OptionRow(s.server_name.ifBlank { "Server ${i + 1}" }, vm.serverIdx == i) {
                vm.select(i, vm.epIdx.coerceAtMost((s.server_data.size - 1).coerceAtLeast(0)))
                onPicked()
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    val eps = servers.getOrNull(vm.serverIdx)?.server_data ?: emptyList()
    eps.forEachIndexed { i, ep ->
        if (vm.source == "SV" && ep.link_m3u8.isBlank()) return@forEachIndexed
        val prog = Store.getProgress(vm.slug, vm.source, vm.serverIdx, i)
        OptionRow(
            label = epTitle(ep.name),
            selected = vm.epIdx == i,
            hint = if (prog > 0.95f) "đã xem" else if (prog > 0f) "${(prog * 100).toInt()}%" else null
        ) {
            vm.select(vm.serverIdx, i)
            onPicked()
        }
    }
}

@Composable
private fun SettingsPanel(
    vm: PlayerViewModel,
    item: PlayItem,
    subSel: String,
    subSizePct: Int,
    subColor: Int,
    subBg: Int,
    subEdge: Int,
    subBottom: Int,
    subBold: Boolean,
    subOffsetMs: Long,
    speed: Float,
    resizeMode: Int,
    maxHeight: Int,
    showStats: Boolean,
    onMaxHeight: (Int) -> Unit,
    onShowStats: (Boolean) -> Unit,
    onCopyLink: (Boolean) -> Unit,
    onSpeedTest: () -> Unit,
    vsRoute: Int,
    onVsRoute: (Int) -> Unit,
    onSub: (String) -> Unit,
    onSubSize: (Int) -> Unit,
    onSubColor: (Int) -> Unit,
    onSubBg: (Int) -> Unit,
    onSubEdge: (Int) -> Unit,
    onSubBottom: (Int) -> Unit,
    onSubBold: (Boolean) -> Unit,
    onSubOffset: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    onResize: (Int) -> Unit,
    onClose: () -> Unit
) {
    // Nguồn/server nằm ở nút "KKPhim ▾" trên thanh trên (dễ thấy hơn); ở đây chỉ nhắc lại nguồn hiện tại.
    SectionLabel("Nguồn phát")
    Text(
        if (vm.isCdn) "Đang phát từ Server (CDN riêng)."
        else "Đang phát từ " + (when (vm.source) { "VS" -> "VSMOV"; "SV" -> "KTuongFX"; else -> "KKPhim" }) + ". Bấm nút nguồn ở thanh trên để đổi nguồn hoặc server.",
        color = TextMuted,
        fontSize = 12.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )

    SectionLabel("Phụ đề")
    if (item.subs.isEmpty()) {
        Text(
            if (vm.isCdn || vm.source != "KK") "Tập này không có phụ đề rời." else "KKPhim là hardsub (sub nằm sẵn trong hình), không có CC. Chọn VSMOV để dùng sub rời.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )
    } else {
        OptionRow("Tắt", subSel == "off") { onSub("off") }
        item.subs.forEach { s ->
            OptionRow(s.label.ifBlank { s.code }, subSel == s.code, if (s.code.startsWith("xa")) "admin" else null) { onSub(s.code) }
        }
    }

    // Kiểu phụ đề luôn hiện (áp dụng cho mọi phụ đề rời: VSMOV hoặc do admin thêm).
    SectionLabel("Kiểu phụ đề")
    SubPreview(subSizePct, subColor, subBg, subEdge, subBold, subBottom)
    SliderRow("Cỡ chữ", "$subSizePct%", subSizePct.toFloat(), 60f..200f, 13) { onSubSize(it.toInt() / 10 * 10) }
    SliderRow("Độ cao (cách đáy)", "$subBottom%", subBottom.toFloat(), 2f..30f, 13) { onSubBottom(it.toInt()) }
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Chữ đậm", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = subBold,
            onCheckedChange = onSubBold,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = TextOnGold,
                checkedTrackColor = AppGold
            )
        )
    }
    run {

        Text("Màu chữ", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SUB_COLORS.forEachIndexed { i, c ->
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .then(if (i == subColor) Modifier.border(2.dp, AppGold, CircleShape) else Modifier.border(1.dp, Color(0x40FFFFFF), CircleShape))
                        .clickable { onSubColor(i) }
                )
            }
        }

        Text("Nền", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        ChipRow(listOf("Không", "Mờ", "Đặc"), subBg, onSubBg)
        Text("Viền chữ", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
        ChipRow(listOf("Không", "Viền", "Bóng"), subEdge, onSubEdge)

        if (item.subs.isNotEmpty()) {
            Text(
                "Lệch thời gian: " + String.format(java.util.Locale.US, "%+.1f", subOffsetMs / 1000.0) + " giây",
                color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OffsetBtn("−0,5s") { onSubOffset(subOffsetMs - 500) }
                OffsetBtn("+0,5s") { onSubOffset(subOffsetMs + 500) }
                OffsetBtn("Đặt lại") { onSubOffset(0L) }
            }
            Text("Sub chậm hơn tiếng thì bấm −, sub sớm hơn thì bấm +.", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }

    SectionLabel("Tốc độ phát")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SPEEDS.forEach { spd ->
            val on = spd == speed
            Text(
                if (spd == 1f) "1x" else "${spd}x".replace(".0x", "x"),
                color = if (on) TextOnGold else Color.White,
                fontSize = 12.sp,
                fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) AppGold else AppCard)
                    .clickable { onSpeed(spd) }
                    .padding(vertical = 8.dp)
            )
        }
    }

    SectionLabel("Chất lượng")
    val qualities = listOf(0, 1080, 720, 480)
    ChipRow(listOf("Tự động", "1080p", "720p", "480p"), qualities.indexOf(maxHeight).coerceAtLeast(0)) { onMaxHeight(qualities[it]) }
    Text(
        "Hạ chất lượng khi mạng yếu hoặc nguồn bị giật. Chỉ có tác dụng với nguồn có nhiều mức chất lượng.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 8.dp)
    )

    if (item.source == "VS") {
        SectionLabel("Đường phát VSMOV")
        ChipRow(listOf("Tự động", "Server gốc", "Proxy"), vsRoute.coerceIn(0, 2)) { onVsRoute(it) }
        Text(
            "Tự động: phát từ server gốc, lỗi hoặc đứng hình nhiều thì tự chuyển sang proxy. " +
                "Server gốc: chỉ phát thẳng, không tự chuyển. Proxy: luôn qua Worker. Đổi là áp dụng ngay, giữ nguyên vị trí.",
            color = TextMuted,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }

    SectionLabel("Tỉ lệ màn hình")
    RESIZE_NAMES.forEachIndexed { i, n -> OptionRow(n, resizeMode == i) { onResize(i) } }
    Text("Chụm hai ngón để phóng to, chạm đúp trái/phải để tua 10 giây.", color = TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp))

    SectionLabel("Nâng cao")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Hiện thông tin kỹ thuật", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = showStats,
            onCheckedChange = onShowStats,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = TextOnGold,
                checkedTrackColor = AppGold
            )
        )
    }
    Text(
        "Hiện nguồn phát (trực tiếp hay qua Worker), độ phân giải, tốc độ mạng và số lần đứng hình để biết vì sao bị lag.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 4.dp)
    )

    var prefetchOn by remember { mutableStateOf(Store.prefetch) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tải trước song song", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = prefetchOn,
            onCheckedChange = { prefetchOn = it; Store.prefetch = it },
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = TextOnGold,
                checkedTrackColor = AppGold
            )
        )
    }
    Text(
        "Tải trước các đoạn phía trước (tối đa 90 giây) bằng 4 luồng song song vào bộ nhớ đệm trên đĩa. " +
            "Tắt để về cách tải tuần tự cũ, dùng để so sánh tốc độ.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 4.dp)
    )

    var pipeOn by remember { mutableStateOf(Store.pipeRotate) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Xoay vòng kết nối", color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        androidx.compose.material3.Switch(
            checked = pipeOn,
            onCheckedChange = { pipeOn = it; Store.pipeRotate = it },
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = TextOnGold,
                checkedTrackColor = AppGold
            )
        )
    }
    Text(
        "Dùng 2 \"ống\" kết nối so le nhau, mỗi ống chỉ sống khoảng 4 phút rồi được thay bằng ống mới, " +
            "để xem lâu không bị chậm dần. Tắt để về một kết nối dùng mãi như cũ, dùng để so sánh.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 4.dp)
    )

    SectionLabel("Đo tốc độ")
    CopyLinkButton("Đo tốc độ ngay trong app") { onSpeedTest() }
    Text(
        "Tạm dừng video và tải thử 1, 2, 4, 8 luồng song song bằng đúng bộ mạng của trình phát. " +
            "Nguồn VSMOV sẽ đo cả server gốc lẫn qua Worker để so sánh.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 6.dp)
    )

    SectionLabel("Link m3u8 (để đo tốc độ)")
    CopyLinkButton("Sao chép link đang phát") { onCopyLink(false) }
    if (item.source == "VS") {
        CopyLinkButton("Sao chép link gốc VSMOV") { onCopyLink(true) }
    }
    Text(
        "Dán vào công cụ đo tốc độ. Link đang phát có thể là link qua Worker (đo được trong trình duyệt); " +
            "link gốc chỉ đo được trong app vì bị chặn CORS. Link có hạn dùng nên đo ngay sau khi sao chép.",
        color = TextMuted,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun CopyLinkButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = TextOnGold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AppGold)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
private fun SubPreview(sizePct: Int, color: Int, bg: Int, edge: Int, bold: Boolean, bottomPct: Int) {
    // Khung xem trước cao 74dp; chữ nằm cách đáy đúng tỉ lệ % đang chọn để thấy ngay độ cao.
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .height(74.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3A3A48), Color(0xFF15151C))))
            .padding(bottom = (74f * bottomPct / 100f).dp, start = 10.dp, end = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Text(
            "Phụ đề xem trước",
            color = Color(SUB_COLORS[color.coerceIn(0, SUB_COLORS.size - 1)]),
            fontSize = (14f * sizePct / 100f).sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            style = androidx.compose.ui.text.TextStyle(
                shadow = when (edge) {
                    1 -> androidx.compose.ui.graphics.Shadow(Color.Black, Offset.Zero, 6f)
                    2 -> androidx.compose.ui.graphics.Shadow(Color.Black, Offset(3f, 3f), 4f)
                    else -> null
                }
            ),
            modifier = Modifier.background(
                when (bg) { 1 -> Color(0x96000000); 2 -> Color(0xEB000000); else -> Color.Transparent }
            ).padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SliderRow(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFC4C4CE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(valueText, color = AppGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = AppGold, activeTrackColor = AppGold, inactiveTrackColor = Color(0x47FFFFFF))
        )
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, n ->
            val on = i == selected
            Text(
                n,
                color = if (on) TextOnGold else Color.White,
                fontSize = 12.5.sp,
                fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) AppGold else AppCard)
                    .clickable { onSelect(i) }
                    .padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun OffsetBtn(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Color.White,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(AppCard).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
