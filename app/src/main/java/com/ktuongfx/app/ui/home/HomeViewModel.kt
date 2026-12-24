package com.ktuongfx.app.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ktuongfx.app.data.Api
import com.ktuongfx.app.data.CustomRow
import com.ktuongfx.app.data.ErrorText
import com.ktuongfx.app.data.HOME_ROWS
import com.ktuongfx.app.data.FavActor
import com.ktuongfx.app.data.HeroCandidate
import com.ktuongfx.app.data.HeroRepository
import com.ktuongfx.app.data.HeroSlide
import com.ktuongfx.app.data.HomeRowConfig
import com.ktuongfx.app.data.Movie
import com.ktuongfx.app.data.Net
import com.ktuongfx.app.data.Store
import com.ktuongfx.app.data.TMDB_IMG_W342
import com.ktuongfx.app.data.WorkerApi
import com.ktuongfx.app.data.TmdbRepository
import com.ktuongfx.app.data.TMDB_IMG_W780
import com.ktuongfx.app.data.dedupeSeries
import com.ktuongfx.app.data.limitAnimation
import com.ktuongfx.app.data.sortByPopularity
import com.ktuongfx.app.data.toMatchInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Một hàng phim trên trang chủ (từ cấu hình admin hoặc bộ mặc định). */
data class HomeSection(
    val key: String,
    val title: String,
    val movies: List<Movie>,
    val error: String?,
    val layout: String,
    val rank: Boolean,
    val config: HomeRowConfig? = null,
    /** Hàng "Diễn viên yêu thích" (admin chọn) dùng danh sách này thay cho movies. */
    val actors: List<FavActor> = emptyList()
) {
    val hasContent: Boolean get() = movies.isNotEmpty() || actors.isNotEmpty()
}

/** Vị trí chèn hàng tùy chỉnh do admin đặt. */
private class Placed(val position: String, val afterRowIndex: Int, val section: HomeSection)

private val DEFAULT_CONFIGS = HOME_ROWS.map {
    HomeRowConfig(title = it.title, type = it.type, slug = it.slug, limit = 12)
}

class HomeViewModel : ViewModel() {
    /** Danh sách phim trong Hero (đủ hết để lướt); dữ liệu từng slide tải dần. */
    val heroCands = mutableStateListOf<HeroCandidate>()
    val heroSlides = mutableStateMapOf<String, HeroSlide>()
    var heroLoading by mutableStateOf(true)
        private set
    var heroError by mutableStateOf<String?>(null)
        private set

    /** Slug phim có sub rời (Worker quét sẵn) -> hiện badge "Song ngữ". */
    var bilingual by mutableStateOf<Set<String>>(emptySet())
        private set

    /** "Đang xem dở" (lưu cục bộ). */
    var continueList by mutableStateOf<List<Store.HistEntry>>(emptyList())
        private set

    var sections by mutableStateOf<List<HomeSection>>(emptyList())
        private set
    var rowsLoading by mutableStateOf(true)
        private set

    /** slug -> URL poster TMDB (chỉ có khi ghép chắc chắn, có tính cả admin override). */
    val posters = mutableStateMapOf<String, String>()

    /** slug -> URL ảnh nền ngang TMDB (dùng cho các hàng layout ngang), cùng điều kiện ghép chắc chắn như poster. */
    val backdrops = mutableStateMapOf<String, String>()

    /** slug đã ghép TMDB xong (dù có ảnh hay không) -> hàng ngang biết lúc nào nên dùng ảnh dự phòng của KKPhim. */
    val resolved = mutableStateMapOf<String, Boolean>()

    var refreshing by mutableStateOf(false)
        private set

    private var heroJob: Job? = null
    private var rowsJob: Job? = null
    private var heroGen = 0
    private var rowsGen = 0
    private val posterGate = Semaphore(4)
    private val heroGate = Semaphore(2)
    private val heroBuilding = HashSet<String>()

    init {
        loadHero()
        loadRows()
        refreshContinue()
        viewModelScope.launch { bilingual = WorkerApi.bilingual()?.slugs ?: emptySet() }
    }

    fun refreshContinue() {
        continueList = Store.history().filter { it.progress in 0.02f..0.95f }.take(15)
    }

    fun removeContinue(slug: String) {
        Store.removeHistory(slug)
        refreshContinue()
    }

