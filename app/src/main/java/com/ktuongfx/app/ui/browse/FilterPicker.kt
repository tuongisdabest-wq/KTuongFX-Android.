package com.ktuongfx.app.ui.browse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ktuongfx.app.data.Catalog
import com.ktuongfx.app.data.NamedSlug
import com.ktuongfx.app.ui.common.SkeletonBox
import com.ktuongfx.app.ui.common.pressClickable
import com.ktuongfx.app.ui.theme.AppBlack
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextSoft

/**
 * Bảng chọn thể loại / quốc gia toàn màn hình (2 tab). Chọn một mục thì gọi callback rồi đóng.
 * Truyền null nghĩa là bỏ chọn ("Tất cả").
 */
@Composable
fun FilterPickerDialog(
    initialTab: Int,
    selectedGenre: String,
    selectedCountry: String,
    onPickGenre: (NamedSlug?) -> Unit,
    onPickCountry: (NamedSlug?) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val genres by produceState<List<NamedSlug>?>(null) { value = Catalog.genres() }
    val countries by produceState<List<NamedSlug>?>(null) { value = Catalog.countries() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = AppBlack, modifier = Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF1D2038), AppBlack), endY = 900f)
                )
            ) {
                Column(Modifier.fillMaxSize().padding(top = 40.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)
                    ) {
                        TabLabel("Thể loại", tab == 0) { tab = 0 }
                        TabLabel("Quốc gia", tab == 1) { tab = 1 }
                    }

                    val list = if (tab == 0) genres else countries
                    if (list == null) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            items(10) { SkeletonBox(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(14.dp)) }
                        }
                    } else {
                        val selected = if (tab == 0) selectedGenre else selectedCountry
                        val pinnedCount = if (tab == 1) list.takeWhile { c -> Catalog.PINNED_COUNTRIES.any { it.equals(c.name, true) } }.size else 0
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                OptionCell(
                                    if (tab == 0) "Tất cả thể loại" else "Tất cả quốc gia",
                                    selected.isBlank()
                                ) { if (tab == 0) onPickGenre(null) else onPickCountry(null) }
                            }
                            if (pinnedCount > 0) {
                                item(span = { GridItemSpan(maxLineSpan) }) { GroupLabel("Phổ biến") }
                                items(list.take(pinnedCount), key = { "p-" + it.slug }) { c ->
                                    OptionCell(c.name, c.slug == selected) { onPickCountry(c) }
                                }
                                item(span = { GridItemSpan(maxLineSpan) }) { GroupLabel("Tất cả quốc gia") }
                                items(list.drop(pinnedCount), key = { it.slug }) { c ->
                                    OptionCell(c.name, c.slug == selected) { onPickCountry(c) }
                                }
                            } else {
                                items(list, key = { it.slug }) { g ->
                                    OptionCell(g.name, g.slug == selected) {
                                        if (tab == 0) onPickGenre(g) else onPickCountry(g)
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Close, "Đóng", tint = Color(0xFF0A0A0D), modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
private fun TabLabel(text: String, active: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable { onClick() }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = if (active) Color.White else TextMuted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Box(
            Modifier
                .padding(top = 4.dp)
                .height(2.5.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(2.dp))
                .background(if (active) AppGold else Color.Transparent)
        )
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(text, color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, top = 8.dp))
}

@Composable
private fun OptionCell(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) AppGold.copy(alpha = 0.12f) else AppCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) AppGold else Color(0xFF262833)),
        modifier = Modifier.fillMaxWidth().height(48.dp).pressClickable(onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text,
                color = if (selected) AppGold else TextSoft,
                fontSize = 14.5.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
