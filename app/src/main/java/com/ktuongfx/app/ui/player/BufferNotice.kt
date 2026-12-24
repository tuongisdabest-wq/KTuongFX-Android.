package com.ktuongfx.app.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Thông báo chờ đệm: mèo pixel chạy dọc thanh liền tới con cá theo đệm thật (đệm hiện có / đệm cần để phát).
 * Hiện sau ~1s chờ (chờ ngắn không nháy), đã hiện thì giữ tối thiểu 0,6s, hết chờ là biến mất.
 * Đệm đứng yên thì mèo nhún tại chỗ (không chạy giả). Chỉ vẽ vài ô vuông ở tầng vẽ nên rất nhẹ.
 */
private class Cell(val x: Int, val y: Int, val color: Color)

private fun parse(rows: Array<String>, pal: Map<Char, Color>): List<Cell> {
    val out = ArrayList<Cell>()
    for (y in rows.indices) for (x in rows[y].indices) {
        val c = pal[rows[y][x]]
        if (c != null) out.add(Cell(x, y, c))
    }
    return out
}

private val CAT_PAL = mapOf(
    '1' to Color(0xFFFECF59), '2' to Color(0xFF3A2808), '3' to Color(0xFF140E04),
    '4' to Color(0xFFFF8CA0), '7' to Color(0xFFD6A028)
)
private val FISH_PAL = mapOf(
    '1' to Color(0xFF78BEF0), '2' to Color(0xFF183050), '3' to Color(0xFF0A0A0E), '7' to Color(0xFF5096D7)
)

private val CAT_RUN = parse(
    arrayOf(
        "0000000000000000000000",
        "0000000000000022002200",
        "0000000000000211221120",
        "0002200000000211111120",
        "0021122222222211111120",
        "0021211111111111113120",
        "0021211171171111111120",
        "0021111171171111111140",
        "0002211111111111111120",
        "0000211111111111111120",
        "0002112222222211222200",
        "0002111120000211112000",
        "0000221120000022112000",
        "0000002200000000220000",
        "0000000000000000000000"
    ), CAT_PAL
)
private val CAT_STAND = parse(
    arrayOf(
        "0000000000000022002200",
        "0000000000000211221120",
        "0002200000000211111120",
        "0021122222222211111120",
        "0021211111111111113120",
        "0021211171171111111120",
        "0021111171171111111140",
        "0002211111111111111120",
        "0000211111111111111120",
        "0000021121122112112200",
        "0000021121122112112000",
        "0000021121122112112000",
        "0000021121122112112000",
        "0000002202200220220000",
        "0000000000000000000000"
    ), CAT_PAL
)
private val FISH = parse(
    arrayOf(
        "000002222200000",
        "000221111122220",
        "002111171111112",
        "021311171111112",
        "211111171111112",
        "021111171111112",
        "002111171111112",
        "000221111122220",
        "000002222200000"
    ), FISH_PAL
)
private const val CAT_W = 22
private const val CAT_H = 15
private const val FISH_H = 9

@Composable
fun BufferNotice(active: Boolean, player: Player, targetMs: Long, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    var shownAt by remember { mutableStateOf(0L) }
    LaunchedEffect(active) {
        if (active) {
            if (!shown) {
                delay(1000)
                shown = true
                shownAt = System.currentTimeMillis()
            }
        } else if (shown) {
            val left = 600L - (System.currentTimeMillis() - shownAt)
            if (left > 0L) delay(left)
            shown = false
        }
    }
    if (!shown) return

    var target by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf(false) }
    LaunchedEffect(shown, targetMs) {
        var lastMoveAt = 0L
        var prev = 0f
        var tick = 0
        while (true) {
            val ahead = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
            val p = (ahead.toFloat() / targetMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            if (p > prev + 0.004f) lastMoveAt = System.currentTimeMillis()
            prev = p
            target = p
            moving = System.currentTimeMillis() - lastMoveAt < 1200L
            frame = tick++ % 2
            delay(125)
        }
    }
    val progress by animateFloatAsState(target, tween(300), label = "bufp")

    Column(
        modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth(0.72f)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xF2181820))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(20.dp))
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp)
    ) {
        Text("Đang thiết lập để xem mượt…", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(66.dp).padding(top = 6.dp)) {
            Canvas(Modifier.fillMaxWidth().height(60.dp)) {
                val px = 3.dp.toPx().roundToInt().coerceAtLeast(2).toFloat()
                val barY = size.height - 8.dp.toPx()
                val bh = 7.dp.toPx()
                val left = 6.dp.toPx()
                val right = size.width - (FISH.maxOf { it.x } + 1) * px - 12.dp.toPx()
                val r = CornerRadius(bh / 2, bh / 2)
                drawRoundRect(Color(0xFF3E3E46), Offset(left, barY - bh / 2), Size(right - left, bh), r)
                val cx = left + (right - left) * progress
                if (cx > left) {
                    drawRoundRect(Color(0xFFFECF59), Offset(left, barY - bh / 2), Size((cx - left).coerceAtLeast(bh), bh), r)
                }
                drawCircle(
                    Brush.radialGradient(listOf(Color(0x70FECF59), Color(0x00FECF59)), Offset(cx, barY), 18.dp.toPx()),
                    18.dp.toPx(), Offset(cx, barY)
                )
                // mèo: chạy (2 khung) khi đệm đang tăng, nhún tại chỗ khi đứng yên
                val bob = if (!moving && frame == 1) -px else 0f
                val catCells = if (moving && frame == 0) CAT_RUN else CAT_STAND
                val ox = cx - CAT_W * px * 0.55f
                val oy = barY - bh / 2 - (CAT_H - 1) * px + bob
                for (c in catCells) drawRect(c.color, Offset(ox + c.x * px, oy + c.y * px), Size(px, px))
                // cá ở đích
                val fx = right + 12.dp.toPx()
                val fy = barY - FISH_H * px / 2
                for (c in FISH) drawRect(c.color, Offset(fx + c.x * px, fy + c.y * px), Size(px, px))
            }
        }
    }
}
