package com.ktuongfx.app.ui.player

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.ktuongfx.app.ui.theme.AppCard
import com.ktuongfx.app.ui.theme.AppGold
import com.ktuongfx.app.ui.theme.AppGreen
import com.ktuongfx.app.ui.theme.AppRed
import com.ktuongfx.app.ui.theme.TextMuted
import com.ktuongfx.app.ui.theme.TextOnGold
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Kết quả đo ở một mức số luồng song song. */
class SpeedLevel(
    val n: Int,
    val avgMbps: Double,
    val peakMbps: Double,
    val ttfbMs: Double,
    val needMbps: Double,
    val error: String?
)

/** Kết quả đo của một đường phát (gốc / qua Worker). */
class SpeedReport(val label: String, val levels: List<SpeedLevel>, val notes: String)

private class Seg(val url: String, val durSec: Double)

/**
 * Đo tốc độ tải thật bằng đúng tầng mạng của trình phát ([PlayerHttp.dataSourceFactory]: Cronet/OkHttp,
 * Referer/Origin/User-Agent giống lúc phát), nên đo được cả link VSMOV gốc mà trình duyệt bị CORS chặn.
 */
object SpeedTest {
    private val LEVELS = intArrayOf(1, 2, 4, 8)
    private const val MAX_SEGS = 40

    private fun readText(f: DataSource.Factory, url: String): String {
        val ds = f.createDataSource()
        try {
            ds.open(DataSpec(Uri.parse(url)))
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (out.size() < 2_000_000) {
                val r = ds.read(buf, 0, buf.size)
                if (r == C.RESULT_END_OF_INPUT) break
                out.write(buf, 0, r)
            }
            return out.toString("UTF-8")
        } finally {
            try { ds.close() } catch (e: Exception) { }
        }
    }

    private fun resolve(base: String, u: String): String =
        try { URI(base).resolve(u.trim()).toString() } catch (e: Exception) { u.trim() }

