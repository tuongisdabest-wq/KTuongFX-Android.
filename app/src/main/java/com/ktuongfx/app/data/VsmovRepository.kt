package com.ktuongfx.app.data

import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * VSMOV (server dự phòng, có sub rời): tìm phim tương ứng theo tmdb.id (giống checkVsmovIdentity trên web),
 * lấy chi tiết, và đổi link_embed thành m3u8 + phụ đề qua Worker /vsmov/resolve.
 */
object VsmovRepository {
    class VsInfo(val slug: String, val servers: List<Server>)

    /** Ứng viên để hỏi "có phải phim bạn đang tìm không". */
    class VsCandidate(
        val slug: String,
        val name: String,
        val originName: String,
        val year: String,
        val poster: String,
        val country: String,
        val episodes: String
    )

    /** Kết quả tìm: Found = chắc chắn; Ask = không chắc, cho người xem chọn; None = không có; Error = lỗi mạng. */
    sealed class VsFind {
        class Found(val info: VsInfo) : VsFind()
        class Ask(val candidates: List<VsCandidate>) : VsFind()
        object None : VsFind()
        object Error : VsFind()
    }

    private const val NONE_TTL_MS = 3L * 24 * 3600 * 1000
    private const val MAX_KEYWORDS = 3
    private const val MAX_CANDIDATES = 3
    private const val SIM_MIN = 0.6

    private val cache = ConcurrentHashMap<String, VsInfo>()
    private val EMBED_RE = Regex("^https?://([a-zA-Z0-9-]+\\.streamvsmov\\.com)/video/([a-zA-Z0-9-]+)")

    private class Scored(val mv: Movie, val score: Double, val origEq: Boolean)
    private class Checked(val scored: Scored, val dm: MovieDetail, val info: VsInfo, val certain: Boolean)

    private fun sameMovie(kk: MovieDetail, vs: Movie, tmdbId: String): Boolean {
        if (vs.tmdb?.id.asText() != tmdbId) return false
        val kt = kk.tmdb?.type
        val vt = vs.tmdb?.type
        if (!kt.isNullOrBlank() && !vt.isNullOrBlank() && kt != vt) return false
        return true
    }

    /** Lần tìm gần đây kết luận VSMOV không có phim này (giữ 3 ngày). */
    fun noneFresh(kkSlug: String): Boolean {
        val at = Store.vsNoneAt(kkSlug)
        return at > 0L && System.currentTimeMillis() - at < NONE_TTL_MS
    }

    private suspend fun fetchDetail(slug: String): DetailResponse? =
        soft { Net.decode<DetailResponse>(Net.get("$API_VS/phim/$slug", 600_000)) }

    private fun infoFrom(slug: String, d: DetailResponse): VsInfo? {
        val servers = d.episodes.filter { it.server_data.isNotEmpty() }
        return if (d.status && servers.isNotEmpty()) VsInfo(slug, servers) else null
    }

    /** Chỉ phân biệt phim lẻ / phim bộ; các nhãn khác (hoạt hình, tv show...) bỏ qua vì hai bên đặt nhãn khác nhau. */
    private fun kind(t: String?): String? = when (t?.trim()?.lowercase()) {
        "single" -> "movie"
        "series" -> "tv"
        else -> null
    }

    private fun countrySet(tags: List<Tag>): Set<String> =
        tags.flatMap { listOf(normCmp(it.name), normCmp(it.slug)) }.filter { it.isNotEmpty() }.toSet()

    private fun candidateOf(c: Checked) = VsCandidate(
        slug = c.scored.mv.slug,
        name = c.dm.name.ifBlank { c.scored.mv.name },
        originName = c.dm.origin_name.ifBlank { c.scored.mv.origin_name },
        year = c.dm.year.ifBlank { c.scored.mv.year },
        poster = Api.image(
            c.dm.poster_url.ifBlank { c.dm.thumb_url }.ifBlank { c.scored.mv.poster_url }.ifBlank { c.scored.mv.thumb_url }
        ),
        country = c.dm.country.joinToString(", ") { it.name }.trim(),
        episodes = c.dm.episode_current
    )

