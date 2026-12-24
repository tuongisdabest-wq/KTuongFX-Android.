package com.ktuongfx.app.ui.cdn

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.CdnRepository
import com.ktuongfx.app.data.CdnTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class CdnViewModel : ViewModel() {
    var items by mutableStateOf<List<CdnTitle>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    init { load(false) }

    fun refresh() = load(true)

    private fun load(force: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            refreshing = force
            error = null
            try {
                val base = CdnRepository.titles(force)
                if (items.isEmpty()) items = base
                loading = false
                val gate = Semaphore(6)
                items = coroutineScope {
                    base.map { async { gate.withPermit { CdnRepository.withTmdb(it) } } }.awaitAll()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Không tải được danh sách"
            }
            loading = false
            refreshing = false
        }
    }
}
