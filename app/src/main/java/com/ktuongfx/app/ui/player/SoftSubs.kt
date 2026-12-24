package com.ktuongfx.app.ui.player

import com.ktuongfx.app.data.Net
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

class SoftCue(val startMs: Long, val endMs: Long, val text: String)

/**
 * Phụ đề rời (SRT/WebVTT) do app tự tải và tự hiển thị, không đưa vào ExoPlayer:
 * - ExoPlayer chờ file sub tải xong mới coi là đủ dữ liệu để phát, sub chậm thì hình đứng.
 * - Chỉnh lệch thời gian áp dụng ngay, không phải nạp lại video.
 */
object SoftSubs {
    private val TIMING = Regex("""((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})""")
    private val TAGS = Regex("""<[^>]*>|\{\\[^}]*\}""")
    private val BLOCKS = Regex("\n{2,}")

    suspend fun load(url: String): List<SoftCue> = withContext(Dispatchers.IO) {
        try {
            parse(Net.get(url, 3_600_000))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun parse(raw: String): List<SoftCue> {
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val out = ArrayList<SoftCue>()
        for (block in text.split(BLOCKS)) {
            val lines = block.split('\n')
            val idx = lines.indexOfFirst { "-->" in it }
            if (idx < 0) continue
            val m = TIMING.find(lines[idx]) ?: continue
            val start = ms(m.groupValues[1])
            val end = ms(m.groupValues[2])
            val body = TAGS.replace(lines.drop(idx + 1).joinToString("\n"), "")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
                .trim()
            if (body.isNotEmpty() && end > start) out += SoftCue(start, end, body)
        }
        out.sortBy { it.startMs }
        return out
    }

    private fun ms(ts: String): Long {
        val p = ts.replace(',', '.').split(':')
        val sec = p.last().toDouble()
        val min = p[p.size - 2].toLong()
        val h = if (p.size >= 3) p[p.size - 3].toLong() else 0L
        return (h * 60 + min) * 60_000L + (sec * 1000).roundToLong()
    }

    /** Nội dung phụ đề đang hiển thị tại thời điểm [t] (ms); nhiều dòng chồng nhau thì nối bằng xuống dòng. */
    fun textAt(list: List<SoftCue>, t: Long): String? {
        var res: StringBuilder? = null
        for (c in list) {
            if (c.startMs > t) break
            if (t < c.endMs) {
                if (res == null) res = StringBuilder(c.text) else res.append('\n').append(c.text)
            }
        }
        return res?.toString()
    }
}
