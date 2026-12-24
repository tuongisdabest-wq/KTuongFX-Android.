package com.ktuongfx.app.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.ScheduleItem
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.data.asDouble
import com.ktuongfx.app.ui.common.PulseImage
import com.ktuongfx.app.ui.common.PulseLoader
import com.ktuongfx.app.ui.common.pressClickable
import com.ktuongfx.app.ui.theme.VioletAcc
import com.ktuongfx.app.ui.theme.VioletBg
import com.ktuongfx.app.ui.theme.VioletCard
import com.ktuongfx.app.ui.theme.VioletLine
import com.ktuongfx.app.ui.theme.VioletMuted
import com.ktuongfx.app.ui.theme.VioletOn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class ScheduleViewModel : ViewModel() {
    var selected by mutableIntStateOf(0)
        private set
    val items = mutableStateMapOf<Int, List<ScheduleItem>>()
    private val loadingSet = mutableStateMapOf<Int, Boolean>()
    private val errors = mutableStateMapOf<Int, String>()

    fun isLoading(i: Int) = loadingSet[i] == true
    fun errorOf(i: Int): String? = errors[i]

    init {
        load(0)
    }

    fun select(i: Int) {
        selected = i
        if (!items.containsKey(i)) load(i)
    }

    fun load(i: Int) {
        if (loadingSet[i] == true) return
        loadingSet[i] = true
        errors.remove(i)
        viewModelScope.launch {
            try {
                items[i] = WorkerApi.schedule(i)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors[i] = "Không tải được lịch chiếu."
            }
            loadingSet[i] = false
        }
    }
}

private val Star = Color(0xFFFBBF24)

private fun dowShort(d: LocalDate): String = when (d.dayOfWeek.value) {
    1 -> "T2"
    2 -> "T3"
    3 -> "T4"
    4 -> "T5"
    5 -> "T6"
    6 -> "T7"
    else -> "CN"
}

private fun whenText(offset: Int, d: LocalDate): String = when (offset) {
    0 -> "hôm nay"
    1 -> "ngày mai"
    else -> "ngày %02d/%02d".format(d.dayOfMonth, d.monthValue)
}

@Composable
fun ScheduleScreen(
    onOpen: (slug: String, provider: String) -> Unit,
    vm: ScheduleViewModel = viewModel()
) {
    val today = remember { LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) }
    val sel = vm.selected
    val list = vm.items[sel]
    val listState = rememberLazyListState()
    val pastHero by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

    LaunchedEffect(Unit) { if (!vm.items.containsKey(0)) vm.load(0) }

    // Phim điểm IMDb cao nhất thành banner; còn lại xếp lưới 2 cột.
    val ranked = remember(list) { list?.sortedByDescending { it.imdb_score.asDouble() ?: 0.0 } ?: emptyList() }
    val featured = ranked.firstOrNull()
    val rest = if (ranked.size > 1) ranked.drop(1) else emptyList()
    val selDate = today.plusDays(sel.toLong())

    Box(Modifier.fillMaxSize().background(VioletBg)) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp + com.ktuongfx.app.ui.common.LocalNavInset.current)) {
            item(key = "top") {
                if (featured != null) {
                    Hero(featured, whenText(sel, selDate), onOpen)
                } else {
                    Text(
                        "Lịch chiếu", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 14.dp, bottom = 8.dp)
                    )
                }
            }
            item(key = "days") { DayCapsule(today, sel) { vm.select(it) } }
            when {
                list != null && list.isEmpty() -> item(key = "empty") {
                    Text(
                        "Chưa có phim lên lịch ${whenText(sel, selDate)}.", color = VioletMuted, fontSize = 14.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp)
                    )
                }
                list != null -> {
                    if (rest.isNotEmpty()) {
                        item(key = "head") {
                            Text(
                                "Cũng lên lịch ${whenText(sel, selDate)}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp)
                            )
                        }
                        items(rest.chunked(2)) { pair ->
                            Row(
                                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { Cell(it, Modifier.weight(1f), onOpen) }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                vm.isLoading(sel) -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(top = 56.dp), contentAlignment = Alignment.TopCenter) { PulseLoader(color = VioletAcc) }
                }
                else -> item(key = "error") {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(vm.errorOf(sel) ?: "Không tải được lịch chiếu.", color = VioletMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Button(
                            onClick = { vm.load(sel) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VioletAcc, contentColor = VioletOn),
                            modifier = Modifier.padding(top = 14.dp)
                        ) { Text("Thử lại", fontWeight = FontWeight.ExtraBold) }
                    }
                }
            }
            Unit
        }
        if (pastHero) {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(VioletBg))
        }
    }
}

/** Banner phim nổi bật (điểm IMDb cao nhất trong ngày). */
@Composable
private fun Hero(m: ScheduleItem, whenLabel: String, onOpen: (String, String) -> Unit) {
    val score = m.imdb_score.asDouble()?.takeIf { it > 0.0 }
    Box(Modifier.fillMaxWidth().height(390.dp).pressClickable { onOpen(m.slug.orEmpty(), m.provider ?: "KK") }) {
        PulseImage(
            model = Api.image(m.poster_url), contentDescription = m.name,
            modifier = Modifier.fillMaxSize(), alignment = Alignment.TopCenter
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x99120D1D),
                    0.30f to Color.Transparent,
                    0.60f to Color(0x66120D1D),
                    1f to VioletBg
                )
            )
        )
        Text(
            "Lịch chiếu", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 14.dp)
        )
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                "Nổi bật $whenLabel", color = VioletAcc, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(VioletAcc.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Text(
                m.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp)
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (m.origin_name.isNotBlank()) {
                    Text(
                        m.origin_name, color = Color(0xFFD9D3E8), fontSize = 13.5.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (score != null) {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Filled.Star, null, tint = Star, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(String.format(Locale.US, "%.1f", score), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "Xem chi tiết", color = VioletOn, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(VioletAcc).padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/** Thanh 7 ngày bo tròn; ngày đang chọn tô tím nhạt. */
@Composable
private fun DayCapsule(today: LocalDate, sel: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)
            .clip(shape).background(VioletCard).border(1.dp, VioletLine, shape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (i in 0..6) {
            val d = today.plusDays(i.toLong())
            val on = i == sel
            Column(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(15.dp))
                    .background(if (on) VioletAcc else Color.Transparent)
                    .clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(dowShort(d), color = if (on) VioletOn.copy(alpha = 0.75f) else VioletMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(d.dayOfMonth.toString(), color = if (on) VioletOn else Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun Cell(m: ScheduleItem, modifier: Modifier, onOpen: (String, String) -> Unit) {
    val score = m.imdb_score.asDouble()?.takeIf { it > 0.0 }
    Column(modifier.pressClickable { onOpen(m.slug.orEmpty(), m.provider ?: "KK") }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(13.dp))) {
            PulseImage(
                model = Api.image(m.poster_url), contentDescription = m.name,
                modifier = Modifier.fillMaxSize(), alignment = Alignment.TopCenter
            )
            if (score != null) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(0xB80A0A0D)).padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Star, null, tint = Star, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(String.format(Locale.US, "%.1f", score), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        Text(m.name, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        if (m.origin_name.isNotBlank()) {
            Text(m.origin_name, color = VioletMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