    /** Kéo xuống để tải lại: bỏ cache ngắn hạn + cache ghép TMDB để lấy cấu hình admin mới nhất. */
    fun refresh() {
        if (refreshing) return
        Net.clearCache()
        TmdbRepository.invalidate()
        refreshing = true
        heroSlides.clear()
        heroBuilding.clear()
        resolved.clear()
        loadHero()
        loadRows()
        viewModelScope.launch {
            listOfNotNull(heroJob, rowsJob).joinAll()
            refreshing = false
        }
    }

    fun retryHero() = loadHero()

    fun retryRow(section: HomeSection) {
        val c = section.config ?: return
        val gen = rowsGen
        viewModelScope.launch {
            val (movies, err) = fetchRow(c)
            update(section.key) { it.copy(movies = movies, error = err) }
            if (movies.isNotEmpty()) resolvePosters(movies, gen)
        }
    }

    private fun loadHero() {
        val gen = ++heroGen
        heroJob?.cancel()
        heroJob = viewModelScope.launch {
            heroLoading = heroCands.isEmpty()
            heroError = null
            try {
                val cands = HeroRepository.candidates()
                if (gen != heroGen) return@launch
                heroCands.clear()
                heroCands.addAll(cands)
                if (cands.isEmpty()) heroError = "Không có banner nào để hiển thị."
                ensureHero(0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == heroGen && heroCands.isEmpty()) {
                    heroError = "Không tải được banner. Kiểm tra mạng rồi thử lại."
                }
            } finally {
                if (gen == heroGen) heroLoading = false
            }
        }
    }

