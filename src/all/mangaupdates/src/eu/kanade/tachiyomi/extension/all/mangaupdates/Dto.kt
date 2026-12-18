package eu.kanade.tachiyomi.extension.all.mangaupdates

import keiyoushi.source.model.SManga
import keiyoushi.utils.MarkdownDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
class SeriesSearchRequest(
    private val search: String?,
    private val stype: String?,
    private val licensed: String?,
    private val type: List<String>?,
    private val year: String?,
    private val category: List<String>?,
    private val filters: List<String>?,
    private val genre: List<String>?,
    @SerialName("exclude_genre") private val excludeGenre: List<String>?,
    private val orderby: String?,
    private val page: Int,
    private val perpage: Int,
)

@Serializable
class SeriesSearchResponse(
    @SerialName("total_hits") private val totalHits: Int,
    private val page: Int,
    @SerialName("per_page") private val perPage: Int,
    val results: List<SearchResult>,
) {
    val hasNextPage get() = results.isNotEmpty() && page * perPage < totalHits && page < MAX_PAGE
}

@Serializable
class SearchResult(
    val record: SeriesRecord,
)

@Serializable
class SeriesRecord(
    @SerialName("series_id") private val seriesId: Long,
    private val title: String,
    private val url: String?,
    private val image: Image?,
    private val genres: List<Genre>?,
) {
    val genreNames get() = genres.orEmpty().map { it.genre }

    fun toSManga(): SManga? {
        if (title.isBlank()) return null
        return SManga(
            url = seriesId.toString(),
            title = title,
            thumbnailUrl = image?.thumbUrl,
            memo = pageMemo(url),
        )
    }
}

@Serializable
class CategorySearchRequest(
    private val search: String?,
    private val perpage: Int?,
    private val orderby: String?,
    private val page: Int? = null,
)

@Serializable
class CategorySearchResponse(
    val results: List<CategorySearchResult>,
)

@Serializable
class CategorySearchResult(
    val record: CategoryRecord,
)

@Serializable
class CategoryRecord(
    val category: String,
    val usage: Int?,
)

/** Everything the filter list is built from; stored in the framework's filter cache as JSON. */
@Serializable
class FilterData(
    val genres: List<GenreInfo>,
    val categories: List<CategoryRecord>,
)

@Serializable
class GenreInfo(
    val genre: String,
    private val stats: GenreStats?,
) {
    val seriesCount get() = stats?.seriesCount ?: 0
}

@Serializable
class GenreStats(
    private val series: Int?,
) {
    val seriesCount get() = series ?: 0
}

@Serializable
class Image(
    private val url: ImageUrls?,
) {
    val thumbUrl get() = url?.thumb ?: url?.original
    val detailUrl get() = url?.original ?: url?.thumb
}

@Serializable
class ImageUrls(
    val original: String?,
    val thumb: String?,
)

@Serializable
class Genre(
    val genre: String,
)

