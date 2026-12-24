package com.ktuongfx.app.ui.account

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.FavItem
import com.ktuongfx.app.data.HistoryItem
import com.ktuongfx.app.data.Net
import com.ktuongfx.app.data.Session
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.asDouble
import com.ktuongfx.app.data.WorkerApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Một dòng lịch sử đã gộp từ server và từ máy. */
data class HistRow(
    val slug: String,
    val name: String,
    val poster: String,
    val source: String,
    val server: Int,
    val ep: Int,
    val provider: String,
    val epLabel: String,
    val posMs: Long,
    val durMs: Long,
    val at: Long,
    val fromLocal: Boolean
) {
    val progress: Float get() = if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
}

/** Gộp lịch sử server và lịch sử trong máy theo phim; cùng phim thì lấy bản mới hơn để hiển thị. */
fun mergeHistory(server: List<HistoryItem>, local: List<Store.HistEntry>): List<HistRow> {
    val map = LinkedHashMap<String, HistRow>()
    for (h in server) {
        val p = h.source_provider.ifBlank { "KK" }
        val ep = h.last_ep_idx.coerceAtLeast(0)
        map[h.movie_slug] = HistRow(
            slug = h.movie_slug, name = h.movie_name, poster = h.poster_url,
            source = p, server = 0, ep = ep, provider = p,
            epLabel = h.last_ep_name.ifBlank { "Tập ${ep + 1}" },
            posMs = ((h.current_time.asDouble() ?: 0.0) * 1000.0).toLong(), durMs = 0L,
            at = h.updated_at, fromLocal = false
        )
    }
    for (e in local) {
        val cur = map[e.slug]
        if (cur == null || e.at >= cur.at) {
            map[e.slug] = HistRow(
                slug = e.slug, name = e.name, poster = e.poster,
                source = e.source, server = e.server, ep = e.ep, provider = e.provider,
                epLabel = e.epLabel.ifBlank { "Tập ${e.ep + 1}" },
                posMs = e.pos, durMs = e.dur, at = e.at, fromLocal = true
            )
        }
    }
    return map.values.sortedByDescending { it.at }
}

class AccountViewModel : ViewModel() {
    var registerMode by mutableStateOf(false)
    var user by mutableStateOf("")
    var pass by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    var history by mutableStateOf<List<HistoryItem>>(emptyList())
        private set
    var favs by mutableStateOf<List<FavItem>>(emptyList())
        private set
    var listsLoading by mutableStateOf(false)
        private set

    /** Lịch sử lưu trong máy (có cả khi chưa đăng nhập). */
    var localHistory by mutableStateOf<List<Store.HistEntry>>(emptyList())
        private set

    /** Các phim đang được ẩn tạm (chờ hết thời gian "Hoàn tác" mới xóa hẳn). */
    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set

    init {
        loadLocal()
    }

    fun loadLocal() {
        localHistory = Store.history()
    }

    /** Danh sách lịch sử đã gộp (server + máy), bỏ các mục đang ẩn. */
    fun rows(): List<HistRow> = mergeHistory(history, localHistory).filter { it.slug !in hidden }

    /**
     * Trước khi mở phim từ lịch sử: tin vị trí trong máy; chỉ khi máy chưa có vị trí của tập đó
     * thì lấy phút từ server để player tua đúng chỗ.
     */
    fun prepareOpen(r: HistRow) {
        if (r.posMs > 0 && Store.getPosition(r.slug, r.source, r.server, r.ep) <= 0L) {
            Store.savePosition(r.slug, r.source, r.server, r.ep, r.posMs, Store.getDuration(r.slug, r.source, r.server, r.ep))
        }
    }