    /**
     * Tìm bản VSMOV của phim KK [m]:
     *  1. Đã từng chọn: dùng lại lựa chọn đó.
     *  2. Chắc chắn (tự nhận): TMDB trùng, hoặc slug giống hệt, hoặc tên gốc giống hệt + năm khớp (lệch tối đa 1)
     *     + quốc gia không mâu thuẫn.
     *  3. Không chắc: trả tối đa 3 ứng viên để hỏi "có phải phim bạn đang tìm không".
     *  4. Không có ứng viên: None (nhớ 3 ngày, chỉ khi mọi yêu cầu đều thành công); lỗi mạng: Error (không nhớ).
     * [manual] = false (tìm ngầm): bỏ qua nếu đã nhớ "không có".
     */
    suspend fun search(m: MovieDetail, tmdbId: String?, manual: Boolean = true): VsFind {
        cache[m.slug]?.let { return VsFind.Found(it) }

        Store.vsPick(m.slug)?.let { picked ->
            val d = fetchDetail(picked) ?: return VsFind.Error
            val info = infoFrom(picked, d)
            if (info != null) {
                cache[m.slug] = info
                return VsFind.Found(info)
            }
        }
        if (!manual && noneFresh(m.slug)) return VsFind.None

        val rejects = Store.vsRejects(m.slug)
        val keywords = listOf(m.origin_name, m.name, m.slug.replace('-', ' '))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { normCmp(it) }
            .take(MAX_KEYWORDS)
        val found = LinkedHashMap<String, Movie>()
        var failed = false
        var okCount = 0

        fun tierA(): Movie? = found.values.firstOrNull { v ->
            v.slug == m.slug || (!tmdbId.isNullOrBlank() && sameMovie(m, v, tmdbId))
        }

        for (kw in keywords) {
            val url = "$API_VS/tim-kiem?keyword=${URLEncoder.encode(kw, "UTF-8")}"
            val items = soft { Net.decode<VsSearchResponse>(Net.get(url, 600_000)).items }
            if (items == null) {
                failed = true
                continue
            }
            okCount++
            for (v in items) if (v.slug.isNotBlank() && v.slug !in rejects) found.putIfAbsent(v.slug, v)
            if (tierA() != null) break
        }
        if (okCount == 0) return VsFind.Error

        // Mức chắc chắn 1: TMDB trùng hoặc slug giống hệt.
        tierA()?.let { hit ->
            val d = fetchDetail(hit.slug) ?: return VsFind.Error
            val info = infoFrom(hit.slug, d)
            if (info != null) {
                cache[m.slug] = info
                Store.clearVsNone(m.slug)
                return VsFind.Found(info)
            }
            found.remove(hit.slug)
        }

        // Tìm ngầm lúc mở phim chỉ dùng mức chắc chắn ở trên (giữ nguyên số request như trước);
        // đối chiếu tên/năm/quốc gia và hỏi người xem chỉ làm khi họ chạm nút VSMOV.
        if (!manual) return if (failed) VsFind.Error else VsFind.None

        // Còn lại: chấm điểm theo tên, lấy tối đa 3 ứng viên rồi đối chiếu năm / quốc gia / loại phim.
        val oN = normCmp(m.origin_name)
        val scored = found.values.map { v ->
            val origEq = oN.isNotEmpty() && normCmp(v.origin_name) == oN
            val sim = maxOf(
                textSimilarity(m.origin_name, v.origin_name),
                textSimilarity(m.name, v.name),
                textSimilarity(m.name, v.origin_name)
            )
            Scored(v, if (origEq) 1.0 else sim, origEq)
        }.filter { it.origEq || it.score >= SIM_MIN }
            .sortedByDescending { it.score }
            .take(MAX_CANDIDATES)

        if (scored.isEmpty()) {
            if (failed) return VsFind.Error
            Store.setVsNone(m.slug)
            return VsFind.None
        }

        val loaded = coroutineScope {
            scored.map { s -> async { s to fetchDetail(s.mv.slug) } }.map { it.await() }
        }
        if (loaded.all { it.second == null }) return VsFind.Error

        val kc = countrySet(m.country)
        val my = m.year.trim().toIntOrNull()
        val mk = kind(m.type)
        val checked = ArrayList<Checked>()
        for ((s, d) in loaded) {
            if (d == null) continue
            val dm = d.movie ?: continue
            val info = infoFrom(s.mv.slug, d) ?: continue
            val vc = countrySet(dm.country)
            val countryConflict = kc.isNotEmpty() && vc.isNotEmpty() && kc.intersect(vc).isEmpty()
            val vy = dm.year.trim().toIntOrNull() ?: s.mv.year.trim().toIntOrNull()
            val yearDiff = if (my != null && vy != null) Math.abs(my - vy) else null
            val vk = kind(dm.type)
            if (mk != null && vk != null && mk != vk) continue                    // khác loại lẻ/bộ: loại
            if (yearDiff != null && yearDiff >= 2 && countryConflict) continue     // lệch năm + khác nước: loại
            val certain = s.origEq && yearDiff != null && yearDiff <= 1 && !countryConflict
            checked.add(Checked(s, dm, info, certain))
        }

        val certainList = checked.filter { it.certain }
        if (certainList.size == 1) {
            val c = certainList[0]
            cache[m.slug] = c.info
            Store.clearVsNone(m.slug)
            return VsFind.Found(c.info)
        }
        if (checked.isNotEmpty()) return VsFind.Ask(checked.map { candidateOf(it) })

        val someFailed = failed || loaded.any { it.second == null }
        if (someFailed) return VsFind.Error
        Store.setVsNone(m.slug)
        return VsFind.None
    }

