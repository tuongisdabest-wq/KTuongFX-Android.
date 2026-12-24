package com.ktuongfx.app.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/** Các endpoint riêng của Worker (song ngữ, sub admin, lịch chiếu, dịch overview, tài khoản…). */
object WorkerApi {
    // ---------- Song ngữ ----------
    class Bilingual(val slugs: Set<String>, val tmdbIds: Set<String>)

    @Volatile
    private var bilingualMem: Bilingual? = null

    /** Danh sách phim VSMOV có sub rời (Worker quét sẵn). null = không lấy được. */
    suspend fun bilingual(): Bilingual? {
        bilingualMem?.let { return it }
        val r = soft { Net.decode<BilingualResponse>(Net.get("$WORKER/bilingual-slugs", 600_000, swr = true)) } ?: return null
        val b = Bilingual(r.slugs.toSet(), r.tmdbIds.mapNotNull { it.asText() }.toSet())
        bilingualMem = b
        return b
    }

    suspend fun bilingualOverride(): BilingualOverrideResponse? =
        soft { Net.decode<BilingualOverrideResponse>(Net.get("$WORKER/bilingual-override", 300_000, swr = true)) }

    suspend fun favActors(): List<FavActor> =
        soft { Net.decode<FavActorsResponse>(Net.get("$WORKER/actors", 300_000, swr = true)).items } ?: emptyList()

    // ---------- Phụ đề admin ----------
    suspend fun customSubtitles(slug: String): List<CustomSubItem> =
        soft { Net.decode<CustomSubResponse>(Net.get("$WORKER/custom-subtitles?movie_slug=${enc(slug)}", 300_000)).items }
            ?: emptyList()

    // ---------- Lịch chiếu ----------
    suspend fun schedule(offset: Int): List<ScheduleItem> =
        Net.decode<ScheduleResponse>(Net.get("$WORKER/api/lich-chieu?offset=$offset", 300_000)).items

    // ---------- Bảo trì ----------
    suspend fun maintenance(): MaintenanceResponse? =
        soft { Net.decode<MaintenanceResponse>(Net.get("$WORKER/maintenance")) }

    // ---------- Dịch overview từng tập ----------
    /** Tối đa ~15 tập mỗi lượt. Lỗi mạng/giới hạn -> ném HttpException. */
    suspend fun translateBatch(tmdbId: Long, season: Int, eps: List<Pair<Int, String>>): List<BatchResult> {
        val body = buildJsonObject {
            put("tmdb_id", tmdbId)
            put("season_number", season)
            put("episodes", buildJsonArray {
                eps.forEach { (n, t) ->
                    add(buildJsonObject {
                        put("episode_number", n)
                        put("text", t)
                    })
                }
            })
        }
        return Net.decode<BatchResponse>(Net.postJson("$WORKER/translate-groq-batch", body.toString())).results
    }

    /** triples: (số tập, bản gốc tiếng Anh, bản dịch). */
    suspend fun saveEpisodeTranslations(tmdbId: Long, season: Int, triples: List<Triple<Int, String, String>>): Boolean {
        val body = buildJsonObject {
            put("tmdb_id", tmdbId)
            put("season_number", season)
            put("episodes", buildJsonArray {
                triples.forEach { (n, src, vi) ->
                    add(buildJsonObject {
                        put("episode_number", n)
                        put("source_text", src)
                        put("overview_vi", vi)
                    })
                }
            })
        }
        val r = Net.postJson("$WORKER/save-episode-translations", body.toString())
        return Net.json.parseToJsonElement(r).jsonObject["success"]?.jsonPrimitive?.contentOrNull == "true"
    }

    // ---------- Tiểu sử diễn viên ----------
    suspend fun bioCached(personId: Long, text: String): String? = soft {
        val body = buildJsonObject {
            put("person_id", personId)
            put("text", text)
            put("check_only", true)
        }
        Net.decode<BioResponse>(Net.postJson("$WORKER/translate-actor-bio", body.toString())).bio_vi?.takeIf { it.isNotBlank() }
    }

    /** Dịch tiểu sử. Trả null nếu Groq lỗi/bản dịch fallback. */
    suspend fun translateBio(personId: Long, text: String): String? {
        val body = buildJsonObject {
            put("person_id", personId)
            put("text", text)
        }
        val r = Net.decode<BioResponse>(Net.postJson("$WORKER/translate-actor-bio", body.toString()))
        return if (r.fallback) null else r.bio_vi?.takeIf { it.isNotBlank() }
    }

