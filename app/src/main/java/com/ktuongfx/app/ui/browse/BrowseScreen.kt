package com.ktuongfx.app.ui.browse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.ui.common.PosterCard
import com.ktuongfx.app.ui.common.PulseLoader
import com.ktuongfx.app.ui.common.SkeletonBox
import com.ktuongfx.app.ui.common.StateMessage
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextSoft

@Composable
fun BrowseScreen(
    onBack: () -> Unit,
    onOpen: (slug: String) -> Unit,
    vm: BrowseViewModel = viewModel()
) {
    var picker by remember { mutableStateOf<Int?>(null) }
    val gridState = rememberLazyGridState()

    // Còn cách cuối danh sách khoảng 2 hàng thì tải trang kế tiếp.
    LaunchedEffect(gridState) {
        snapshotFlow {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last to gridState.layoutInfo.totalItemsCount
        }.collect { (last, total) ->
            if (total > 0 && last >= total - 7) vm.loadMore()
        }
    }

    Column(Modifier.fillMaxSize().background(AppBlack).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", tint = Color.White)
            }
            Text("Khám phá", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }

        // Hàng bộ lọc: bấm chip đã chọn để bỏ lọc, chip trống để mở bảng chọn.
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "bo") { FilterChip("Phim bộ", vm.type == "phim-bo", showClose = vm.type == "phim-bo") { vm.changeType(if (vm.type == "phim-bo") "" else "phim-bo") } }
            item(key = "le") { FilterChip("Phim lẻ", vm.type == "phim-le", showClose = vm.type == "phim-le") { vm.changeType(if (vm.type == "phim-le") "" else "phim-le") } }
            item(key = "genre") {
                if (vm.genre.isNotBlank()) FilterChip(vm.genreName.ifBlank { vm.genre }, true, showClose = true) { vm.setGenre("", "") }
                else FilterChip("Thể loại", false, dropdown = true) { picker = 0 }
            }
            item(key = "country") {
                if (vm.country.isNotBlank()) FilterChip(vm.countryName.ifBlank { vm.country }, true, showClose = true) { vm.setCountry("", "") }
                else FilterChip("Quốc gia", false, dropdown = true) { picker = 1 }
            }
            item(key = "year") {
                var yearMenu by remember { mutableStateOf(false) }
                Box {
                    if (vm.year.isNotBlank()) FilterChip(vm.year, true, showClose = true) { vm.changeYear("") }
                    else FilterChip("Năm", false, dropdown = true) { yearMenu = true }
                    DropdownMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                        val now = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                        for (y in now downTo 1990) {
                            DropdownMenuItem(text = { Text(y.toString()) }, onClick = { vm.changeYear(y.toString()); yearMenu = false })
                        }
                    }
                }
            }
        }

        var sortMenu by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Row(Modifier.clickable { sortMenu = true }, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Sắp xếp: " + (if (vm.sort == "year") "Năm mới nhất" else "Mới cập nhật"),
                        color = TextSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                    Icon(Icons.Filled.ArrowDropDown, null, tint = TextSoft, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    DropdownMenuItem(text = { Text("Mới cập nhật") }, onClick = { vm.changeSort("modified.time"); sortMenu = false })
                    DropdownMenuItem(text = { Text("Năm mới nhất") }, onClick = { vm.changeSort("year"); sortMenu = false })
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.items.isEmpty() && vm.loading -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    userScrollEnabled = false
                ) {
                    items(9) { Column { SkeletonBox(Modifier.fillMaxWidth().aspectRatio(2f / 3f)); SkeletonBox(Modifier.padding(top = 6.dp).fillMaxWidth(0.7f).height(10.dp), RoundedCornerShape(4.dp)) } }
                }
                vm.items.isEmpty() && vm.error != null -> StateMessage(
                    icon = Icons.Filled.Warning,
                    title = "Chưa tải được danh sách",
                    message = vm.error ?: "",
                    actionLabel = "Thử lại",
                    onAction = { vm.reload() },
                    modifier = Modifier.align(Alignment.Center)
                )
                vm.items.isEmpty() -> StateMessage(
                    icon = Icons.Filled.Search,
                    title = "Chưa có phim phù hợp",
                    message = "Thử bỏ bớt một bộ lọc hoặc chọn thể loại, quốc gia, năm khác.",
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(vm.items, key = { it.slug }) { m ->
                        PosterCard(
                            title = m.name,
                            originName = m.origin_name,
                            imageUrl = Api.image(m.thumb_url.ifBlank { m.poster_url }),
                            episode = m.episode_current,
                            subtitle = m.year.takeIf { it.isNotBlank() },
                            onClick = { onOpen(m.slug) }
                        )
                    }
                    if (vm.loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { PulseLoader(Modifier, AppGold, 24.dp) }
                        }
                    } else if (vm.error != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            StateMessage(
                                icon = Icons.Filled.Warning,
                                title = "Không tải thêm được",
                                message = vm.error ?: "",
                                actionLabel = "Thử lại",
                                onAction = { vm.loadMore() }
                            )
                        }
                    }
                }
            }
        }
    }

    picker?.let { tab ->
        FilterPickerDialog(
            initialTab = tab,
            selectedGenre = vm.genre,
            selectedCountry = vm.country,
            onPickGenre = { g -> vm.setGenre(g?.slug.orEmpty(), g?.name.orEmpty()); picker = null },
            onPickCountry = { c -> vm.setCountry(c?.slug.orEmpty(), c?.name.orEmpty()); picker = null },
            onDismiss = { picker = null }
        )
    }
}

@Composable
private fun FilterChip(
    text: String,
    selected: Boolean,
    showClose: Boolean = false,
    dropdown: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) AppGold.copy(alpha = 0.13f) else AppCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (selected) AppGold else Color.Transparent),
        modifier = Modifier.height(32.dp).clickable { onClick() }
    ) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = if (selected) AppGold else Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (dropdown) Icon(Icons.Filled.ArrowDropDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
            if (showClose) Icon(Icons.Filled.Close, "Bỏ lọc", tint = AppGold, modifier = Modifier.padding(start = 4.dp).size(14.dp))
        }
    }
}
