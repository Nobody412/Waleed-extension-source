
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
import kotlin.time.Duration.Companion.seconds

// MangaBaka is a metadata database, so this source only browses and filters; it has no chapters to read
@Source
abstract class MangaBaka : KeiSource(), ConfigurableSource {

    private val globalSettings by lazy { GlobalSettings(getPreferences()) }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        globalSettings.setupPreferenceScreen(screen)
    }

    // Only the API is throttled, never the cover images, or covers and taps end up queued behind each other.
    // MangaBaka allows 30 searches and 120 other requests per minute per IP, so stay a little under both.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = this
        .rateLimit(permits = 1, period = 2.seconds) { it.host == API_HOST && it.encodedPath.endsWith("/series/search") }
        .rateLimit(permits = 3, period = 2.seconds) { it.host == API_HOST }
        .addInterceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            if (response.code != 429 || request.url.host != API_HOST) return@addInterceptor response
            // Rate limited anyway: wait as told and try once more instead of failing the page
            val wait = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 30L) ?: 5L
            response.close()
            Thread.sleep(wait * 1000)
            chain.proceed(request)
        }

    private val randomSeed = Random.nextDouble()

    override suspend fun getPopularMangaList(page: Int): MangasPage = browse(page) {
        addQueryParameter("sort_by", "score_desc")
    }

    override suspend fun getLatestMangaList(page: Int): MangasPage = browse(page) {
        addQueryParameter("sort_by", "latest")
    }

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        val includedTags = resolveTags(filters.firstInstance<IncludeTagsFilter>().state)
        val excludedTags = resolveTags(filters.firstInstance<ExcludeTagsFilter>().state)

        return browse(page) {
            if (query.isNotBlank()) addQueryParameter("q", query.trim())

            val sort = filters.firstInstance<SortFilter>().value
                .ifEmpty { if (query.isBlank()) "score_desc" else null }
            if (sort != null) addQueryParameter("sort_by", sort)
            if (sort == "random") addQueryParameter("random_seed", randomSeed.toString())

            includedTags.forEach { addQueryParameter("tag", it.toString()) }
            excludedTags.forEach { addQueryParameter("tag_not", it.toString()) }

            filters.forEach { filter ->
                when (filter) {
                    is TypeGroup -> filter.addTo(this, "type")
                    is StatusGroup -> filter.addTo(this, "status")
                    is ContentRatingGroup -> filter.addTo(this, "content_rating")
                    is TagModeFilter -> if (filter.value != "and") addQueryParameter("tag_mode", filter.value)
                    is TagGroup -> filter.state.forEach {
                        when {
                            it.isIncluded() && it.id !in includedTags ->
                                addQueryParameter("tag", it.id.toString())

                            it.isExcluded() && it.id !in excludedTags ->
                                addQueryParameter("tag_not", it.id.toString())
                        }
                    }
                    is AnimeFilter -> filter.value?.let { addQueryParameter("has_anime", it) }
                    is StaffFilter -> filter.state.trim().takeIf { it.isNotEmpty() }
                        ?.let { addQueryParameter("staff", it) }
                    is YearFromFilter -> filter.state.asYear()
                        ?.let { addQueryParameter("published_start_date_lower", "$it-01-01") }
                    is YearToFilter -> filter.state.asYear()
                        ?.let { addQueryParameter("published_start_date_upper", "$it-12-31") }
                    is MinRatingFilter -> filter.state.trim().toIntOrNull()?.coerceIn(0, 100)
                        ?.let { addQueryParameter("rating_lower", it.toString()) }
                    else -> {}
                }
            }
        }
    }

    private suspend fun resolveTags(typed: String): List<Int> {
        val names = typed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return emptyList()
        val tags = loadTags()
        return names.map { tags.resolveTag(it).id }.distinct()
    }

    // The tag list changes rarely, so it is kept after the first load instead of being fetched or parsed again
    @Volatile
    private var tagCache: List<Tag>? = null

    @Volatile
    private var tagCacheSource: JsonElement? = null

    private suspend fun loadTags(): List<Tag> = tagCache
        ?: client.get("$API_URL/v1/tags".toHttpUrl(), Fetch.XHR).parseAs<TagList>().data
            .filter { it.mergedWith == null }
            .also { tagCache = it }

    private fun tagsFrom(data: JsonElement): List<Tag> {
        if (data !== tagCacheSource || tagCache == null) {
            tagCache = data.parseAs<TagList>().data.filter { it.mergedWith == null }
            tagCacheSource = data
        }
        return tagCache!!
    }

    private fun Filter.Group<ValueCheckBox>.addTo(url: HttpUrl.Builder, param: String) {
        state.filter { it.state }.forEach { url.addQueryParameter(param, it.value) }
    }

    private fun String.asYear() = trim().takeIf { it.length == 4 && it.all(Char::isDigit) }

    private suspend fun browse(page: Int, params: HttpUrl.Builder.() -> Unit): MangasPage {
        val url = "$API_URL/v2/series/search".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.toString())
            .addQueryParameter("limit", PAGE_SIZE.toString())
            .apply(params)
            .build()

        val result = client.get(url, Fetch.XHR).parseAs<SeriesList>()

        val mangas = result.data.asSequence()
            .filter(globalSettings::allows)
            .mapNotNull { it.toSManga() }
            .toList()

        return MangasPage(mangas, result.hasNextPage)
    }

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host) return null
        val id = url.pathSegments.firstOrNull { it.isNotEmpty() && it.all(Char::isDigit) } ?: return null
        return getSeries(id, full = false).toSManga()
    }

    override fun getMangaUrl(manga: SManga): String = "$baseUrl/${manga.url}"

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        if (fetchDetails) getSeries(manga.url, full = true).applyDetails(manga)
        return SMangaUpdate(manga, emptyList<SChapter>())
    }

    private suspend fun getSeries(id: String, full: Boolean): Series {
        val url = "$API_URL/v2/series".toHttpUrl().newBuilder()
            .addPathSegment(id)
            .apply { if (full) addQueryParameter("schema", "full") }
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

        return client.get(url, Fetch.XHR).parseAs<SimilarList>().data
            .mapNotNull { it.series.toSManga() }
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> =
        throw UnsupportedOperationException("MangaBaka has no chapters")

    override val supportsFilterFetching = true

    // The whole tag tree in one request
    override suspend fun fetchFilterData(): JsonElement =
        client.get("$API_URL/v1/tags".toHttpUrl(), Fetch.XHR).parseAs()

    override fun getFilterList(data: JsonElement?): FilterList {
        val genres = data?.let { tagsFrom(it).toGenreGroup() }

        return FilterList(
            listOfNotNull<Filter<*>>(
                SortFilter(),
                IncludeTagsFilter(),
                ExcludeTagsFilter(),
                TagModeFilter(),
                Filter.Separator(),
                genres,
                TypeGroup(),
                StatusGroup(),
                ContentRatingGroup(),
                AnimeFilter(),
                StaffFilter(),
                YearFromFilter(),
                YearToFilter(),
                MinRatingFilter(),
            ),
        )
    }
}

private const val API_HOST = "api.mangabaka.org"
private const val API_URL = "https://$API_HOST"
private const val PAGE_SIZE = 40
private const val MAX_SIMILAR = 24
