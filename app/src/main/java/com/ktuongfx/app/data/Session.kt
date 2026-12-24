package com.ktuongfx.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Phiên đăng nhập (token lưu mã hóa nếu thiết bị hỗ trợ) + danh sách yêu thích của người dùng. */
object Session {
    private var prefs: SharedPreferences? = null

    /** Hoàn tất khi đã đọc xong token từ kho mã hóa (chạy luồng nền lúc mở app). */
    private val ready = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Chờ token nạp xong trước khi đọc [token] ở các thao tác chạy ngay lúc mở app. */
    suspend fun awaitReady() = ready.await()

    var token by mutableStateOf("")
        private set
    var username by mutableStateOf("")
        private set
    var displayName by mutableStateOf("")
        private set
    var avatarUrl by mutableStateOf("")
        private set

    /** Slug các phim đã thích. */
    var favorites by mutableStateOf<Set<String>>(emptySet())
        private set

    val loggedIn: Boolean get() = token.isNotBlank()
    val shownName: String get() = displayName.ifBlank { username }

    fun init(context: Context) {
        val app = context.applicationContext
        // Mở kho mã hóa ở luồng nền để không làm chậm lúc khởi động.
        Thread {
            val p = try {
                val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                EncryptedSharedPreferences.create(
                    app, "ktuongfx_secure", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                app.getSharedPreferences("ktuongfx_session", Context.MODE_PRIVATE)
            }
            prefs = p
            token = p.getString("token", "") ?: ""
            username = p.getString("username", "") ?: ""
            displayName = p.getString("display_name", "") ?: ""
            avatarUrl = p.getString("avatar_url", "") ?: ""
            ready.complete(Unit)
        }.start()
    }

    private fun persist() {
        prefs?.edit()
            ?.putString("token", token)
            ?.putString("username", username)
            ?.putString("display_name", displayName)
            ?.putString("avatar_url", avatarUrl)
            ?.apply()
    }

    fun applyAuth(r: AuthResponse) {
        token = r.token
        username = r.username
        displayName = r.display_name
        avatarUrl = r.avatar_url
        persist()
    }

    fun applyProfile(name: String, avatar: String) {
        displayName = name
        avatarUrl = avatar
        persist()
    }

    fun logout() {
        token = ""
        username = ""
        displayName = ""
        avatarUrl = ""
        favorites = emptySet()
        persist()
    }

    /** Phiên hết hạn (401) thì đăng xuất. */
    fun onUnauthorized(e: Exception) {
        if (e is HttpException && e.code == 401) logout()
    }

    suspend fun loadFavorites() {
        awaitReady()
        val t = token
        if (t.isBlank()) return
        try {
            favorites = WorkerApi.favorites(t).map { it.movie_slug }.toSet()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            onUnauthorized(e)
        }
    }

    /** @return true = đang thích sau khi bấm, null = lỗi. */
    suspend fun toggleFavorite(slug: String, name: String, poster: String, provider: String): Boolean? {
        awaitReady()
        val t = token
        if (t.isBlank()) return null
        return try {
            val now = WorkerApi.toggleFavorite(t, slug, name, poster, provider)
            favorites = if (now) favorites + slug else favorites - slug
            now
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            onUnauthorized(e)
            null
        }
    }
}
