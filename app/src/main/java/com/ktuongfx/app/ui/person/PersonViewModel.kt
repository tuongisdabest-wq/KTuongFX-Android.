package com.ktuongfx.app.ui.person

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.Availability
import com.ktuongfx.app.data.CreditItem
import com.ktuongfx.app.data.PersonDetail
import com.ktuongfx.app.data.TmdbRepository
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.data.hasLatin
import com.ktuongfx.app.data.soft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class PersonViewModel(handle: SavedStateHandle) : ViewModel() {
    val id: Long = handle.get<Long>("id") ?: 0L

    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var person by mutableStateOf<PersonDetail?>(null)
        private set
    var credits by mutableStateOf<List<CreditItem>>(emptyList())
        private set

    /** Đang kiểm tra phim nào có nguồn xem. */
    var checking by mutableStateOf(true)
        private set

    /** Tiểu sử đang hiển thị (tiếng Việt nếu có). */
    var bio by mutableStateOf("")
        private set

    /** true = bio đang hiển thị là bản gốc tiếng Anh, có thể bấm dịch. */
    var canTranslate by mutableStateOf(false)
        private set
    private var bioEn = ""

    var translating by mutableStateOf(false)
        private set

    /** Đã dịch xong nhưng chưa lưu lên Worker. */
    var unsaved by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        load()
    }

    fun retry() {
        loading = true
        error = null
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val p = soft { TmdbRepository.getPerson(id, "vi-VN") }
            if (p == null) {
                error = "Không tải được thông tin. Kiểm tra mạng rồi thử lại."
                loading = false
                return@launch
            }
            person = p
            val candidates = p.combined_credits?.cast.orEmpty()
                .filter { !it.poster_path.isNullOrBlank() && !(it.title ?: it.name).isNullOrBlank() && !Availability.isShow(it) }
                .distinctBy { it.id }
                .sortedByDescending { it.popularity }
                .take(40)
            // Chạy riêng để tiểu sử hiện ngay, không chờ kiểm tra nguồn.
            viewModelScope.launch {
                val enTitles = soft { TmdbRepository.getPerson(id, "en-US") }?.combined_credits?.cast.orEmpty()
                    .mapNotNull { c -> (c.title ?: c.name)?.let { c.id to it } }
                    .toMap()
                credits = Availability.filter(candidates, enTitles)
                checking = false
            }
            bio = p.biography.trim()
            loading = false

            // Tên bị trả bằng Hangul/Kana/Hán tự thì lấy tên chữ Latin (bản en-US).
            if (!hasLatin(p.name)) {
                soft { TmdbRepository.getPerson(id, "en-US") }?.name?.takeIf { hasLatin(it) }?.let { person = p.copy(name = it) }
            }

            if (bio.isBlank()) {
                // TMDB chưa có tiểu sử tiếng Việt: lấy bản tiếng Anh, có bản dịch lưu sẵn thì dùng.
                val en = soft { TmdbRepository.getPerson(id, "en-US") }?.biography?.trim().orEmpty()
                if (en.isNotBlank()) {
                    bioEn = en
                    val cached = WorkerApi.bioCached(id, en)
                    if (cached != null) {
                        bio = cached
                    } else {
                        bio = en
                        canTranslate = true
                    }
                }
            }
        }
    }

    fun translate() {
        if (translating || bioEn.isBlank()) return
        translating = true
        message = null
        viewModelScope.launch {
            try {
                val vi = WorkerApi.translateBio(id, bioEn)
                if (vi != null) {
                    bio = vi
                    canTranslate = false
                    unsaved = true
                } else {
                    message = "Dịch chưa được, thử lại sau."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = WorkerApi.friendly(e)
            }
            translating = false
        }
    }

    fun save() {
        if (!unsaved) return
        viewModelScope.launch {
            val ok = WorkerApi.saveBio(id, bioEn, bio)
            if (ok) unsaved = false
            message = if (ok) "Đã lưu bản dịch." else "Lưu chưa được, thử lại sau."
        }
    }
}
