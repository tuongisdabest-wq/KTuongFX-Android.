package com.ktuongfx.app.ui.account

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.Session
import com.ktuongfx.app.data.normCmp
import com.ktuongfx.app.ui.common.PosterCard
import com.ktuongfx.app.ui.common.PulseImage
import com.ktuongfx.app.ui.common.PulseLoader
import com.ktuongfx.app.ui.common.StateMessage
import com.ktuongfx.app.ui.common.pressClickable
import com.ktuongfx.app.ui.theme.VioletAcc
import com.ktuongfx.app.ui.theme.VioletBg
import com.ktuongfx.app.ui.theme.VioletCard
import com.ktuongfx.app.ui.theme.VioletLine
import com.ktuongfx.app.ui.theme.VioletMuted
import com.ktuongfx.app.ui.theme.VioletOn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Danger = Color(0xFFFB7185)
private val BannerBrush = Brush.linearGradient(listOf(Color(0xFF2E1F66), Color(0xFF5B3FC4), Color(0xFF241552)))

@Composable
fun AccountScreen(
    onOpen: (slug: String, provider: String) -> Unit,
    onPlay: (slug: String, source: String, server: Int, ep: Int, provider: String) -> Unit,
    vm: AccountViewModel = viewModel()
) {
    val context = LocalContext.current
    var showForm by remember { mutableStateOf(false) }

    LaunchedEffect(Session.token) { if (Session.loggedIn) vm.refreshAll() }
    LaunchedEffect(Unit) { vm.loadLocal() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.message = null
        }
    }

    Box(Modifier.fillMaxSize().background(VioletBg)) {
        if (!Session.loggedIn && showForm) {
            LoginForm(vm) { showForm = false }
        } else {
            AccountBody(vm, onOpen, onPlay) { register ->
                vm.registerMode = register
                showForm = true
            }
        }
    }
}

@Composable
private fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = VioletCard,
    unfocusedContainerColor = VioletCard,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = VioletAcc,
    focusedLabelColor = VioletAcc,
    unfocusedLabelColor = VioletMuted
)

