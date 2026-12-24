package com.ktuongfx.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.ktuongfx.app.data.MaintenanceResponse
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.ui.account.AccountScreen
import com.ktuongfx.app.ui.browse.BrowseScreen
import com.ktuongfx.app.ui.cdn.CdnScreen
import com.ktuongfx.app.ui.detail.DetailScreen
import com.ktuongfx.app.ui.home.HomeScreen
import com.ktuongfx.app.ui.person.PersonScreen
import com.ktuongfx.app.ui.player.PlayerScreen
import com.ktuongfx.app.ui.schedule.ScheduleScreen
import com.ktuongfx.app.ui.search.SearchScreen
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.KTuongTheme
import com.ktuongfx.app.ui.theme.TextDim
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import com.ktuongfx.app.ui.theme.VioletAcc
import com.ktuongfx.app.ui.theme.VioletBg
import com.ktuongfx.app.ui.theme.VioletCard

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { KTuongApp(); CrashReportDialog() }
    }
}

private fun detailRoute(slug: String, provider: String = "KK") = "detail/$slug?p=$provider"

private fun playRoute(slug: String, source: String = "KK", server: Int = 0, ep: Int = 0, provider: String = "KK") =
    "player/$slug/$source/$server/$ep?p=$provider"

/** Phim Server dùng chung màn chi tiết với phim thường. */
private fun cdnRoute(key: String) = detailRoute(Uri.encode("cdn:$key"), "CDN")

/** Phát phim từ Server: slug tạm "cdn:{id video}", PlayerViewModel tự đổi thành key ô phim khi tải xong. */
private fun cdnPlayRoute(videoId: String) = playRoute("cdn:${Uri.encode(videoId)}", "CDN", 0, 0, "CDN")

private fun searchRoute(q: String = "") = "search?q=${Uri.encode(q)}"

private fun browseRoute(type: String = "", genre: String = "", country: String = "") =
    "browse?type=${Uri.encode(type)}&genre=${Uri.encode(genre)}&country=${Uri.encode(country)}"

@Composable
fun KTuongApp() {
    KTuongTheme {
        var maint by remember { mutableStateOf<MaintenanceResponse?>(null) }
        var maintTick by remember { mutableIntStateOf(0) }
        LaunchedEffect(maintTick) { maint = WorkerApi.maintenance() }

        val m = maint
        if (m != null && m.enabled) {
            MaintenanceScreen(m) { maintTick++ }
            return@KTuongTheme
        }

        val nav = rememberNavController()
        // Chuyển màn mượt: màn mới hiện dần và trượt nhẹ vào, quay lại thì trượt nhẹ ra.
        NavHost(
            navController = nav,
            startDestination = "main",
            enterTransition = { fadeIn(tween(280)) + slideInHorizontally(tween(320)) { it / 10 } },
            exitTransition = { fadeOut(tween(200)) },
            popEnterTransition = { fadeIn(tween(280)) },
            popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(300)) { it / 10 } }
        ) {
            composable("main") {
                MainTabs(
                    onOpen = { slug, provider -> nav.navigate(detailRoute(slug, provider)) },
                    onContinue = { e -> nav.navigate(playRoute(e.slug, e.source, e.server, e.ep, e.provider)) },
                    onPlay = { slug, source, server, ep, provider -> nav.navigate(playRoute(slug, source, server, ep, provider)) },
                    onActor = { id -> nav.navigate("person/$id") },
                    onSearch = { nav.navigate(searchRoute()) },
                    onBrowse = { t, g, c -> nav.navigate(browseRoute(t, g, c)) },
                    onCdnOpen = { key -> nav.navigate(cdnRoute(key)) },
                    onCdnPlay = { id -> nav.navigate(cdnPlayRoute(id)) }
                )
            }
            composable(
                "browse?type={type}&genre={genre}&country={country}",
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType; defaultValue = "" },
                    navArgument("genre") { type = NavType.StringType; defaultValue = "" },
                    navArgument("country") { type = NavType.StringType; defaultValue = "" }
                )
            ) {
                BrowseScreen(
                    onBack = { nav.popBackStack() },
                    onOpen = { slug -> nav.navigate(detailRoute(slug, "KK")) }
                )
            }
            composable(
                "detail/{slug}?p={p}",
                arguments = listOf(
                    navArgument("slug") { type = NavType.StringType },
                    navArgument("p") { type = NavType.StringType; defaultValue = "KK" }
                )
            ) {
                DetailScreen(
                    onBack = { nav.popBackStack() },
                    onPlay = { slug, source, server, ep, provider ->
                        val s = if (provider == "CDN") Uri.encode(slug) else slug
                        nav.navigate(playRoute(s, source, server, ep, provider))
                    },
                    onPerson = { id -> nav.navigate("person/$id") },
                    onBrowse = { t, g, c -> nav.navigate(browseRoute(t, g, c)) }
                )
            }
            composable(
                "player/{slug}/{source}/{server}/{ep}?p={p}",
                arguments = listOf(
                    navArgument("slug") { type = NavType.StringType },
                    navArgument("source") { type = NavType.StringType },
                    navArgument("server") { type = NavType.IntType },
                    navArgument("ep") { type = NavType.IntType },
                    navArgument("p") { type = NavType.StringType; defaultValue = "KK" }
                )
            ) {
                PlayerScreen(onBack = { nav.popBackStack() })
            }
            composable(
                "search?q={q}",
                arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" })
            ) {
                SearchScreen(
                    onBack = { nav.popBackStack() },
                    onOpen = { slug, provider -> nav.navigate(detailRoute(slug, provider)) },
                    onPerson = { id -> nav.navigate("person/$id") }
                )
            }
            composable(
                "person/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) {
                PersonScreen(
                    onBack = { nav.popBackStack() },
                    onSearchTitle = { title -> nav.navigate(searchRoute(title)) }
                )
            }
        }
    }
}