@Serializable
class SeriesDetails(
    @SerialName("series_id") private val seriesId: Long,
    private val title: String,
    private val url: String?,
    private val associated: List<AssociatedTitle>?,
    private val description: String?,
    private val image: Image?,
    private val type: String?,
    private val year: String?,
    @SerialName("bayesian_rating") private val bayesianRating: Double?,
    @SerialName("rating_votes") private val ratingVotes: Int?,
    private val genres: List<Genre>?,
    private val categories: List<Category>?,
    private val status: String?,
    private val licensed: Boolean?,
    private val completed: Boolean?,
    @SerialName("related_series") private val relatedSeries: List<RelatedSeries>?,
    private val authors: List<Author>?,
    private val publishers: List<Publisher>?,
    private val recommendations: List<Recommendation>?,
) {
    fun applyDetails(manga: SManga) {
        manga.title = title
        manga.thumbnailUrl = image?.detailUrl ?: manga.thumbnailUrl
        manga.author = namesForRole("Author").joinToString().ifEmpty { null }
        manga.artist = namesForRole("Artist").joinToString().ifEmpty { null }

        val statusText = status?.lowercase().orEmpty()
        manga.status = when {
            completed == true -> SManga.Status.COMPLETED
            "hiatus" in statusText -> SManga.Status.ON_HIATUS
            "cancel" in statusText -> SManga.Status.CANCELLED
            statusText.isNotBlank() -> SManga.Status.ONGOING
            else -> SManga.Status.UNKNOWN
        }

        val genreNames = genres.orEmpty().map { it.genre }.filter { it.isNotBlank() }
        manga.contentRating = genreNames.approximateContentRating()

        val categoryNames = categories.orEmpty()
            .sortedByDescending { it.votes ?: 0 }
            .map { it.category }
            .filter { it.isNotBlank() }
        manga.genres = (genreNames + categoryNames.take(MAX_CATEGORY_GENRES)).distinct()

        manga.trackers = SManga.Trackers(mangaUpdates = seriesId.toString())
        if (!url.isNullOrBlank()) manga.memo = pageMemo(url)
        manga.description = buildDescription()
    }

    fun toSManga(): SManga? {
        if (title.isBlank()) return null
        return SManga(url = seriesId.toString(), title = title).also { applyDetails(it) }
    }

    fun relatedMangas(): List<SManga> {
        val seen = mutableSetOf<Long>()
        return buildList {
            relatedSeries.orEmpty().forEach { item ->
                if (seen.add(item.id)) item.toSManga()?.let(::add)
            }
            recommendations.orEmpty().forEach { item ->
                if (seen.add(item.id)) item.toSManga()?.let(::add)
            }
        }
    }

    private fun namesForRole(role: String) = authors.orEmpty()
        .filter { it.hasRole(role) }
        .map { it.name }
        .filter { it.isNotBlank() }
        .distinct()

    private fun publisherNames() = publishers.orEmpty()
        .mapNotNull { it.publisherName?.takeIf { name -> name.isNotBlank() } }
        .distinct()

    private fun canonicalUrl(): String = url?.takeIf { it.isNotBlank() } ?: "$SITE_URL/series.html?id=$seriesId"

    private fun buildDescription(): String? = MarkdownDescription.Builder()
        .rating(bayesianRating, max = 10, votes = ratingVotes)
        .info(
            type,
            year?.takeIf { it.isNotBlank() },
            status?.trim()?.replace(WHITESPACE, " "),
            licensed?.takeIf { it }?.let { "Licensed" },
        )
        .field("Authors", namesForRole("Author"))
        .field("Publishers", publisherNames())
        .description(description)
        .altTitles(associated.orEmpty().map { it.title }.filter { it != title })
        .links(listOf("MangaUpdates" to canonicalUrl()), label = "Data from")
        .build()
}

@Serializable
class AssociatedTitle(
    val title: String,
)

@Serializable
class Category(
    val category: String,
    val votes: Int?,
)

@Serializable
class Author(
    val name: String,
    private val type: String?,
) {
    fun hasRole(role: String) = type.equals(role, ignoreCase = true)
}

@Serializable
class Publisher(
    @SerialName("publisher_name") val publisherName: String?,
)

@Serializable
class RelatedSeries(
    @SerialName("related_series_id") private val seriesId: Long,
    @SerialName("related_series_name") private val seriesName: String,
    @SerialName("related_series_url") private val seriesUrl: String?,
) {
    val id get() = seriesId

    fun toSManga(): SManga? {
        if (seriesName.isBlank()) return null
        return SManga(
            url = seriesId.toString(),
            title = seriesName,
            memo = pageMemo(seriesUrl),
        )
    }
}

@Serializable
class Recommendation(
    @SerialName("series_id") private val seriesId: Long,
    @SerialName("series_name") private val seriesName: String,
    @SerialName("series_url") private val seriesUrl: String?,
    @SerialName("series_image") private val seriesImage: Image?,
) {
    val id get() = seriesId

    fun toSManga(): SManga? {
        if (seriesName.isBlank()) return null
        return SManga(
            url = seriesId.toString(),
            title = seriesName,
            thumbnailUrl = seriesImage?.thumbUrl,
            memo = pageMemo(seriesUrl),
        )
    }
}

private fun pageMemo(url: String?) = buildJsonObject {
    url?.takeIf { it.isNotBlank() }?.let { put("page_url", it) }
}

private fun List<String>.approximateContentRating(): SManga.ContentRating {
    val normalized = map { it.lowercase() }
    return when {
        normalized.any { it in ADULT_GENRES } -> SManga.ContentRating.Adults
        normalized.any { it in NSFW_GENRES } -> SManga.ContentRating.Mature
        else -> SManga.ContentRating.Everyone
    }
}

private const val MAX_PAGE = 400
private const val MAX_CATEGORY_GENRES = 20
private const val SITE_URL = "https://www.mangaupdates.com"
private val ADULT_GENRES = setOf("hentai", "lolicon", "shotacon")
private val WHITESPACE = Regex("""\s+""")