@Composable
private fun LoginForm(vm: AccountViewModel, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp).padding(bottom = com.ktuongfx.app.ui.common.LocalNavInset.current)) {
        TextButton(onClick = onBack) { Text("‹ Quay lại", color = VioletAcc, fontWeight = FontWeight.SemiBold) }
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            Text(
                if (vm.registerMode) "Tạo tài khoản" else "Đăng nhập",
                color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold
            )
            Text(
                "Đăng nhập để lưu phim yêu thích và đồng bộ lịch sử xem. Không đăng nhập vẫn xem phim bình thường.",
                color = VioletMuted, fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 22.dp)
            )
            TextField(
                value = vm.user,
                onValueChange = { vm.user = it },
                label = { Text("Tên đăng nhập") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            TextField(
                value = vm.pass,
                onValueChange = { vm.pass = it },
                label = { Text("Mật khẩu") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            vm.error?.let { Text(it, color = Danger, fontSize = 12.5.sp, modifier = Modifier.padding(top = 10.dp)) }
            Button(
                onClick = { vm.submit() },
                enabled = !vm.busy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VioletAcc, contentColor = VioletOn),
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(52.dp)
            ) {
                if (vm.busy) PulseLoader(Modifier.size(20.dp), color = VioletOn)
                else Text(if (vm.registerMode) "Đăng ký" else "Đăng nhập", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
            TextButton(onClick = { vm.registerMode = !vm.registerMode }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (vm.registerMode) "Đã có tài khoản? Đăng nhập" else "Chưa có tài khoản? Đăng ký", color = VioletAcc)
            }
        }
    }
}

@Composable
private fun AccountBody(
    vm: AccountViewModel,
    onOpen: (String, String) -> Unit,
    onPlay: (String, String, Int, Int, String) -> Unit,
    onShowForm: (register: Boolean) -> Unit
) {
    val context = LocalContext.current
    val loggedIn = Session.loggedIn
    var editMenu by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    // Cuộn qua banner thì che vạch trạng thái bằng nền tối để chữ không đè lên biểu tượng hệ thống.
    val pastBanner by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

    val rows = remember(vm.history, vm.localHistory, vm.hidden) { vm.rows() }
    val shown = remember(rows, query) {
        val q = normCmp(query)
        if (q.isBlank()) rows else rows.filter { normCmp(it.name).contains(q) }
    }
    val groups = remember(shown) { groupByDay(shown) }
    val inProgress = remember(rows) { rows.filter { it.fromLocal && it.progress in 0.02f..0.95f } }

    fun open(h: HistRow) {
        vm.prepareOpen(h)
        onPlay(h.slug, h.source, h.server, h.ep, h.provider)
    }

    // Xóa một mục: ẩn ngay, hiện "Hoàn tác" vài giây; hết thời gian (hoặc rời màn) thì xóa hẳn.
    fun deleteWithUndo(h: HistRow) {
        vm.hide(h.slug)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            var undo = false
            try {
                undo = snackbar.showSnackbar(
                    message = "Đã xóa “${h.name}”",
                    actionLabel = "Hoàn tác",
                    duration = SnackbarDuration.Short
                ) == SnackbarResult.ActionPerformed
            } finally {
                if (undo) vm.unhide(h.slug) else vm.commitDelete(h.slug)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.uploadAvatar(context, uri)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 28.dp + com.ktuongfx.app.ui.common.LocalNavInset.current)) {
            if (loggedIn) {
                item(key = "profile") {
                    ProfileHeader(busy = vm.busy, onPickPhoto = { picker.launch("image/*") }, onEdit = { editMenu = true })
                }
                item(key = "name") {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Text(Session.shownName, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (Session.username.isNotBlank()) Text("@" + Session.username, color = VioletMuted, fontSize = 14.sp)
                    }
                }
                item(key = "stats") {
                    StatsRow(rows.size, vm.favs.size, inProgress.size)
                }
                if (inProgress.isNotEmpty()) {
                    item(key = "cont-h") { SectionHeader("Tiếp tục xem") }
                    item(key = "cont-r") {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(inProgress.take(10), key = { "c-" + it.slug }) { h ->
                                ContinueCard(h) { open(h) }
                            }
                        }
                    }
                }
                item(key = "fav-h") { SectionHeader("Yêu thích") }
                item(key = "fav-r") {
                    when {
                        vm.listsLoading && vm.favs.isEmpty() -> Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) { PulseLoader(color = VioletAcc) }
                        vm.favs.isEmpty() -> StateMessage(Icons.Filled.Search, "Chưa có phim yêu thích", "Bấm trái tim trong trang phim để lưu lại ở đây.")
                        else -> LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(vm.favs, key = { "f-" + it.movie_slug }) { f ->
                                PosterCard(
                                    title = f.movie_name,
                                    imageUrl = Api.image(f.poster_url),
                                    modifier = Modifier.width(108.dp),
                                    onClick = { onOpen(f.movie_slug, f.source_provider.ifBlank { "KK" }) }
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "guest") { GuestHeader(onShowForm) }
            }

            historyItems(
                title = if (loggedIn) "Lịch sử xem" else "Lịch sử trên máy",
                rows = rows, shown = shown, groups = groups, query = query,
                onQuery = { query = it },
                onClearAll = { confirmClear = true },
                onPlay = { open(it) },
                onDelete = { deleteWithUndo(it) }
            )

            item(key = "settings") {
                Column(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp)
                        .clip(RoundedCornerShape(16.dp)).background(VioletCard)
                        .border(1.dp, VioletLine, RoundedCornerShape(16.dp))
                ) {
                    SettingRow(Icons.Filled.Delete, "Xóa bộ nhớ đệm", danger = false) { vm.clearCache() }
                    if (loggedIn) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(VioletLine))
                        SettingRow(Icons.AutoMirrored.Filled.ExitToApp, "Đăng xuất", danger = true) { vm.logout() }
                    }
                }
                Text("KTuongFx v1.0", color = Color(0xFF6F6F80), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
            }
        }
        if (pastBanner) {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(VioletBg))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Xóa toàn bộ lịch sử xem?") },
            text = { Text("Thao tác này không thể hoàn tác.", color = VioletMuted) },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.deleteAll() }) { Text("Xóa", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Hủy", color = VioletMuted) } },
            containerColor = VioletCard
        )
    }

    if (editMenu) {
        AlertDialog(
            onDismissRequest = { editMenu = false },
            title = { Text("Chỉnh sửa hồ sơ") },
            text = {
                Column {
                    Text(
                        "Đổi tên hiển thị", color = Color.White, fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth().clickable { editMenu = false; editName = true }.padding(vertical = 12.dp)
                    )
                    Text(
                        "Đổi ảnh đại diện", color = Color.White, fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth().clickable { editMenu = false; picker.launch("image/*") }.padding(vertical = 12.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { editMenu = false }) { Text("Đóng", color = VioletMuted) } },
            containerColor = VioletCard
        )
    }

    if (editName) {
        var text by remember { mutableStateOf(Session.displayName) }
        AlertDialog(
            onDismissRequest = { editName = false },
            title = { Text("Đổi tên hiển thị") },
            text = {
                TextField(value = text, onValueChange = { text = it.take(40) }, singleLine = true, colors = fieldColors())
            },
            confirmButton = {
                TextButton(onClick = { vm.saveName(text); editName = false }) { Text("Lưu", color = VioletAcc) }
            },
            dismissButton = { TextButton(onClick = { editName = false }) { Text("Hủy", color = VioletMuted) } },
            containerColor = VioletCard
        )
    }
}

/** Banner tím + ảnh đại diện đè lên mép banner + nút chỉnh sửa. */
@Composable
private fun ProfileHeader(busy: Boolean, onPickPhoto: () -> Unit, onEdit: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(244.dp)) {
        Box(Modifier.fillMaxWidth().height(196.dp).background(BannerBrush)) {
            Text(
                "Tài khoản", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 14.dp)
            )
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, VioletBg)))
            )
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                Modifier.size(100.dp).clip(CircleShape).background(VioletBg).padding(5.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFFEC4899))))
                    .clickable(onClick = onPickPhoto),
                contentAlignment = Alignment.Center
            ) {
                if (Session.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = Session.avatarUrl, contentDescription = "Ảnh đại diện",
                        modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Text(initials(Session.shownName), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (busy) {
                    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) { PulseLoader(color = VioletAcc, size = 26.dp) }
                }
            }
            Row(
                Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(19.dp)).background(VioletCard)
                    .border(1.dp, VioletLine, RoundedCornerShape(19.dp))
                    .pressClickable(onEdit).padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Edit, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Chỉnh sửa", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Màn chưa đăng nhập: banner, lời chào và hai nút. */
@Composable
private fun GuestHeader(onShowForm: (Boolean) -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(250.dp).background(BannerBrush)) {
            Text(
                "Tài khoản", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 14.dp)
            )
            Box(
                Modifier.align(Alignment.Center).size(90.dp).clip(CircleShape).background(Color(0x24FFFFFF))
                    .border(1.dp, Color(0x4DFFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(46.dp)) }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, VioletBg)))
            )
        }
        Text("Chào bạn", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            "Đăng nhập để đồng bộ phim yêu thích và lịch sử xem trên mọi máy. Không đăng nhập vẫn xem phim bình thường.",
            color = VioletMuted, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 8.dp)
        )
        Button(
            onClick = { onShowForm(false) },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = VioletAcc, contentColor = VioletOn),
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp).height(52.dp)
        ) { Text("Đăng nhập", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
        Box(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp).height(52.dp)
                .clip(RoundedCornerShape(14.dp)).border(1.5.dp, VioletLine, RoundedCornerShape(14.dp))
                .clickable { onShowForm(true) },
            contentAlignment = Alignment.Center
        ) { Text("Tạo tài khoản", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.5.sp) }
    }
}