@Composable
private fun MaintenanceScreen(m: MaintenanceResponse, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(AppBlack).padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (m.image.isNotBlank()) {
            AsyncImage(
                model = m.image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(200.dp)
            )
            Spacer(Modifier.height(18.dp))
        }
        Text("Đang bảo trì", color = AppGold, fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
        Text(
            m.text.ifBlank { "Hệ thống đang được nâng cấp, vui lòng quay lại sau." },
            color = TextMuted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp)
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = AppGold, contentColor = TextOnGold)) {
            Text("Thử lại")
        }
    }
}

@Composable
private fun MainTabs(
    onOpen: (slug: String, provider: String) -> Unit,
    onContinue: (com.ktuongfx.app.data.Store.HistEntry) -> Unit,
    onPlay: (slug: String, source: String, server: Int, ep: Int, provider: String) -> Unit,
    onActor: (Long) -> Unit,
    onSearch: () -> Unit,
    onBrowse: (type: String, genre: String, country: String) -> Unit,
    onCdnOpen: (key: String) -> Unit,
    onCdnPlay: (videoId: String) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()
    // 0 Trang chủ, 1 Server, 2 Lịch chiếu, 3 Tài khoản
    val tabs = listOf("Trang chủ", "Server", "Lịch chiếu", "Tài khoản")
    Scaffold(
        containerColor = AppBlack,
        bottomBar = {
            // Tab Lịch chiếu và Tài khoản dùng tông tím; Trang chủ và Server giữ đen và vàng.
            val violet = tab >= 2
            NavigationBar(containerColor = if (violet) VioletBg else AppBlack) {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            when (i) {
                                0 -> Icon(Icons.Filled.Home, contentDescription = label)
                                1 -> Icon(painterResource(R.drawable.ic_server_tab), contentDescription = label)
                                2 -> Icon(Icons.Filled.DateRange, contentDescription = label)
                                else -> Icon(Icons.Filled.Person, contentDescription = label)
                            }
                        },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = if (violet) VioletAcc else AppGold,
                            selectedTextColor = if (violet) VioletAcc else AppGold,
                            indicatorColor = if (violet) VioletCard else AppCard,
                            unselectedIconColor = TextDim,
                            unselectedTextColor = TextDim
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(bottom = padding.calculateBottomPadding())) {
            // Giữ vị trí cuộn của từng tab khi chuyển qua lại.
            holder.SaveableStateProvider(tab) {
                when (tab) {
                    0 -> HomeScreen(
                        onMovieClick = { m -> onOpen(m.slug, "KK") },
                        onHeroOpen = { slide -> onOpen(slide.slug, "KK") },
                        onContinue = onContinue,
                        onActorClick = onActor,
                        onSearch = onSearch,
                        onBrowse = onBrowse
                    )
                    1 -> CdnScreen(onOpen = onCdnOpen, onPlay = onCdnPlay)
                    2 -> ScheduleScreen(onOpen = onOpen)
                    else -> AccountScreen(onOpen = onOpen, onPlay = onPlay)
                }
            }
        }
    }
}