    fun submit() {
        if (busy) return
        val u = user.trim()
        if (u.isBlank() || pass.isBlank()) {
            error = "Nhập đủ tên đăng nhập và mật khẩu."
            return
        }
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val r = if (registerMode) WorkerApi.register(u, pass) else WorkerApi.login(u, pass)
                if (r.token.isBlank()) {
                    error = r.detail.ifBlank { "Chưa đăng nhập được, thử lại." }
                } else {
                    Session.applyAuth(r)
                    pass = ""
                    pushLocalHistory(Session.token)
                    refreshAll()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = WorkerApi.friendly(e)
            }
            busy = false
        }
    }

    fun refreshAll() {
        val t = Session.token
        if (t.isBlank()) return
        listsLoading = true
        viewModelScope.launch {
            try {
                history = WorkerApi.history(t)
                favs = WorkerApi.favorites(t)
                Session.loadFavorites()
                // Đồng bộ tên/ảnh mới nhất từ server.
                val p = WorkerApi.profile(t)
                Session.applyProfile(p.display_name, p.avatar_url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Session.onUnauthorized(e)
            }
            listsLoading = false
        }
    }

    fun logout() {
        Session.logout()
        history = emptyList()
        favs = emptyList()
        user = ""
        pass = ""
    }

    /** Vừa đăng nhập: đẩy các phim đã xem lúc chưa đăng nhập lên server (không ghi đè bản server mới hơn). */
    private suspend fun pushLocalHistory(t: String) {
        val local = Store.history()
        if (local.isEmpty() || t.isBlank()) return
        val server = try {
            WorkerApi.history(t)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        val bySlug = server.associateBy { it.movie_slug }
        // Đẩy từ cũ tới mới để thứ tự "xem gần nhất" trên server vẫn đúng.
        for (en in local.take(30).reversed()) {
            val sv = bySlug[en.slug]
            if (sv != null && sv.updated_at >= en.at) continue
            try {
                WorkerApi.postHistory(
                    t, en.slug, en.name, en.poster, if (en.provider == "VS") "VS" else "KK",
                    en.pos / 1000.0, en.ep, en.epLabel
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
            }
        }
    }

    /** Ẩn tạm một mục để hiện thông báo "Hoàn tác". */
    fun hide(slug: String) {
        hidden = hidden + slug
    }

    fun unhide(slug: String) {
        hidden = hidden - slug
    }

    /** Hết thời gian hoàn tác: xóa hẳn trong máy và (nếu đã đăng nhập) trên server; server lỗi thì khôi phục danh sách server. */
    fun commitDelete(slug: String) {
        Store.removeHistory(slug)
        loadLocal()
        val before = history
        history = history.filter { it.movie_slug != slug }
        hidden = hidden - slug
        val t = Session.token
        if (t.isBlank()) return
        viewModelScope.launch {
            try {
                WorkerApi.deleteHistory(t, slug)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                history = before
                message = "Chưa xóa được lịch sử. " + WorkerApi.friendly(e)
            }
        }
    }

    fun deleteAll() {
        val before = history
        for (e in Store.history()) Store.removeHistory(e.slug)
        loadLocal()
        history = emptyList()
        val t = Session.token
        if (t.isBlank()) return
        viewModelScope.launch {
            try {
                WorkerApi.deleteHistory(t, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                history = before
                message = "Chưa xóa được lịch sử. " + WorkerApi.friendly(e)
            }
        }
    }

    fun saveName(name: String) {
        val t = Session.token
        viewModelScope.launch {
            try {
                WorkerApi.updateProfile(t, name.trim(), Session.avatarUrl)
                Session.applyProfile(name.trim(), Session.avatarUrl)
                message = "Đã đổi tên hiển thị."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = WorkerApi.friendly(e)
            }
        }
    }

    fun uploadAvatar(context: Context, uri: Uri) {
        val t = Session.token
        if (t.isBlank() || busy) return
        busy = true
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { shrink(context, uri) }
                if (bytes == null) {
                    message = "Không đọc được ảnh."
                } else {
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    val url = WorkerApi.uploadAvatar(t, b64, "avatar.jpg")
                    WorkerApi.updateProfile(t, Session.displayName, url)
                    Session.applyProfile(Session.displayName, url)
                    message = "Đã đổi ảnh đại diện."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = WorkerApi.friendly(e)
            }
            busy = false
        }
    }

    /** Thu nhỏ ảnh về tối đa ~1024px, nén JPEG để upload nhẹ. */
    private fun shrink(context: Context, uri: Uri): ByteArray? {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    fun clearCache() {
        Net.clearCache()
        message = "Đã xóa bộ nhớ đệm."
    }
}