@Composable
private fun StatsRow(watched: Int, favs: Int, inProgress: Int) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(VioletLine))
        Row(Modifier.fillMaxWidth().height(66.dp)) {
            StatCell(watched, "Đã xem", Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(VioletLine))
            StatCell(favs, "Yêu thích", Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(VioletLine))
            StatCell(inProgress, "Đang xem dở", Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(VioletLine))
    }
}

@Composable
private fun StatCell(n: Int, label: String, modifier: Modifier) {
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(n.toString(), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = VioletMuted, fontSize = 11.5.sp)
    }
}

@Composable
private fun SectionHeader(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        if (action != null && onAction != null) {
            Text(action, color = VioletAcc, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onAction))
        }
    }
}

/** Thẻ "Tiếp tục xem": ảnh ngang, nút phát giữa ảnh, thanh tiến trình tím. */
@Composable
private fun ContinueCard(h: HistRow, onClick: () -> Unit) {
    Column(Modifier.width(236.dp).pressClickable(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            PulseImage(
                model = Api.image(h.poster), contentDescription = h.name,
                modifier = Modifier.fillMaxSize(), alignment = Alignment.TopCenter
            )
            Box(
                Modifier.align(Alignment.Center).size(38.dp).clip(CircleShape).background(Color(0x8C0A0A0D))
                    .border(1.5.dp, Color(0xD9FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x38FFFFFF))) {
                Box(Modifier.fillMaxWidth(h.progress).height(4.dp).background(VioletAcc))
            }
        }
        Text(h.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp))
        val left = ((h.durMs - h.posMs) / 60_000L).toInt().coerceAtLeast(1)
        Text("${h.epLabel} · còn $left phút", color = VioletMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Mục "Lịch sử": tiêu đề, ô tìm kiếm, danh sách nhóm theo ngày. */
private fun LazyListScope.historyItems(
    title: String,
    rows: List<HistRow>,
    shown: List<HistRow>,
    groups: List<Pair<String, List<HistRow>>>,
    query: String,
    onQuery: (String) -> Unit,
    onClearAll: () -> Unit,
    onPlay: (HistRow) -> Unit,
    onDelete: (HistRow) -> Unit
) {
    item(key = "hist-h") {
        SectionHeader(title, if (rows.isNotEmpty()) "Xóa tất cả" else null, onClearAll)
    }
    if (rows.isEmpty()) {
        item(key = "hist-empty") {
            StateMessage(Icons.Filled.Search, "Chưa có lịch sử xem", "Phim bạn xem sẽ xuất hiện ở đây để xem tiếp.")
        }
        return
    }
    item(key = "hist-search") { HistorySearch(query, onQuery) }
    if (query.isBlank()) {
        item(key = "hist-hint") {
            Text("Vuốt sang trái để xóa một mục.", color = VioletMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, top = 8.dp))
        }
    } else {
        item(key = "hist-count") {
            Text("${shown.size} kết quả cho “$query”", color = VioletMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 22.dp, top = 14.dp))
        }
        if (shown.isEmpty()) {
            item(key = "hist-none") {
                StateMessage(Icons.Filled.Search, "Không tìm thấy", "Thử tìm bằng tên khác.", modifier = Modifier.padding(top = 24.dp))
            }
        }
    }
    groups.forEach { (label, list) ->
        item(key = "g-$label") {
            Text(label, color = VioletMuted, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp))
        }
        items(list, key = { "h-" + it.slug }) { h ->
            HistoryCard(h, onPlay = { onPlay(h) }, onDelete = { onDelete(h) })
        }
    }
}

