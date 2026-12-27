package com.ktuongfx.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

// KKPhim đôi khi trả id/điểm dạng chuỗi, đôi khi dạng số -> đọc bằng JsonPrimitive rồi tự ép kiểu.
fun JsonPrimitive?.asText(): String? =
    if (this == null || this is JsonNull) null else content.takeIf { it.isNotBlank() }

fun JsonPrimitive?.asDouble(): Double? =
    if (this == null || this is JsonNull) null else content.toDoubleOrNull()

@Serializable
data class TmdbRef(
    val id: JsonPrimitive? = null,
    val type: String? = null,
    val vote_average: JsonPrimitive? = null,
    val vote_count: JsonPrimitive? = null
)

@Serializable
data class Tag(val name: String = "", val slug: String = "")

@Serializable
data class Movie(
    val name: String = "",
    val slug: String = "",
    val origin_name: String = "",
    val thumb_url: String = "",
    val poster_url: String = "",
    val year: String = "",
    val quality: String = "",
    val episode_current: String = "",
    val lang: String = "",
    /** Loại phim KKPhim: "hoathinh", "series", "single", "tvshows"... */
    val type: String = "",
    val category: List<Tag> = emptyList(),
    val tmdb: TmdbRef? = null
)

@Serializable
data class ListResponse(val data: ListData? = null)

@Serializable
data class ListData(val items: List<Movie> = emptyList(), val params: ListParams? = null)

@Serializable
data class ListParams(val pagination: ListPagination? = null)

@Serializable
data class ListPagination(
    val totalItems: Int = 0,
    val currentPage: Int = 1,
    val totalPages: Int = 1
)

/** Thể loại / quốc gia do KKPhim trả (GET /the-loai, /quoc-gia). */
@Serializable
data class NamedSlug(val name: String = "", val slug: String = "")

/** Phản hồi của /danh-sach/phim-moi-cap-nhat (items nằm ở gốc, không có "data"). */
@Serializable
data class NewListResponse(val items: List<Movie> = emptyList())

@Serializable
data class MovieDetail(
    val name: String = "",
    val slug: String = "",
    val origin_name: String = "",
    val thumb_url: String = "",
    val poster_url: String = "",
    val content: String = "",
    val year: String = "",
    val quality: String = "",
    val episode_current: String = "",
    val episode_total: String = "",
    val time: String = "",
    val lang: String = "",
    val type: String = "",
    val category: List<Tag> = emptyList(),
    val country: List<Tag> = emptyList(),
    val actor: List<String> = emptyList(),
    val trailer_url: String = "",
    val tmdb: TmdbRef? = null
)

@Serializable
data class Episode(
    val name: String = "",
    val slug: String = "",
    val link_m3u8: String = "",
    val link_embed: String = ""
)

@Serializable
data class Server(
    val server_name: String = "",
    val server_data: List<Episode> = emptyList()
)

@Serializable
data class DetailResponse(
    val status: Boolean = false,
    val movie: MovieDetail? = null,
    val episodes: List<Server> = emptyList()
)

data class HomeRow(val title: String, val type: String, val slug: String)

val HOME_ROWS = listOf(
    HomeRow("Phim mới phát hành", "danh-sach", "phim-moi-cap-nhat"),
    HomeRow("Phim Hàn thịnh hành", "quoc-gia", "han-quoc"),
    HomeRow("Hành động kịch tính", "the-loai", "hanh-dong"),
    HomeRow("Hoạt hình mới và hot", "the-loai", "hoat-hinh"),
    HomeRow("Kinh dị và ám ảnh", "the-loai", "kinh-di"),
    HomeRow("Hài hước xả stress", "the-loai", "hai-huoc"),
    HomeRow("Phim lẻ đặc sắc", "danh-sach", "phim-le")
)

