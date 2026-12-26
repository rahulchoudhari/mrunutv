package com.mrunutv.player.data

enum class ContentType { LIVE, MOVIE, SERIES }

data class CategoryUi(
    val id: String,
    val name: String,
    val itemCount: Int
)

data class MediaItemUi(
    val id: String,
    val rawId: String,
    val title: String,
    val categoryId: String,
    val category: String,
    val logoUrl: String?,
    val streamUrl: String,
    val fallbackUrl: String? = null,
    val type: ContentType,
    val containerExtension: String = "mp4",
    val seriesId: String? = null,
    val seriesTitle: String? = null,
    val season: Int? = null,
    val episodeNum: Int? = null,
    // Catalog metadata used for sorting and filtering (v22). Not every provider fills these.
    val addedEpochSeconds: Long = 0L,
    val rating: Double? = null,
    val year: Int? = null,
    val genre: String? = null,
    /** From the title or category (see Languages); null when neither names one. */
    val language: String? = null
)

/** Extra information shown on the movie and series detail pages. */
data class MediaDetails(
    val plot: String? = null,
    val genre: String? = null,
    val releaseDate: String? = null,
    val rating: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val duration: String? = null,
    val backdropUrl: String? = null,
    val posterUrl: String? = null
)

/** How a catch-up sync went for one catalog file. */
enum class FetchOutcome { DOWNLOADED, NOT_MODIFIED, SAME_CONTENT }

data class SectionSync(
    val items: List<MediaItemUi>,
    val outcome: FetchOutcome,
    val addedIds: List<String>,
    val removedCount: Int
)

data class SeriesInfo(
    val details: MediaDetails?,
    val episodes: List<SeriesEpisodeUi>
)

/** Turns an episode into a playable item. Used by the series page and by Continue Watching. */
fun SeriesEpisodeUi.toMediaItem(seriesId: String?, seriesTitle: String?): MediaItemUi = MediaItemUi(
    id = id,
    rawId = id,
    title = "S${season}E${episodeNum}  •  $title",
    categoryId = season.toString(),
    category = "Season $season",
    logoUrl = coverUrl,
    streamUrl = streamUrl,
    type = ContentType.SERIES,
    seriesId = seriesId,
    seriesTitle = seriesTitle,
    season = season,
    episodeNum = episodeNum
)

data class SeriesEpisodeUi(
    val id: String,
    val season: Int,
    val episodeNum: Int,
    val title: String,
    val streamUrl: String,
    val coverUrl: String?
)

data class ResumeEntry(
    val itemId: String,
    val title: String,
    val subtitle: String,
    val type: ContentType,
    val streamUrl: String,
    val logoUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
    val seriesId: String? = null,
    val seriesTitle: String? = null,
    val season: Int? = null,
    val episodeNum: Int? = null
)

data class AccountInfo(
    val username: String = "",
    val status: String = "",
    val expDateEpochSeconds: Long? = null,
    val activeCons: String = "0",
    val maxCons: String = "1"
)

data class XtreamCredentials(
    // No provider is built in (v23.0): the viewer enters their own on first launch.
    val host: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val preferTsForLive: Boolean = true
) {
    val isConfigured: Boolean
        get() = host.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    companion object {
        /** Adds http:// when no scheme was given and drops trailing slashes. */
        fun normalizeHost(raw: String): String {
            val host = raw.trim().trimEnd('/')
            val hasScheme = host.startsWith("http://", ignoreCase = true) || host.startsWith("https://", ignoreCase = true)
            return if (hasScheme) host else "http://$host"
        }
    }
}