@Composable
private fun HistorySearch(query: String, onQuery: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(26.dp)
    TextField(
        value = query,
        onValueChange = { onQuery(it.take(60)) },
        placeholder = { Text("Tìm trong lịch sử xem", color = VioletMuted) },
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = VioletMuted) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                Icon(Icons.Filled.Close, "Xóa chữ", tint = Color.White, modifier = Modifier.size(20.dp).clickable { onQuery("") })
            }
        },
        singleLine = true,
        shape = shape,
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).clip(shape)
            .border(1.5.dp, if (focused) VioletAcc else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
    )
}

/** Thẻ lịch sử: ảnh ngang bên trái, tên + tập + thời điểm xem, nút xem tiếp; vuốt sang trái để xóa. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryCard(h: HistRow, onPlay: () -> Unit, onDelete: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else false
        }
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(Color(0xFF7F1D2D)).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Filled.Delete, "Xóa", tint = Color.White)
            }
        }
    ) {
        Row(
            Modifier.fillMaxWidth().background(VioletBg).pressClickable(onPlay).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(118.dp).height(66.dp).clip(RoundedCornerShape(9.dp))) {
                PulseImage(
                    model = Api.image(h.poster), contentDescription = h.name,
                    modifier = Modifier.fillMaxSize(), alignment = Alignment.TopCenter
                )
                if (h.progress > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x38FFFFFF))) {
                        Box(Modifier.fillMaxWidth(h.progress).height(4.dp).background(VioletAcc))
                    }
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(h.name, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val mins = (h.posMs / 60_000L).toInt()
                Text(
                    if (mins > 0) "${h.epLabel} · đã xem tới phút $mins" else h.epLabel,
                    color = Color(0xFFD0CCDC), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
                val whenText = whenLabel(h.at)
                if (whenText.isNotEmpty()) Text(whenText, color = VioletMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(VioletCard),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.PlayArrow, "Xem tiếp", tint = VioletAcc, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun SettingRow(icon: ImageVector, label: String, danger: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(if (danger) Danger.copy(alpha = 0.16f) else Color(0x14FFFFFF)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = if (danger) Danger else Color(0xFFD0D0D8), modifier = Modifier.size(17.dp)) }
        Text(label, color = if (danger) Danger else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 13.dp).weight(1f))
        if (!danger) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFF6F6F80), modifier = Modifier.size(20.dp))
    }
}

private fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}

private fun dayGroup(ms: Long): String {
    if (ms <= 0L) return "Gần đây"
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val day = 86_400_000L
    return when {
        ms >= today -> "Hôm nay"
        ms >= today - day -> "Hôm qua"
        ms >= today - 6 * day -> "Tuần này"
        else -> "Trước đó"
    }
}

/** Nhóm theo ngày, giữ nguyên thứ tự (mới nhất trước) trong từng nhóm. */
private fun groupByDay(list: List<HistRow>): List<Pair<String, List<HistRow>>> {
    val order = listOf("Hôm nay", "Hôm qua", "Tuần này", "Trước đó", "Gần đây")
    val map = list.groupBy { dayGroup(it.at) }
    return order.mapNotNull { k -> map[k]?.let { k to it } }
}

private fun whenLabel(ms: Long): String {
    if (ms <= 0L) return ""
    return when (dayGroup(ms)) {
        "Hôm nay" -> "Hôm nay " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
        "Hôm qua" -> "Hôm qua " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
        else -> SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(ms))
    }
}