/** Một slide trong Hero banner, đã ghép xong TMDB. */
data class HeroSlide(
    val slug: String,
    val title: String,
    val genreLine: String,
    val year: String,
    val quality: String,
    val episode: String,
    val tmdbScore: Double?,
    val tag: String,
    val backdropUrl: String,
    /** Ảnh dọc cho hero cao: admin chọn > poster TMDB (w780) > ảnh dọc KKPhim. */
    val artUrl: String,
    val logoUrl: String?,
    val originName: String = ""
)

// ---- Cấu hình hàng phim do admin quản lý (Worker: /homepage-rows, /custom-rows, /recommended) ----
@Serializable
data class HomeRowConfig(
    val title: String = "",
    val type: String = "danh-sach",
    val slug: String = "",
    val limit: Int = 12,
    val rank: Boolean = false,
    val popularity: Boolean = false,
    val hidden: Boolean = false,
    val layout: String = "vertical",
    val logo: String = "",
    val excludedSlugs: List<String> = emptyList()
)

@Serializable
data class HomeRowsResponse(val rows: List<HomeRowConfig> = emptyList())

@Serializable
data class CustomRow(
    val id: String = "",
    val title: String = "",
    val items: List<Movie> = emptyList(),
    val position: String = "top",
    val afterRowIndex: Int = 1,
    val hidden: Boolean = false,
    val logo: String = "",
    val layout: String = "vertical"
)

@Serializable
data class CustomRowsResponse(val rows: List<CustomRow> = emptyList())

@Serializable
data class RecommendedResponse(val items: List<Movie> = emptyList())

// ---- Từng tập (TMDB qua Worker /episode-overview) ----
@Serializable
data class EpisodeInfo(
    val episode_number: Int = 0,
    val name: String = "",
    val still_path: String? = null,
    val runtime: Int? = null,
    val overview_en: String = "",
    val overview_vi: String? = null
)

@Serializable
data class EpisodeOverviewResponse(val episodes: List<EpisodeInfo> = emptyList())

// ---- VSMOV ----
@Serializable
data class VsSearchResponse(val items: List<Movie> = emptyList())

@Serializable
data class SubTrack(val code: String = "", val label: String = "", val url: String = "", val lang: String = "")

@Serializable
data class ResolvedStream(val m3u8: String = "", val subtitles: List<SubTrack> = emptyList())


// ---- TMDB mở rộng: diễn viên, trailer, ảnh phim ----
@Serializable
data class CastMember(
    val id: Long = 0,
    val name: String = "",
    val original_name: String = "",
    val character: String = "",
    val profile_path: String? = null
)

@Serializable
data class CrewMember(
    val id: Long = 0,
    val name: String = "",
    val job: String = "",
    val profile_path: String? = null
)

@Serializable
data class TmdbCredits(val cast: List<CastMember> = emptyList(), val crew: List<CrewMember> = emptyList())

@Serializable
data class TmdbVideo(
    val key: String = "",
    val site: String = "",
    val type: String = "",
    val name: String = "",
    val iso_639_1: String? = null
)

@Serializable
data class TmdbVideos(val results: List<TmdbVideo> = emptyList())

@Serializable
data class TmdbImageFile(val file_path: String = "", val iso_639_1: String? = null)

@Serializable
data class TmdbImagesFull(val backdrops: List<TmdbImageFile> = emptyList())

@Serializable
data class NextEpisode(val air_date: String? = null, val episode_number: Int = 0)

@Serializable
data class TmdbFull(
    val id: Long = 0,
    val credits: TmdbCredits? = null,
    val videos: TmdbVideos? = null,
    val images: TmdbImagesFull? = null,
    val next_episode_to_air: NextEpisode? = null
)

// ---- Người (diễn viên / đạo diễn) ----
@Serializable
data class CreditItem(
    val id: Long = 0,
    val media_type: String? = null,
    val title: String? = null,
    val name: String? = null,
    val poster_path: String? = null,
    val character: String? = null,
    val vote_count: Int = 0,
    val popularity: Double = 0.0,
    val original_title: String? = null,
    val original_name: String? = null,
    val genre_ids: List<Int> = emptyList()
)

