package com.ktuongfx.app.data

import android.content.Context
import android.content.SharedPreferences

data class LastWatch(val source: String, val server: Int, val ep: Int)

/** Lưu cục bộ: vị trí xem, tập xem gần nhất, lựa chọn phụ đề/tỉ lệ màn hình. */
object Store {
    private var sp: SharedPreferences? = null

    val prefs: SharedPreferences? get() = sp

    fun init(context: Context) {
        if (sp == null) {
            sp = context.applicationContext.getSharedPreferences("ktuongfx", Context.MODE_PRIVATE)
        }
    }

    private fun key(slug: String, source: String, server: Int, ep: Int) = "$slug|$source|$server|$ep"

    fun savePosition(slug: String, source: String, server: Int, ep: Int, posMs: Long, durMs: Long) {
        val s = sp ?: return
        val k = key(slug, source, server, ep)
        s.edit()
            .putLong("pos|$k", posMs)
            .putLong("dur|$k", durMs)
            .putString("last|$slug", "$source,$server,$ep")
            .apply()
    }

    fun saveLast(slug: String, source: String, server: Int, ep: Int) {
        sp?.edit()?.putString("last|$slug", "$source,$server,$ep")?.apply()
    }

    fun getPosition(slug: String, source: String, server: Int, ep: Int): Long =
        sp?.getLong("pos|" + key(slug, source, server, ep), 0L) ?: 0L

    /** Thời lượng (ms) đã lưu của tập; 0 = chưa có. */
    fun getDuration(slug: String, source: String, server: Int, ep: Int): Long =
        sp?.getLong("dur|" + key(slug, source, server, ep), 0L) ?: 0L

    /** 0..1 */
    fun getProgress(slug: String, source: String, server: Int, ep: Int): Float {
        val s = sp ?: return 0f
        val k = key(slug, source, server, ep)
        val dur = s.getLong("dur|$k", 0L)
        val pos = s.getLong("pos|$k", 0L)
        return if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    }

    fun getLast(slug: String): LastWatch? {
        val raw = sp?.getString("last|$slug", null) ?: return null
        val parts = raw.split(",")
        if (parts.size != 3) return null
        val server = parts[1].toIntOrNull() ?: return null
        val ep = parts[2].toIntOrNull() ?: return null
        return LastWatch(parts[0], server, ep)
    }

    /** Đánh dấu tập vừa lỗi phát nặng (kèm vị trí đang xem dở, ms). Lần vào sau sẽ lấy link mới, xóa cache, phát từ đầu. */
    fun markBad(slug: String, source: String, server: Int, ep: Int, posMs: Long) {
        sp?.edit()?.putLong("bad|" + key(slug, source, server, ep), posMs.coerceAtLeast(0L))?.apply()
    }

    /** @return vị trí lúc lỗi (ms) nếu tập đang bị đánh dấu "hỏng", -1 nếu không. Đọc xong là xóa dấu. */
    fun takeBad(slug: String, source: String, server: Int, ep: Int): Long {
        val s = sp ?: return -1L
        val k = "bad|" + key(slug, source, server, ep)
        if (!s.contains(k)) return -1L
        val v = s.getLong(k, 0L)
        s.edit().remove(k).apply()
        return v
    }

    /** "" = chưa chọn, "off" = tắt, hoặc khóa ngôn ngữ từ [Subs.key] (vi, en...). */
    var subLang: String
        get() = sp?.getString("sub_lang", "") ?: ""
        set(v) { sp?.edit()?.putString("sub_lang", v)?.apply() }

    // ---- Kiểu phụ đề (mặc định kiểu Netflix: chữ trắng, viền, không nền, sát đáy) ----
    /** Cỡ chữ theo %, 60..200. */
    var subSizePct: Int
        get() = sp?.getInt("sub_size_pct", 100) ?: 100
        set(v) { sp?.edit()?.putInt("sub_size_pct", v)?.apply() }

    /** 0 trắng, 1 vàng, 2 xanh lơ, 3 xanh lá. */
    var subColor: Int
        get() = sp?.getInt("sub_color", 0) ?: 0
        set(v) { sp?.edit()?.putInt("sub_color", v)?.apply() }

    /** 0 không nền, 1 nền mờ, 2 nền đặc. */
    var subBg: Int
        get() = sp?.getInt("sub_bg", 0) ?: 0
        set(v) { sp?.edit()?.putInt("sub_bg", v)?.apply() }

    /** 0 không viền, 1 viền, 2 bóng đổ (mặc định: bóng nhẹ cho dễ đọc trên mọi nền). */
    var subEdge: Int
        get() = sp?.getInt("sub_edge", 2) ?: 2
        set(v) { sp?.edit()?.putInt("sub_edge", v)?.apply() }

    /** Giới hạn chiều cao video tối đa (px): 0 = tự động, 1080 / 720 / 480. */
    var maxHeight: Int
        get() = sp?.getInt("max_height", 0) ?: 0
        set(v) { sp?.edit()?.putInt("max_height", v)?.apply() }

    /** Đường phát VSMOV: 0 = tự động (gốc, lỗi thì lùi về proxy), 1 = chỉ server gốc, 2 = chỉ proxy (Worker). */
    var vsRoute: Int
        get() = sp?.getInt("vs_route", 1) ?: 1
        set(v) { sp?.edit()?.putInt("vs_route", v)?.apply() }

    /** Tải trước song song các đoạn phía trước vào cache (mặc định bật). Tắt = tải tuần tự như cũ. */
    var prefetch: Boolean
        get() = sp?.getBoolean("prefetch", true) ?: true
        set(v) { sp?.edit()?.putBoolean("prefetch", v)?.apply() }

