package com.ktuongfx.app.ui.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.Catalog
import com.ktuongfx.app.data.ErrorText
import com.ktuongfx.app.data.Movie
import com.ktuongfx.app.data.dedupeSeries
import com.ktuongfx.app.data.soft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Màn Khám phá: lọc theo loại phim, thể loại, quốc gia và sắp xếp; tải thêm khi cuộn tới cuối. */
class BrowseViewModel(saved: SavedStateHandle) : ViewModel() {
    var type by mutableStateOf(saved.get<String>("type").orEmpty())
        private set
    var genre by mutableStateOf(saved.get<String>("genre").orEmpty())
        private set
    var country by mutableStateOf(saved.get<String>("country").orEmpty())
        private set
    /** Năm phát hành (rỗng = tất cả). */
    var year by mutableStateOf("")
        private set
    var genreName by mutableStateOf("")
        private set
    var countryName by mutableStateOf("")
        private set

    /** "modified.time" (mới cập nhật) hoặc "year" (năm phát hành mới nhất). */
    var sort by mutableStateOf("modified.time")
        private set

    var items by mutableStateOf<List<Movie>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var endReached by mutableStateOf(false)
        private set

    private var page = 0
    private var raw = emptyList<Movie>()
    private var job: Job? = null

    init {
        // Tên hiển thị cho slug được truyền vào từ trang chủ.
        viewModelScope.launch {
            if (genre.isNotBlank()) genreName = soft { Catalog.genres() }?.firstOrNull { it.slug == genre }?.name ?: genre
            if (country.isNotBlank()) countryName = soft { Catalog.countries() }?.firstOrNull { it.slug == country }?.name ?: country
        }
        reload()
    }

    fun changeType(t: String) { if (t != type) { type = t; reload() } }
    fun setGenre(slug: String, name: String) { genre = slug; genreName = name; reload() }
    fun setCountry(slug: String, name: String) { country = slug; countryName = name; reload() }
    fun changeYear(y: String) { if (y != year) { year = y; reload() } }
    fun changeSort(s: String) { if (s != sort) { sort = s; reload() } }

    fun reload() {
        job?.cancel()
        page = 0
        raw = emptyList()
        items = emptyList()
        endReached = false
        error = null
        loading = false
        loadMore()
    }

    fun loadMore() {
        if (loading || endReached) return
        loading = true
        error = null
        job = viewModelScope.launch {
            try {
                val next = page + 1
                val r = Api.browse(type, genre, country, sort, next, year = year)
                page = next
                raw = (raw + r.items.filter { it.slug.isNotBlank() }).distinctBy { it.slug }
                // Mỗi bộ chỉ hiện 1 mục (Phần 1, Phần 2... gộp lại, ưu tiên phần mới nhất).
                items = dedupeSeries(raw)
                endReached = r.items.isEmpty() || next >= r.totalPages
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = ErrorText.of(e)
            } finally {
                loading = false
            }
        }
    }
}