@Serializable
data class CombinedCredits(val cast: List<CreditItem> = emptyList())

@Serializable
data class PersonDetail(
    val id: Long = 0,
    val name: String = "",
    val biography: String = "",
    val birthday: String? = null,
    val place_of_birth: String? = null,
    val profile_path: String? = null,
    val known_for_department: String? = null,
    val combined_credits: CombinedCredits? = null
)

@Serializable
data class PersonHit(
    val id: Long = 0,
    val name: String = "",
    val profile_path: String? = null,
    val known_for_department: String? = null
)

@Serializable
data class PersonSearch(val results: List<PersonHit> = emptyList())

@Serializable
data class BioResponse(val success: Boolean = false, val bio_vi: String? = null, val fallback: Boolean = false)

// ---- Lịch chiếu ----
@Serializable
data class ScheduleItem(
    val name: String = "",
    val origin_name: String = "",
    val poster_url: String = "",
    val slug: String? = null,
    val provider: String? = null,
    val imdb_score: JsonPrimitive? = null
)

@Serializable
data class ScheduleResponse(val date: String = "", val items: List<ScheduleItem> = emptyList())

// ---- Phụ đề admin, song ngữ, bảo trì ----
@Serializable
data class CustomSubItem(
    val ep_idx: Int = 0,
    val ep_name: String = "",
    val lang_label: String = "",
    val url: String = ""
)

@Serializable
data class CustomSubResponse(val items: List<CustomSubItem> = emptyList())

@Serializable
data class BilingualResponse(val slugs: List<String> = emptyList(), val tmdbIds: List<JsonPrimitive> = emptyList())

@Serializable
data class BilingualOverrideResponse(
    val items: List<Movie> = emptyList(),
    val position: String = "top",
    val afterRowIndex: Int = 1
)

@Serializable
data class MaintenanceResponse(val enabled: Boolean = false, val image: String = "", val text: String = "")

@Serializable
data class FavActor(
    val id: JsonPrimitive? = null,
    val tmdbId: JsonPrimitive? = null,
    val name: String = "",
    val photo: String = "",
    val bio: String = "",
    val position: String = "top",
    val afterRowIndex: Int = 1
)

@Serializable
data class FavActorsResponse(val items: List<FavActor> = emptyList())

// ---- Dịch overview bằng Groq ----
@Serializable
data class BatchResult(
    val episode_number: Int = 0,
    val overview_vi: String = "",
    val fallback: Boolean = false,
    val error: String? = null
)

@Serializable
data class BatchResponse(val results: List<BatchResult> = emptyList())

// ---- Tài khoản ----
@Serializable
data class AuthResponse(
    val token: String = "",
    val username: String = "",
    val display_name: String = "",
    val avatar_url: String = "",
    val error: String = "",
    val detail: String = ""
)

@Serializable
data class HistoryItem(
    val movie_slug: String = "",
    val movie_name: String = "",
    val poster_url: String = "",
    val source_provider: String = "KK",
    val current_time: JsonPrimitive? = null,
    val last_ep_idx: Int = 0,
    val last_ep_name: String = "",
    /** Thời điểm xem gần nhất (ms từ epoch, do Worker ghi). */
    val updated_at: Long = 0
)

@Serializable
data class HistoryResponse(val items: List<HistoryItem> = emptyList())

@Serializable
data class FavItem(
    val movie_slug: String = "",
    val movie_name: String = "",
    val poster_url: String = "",
    val source_provider: String = "KK"
)

@Serializable
data class FavResponse(val items: List<FavItem> = emptyList())

@Serializable
data class ToggleResponse(val is_favorite: Boolean = false)

@Serializable
data class UrlResponse(val url: String = "")
