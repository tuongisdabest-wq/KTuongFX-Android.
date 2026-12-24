package com.ktuongfx.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

const val WORKER = "https://tmdb-proxy.tuongisdabest.workers.dev"
const val API_KK = "$WORKER/kkphim"
const val IMG_KK = "$WORKER/kkphimimg/"
const val TMDB_BASE = "$WORKER/tmdb"
const val TMDB_IMG = "$WORKER/tmdbimg/w500"
const val TMDB_IMG_W185 = "$WORKER/tmdbimg/w185"
const val TMDB_IMG_W300 = "$WORKER/tmdbimg/w300"
const val TMDB_IMG_W342 = "$WORKER/tmdbimg/w342"
const val TMDB_IMG_W780 = "$WORKER/tmdbimg/w780"
const val TMDB_IMG_W1280 = "$WORKER/tmdbimg/w1280"
const val TMDB_IMG_ORIGINAL = "$WORKER/tmdbimg/original"
const val API_VS = "https://vsmov.com/api"

private const val UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

/** Lỗi HTTP kèm mã + nội dung trả về (để màn hình đọc được mã lỗi của Worker). */
class HttpException(val code: Int, val body: String) : IOException("HTTP $code")

/** Chạy block, lỗi (trừ hủy coroutine) thì trả null. */
suspend fun <T> soft(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

object Net {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    // Toàn bộ request đều đi tới 1 host (Worker) nên phải nâng giới hạn mặc định (5/host) kẻo bị xếp hàng.
    private val client = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 24 })
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private class Cached(val at: Long, val body: String)

    private val cache = ConcurrentHashMap<String, Cached>()
    private val refreshing = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dir: File? = null
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun init(context: Context) {
        if (dir == null) dir = File(context.applicationContext.cacheDir, "kt-http").also { it.mkdirs() }
    }

    private fun fileFor(url: String): File? {
        val d = dir ?: return null
        val h = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(d, h)
    }

    private fun writeDisk(url: String, body: String) {
        try { fileFor(url)?.writeText(body) } catch (e: Exception) { }
    }

    private suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw HttpException(res.code, text)
            text
        }
    }

    /** Bỏ kết quả đã lưu trong bộ nhớ của url này, để lần get kế tiếp lấy bản mới. */
    fun forget(url: String) {
        cache.remove(url)
    }

    /** Ghi tay kết quả vào cache bộ nhớ (dùng khi đã lấy bản mới bằng url khác, ví dụ có thêm tham số chống cache). */
    fun put(url: String, body: String) {
        cache[url] = Cached(System.currentTimeMillis(), body)
    }

    /**
     * GET trả về text.
     * ttlMs > 0: dùng lại kết quả trong bộ nhớ trong khoảng đó.
     * swr = true: lưu cả ra đĩa; có bản cũ thì trả ngay (kể cả đã quá hạn) rồi làm mới ngầm cho lần sau,
     * nhờ vậy mở app là có nội dung ngay thay vì chờ mạng.
     */
    suspend fun get(url: String, ttlMs: Long = 0, swr: Boolean = false): String {
        if (ttlMs > 0) {
            val hit = cache[url]
            if (hit != null && System.currentTimeMillis() - hit.at < ttlMs) return hit.body
        }
        if (swr) {
            val f = fileFor(url)
            if (f != null) {
                val stale = withContext(Dispatchers.IO) {
                    try {
                        if (f.exists()) Pair(f.readText(), System.currentTimeMillis() - f.lastModified()) else null
                    } catch (e: Exception) {
                        null
                    }
                }
                if (stale != null && stale.first.isNotEmpty()) {
                    if (stale.second >= ttlMs && refreshing.add(url)) {
                        scope.launch {
                            try {
                                val fresh = fetch(url)
                                writeDisk(url, fresh)
                                cache[url] = Cached(System.currentTimeMillis(), fresh)
                            } catch (e: Exception) {
                            } finally {
                                refreshing.remove(url)
                            }
                        }
                    }
                    cache[url] = Cached(System.currentTimeMillis(), stale.first)
                    return stale.first
                }
            }
        }
        val body = fetch(url)
        if (ttlMs > 0) cache[url] = Cached(System.currentTimeMillis(), body)
        if (swr) writeDisk(url, body)
        return body
    }

    suspend fun postJson(url: String, body: String, token: String? = null): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", UA).post(body.toRequestBody(JSON_MEDIA))
        if (!token.isNullOrBlank()) b.header("Authorization", "Bearer $token")
        client.newCall(b.build()).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw HttpException(res.code, text)
            text
        }
    }

    suspend fun delete(url: String, token: String? = null): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", UA).delete()
        if (!token.isNullOrBlank()) b.header("Authorization", "Bearer $token")
        client.newCall(b.build()).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw HttpException(res.code, text)
            text
        }
    }

    suspend fun getAuth(url: String, token: String?): String = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        if (!token.isNullOrBlank()) b.header("Authorization", "Bearer $token")
        client.newCall(b.build()).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw HttpException(res.code, text)
            text
        }
    }

    /** Xóa cache bộ nhớ + đĩa (kéo để tải lại trang chủ). */
    fun clearCache() {
        cache.clear()
        try { dir?.listFiles()?.forEach { it.delete() } } catch (e: Exception) { }
    }

    inline fun <reified T> decode(text: String): T = json.decodeFromString<T>(text)
}