    /** Xoay vòng kết nối (2 "ống" Cronet, mỗi ống sống vài phút) để tốc độ không tụt khi xem lâu. Mặc định bật. */
    var pipeRotate: Boolean
        get() = sp?.getBoolean("pipe_rotate", true) ?: true
        set(v) { sp?.edit()?.putBoolean("pipe_rotate", v)?.apply() }

    /** Hiện bảng thông tin kỹ thuật trên trình phát (để đo lag). */
    var debugStats: Boolean
        get() = sp?.getBoolean("debug_stats", false) ?: false
        set(v) { sp?.edit()?.putBoolean("debug_stats", v)?.apply() }

    /** Chữ đậm (mặc định bật). */
    var subBold: Boolean
        get() = sp?.getBoolean("sub_bold", true) ?: true
        set(v) { sp?.edit()?.putBoolean("sub_bold", v)?.apply() }

    /** Khoảng cách tới đáy màn hình theo % chiều cao, 2..30 (mặc định 12% để sub nằm cao hơn mép dưới). */
    var subBottomPct: Int
        get() = sp?.getInt("sub_bottom_pct", 12) ?: 12
        set(v) { sp?.edit()?.putInt("sub_bottom_pct", v)?.apply() }

    // ---- Lịch sử tìm kiếm ----
    fun recentSearches(): List<String> =
        (sp?.getString("recent_search", "") ?: "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }

    fun addSearch(q: String) {
        val t = q.trim().replace("\n", " ")
        if (t.length < 2) return
        val list = listOf(t) + recentSearches().filter { !it.equals(t, ignoreCase = true) }
        sp?.edit()?.putString("recent_search", list.take(10).joinToString("\n"))?.apply()
    }

    fun removeSearch(q: String) {
        sp?.edit()?.putString("recent_search", recentSearches().filter { it != q }.joinToString("\n"))?.apply()
    }

    fun clearSearches() {
        sp?.edit()?.remove("recent_search")?.apply()
    }

    // ---- Ghép phim KKPhim ⇄ VSMOV (lựa chọn của người xem) ----
    /** Slug VSMOV mà người xem đã chọn cho phim KK này. */
    fun vsPick(kkSlug: String): String? = sp?.getString("vspick|$kkSlug", null)?.takeIf { it.isNotBlank() }

    fun setVsPick(kkSlug: String, vsSlug: String) {
        sp?.edit()?.putString("vspick|$kkSlug", vsSlug)?.apply()
    }

    /** Các slug VSMOV mà người xem đã bấm "Không phải" cho phim KK này (không hỏi lại). */
    fun vsRejects(kkSlug: String): Set<String> =
        (sp?.getString("vsrej|$kkSlug", "") ?: "").split(',').filter { it.isNotBlank() }.toSet()

    fun addVsRejects(kkSlug: String, vsSlugs: Collection<String>) {
        val all = (vsRejects(kkSlug) + vsSlugs).toList().takeLast(30)
        sp?.edit()?.putString("vsrej|$kkSlug", all.joinToString(","))?.apply()
    }

    /** Thời điểm (ms) lần tìm gần nhất kết luận VSMOV không có phim này; 0 = chưa có. */
    fun vsNoneAt(kkSlug: String): Long = sp?.getLong("vsnone|$kkSlug", 0L) ?: 0L

    fun setVsNone(kkSlug: String) {
        sp?.edit()?.putLong("vsnone|$kkSlug", System.currentTimeMillis())?.apply()
    }

    fun clearVsNone(kkSlug: String) {
        sp?.edit()?.remove("vsnone|$kkSlug")?.apply()
    }

    // ---- "Đang xem dở" (cục bộ) ----
    data class HistEntry(
        val slug: String,
        val name: String,
        val poster: String,
        val provider: String,
        val source: String,
        val server: Int,
        val ep: Int,
        val epLabel: String,
        val pos: Long,
        val dur: Long,
        val at: Long
    ) {
        val progress: Float get() = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')

    fun history(): List<HistEntry> {
        val raw = sp?.getString("hist", "") ?: ""
        return raw.split('\n').mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 11) return@mapNotNull null
            HistEntry(
                slug = p[0], name = p[1], poster = p[2], provider = p[3], source = p[4],
                server = p[5].toIntOrNull() ?: 0, ep = p[6].toIntOrNull() ?: 0, epLabel = p[7],
                pos = p[8].toLongOrNull() ?: 0L, dur = p[9].toLongOrNull() ?: 0L, at = p[10].toLongOrNull() ?: 0L
            )
        }.sortedByDescending { it.at }
    }

    fun touchHistory(e: HistEntry) {
        val list = listOf(e.copy(at = System.currentTimeMillis())) + history().filter { it.slug != e.slug }
        val text = list.take(30).joinToString("\n") {
            listOf(it.slug, clean(it.name), it.poster, it.provider, it.source, it.server, it.ep, clean(it.epLabel), it.pos, it.dur, it.at)
                .joinToString("\t")
        }
        sp?.edit()?.putString("hist", text)?.apply()
    }

    fun removeHistory(slug: String) {
        val list = history().filter { it.slug != slug }
        val text = list.joinToString("\n") {
            listOf(it.slug, clean(it.name), it.poster, it.provider, it.source, it.server, it.ep, clean(it.epLabel), it.pos, it.dur, it.at)
                .joinToString("\t")
        }
        sp?.edit()?.putString("hist", text)?.apply()
    }

    /** 0 vừa màn hình, 1 lấp đầy, 2 kéo giãn. */
    var resizeMode: Int
        get() = sp?.getInt("resize_mode", 0) ?: 0
        set(v) { sp?.edit()?.putInt("resize_mode", v)?.apply() }
}
