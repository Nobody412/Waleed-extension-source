
package eu.kanade.tachiyomi.extension.all.mangabaka

import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import keiyoushi.annotation.Source
import keiyoushi.network.Fetch
import keiyoushi.network.get
import keiyoushi.network.rateLimit
import keiyoushi.source.KeiSource
import keiyoushi.source.model.MangasPage
import keiyoushi.source.model.Page
import keiyoushi.source.model.SChapter
import keiyoushi.source.model.SManga
import keiyoushi.source.model.SMangaUpdate
import keiyoushi.utils.firstInstance
import keiyoushi.utils.getPreferences
import keiyoushi.utils.parseAs
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes

// MangaBaka is a metadata database, so this source only browses and filters; it has no chapters to read
@Source
abstract class MangaBaka : KeiSource(), ConfigurableSource {

    private val globalSettings by lazy {
        GlobalSettings(getPreferences())
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        globalSettings.setupPreferenceScreen(screen)
    }

    // A search is limited to 30 uncached requests per minute, so stay a bit under it
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder =
        rateLimit(permits = 25, period = 1.minutes)

    private val randomSeed = Random.nextDouble()

    override suspend fun getPopularMangaList(page: Int): MangasPage = browse(page) {
        addQueryParameter("sort_by", "score_desc")
        addGlobalRatings()
    }

    override suspend fun getLatestMangaList(page: Int): MangasPage = browse(page) {
        addQueryParameter("sort_by", "latest")
        addGlobalRatings()
    }

    override suspend fun getSearchMangaList(
        page: Int,
        query: String,
        filters: FilterList,
    ): MangasPage = browse(page) {
        // Search query works alongside every filter below.
        if (query.isNotBlank()) {
            addQueryParameter("q", query.trim())
        }

        val sort = filters.firstInstance<SortFilter>().value
            .ifEmpty { if (query.isBlank()) "score_desc" else null }

        if (sort != null) {
            addQueryParameter("sort_by", sort)
        }

        if (sort == "random") {
            addQueryParameter("random_seed", randomSeed.toString())
        }

        filters.forEach { filter ->
            when (filter) {
                is TypeGroup -> filter.addTo(this, "type")

                is StatusGroup -> filter.addTo(this, "status")

                is ContentRatingGroup -> filter.addTo(this, "content_rating")

                is TagModeFilter -> {
                    if (filter.value != "and") {
                        addQueryParameter("tag_mode", filter.value)
                    }
                }

                // Original three-state tag filtering:
                // neutral = ignored, included = tag, excluded = tag_not.
                is TagGroup -> filter.state.forEach {
                    when {
                        it.isIncluded() -> addQueryParameter("tag", it.id.toString())
                        it.isExcluded() -> addQueryParameter("tag_not", it.id.toString())
                    }
                }

                is AnimeFilter -> filter.value?.let {
                    addQueryParameter("has_anime", it)
                }

                is StaffFilter -> filter.state.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { addQueryParameter("staff", it) }

                is YearFromFilter -> filter.state.asYear()
                    ?.let { addQueryParameter("published_start_date_lower", "$it-01-01") }

                is YearToFilter -> filter.state.asYear()
                    ?.let { addQueryParameter("published_start_date_upper", "$it-12-31") }

                is MinRatingFilter -> filter.state.trim()
                    .toIntOrNull()
                    ?.coerceIn(0, 100)
                    ?.let { addQueryParameter("rating_lower", it.toString()) }

                else -> Unit
            }
        }
    }

    private fun HttpUrl.Builder.addGlobalRatings() {
        if (globalSettings.enabled) {
            globalSettings.allowedRatings.forEach {
                addQueryParameter("content_rating", it)
            }
        }
    }

    private fun Filter.Group<ValueCheckBox>.addTo(
        url: HttpUrl.Builder,
        param: String,
    ) {
        state.filter { it.state }.forEach {
            url.addQueryParameter(param, it.value)
        }
    }

    private fun String.asYear() =
        trim().takeIf { it.length == 4 && it.all(Char::isDigit) }

    private suspend fun browse(
        page: Int,
        params: HttpUrl.Builder.() -> Unit,
    ): MangasPage {
        val url = "$API_URL/v2/series/search".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.toString())
            .addQueryParameter("limit", PAGE_SIZE.toString())
            .apply(params)
            .build()

        val result = client.get(url, Fetch.XHR).parseAs<SeriesList>()

        // Global settings apply to popular, latest and search results.
        val mangas = result.data
            .filter(globalSettings::allows)
            .mapNotNull { it.toSManga() }

        return MangasPage(mangas, result.hasNextPage)
    }

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host) return null

        val id = url.pathSegments.firstOrNull {
            it.isNotEmpty() && it.all(Char::isDigit)
        } ?: return null

        return getSeries(id, full = false).toSManga()
    }

    override fun getMangaUrl(manga: SManga): String =
        "$baseUrl/${manga.url}"

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        if (fetchDetails) {
            getSeries(manga.url, full = true).applyDetails(manga)
        }

        return SMangaUpdate(manga, emptyList<SChapter>())
    }

    private suspend fun getSeries(id: String, full: Boolean): Series {
        val url = "$API_URL/v2/series".toHttpUrl().newBuilder()
            .addPathSegment(id)
            .apply {
                if (full) addQueryParameter("schema", "full")
            }
            .build()

        return client.get(url, Fetch.XHR).parseAs<SeriesResponse>().data
    }

    override val supportsRelatedMangas get() = true

    override suspend fun getRelatedMangaList(manga: SManga): List<SManga> {
        val url = "$API_URL/v2/series".toHttpUrl().newBuilder()
            .addPathSegment(manga.url)
            .addPathSegment("similar")
            .addQueryParameter("limit", MAX_SIMILAR.toString())
            .build()

        return client.get(url, Fetch.XHR)
            .parseAs<SimilarList>()
            .data
            .mapNotNull { it.series.toSManga() }
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> =
        throw UnsupportedOperationException("MangaBaka has no chapters")

    override val supportsFilterFetching = true

    // The whole tag tree in one request.
    override suspend fun fetchFilterData(): JsonElement =
        client.get("$API_URL/v1/tags".toHttpUrl(), Fetch.XHR).parseAs()

    override fun getFilterList(data: JsonElement?): FilterList {
        val filters = mutableListOf<Filter<*>>(
            SortFilter(),
            TypeGroup(),
            StatusGroup(),
            ContentRatingGroup(),
            AnimeFilter(),
            StaffFilter(),
            YearFromFilter(),
            YearToFilter(),
            MinRatingFilter(),
            Filter.Separator(),
            TagModeFilter(),
        )

        // Restore all original hierarchical tag groups.
        val tags = data?.parseAs<TagList>()?.data

        if (tags != null) {
            filters += tags.toTagGroups()
        }

        return FilterList(filters)
    }
}

private const val API_URL = "https://api.mangabaka.org"
private const val PAGE_SIZE = 30
private const val MAX_SIMILAR = 24