object Api {
    suspend fun list(type: String, slug: String, limit: Int = 12): List<Movie> {
        val isDanhSach = slug in listOf("phim-bo", "phim-le", "tv-shows", "hoat-hinh", "phim-moi-cap-nhat")
        val base = if (isDanhSach) "/v1/api/danh-sach/$slug" else "/v1/api/$type/$slug"
        val text = Net.get("$API_KK$base?limit=$limit&sort_field=modified.time&sort_type=desc", 120_000, swr = true)
        return Net.decode<ListResponse>(text).data?.items ?: emptyList()
    }

    /** Danh sách phim lẻ theo quốc gia — dùng cho phần tự lấp Hero (giống web). */
    suspend fun phimLeByCountry(country: String, limit: Int): List<Movie> {
        val text = Net.get("$API_KK/v1/api/danh-sach/phim-le?country=$country&limit=$limit", 120_000, swr = true)
        return Net.decode<ListResponse>(text).data?.items ?: emptyList()
    }

    class BrowsePage(val items: List<Movie>, val totalPages: Int)

    /**
     * Danh sách phim theo bộ lọc cho màn Khám phá.
     * [type]: "phim-bo" / "phim-le" / "" (tất cả); [genre], [country]: slug hoặc ""; [sort]: "modified.time" / "year".
     */
    suspend fun browse(type: String, genre: String, country: String, sort: String, page: Int, limit: Int = 24, year: String = ""): BrowsePage {
        val params = StringBuilder("page=$page&limit=$limit&sort_field=$sort&sort_type=desc")
        if (year.isNotBlank()) params.append("&year=").append(year)
        val base = when {
            type.isNotBlank() -> {
                if (genre.isNotBlank()) params.append("&category=").append(genre)
                if (country.isNotBlank()) params.append("&country=").append(country)
                "/v1/api/danh-sach/$type"
            }
            genre.isNotBlank() -> {
                if (country.isNotBlank()) params.append("&country=").append(country)
                "/v1/api/the-loai/$genre"
            }
            country.isNotBlank() -> "/v1/api/quoc-gia/$country"
            else -> "/v1/api/danh-sach/phim-moi-cap-nhat"
        }
        val text = Net.get("$API_KK$base?$params", 120_000, swr = true)
        val data = Net.decode<ListResponse>(text).data
        return BrowsePage(data?.items ?: emptyList(), data?.params?.pagination?.totalPages ?: 1)
    }

    suspend fun newlyUpdated(): List<Movie> {
        val text = Net.get("$API_KK/danh-sach/phim-moi-cap-nhat?page=1", 120_000, swr = true)
        return Net.decode<NewListResponse>(text).items
    }

    suspend fun detail(slug: String, ttlMs: Long = 300_000): DetailResponse {
        val text = Net.get("$API_KK/phim/$slug", ttlMs)
        return Net.decode<DetailResponse>(text)
    }

    /** Chi tiết phim theo nguồn: "VS" lấy từ VSMOV, còn lại từ KKPhim. */
    suspend fun detailBy(provider: String, slug: String): DetailResponse =
        if (provider == "VS") Net.decode<DetailResponse>(Net.get("$API_VS/phim/$slug", 300_000)) else detail(slug)

    suspend fun searchKK(keyword: String, limit: Int = 30): List<Movie> {
        val text = Net.get("$API_KK/v1/api/tim-kiem?keyword=${java.net.URLEncoder.encode(keyword, "UTF-8")}&limit=$limit", 60_000)
        return Net.decode<ListResponse>(text).data?.items ?: emptyList()
    }

    suspend fun searchVS(keyword: String): List<Movie> {
        val text = Net.get("$API_VS/tim-kiem?keyword=${java.net.URLEncoder.encode(keyword, "UTF-8")}", 60_000)
        return Net.decode<VsSearchResponse>(text).items
    }

    // ---- Dữ liệu admin (Worker) ----
    suspend fun homepageRows(): List<HomeRowConfig> =
        soft { Net.decode<HomeRowsResponse>(Net.get("$WORKER/homepage-rows", 300_000, swr = true)).rows } ?: emptyList()

    suspend fun customRows(): List<CustomRow> =
        soft { Net.decode<CustomRowsResponse>(Net.get("$WORKER/custom-rows", 300_000, swr = true)).rows } ?: emptyList()

    suspend fun recommended(): List<Movie> =
        soft { Net.decode<RecommendedResponse>(Net.get("$WORKER/recommended", 300_000, swr = true)).items } ?: emptyList()

    /** Ảnh + overview từng tập (TMDB, có bản dịch tiếng Việt do admin lưu). Key = số tập. */
    suspend fun episodeOverview(tmdbId: Long, season: Int, fresh: Boolean = false): Map<Int, EpisodeInfo> {
        val text = Net.get("$WORKER/episode-overview?tmdb_id=$tmdbId&season=$season", if (fresh) 0 else 600_000)
        return Net.decode<EpisodeOverviewResponse>(text).episodes.associateBy { it.episode_number }
    }

    fun image(path: String): String {
        if (path.isBlank()) return ""
        if (path.startsWith("http")) {
            val m = Regex("^https?://phimimg\\.com/(.+)$", RegexOption.IGNORE_CASE).find(path)
            return if (m != null) IMG_KK + m.groupValues[1] else path
        }
        return IMG_KK + path.trimStart('/')
    }
}
