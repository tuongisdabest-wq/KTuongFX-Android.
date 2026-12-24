package com.ktuongfx.app.ui.search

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.ktuongfx.app.ui.common.PulseLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.PersonHit
import com.ktuongfx.app.data.TMDB_IMG_W185
import com.ktuongfx.app.ui.common.PosterCard
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import com.ktuongfx.app.ui.theme.TextSoft

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpen: (slug: String, provider: String) -> Unit,
    onPerson: (Long) -> Unit,
    vm: SearchViewModel = viewModel()
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (vm.query.isBlank()) focus.requestFocus() }

    Column(Modifier.fillMaxSize().background(AppBlack).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { keyboard?.hide(); onBack() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White)
            }
            TextField(
                value = vm.query,
                onValueChange = { vm.onQuery(it) },
                placeholder = { Text("Tìm phim, diễn viên…", color = TextMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = TextMuted) },
                trailingIcon = {
                    if (vm.query.isNotEmpty()) {
                        Icon(Icons.Filled.Close, "Xóa", tint = TextMuted, modifier = Modifier.clip(CircleShape).clickable { vm.clear(); focus.requestFocus() })
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); vm.submit() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = AppCard,
                    unfocusedContainerColor = AppCard,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = AppGold
                ),
                modifier = Modifier.weight(1f).focusRequester(focus)
            )
        }

        when {
            vm.query.trim().length < 2 -> RecentList(vm)
            vm.loading && vm.hits.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                PulseLoader(Modifier.padding(top = 48.dp))
            }
            vm.error != null -> Text(vm.error ?: "", color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp))
            vm.searched && vm.hits.isEmpty() && vm.people.isEmpty() ->
                Text("Không tìm thấy kết quả cho “${vm.query.trim()}”.", color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp))
            else -> Results(vm, onOpen, onPerson)
        }
    }
}

@Composable
private fun RecentList(vm: SearchViewModel) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        if (vm.recents.isEmpty()) {
            item { Text("Gõ tên phim hoặc diễn viên để tìm kiếm.", color = TextMuted, fontSize = 13.sp) }
        } else {
            item {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tìm gần đây", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Xóa tất cả", color = AppGold, fontSize = 12.5.sp, modifier = Modifier.clickable { vm.clearRecents() })
                }
            }
            items(vm.recents, key = { it }) { q ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.submit(q) }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = TextMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(q, color = TextSoft, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.Close, "Xóa", tint = TextMuted, modifier = Modifier.size(18.dp).clickable { vm.removeRecent(q) })
                }
            }
        }
    }
}

@Composable
private fun Results(vm: SearchViewModel, onOpen: (String, String) -> Unit, onPerson: (Long) -> Unit) {
    val list = vm.filtered
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (vm.people.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("Có phải bạn muốn tìm người này?", color = TextMuted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        vm.people.forEach { p -> PersonChip(p) { onPerson(p.id) } }
                    }
                }
            }
        }
        if (vm.genres.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 2.dp)) {
                    item { GenreChip("Tất cả", vm.genre == null) { vm.genre = null } }
                    items(vm.genres, key = { it }) { g -> GenreChip(g, vm.genre == g) { vm.genre = g } }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "${list.size} kết quả từ " + if (vm.fromVs) "VSMOV" else "KKPhim",
                color = TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        items(list, key = { "${it.provider}:${it.movie.slug}" }) { h ->
            PosterCard(
                title = h.movie.name,
                originName = h.movie.origin_name,
                imageUrl = Api.image(h.movie.thumb_url.ifBlank { h.movie.poster_url }),
                episode = h.movie.episode_current,
                bilingual = h.provider == "VS" || h.movie.slug in vm.bilingual,
                onClick = { vm.submit(); onOpen(h.movie.slug, h.provider) }
            )
        }
    }
}

@Composable
private fun PersonChip(p: PersonHit, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(26.dp)).background(AppCard).clickable { onClick() }.padding(5.dp).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = "$TMDB_IMG_W185${p.profile_path}",
            contentDescription = p.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(34.dp).clip(CircleShape)
        )
        Column(Modifier.padding(start = 8.dp)) {
            Text(p.name, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (p.known_for_department == "Directing") "Đạo diễn" else "Diễn viên", color = TextMuted, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun GenreChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) TextOnGold else TextSoft,
        fontSize = 12.5.sp,
        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) AppGold else AppCard)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

