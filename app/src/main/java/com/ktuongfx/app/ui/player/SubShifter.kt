package com.ktuongfx.app.ui.player

import android.content.Context
import android.net.Uri
import com.ktuongfx.app.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ExoPlayer không có "lệch thời gian phụ đề", nên khi người xem chỉnh lệch ta tải file sub, cộng/trừ thời gian
 * cho mọi mốc và ghi ra file tạm để nạp lại. offset = 0 thì dùng nguyên link gốc.
 */
object SubShifter {
    private val TS = Regex("""(?:(\d{1,2}):)?(\d{2}):(\d{2})([.,])(\d{3})""")

    suspend fun shifted(context: Context, url: String, offsetMs: Long, srt: Boolean): Uri {
        if (offsetMs == 0L) return Uri.parse(url)
        return withContext(Dispatchers.IO) {
            try {
                val body = Net.get(url, 600_000)
                val out = TS.replace(body) { m ->
                    val hasHours = m.groupValues[1].isNotEmpty()
                    val h = m.groupValues[1].toIntOrNull() ?: 0
                    val min = m.groupValues[2].toInt()
                    val sec = m.groupValues[3].toInt()
                    val ms = m.groupValues[5].toInt()
                    var total = ((h * 60L + min) * 60L + sec) * 1000L + ms + offsetMs
                    if (total < 0) total = 0
                    val th = total / 3_600_000
                    val tm = (total / 60_000) % 60
                    val ts = (total / 1000) % 60
                    val tms = total % 1000
                    val sep = m.groupValues[4]
                    if (hasHours || th > 0 || srt) String.format("%02d:%02d:%02d%s%03d", th, tm, ts, sep, tms)
                    else String.format("%02d:%02d%s%03d", tm, ts, sep, tms)
                }
                val f = File(context.cacheDir, "sub_${(url + offsetMs).hashCode()}.${if (srt) "srt" else "vtt"}")
                f.writeText(out)
                Uri.fromFile(f)
            } catch (e: Exception) {
                Uri.parse(url) // không chỉnh được thì dùng sub gốc
            }
        }
    }
}