    /** Người xem chọn một ứng viên: nhớ lựa chọn rồi lấy chi tiết. */
    suspend fun confirm(m: MovieDetail, c: VsCandidate): VsFind {
        val d = fetchDetail(c.slug) ?: return VsFind.Error
        val info = infoFrom(c.slug, d) ?: return VsFind.None
        Store.setVsPick(m.slug, c.slug)
        Store.clearVsNone(m.slug)
        cache[m.slug] = info
        return VsFind.Found(info)
    }

    /** Người xem bấm "Không phải phim nào": nhớ để không hỏi lại các ứng viên này. */
    fun rejectAll(m: MovieDetail, cs: List<VsCandidate>) {
        Store.addVsRejects(m.slug, cs.map { it.slug })
        Store.setVsNone(m.slug)
    }

    /** Giữ cho code cũ: chỉ lấy kết quả chắc chắn. */
    suspend fun find(m: MovieDetail, tmdbId: String?): VsInfo? =
        (search(m, tmdbId, manual = true) as? VsFind.Found)?.info

    /**
     * Tìm ngầm lúc mở phim: chỉ khi Worker đã quét thấy phim này có sub rời (danh sách song ngữ) — bỏ được vài request
     * mỗi lần mở phim. Không lấy được danh sách thì tìm như cũ cho chắc. Chỉ nhận kết quả chắc chắn, không hỏi.
     */
    suspend fun findGated(m: MovieDetail, tmdbId: String?): VsInfo? {
        // Đã tìm/chọn trước đó thì dùng luôn, không để cổng song ngữ chặn.
        cache[m.slug]?.let { return it }
        val b = WorkerApi.bilingual()
        if (b != null && m.slug !in b.slugs && (tmdbId == null || tmdbId !in b.tmdbIds)) return null
        return (search(m, tmdbId, manual = false) as? VsFind.Found)?.info
    }

    /** fresh = true: bỏ kết quả đã lưu (giữ 1 giờ) và lấy link mới, dùng khi người xem bấm "Thử lại". */
    suspend fun resolve(embed: String, fresh: Boolean = false): ResolvedStream? {
        val m = EMBED_RE.find(embed) ?: return null
        val host = m.groupValues[1]
        val hash = m.groupValues[2]
        val url = "$WORKER/vsmov/resolve?hash=$hash&host=$host"
        val r = soft {
            if (fresh) {
                // Lấy link mới thật sự: thêm &t= để qua mặt cache của Worker/Cloudflare (Net.forget chỉ xóa cache trong app),
                // rồi lưu lại dưới url gốc để các lần mở sau trong 1 giờ dùng đúng link mới này.
                Net.forget(url)
                val body = Net.get("$url&t=${System.currentTimeMillis()}", 0)
                val parsed = Net.decode<ResolvedStream>(body)
                if (parsed.m3u8.isNotBlank()) Net.put(url, body)
                parsed
            } else {
                Net.decode<ResolvedStream>(Net.get(url, 3_600_000))
            }
        }
        return r?.takeIf { it.m3u8.isNotBlank() }
    }
}