    private fun pickVariant(text: String, base: String): String? {
        val lines = text.lines()
        var best: String? = null
        var bestBw = -1L
        for (i in lines.indices) {
            if (!lines[i].startsWith("#EXT-X-STREAM-INF")) continue
            val bw = Regex("BANDWIDTH=(\\d+)").find(lines[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            var j = i + 1
            while (j < lines.size && (lines[j].isBlank() || lines[j].startsWith("#"))) j++
            if (j < lines.size && bw > bestBw) {
                bestBw = bw
                best = resolve(base, lines[j])
            }
        }
        return best
    }

    private fun parseSegs(text: String, base: String): List<Seg> {
        val out = ArrayList<Seg>()
        var dur = 0.0
        for (raw in text.lines()) {
            val l = raw.trim()
            if (l.startsWith("#EXTINF:")) {
                dur = l.removePrefix("#EXTINF:").substringBefore(',').toDoubleOrNull() ?: 0.0
            } else if (l.isNotEmpty() && !l.startsWith("#")) {
                out.add(Seg(resolve(base, l), dur))
                dur = 0.0
            }
        }
        return out
    }

    private suspend fun round(f: DataSource.Factory, segs: List<Seg>, n: Int, ms: Long): SpeedLevel =
        coroutineScope {
            val bytes = AtomicLong(0)
            val ttfbSum = AtomicLong(0)
            val ttfbCnt = AtomicInteger(0)
            val doneBytes = AtomicLong(0)
            val doneDurMs = AtomicLong(0)
            val idx = AtomicInteger(0)
            val err = AtomicReference<String?>(null)
            val t0 = SystemClock.elapsedRealtime()
            val deadline = t0 + ms

            val jobs = List(n) {
                launch(Dispatchers.IO) {
                    val buf = ByteArray(64 * 1024)
                    while (isActive && SystemClock.elapsedRealtime() < deadline) {
                        val s = segs[idx.getAndIncrement() % segs.size]
                        val ds = f.createDataSource()
                        val ts = SystemClock.elapsedRealtime()
                        var got = 0L
                        var finished = false
                        try {
                            ds.open(DataSpec(Uri.parse(s.url)))
                            ttfbSum.addAndGet(SystemClock.elapsedRealtime() - ts)
                            ttfbCnt.incrementAndGet()
                            while (isActive && SystemClock.elapsedRealtime() < deadline) {
                                val r = ds.read(buf, 0, buf.size)
                                if (r == C.RESULT_END_OF_INPUT) { finished = true; break }
                                bytes.addAndGet(r.toLong())
                                got += r
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (SystemClock.elapsedRealtime() < deadline) {
                                err.set(e.message ?: e.javaClass.simpleName)
                                break
                            }
                        } finally {
                            try { ds.close() } catch (e: Exception) { }
                        }
                        if (finished && s.durSec > 0) {
                            doneBytes.addAndGet(got)
                            doneDurMs.addAndGet((s.durSec * 1000).toLong())
                        }
                    }
                }
            }

            // Lấy mẫu mỗi 250 ms để tính đỉnh tốc độ trong cửa sổ ~1 giây (tránh bị kéo thấp bởi giai đoạn khởi động TCP).
            val ts = ArrayList<Long>()
            val bs = ArrayList<Long>()
            ts.add(0L); bs.add(0L)
            while (jobs.any { it.isActive }) {
                delay(250)
                ts.add(SystemClock.elapsedRealtime() - t0)
                bs.add(bytes.get())
            }
            jobs.joinAll()
            val elapsed = (minOf(SystemClock.elapsedRealtime(), deadline) - t0).coerceAtLeast(1)
            ts.add(elapsed); bs.add(bytes.get())

            var peak = 0.0
            var j = 0
            for (i in ts.indices) {
                while (j + 1 < i && ts[i] - ts[j + 1] >= 1000) j++
                val dt = ts[i] - ts[j]
                if (dt >= 1000) peak = maxOf(peak, (bs[i] - bs[j]) * 8.0 / dt / 1000.0)
            }
            val total = bytes.get()
            val avg = total * 8.0 / elapsed / 1000.0
            if (peak == 0.0) peak = avg
            val need = if (doneDurMs.get() > 0) doneBytes.get() * 8.0 / doneDurMs.get() / 1000.0 else 0.0
            val cnt = ttfbCnt.get()
            SpeedLevel(
                n = n,
                avgMbps = avg,
                peakMbps = peak,
                ttfbMs = if (cnt > 0) ttfbSum.get().toDouble() / cnt else 0.0,
                needMbps = need,
                error = if (total == 0L) (err.get() ?: "không nhận được dữ liệu") else err.get()
            )
        }

    private fun merge(a: SpeedLevel, b: SpeedLevel): SpeedLevel = SpeedLevel(
        n = a.n,
        avgMbps = (a.avgMbps + b.avgMbps) / 2.0,
        peakMbps = maxOf(a.peakMbps, b.peakMbps),
        ttfbMs = (a.ttfbMs + b.ttfbMs) / 2.0,
        needMbps = if (a.needMbps > 0) a.needMbps else b.needMbps,
        error = a.error ?: b.error
    )

    /**
     * Đo một đường phát. [vsHeaders] = gửi Referer/Origin/UA như khi phát thẳng VSMOV
     * (người gọi phải khôi phục [PlayerHttp.vsDirect] sau khi đo xong).
     */
    suspend fun run(
        context: Context,
        url: String,
        vsHeaders: Boolean,
        label: String,
        secsPerLevel: Int,
        onStatus: (String) -> Unit,
        onLevel: (SpeedLevel) -> Unit
    ): SpeedReport = withContext(Dispatchers.IO) {
        PlayerHttp.vsDirect = vsHeaders
        val f = PlayerHttp.dataSourceFactory(context)
        onStatus("$label: đang tải playlist…")
        var base = url
        var text = readText(f, base)
        if (text.contains("#EXT-X-STREAM-INF")) {
            val v = pickVariant(text, base) ?: throw IllegalStateException("Master playlist không có variant")
            base = v
            text = readText(f, base)
        }
        val segs = parseSegs(text, base).take(MAX_SEGS)
        if (segs.isEmpty()) throw IllegalStateException("Playlist không có đoạn video")
        val levels = ArrayList<SpeedLevel>()
        for (n in LEVELS) {
            onStatus("$label: đo với $n luồng…")
            val r = if (n == 1) {
                // Mức 1 luồng là mức trình phát thật sự dùng -> đo 2 lần lấy trung bình cho đỡ nhiễu.
                merge(round(f, segs, 1, secsPerLevel * 1000L), round(f, segs, 1, secsPerLevel * 1000L))
            } else round(f, segs, n, secsPerLevel * 1000L)
            if (r.error != null && r.avgMbps == 0.0) throw IllegalStateException(r.error)
            levels.add(r)
            onLevel(r)
            delay(600)
        }
        val net = if (PlayerHttp.usingCronet) "Cronet" else "OkHttp"
        SpeedReport(label, levels, "Bộ mạng: $net · ${segs.size} đoạn thử")
    }
}

private fun mbps(v: Double) = String.format(java.util.Locale.US, "%.2f", v)

private fun verdict(levels: List<SpeedLevel>): Pair<String, Boolean> {
    if (levels.isEmpty()) return "" to true
    val base = levels.first().avgMbps.coerceAtLeast(0.001)
    val best = levels.maxBy { it.avgMbps }
    val scale = best.avgMbps / base
    val need = levels.firstOrNull { it.needMbps > 0 }?.needMbps ?: 0.0
    val peak = levels.maxOf { it.peakMbps }
    val sb = StringBuilder()
    var ok = true
    if (scale >= 2) sb.append("Tăng ~${String.format(java.util.Locale.US, "%.1f", scale)}× khi dùng ${best.n} luồng → server bóp THEO TỪNG KẾT NỐI, tải song song có ích.")
    else if (scale >= 1.3) sb.append("Tăng nhẹ (~${String.format(java.util.Locale.US, "%.1f", scale)}×), song song giúp được một phần.")
    else { sb.append("Gần như không tăng → giới hạn theo TỔNG/IP, tải song song không giúp."); ok = false }
    sb.append("\nTối đa đo được: ${mbps(peak)} Mbps (đỉnh).")
    if (need > 0) {
        // Trình phát hiện dùng 1 kết nối, nên so video với tốc độ 1 luồng (không phải mức tốt nhất).
        val enough = base >= need * 1.2
        sb.append("\n1 luồng (trình phát đang dùng) ~${mbps(base)} Mbps, video cần ~${mbps(need)} Mbps → ")
            .append(if (enough) "đủ để xem mượt." else "dễ giật.")
        if (!enough) {
            ok = false
            if (best.avgMbps >= need * 1.2) sb.append("\nTải song song ${best.n} luồng thì đủ → nên bật tải trước song song.")
        }
    }
    return sb.toString() to ok
}

/**
 * Hộp thoại đo tốc độ: tự chạy khi mở. Có link gốc VSMOV + link qua Worker thì đo cả hai để so sánh.
 * [origVsDirect] = giá trị [PlayerHttp.vsDirect] của trình phát lúc mở, để khôi phục sau khi đo.
 */
@Composable
fun SpeedTestDialog(
    context: Context,
    item: PlayItem,
    origVsDirect: Boolean,
    onDismiss: () -> Unit
) {
    var status by remember { mutableStateOf("Đang chuẩn bị…") }
    var done by remember { mutableStateOf(false) }
    val reports = remember { mutableStateListOf<SpeedReport>() }
    val live = remember { mutableStateListOf<SpeedLevel>() }
    var liveLabel by remember { mutableStateOf("") }
    val errors = remember { mutableStateListOf<String>() }

    LaunchedEffect(item.key) {
        try {
            val main = item.m3u8
            if (main.isNullOrBlank()) {
                errors.add("Tập này chưa có link m3u8 để đo.")
                return@LaunchedEffect
            }
            val plans = ArrayList<Triple<String, String, Boolean>>()
            if (item.source == "VS" && item.m3u8Fallback != null) {
                plans.add(Triple("VSMOV server gốc", main, true))
                plans.add(Triple("VSMOV qua Worker", item.m3u8Fallback, false))
            } else {
                plans.add(Triple(if (item.source == "VS") "VSMOV" else "KKPhim", main, false))
            }
            for ((label, url, vs) in plans) {
                live.clear()
                liveLabel = label
                try {
                    val r = SpeedTest.run(context, url, vs, label, 6, { status = it }, { live.add(it) })
                    reports.add(r)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errors.add("$label: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            status = "Xong."
        } finally {
            PlayerHttp.vsDirect = origVsDirect
            done = true
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(AppCard)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("Đo tốc độ trong app", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "Dùng đúng bộ mạng và header của trình phát. Video tạm dừng trong lúc đo (khoảng 25 giây mỗi đường).",
                color = TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
            )

            reports.forEach { r -> ReportBlock(r.label, r.levels, r.notes) }
            if (!done && live.isNotEmpty()) ReportBlock(liveLabel + " (đang đo)", live.toList(), "")

            if (reports.size == 2) {
                val a = reports[0].levels.maxOf { it.peakMbps }
                val b = reports[1].levels.maxOf { it.peakMbps }
                val faster = if (a >= b) reports[0].label else reports[1].label
                val ratio = if (minOf(a, b) > 0) maxOf(a, b) / minOf(a, b) else 0.0
                Text(
                    "So sánh: $faster nhanh hơn (~${String.format(java.util.Locale.US, "%.1f", ratio)}× theo đỉnh).",
                    color = AppGold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            errors.forEach { Text(it, color = AppRed, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
            if (!done) Text(status, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))

            Text(
                if (done) "Đóng" else "Hủy",
                color = TextOnGold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(AppGold)
                    .clickable(onClick = onDismiss)
                    .padding(vertical = 11.dp)
            )
        }
    }
}

@Composable
private fun ReportBlock(title: String, levels: List<SpeedLevel>, notes: String) {
    val peakAll = levels.maxOfOrNull { it.peakMbps }?.coerceAtLeast(0.001) ?: 0.001
    Column(
        Modifier
            .padding(bottom = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x22FFFFFF))
            .padding(10.dp)
    ) {
        Text(title, color = AppGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        levels.forEach { l ->
            Text(
                "${l.n} luồng: TB ${mbps(l.avgMbps)} · đỉnh ${mbps(l.peakMbps)} Mbps · TTFB ${l.ttfbMs.toInt()} ms" +
                    (if (l.error != null) " · lỗi: ${l.error}" else ""),
                color = Color.White, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp)
            )
            Column(
                Modifier
                    .padding(top = 3.dp)
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0x33FFFFFF))
            ) {
                Column(
                    Modifier
                        .fillMaxWidth((l.peakMbps / peakAll).toFloat().coerceIn(0.02f, 1f))
                        .height(5.dp)
                        .background(AppGold)
                ) {}
            }
        }
        if (levels.size == LEVELS_FULL) {
            val (v, ok) = verdict(levels)
            Text(v, color = if (ok) AppGreen else AppRed, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        if (notes.isNotEmpty()) Text(notes, color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

private const val LEVELS_FULL = 4
