
package eu.kanade.tachiyomi.extension.all.mangabaka

import keiyoushi.source.model.SManga
import keiyoushi.utils.MarkdownDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
class SeriesList(
    val data: List<Series>,
    private val pagination: Pagination,
) {
    val hasNextPage get() = pagination.next != null
}

@Serializable
class Pagination(
    val next: String? = null,
)

@Serializable
class SeriesResponse(
    val data: Series,
)

@Serializable
class SimilarList(
    val data: List<SimilarEntry>,
)

@Serializable
class SimilarEntry(
    val series: Series,
)

@Serializable
class TagList(
    val data: List<Tag>,
)

// Entry of the tag tree used to build the filters
@Serializable
class Tag(
    val id: Int,
    val name: String,
    @SerialName("parent_id") val parentId: Int? = null,
    @SerialName("is_genre") val isGenre: Boolean? = null,
    @SerialName("is_spoiler") val isSpoiler: Boolean? = null,
    @SerialName("merged_with") val mergedWith: Int? = null,
    @SerialName("series_count") val seriesCount: Double? = null,
)

@Serializable
class Series(
    val id: Int,
    private val titles: List<Title>? = null,
    private val cover: Cover? = null,
    private val authors: List<String>? = null,
    private val artists: List<String>? = null,
    private val description: String? = null,
    private val status: String? = null,
    private val type: String? = null,
    @SerialName("content_rating") val contentRating: String? = null,
    @SerialName("original_language") private val originalLanguage: String? = null,
    @SerialName("canonical_url") private val canonicalUrl: String? = null,
    private val rating: Double? = null,
    @SerialName("rating_count") private val ratingCount: Double? = null,
    @SerialName("total_chapters") private val totalChapters: Double? = null,
    private val published: Published? = null,
    private val source: SourceIds? = null,
    val tags: List<SeriesTag>? = null,
    private val links: List<Link>? = null,
) {
    private fun displayTitle(): String? {
        val all = titles.orEmpty()
        val english = all.filter { it.language == "en" }

        return (
            english.firstOrNull { it.isPrimary == true }
                ?: english.firstOrNull()
                ?: all.firstOrNull { it.isPrimary == true }
                ?: all.firstOrNull()
            )?.title
    }

    // Entries without a title can't be shown, so listings skip them
    fun toSManga(): SManga? = SManga(
        url = id.toString(),
        title = displayTitle() ?: return null,
        thumbnailUrl = cover?.listUrl,
    )

    fun applyDetails(manga: SManga) {
        displayTitle()?.let { manga.title = it }
        manga.thumbnailUrl = cover?.detailUrl
        manga.author = authors.orEmpty().joinToString().ifEmpty { null }
        manga.artist = artists.orEmpty().joinToString().ifEmpty { null }

        manga.status = when (status) {
            "releasing" -> SManga.Status.ONGOING
            "completed" -> SManga.Status.COMPLETED
            "hiatus" -> SManga.Status.ON_HIATUS
            "cancelled" -> SManga.Status.CANCELLED
            else -> SManga.Status.UNKNOWN
        }

        manga.contentRating = when (contentRating) {
            "safe" -> SManga.ContentRating.Everyone
            "suggestive" -> SManga.ContentRating.Teen
            "erotica" -> SManga.ContentRating.Mature
            "pornographic" -> SManga.ContentRating.Adults
            else -> null
        }

        manga.genres = tags.orEmpty()
            .filter { it.isSpoiler != true }
            .sortedWith(
                compareByDescending<SeriesTag> { it.isGenre == true }
                    .thenBy { it.weightRank() },
            )
            .map { it.name }
            .distinct()

        manga.trackers = source?.toTrackers(id) ?: SManga.Trackers(mangaBaka = id.toString())
        manga.description = buildDescription(manga.title)
    }

    private fun buildDescription(title: String): String? {
        val alternativeTitles = titles.orEmpty()
            .map { it.title }
            .filter { it != title }
            .distinct()
            .take(10)

        val year = published?.startDate?.take(4)

        return MarkdownDescription.Builder()
            .rating(rating?.div(10), max = 10, votes = ratingCount?.toInt())
            .info(
                type?.replaceFirstChar { it.uppercase() },
                year,
                totalChapters?.toInt()?.takeIf { it > 0 }?.let { "$it chapters" },
                originalLanguage,
            )
            .description(description)
            .altTitles(alternativeTitles)
            .links(
                links.orEmpty()
                    .filter { it.type != "piracy" }
                    .take(10)
                    .map { (it.nameDisplay ?: it.url) to it.url },
            )
            .links(listOf("MangaBaka" to canonicalUrl), label = "Data from")
            .build()
    }
}

@Serializable
class Title(
    val title: String,
    val language: String? = null,
    @SerialName("is_primary") val isPrimary: Boolean? = null,
)

@Serializable
class Cover(
    private val x350: String? = null,
    private val x250: String? = null,
    private val raw: String? = null,
) {
    val listUrl get() = x250 ?: x350 ?: raw
    val detailUrl get() = x350 ?: x250 ?: raw
}

@Serializable
class Published(
    @SerialName("start_date") val startDate: String? = null,
)

@Serializable
class SeriesTag(
    val name: String,
    @SerialName("is_genre") val isGenre: Boolean? = null,
    @SerialName("is_demographic") val isDemographic: Boolean? = null,
    @SerialName("is_spoiler") val isSpoiler: Boolean? = null,
    private val weight: String? = null,
) {
    fun weightRank() = WEIGHTS.indexOf(weight).takeIf { it >= 0 } ?: WEIGHTS.size

    private companion object {
        val WEIGHTS = listOf("core", "defining", "recurrent", "incidental", "unweighted")
    }
}

@Serializable
class Link(
    val url: String,
    @SerialName("name_display") val nameDisplay: String? = null,
    val type: String? = null,
)

@Serializable
class SourceIds(
    private val anilist: ExternalId? = null,
    @SerialName("anime_planet") private val animePlanet: ExternalId? = null,
    private val kitsu: ExternalId? = null,
    @SerialName("manga_updates") private val mangaUpdates: ExternalId? = null,
    @SerialName("my_anime_list") private val myAnimeList: ExternalId? = null,
    private val shikimori: ExternalId? = null,
) {
    fun toTrackers(mangaBakaId: Int) = SManga.Trackers(
        aniList = anilist?.value,
        animePlanet = animePlanet?.value,
        kitsu = kitsu?.value,
        mangaBaka = mangaBakaId.toString(),
        mangaUpdates = mangaUpdates?.value,
        myAnimeList = myAnimeList?.value,
        shikimori = shikimori?.value,
    )
}

// Some trackers use numeric ids and others strings
@Serializable
class ExternalId(
    private val id: JsonPrimitive? = null,
) {
    val value get() = id?.contentOrNull
}