    /** Tải slide ở trang [page] và 2 trang kế tiếp (không tải hết một lúc). */
    fun ensureHero(page: Int) {
        val gen = heroGen
        for (i in page..page + 2) {
            val c = heroCands.getOrNull(i) ?: continue
            if (heroSlides.containsKey(c.slug) || !heroBuilding.add(c.slug)) continue
            viewModelScope.launch {
                heroGate.withPermit {
                    val slide = try {
                        HeroRepository.buildSlide(c)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    if (gen == heroGen) {
                        if (slide != null) heroSlides[c.slug] = slide
                        else heroCands.removeAll { it.slug == c.slug } // slide lỗi thì bỏ hẳn
                        if (heroLoading) heroLoading = false
                    }
                    heroBuilding.remove(c.slug)
                }
            }
        }
    }

    private fun update(key: String, block: (HomeSection) -> HomeSection) {
        sections = sections.map { if (it.key == key) block(it) else it }
    }

    private suspend fun fetchRow(c: HomeRowConfig): Pair<List<Movie>, String?> = try {
        // Hàng không phải hoạt hình: lấy dư hơn để sau khi hạn chế hoạt hình vẫn đủ phim người đóng.
        val animRow = c.slug.contains("hoat-hinh") || c.slug.contains("hoathinh") || c.slug.contains("anime")
        val raw = Api.list(c.type, c.slug, (c.limit * (if (animRow) 2 else 3)).coerceIn(12, if (animRow) 40 else 48))
        val excluded = c.excludedSlugs.toSet()
        var items = raw.filter { it.slug.isNotBlank() && it.slug !in excluded }.distinctBy { it.slug }
        if (c.popularity) items = sortByPopularity(items)
        items = dedupeSeries(items)
        // Mỗi hàng chỉ 1-2 phim hoạt hình, ưu tiên phim mới và phim người đóng (hàng hoạt hình thì giữ nguyên).
        if (!animRow) items = limitAnimation(items)
        items.take(c.limit.coerceIn(4, 24)) to null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList<Movie>() to ErrorText.of(e)
    }

    private fun customSection(i: Int, r: CustomRow) = HomeSection(
        key = "custom:$i:${r.id}",
        title = r.title,
        movies = dedupeSeries(r.items.filter { it.slug.isNotBlank() }.distinctBy { it.slug }).take(30),
        error = null,
        layout = r.layout,
        rank = false
    )

    private fun loadRows() {
        val gen = ++rowsGen
        rowsJob?.cancel()
        rowsJob = viewModelScope.launch {
            rowsLoading = sections.isEmpty()
            try {
                coroutineScope {
                    val cfgD = async { Api.homepageRows() }
                    val customD = async { Api.customRows() }
                    val recD = async { Api.recommended() }
                    val bilD = async { WorkerApi.bilingualOverride() }
                    val actD = async { WorkerApi.favActors() }

                    val configs = cfgD.await()
                        .filter { !it.hidden && it.slug.isNotBlank() }
                        .ifEmpty { DEFAULT_CONFIGS }
                    val customs = customD.await()
                        .withIndex()
                        .filter { !it.value.hidden && it.value.items.isNotEmpty() }
                    val rec = dedupeSeries(recD.await().filter { it.slug.isNotBlank() }.distinctBy { it.slug })

                    val bil = bilD.await()
                    val favActors = actD.await().filter { it.name.isNotBlank() }
                    val placed = buildList<Placed> {
                        customs.forEach { add(Placed(it.value.position, it.value.afterRowIndex, customSection(it.index, it.value))) }
                        val bilMovies = dedupeSeries(bil?.items?.filter { it.slug.isNotBlank() }?.distinctBy { it.slug } ?: emptyList()).take(30)
                        if (bil != null && bilMovies.isNotEmpty()) {
                            add(Placed(bil.position, bil.afterRowIndex, HomeSection("bilingual", "Phim song ngữ", bilMovies, null, "vertical", false)))
                        }
                        favActors.groupBy { it.position to it.afterRowIndex }.forEach { (k, list) ->
                            add(Placed(k.first, k.second, HomeSection("actors:${k.first}:${k.second}", "Diễn viên yêu thích", emptyList(), null, "actors", false, null, list)))
                        }
                    }

                    val known = setOf("top", "after_recommended", "middle_rows")
                    fun placedAt(pred: (Placed) -> Boolean) = placed.filter(pred).map { it.section }

                    val skeleton = buildList<HomeSection> {
                        addAll(placedAt { it.position == "top" })
                        if (rec.isNotEmpty()) {
                            add(HomeSection("rec", "Đề xuất cho bạn", rec.take(20), null, "vertical", true))
                        }
                        addAll(placedAt { it.position == "after_recommended" })
                        configs.forEachIndexed { i, c ->
                            add(
                                HomeSection(
                                    key = "row:${c.type}:${c.slug}:$i",
                                    title = c.title.ifBlank { c.slug },
                                    movies = emptyList(),
                                    error = null,
                                    layout = c.layout,
                                    rank = c.rank,
                                    config = c
                                )
                            )
                            addAll(placedAt { it.position == "middle_rows" && it.afterRowIndex == i + 1 })
                        }
                        addAll(placedAt { it.position == "bottom" || it.position !in known })
                    }

                    if (gen != rowsGen) return@coroutineScope
                    // Tải lại: giữ nội dung cũ của hàng nào chưa có dữ liệu mới.
                    val old = sections.associateBy { it.key }
                    sections = skeleton.map { s -> if (!s.hasContent) (old[s.key] ?: s) else s }

                    // Poster cho các hàng có sẵn dữ liệu (đề xuất, hàng tùy chỉnh).
                    skeleton.filter { it.movies.isNotEmpty() }.forEach { resolvePosters(it.movies, gen) }

                    val gate = Semaphore(3)
                    skeleton.filter { it.config != null }.forEach { s ->
                        launch {
                            gate.withPermit {
                                val (movies, err) = fetchRow(s.config!!)
                                if (gen == rowsGen) {
                                    update(s.key) { it.copy(movies = movies.ifEmpty { it.movies }, error = err) }
                                    if (movies.isNotEmpty()) resolvePosters(movies, gen)
                                }
                            }
                        }
                    }
                }
            } finally {
                if (gen == rowsGen) rowsLoading = false
            }
        }
    }

    /**
     * Ghép TMDB để lấy poster (đi qua cùng đường resolveMatch nên áp dụng /tmdb-override của admin).
     * Chỉ đổi poster khi chắc chắn: có override/tmdb.id sẵn (trusted) hoặc khớp theo tên + năm.
     */
    private fun resolvePosters(movies: List<Movie>, gen: Int) {
        for (m in movies) {
            if (resolved.containsKey(m.slug)) continue
            viewModelScope.launch {
                posterGate.withPermit {
                    if (gen == rowsGen) {
                        try {
                            val input = m.toMatchInput()
                            val match = TmdbRepository.resolveMatch(input)
                            val path = match?.posterPath
                            val wide = match?.backdropPath
                            if (match != null && TmdbRepository.isConfident(input, match) &&
                                (match.trusted || m.year.isNotBlank())
                            ) {
                                if (!path.isNullOrBlank()) posters[m.slug] = "$TMDB_IMG_W342$path"
                                if (!wide.isNullOrBlank()) backdrops[m.slug] = "$TMDB_IMG_W780$wide"
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // bỏ qua: giữ ảnh KKPhim
                        } finally {
                            resolved[m.slug] = true
                        }
                    }
                }
            }
        }
    }
}
