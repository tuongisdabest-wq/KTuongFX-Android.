package com.ktuongfx.app.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.Movie
import com.ktuongfx.app.data.PersonHit
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.TmdbRepository
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.data.soft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class Hit(val movie: Movie, val provider: String)

class SearchViewModel(handle: SavedStateHandle) : ViewModel() {
    var query by mutableStateOf(handle.get<String>("q") ?: "")
        private set
    var hits by mutableStateOf<List<Hit>>(emptyList())
        private set
    var people by mutableStateOf<List<PersonHit>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Đã tìm xong ít nhất một lần cho từ khóa hiện tại. */
    var searched by mutableStateOf(false)
        private set
    var fromVs by mutableStateOf(false)
        private set
    var genre by mutableStateOf<String?>(null)
    var recents by mutableStateOf(Store.recentSearches())
        private set
    var bilingual by mutableStateOf<Set<String>>(emptySet())
        private set

    private var job: Job? = null

    init {
        viewModelScope.launch { bilingual = WorkerApi.bilingual()?.slugs ?: emptySet() }
        if (query.isNotBlank()) submit()
    }

    /** Thể loại phổ biến nhất trong kết quả (để lọc nhanh, không gọi lại mạng). */
    val genres: List<String>
        get() = hits.flatMap { h -> h.movie.category.map { it.name }.filter { it.isNotBlank() } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6).map { it.key }

    val filtered: List<Hit>
        get() = genre?.let { g -> hits.filter { h -> h.movie.category.any { it.name == g } } } ?: hits

    fun onQuery(q: String) {
        query = q
        job?.cancel()
        if (q.trim().length < 2) {
            hits = emptyList(); people = emptyList(); searched = false; error = null; loading = false
            return
        }
        job = viewModelScope.launch {
            delay(500)
            run(q.trim())
        }
    }

    /** Bấm tìm trên bàn phím hoặc chọn từ khóa gần đây: tìm ngay, không chờ. */
    fun submit(q: String = query) {
        query = q
        job?.cancel()
        if (q.trim().length < 2) return
        Store.addSearch(q)
        recents = Store.recentSearches()
        job = viewModelScope.launch { run(q.trim()) }
    }

    fun clear() {
        job?.cancel()
        query = ""
        hits = emptyList(); people = emptyList(); searched = false; error = null; loading = false; genre = null
    }

    fun removeRecent(q: String) {
        Store.removeSearch(q)
        recents = Store.recentSearches()
    }

    fun clearRecents() {
        Store.clearSearches()
        recents = emptyList()
    }

    private suspend fun run(q: String) {
        loading = true
        error = null
        genre = null
        try {
            coroutineScope {
                val peopleD = async {
                    soft { TmdbRepository.searchPeople(q) }.orEmpty()
                        .filter { !it.profile_path.isNullOrBlank() && (it.known_for_department == "Acting" || it.known_for_department == "Directing") }
                        .take(2)
                }
                var kk: List<Movie>? = null
                var failed = false
                try {
                    kk = Api.searchKK(q).filter { it.slug.isNotBlank() }.distinctBy { it.slug }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                }
                if (!kk.isNullOrEmpty()) {
                    hits = kk.map { Hit(it, "KK") }
                    fromVs = false
                } else {
                    // KKPhim không có kết quả: thử VSMOV như web.
                    val vs = soft { Api.searchVS(q) }.orEmpty().filter { it.slug.isNotBlank() }.distinctBy { it.slug }
                    hits = vs.map { Hit(it, "VS") }
                    fromVs = vs.isNotEmpty()
                    if (vs.isEmpty() && failed) error = "Không tìm được. Kiểm tra mạng rồi thử lại."
                }
                people = peopleD.await()
            }
            searched = true
        } finally {
            loading = false
        }
    }
}