    suspend fun saveBio(personId: Long, text: String, bioVi: String): Boolean = soft {
        val body = buildJsonObject {
            put("person_id", personId)
            put("text", text)
            put("bio_vi", bioVi)
        }
        Net.postJson("$WORKER/save-actor-bio", body.toString())
        true
    } ?: false

    // ---------- Tài khoản ----------
    private fun errorOf(e: HttpException): String {
        val o = try { Net.json.parseToJsonElement(e.body).jsonObject } catch (e: Exception) { null }
        val code = o?.get("error")?.jsonPrimitive?.contentOrNull
        val detail = o?.get("detail")?.jsonPrimitive?.contentOrNull
        return when (code) {
            "wrong_credentials" -> "Sai tên đăng nhập hoặc mật khẩu."
            "username_taken" -> "Tên đăng nhập đã có người dùng."
            "invalid_username", "invalid_password" -> detail ?: "Thông tin chưa hợp lệ."
            "missing_credentials" -> "Nhập đủ tên đăng nhập và mật khẩu."
            "unauthorized" -> "Phiên đăng nhập đã hết hạn."
            else -> if (e.code >= 500) ErrorText.BUSY else detail ?: ErrorText.of(e)
        }
    }

    fun friendly(e: Exception): String = when (e) {
        is HttpException -> errorOf(e)
        else -> ErrorText.of(e)
    }

    private suspend fun authCall(path: String, user: String, pass: String): AuthResponse {
        val body = buildJsonObject {
            put("username", user)
            put("password", pass)
        }
        return Net.decode<AuthResponse>(Net.postJson("$WORKER$path", body.toString()))
    }

    suspend fun login(user: String, pass: String) = authCall("/login-user", user, pass)
    suspend fun register(user: String, pass: String) = authCall("/register", user, pass)

    suspend fun profile(token: String): AuthResponse =
        Net.decode<AuthResponse>(Net.getAuth("$WORKER/user/profile", token))

    suspend fun updateProfile(token: String, displayName: String, avatarUrl: String) {
        val body = buildJsonObject {
            put("display_name", displayName)
            put("avatar_url", avatarUrl)
        }
        Net.postJson("$WORKER/user/profile", body.toString(), token)
    }

    suspend fun uploadAvatar(token: String, base64: String, filename: String): String {
        val body = buildJsonObject {
            put("dataBase64", base64)
            put("filename", filename)
        }
        return Net.decode<UrlResponse>(Net.postJson("$WORKER/user/upload-avatar", body.toString(), token)).url
    }

    suspend fun history(token: String): List<HistoryItem> =
        Net.decode<HistoryResponse>(Net.getAuth("$WORKER/history", token)).items

    suspend fun postHistory(
        token: String, slug: String, name: String, poster: String, provider: String,
        seconds: Double, epIdx: Int, epName: String
    ) {
        val body = buildJsonObject {
            put("movie_slug", slug)
            put("movie_name", name)
            put("poster_url", poster)
            put("source_provider", provider)
            put("current_time", seconds)
            put("ep_idx", epIdx)
            put("ep_name", epName)
        }
        Net.postJson("$WORKER/history", body.toString(), token)
    }

    suspend fun deleteHistory(token: String, slug: String?) {
        val q = if (slug != null) "?movie_slug=${enc(slug)}" else ""
        Net.delete("$WORKER/history$q", token)
    }

    suspend fun favorites(token: String): List<FavItem> =
        Net.decode<FavResponse>(Net.getAuth("$WORKER/favorites", token)).items

    /** @return trạng thái yêu thích mới. */
    suspend fun toggleFavorite(token: String, slug: String, name: String, poster: String, provider: String): Boolean {
        val body = buildJsonObject {
            put("movie_slug", slug)
            put("movie_name", name)
            put("poster_url", poster)
            put("source_provider", provider)
        }
        return Net.decode<ToggleResponse>(Net.postJson("$WORKER/favorites/toggle", body.toString(), token)).is_favorite
    }
}

@Suppress("unused")
private fun JsonObject.str(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
