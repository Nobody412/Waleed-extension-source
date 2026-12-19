package eu.kanade.tachiyomi.extension.all.mangaupdates

import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import keiyoushi.annotation.Source
import keiyoushi.network.Fetch
import keiyoushi.network.get
import keiyoushi.network.post
import keiyoushi.network.rateLimit
import keiyoushi.source.KeiSource
import keiyoushi.source.model.MangasPage
import keiyoushi.source.model.Page
import keiyoushi.source.model.SChapter
import keiyoushi.source.model.SManga
import keiyoushi.source.model.SMangaUpdate
import keiyoushi.utils.firstInstanceOrNull
import keiyoushi.utils.getPreferences
import keiyoushi.utils.jsonInstance
import keiyoushi.utils.parseAs
import keiyoushi.utils.stringOrNull
import keiyoushi.utils.toJsonRequestBody
import kotlinx.serialization.json.JsonElement
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// MangaUpdates is a metadata database, so this source only browses and filters; it has no chapters to read
@Source
abstract class MangaUpdates :
    KeiSource(),
    ConfigurableSource {

    private val globalSettings by lazy { GlobalSettings(getPreferences()) }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        globalSettings.setupPreferenceScreen(screen)
    }

    // MangaUpdates asks API clients to identify themselves with an app name and contact URL
    override fun Headers.Builder.configureHeaders(): Headers.Builder = set("User-Agent", USER_AGENT)

    private val apiHeaders: Headers
        get() = headersBuilder()
            .set("Accept", "application/json")
            .build()

    // MangaUpdates asks for about 2 searches and 5 requests per second.
    // The rules split that budget: 2 search requests plus up to 3 other API requests per second.
    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder = this
        .rateLimit(permits = 2, period = 1.seconds, interval = 500.milliseconds) {
            it.host == API_HOST && it.encodedPath.endsWith("/series/search")
        }
        .rateLimit(permits = 3, period = 1.seconds) { it.host == API_HOST }
        .addInterceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            if (request.url.host != API_HOST || response.code !in RETRY_CODES) return@addInterceptor response
            // Rate limited: wait as asked and try once more instead of failing the page
            val wait = response.header("Retry-After")?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: 5L
            response.close()
            Thread.sleep(wait * 1000)
            chain.proceed(request)
        }

    @Volatile
    private var genreCache: List<GenreInfo>? = null

    @Volatile
    private var filterDataCache: FilterData? = null

    @Volatile
    private var filterDataSource: JsonElement? = null

    override suspend fun getPopularMangaList(page: Int): MangasPage = browse(buildSearchRequest(page = page, orderby = "rating"))

    override suspend fun getLatestMangaList(page: Int): MangasPage = browse(buildSearchRequest(page = page, orderby = "date_added"))

    override suspend fun getSearchMangaList(page: Int, query: String, filters: FilterList): MangasPage {
        val includedGenres = resolveGenres(filters.firstInstanceOrNull<IncludeGenresFilter>()?.state.orEmpty())
            .toMutableList()
        val excludedGenres = resolveGenres(filters.firstInstanceOrNull<ExcludeGenresFilter>()?.state.orEmpty())
            .toMutableList()
        val includedCategories = resolveCategories(filters.firstInstanceOrNull<IncludeCategoriesFilter>()?.state.orEmpty())
            .toMutableList()
        val excludedCategories = resolveCategories(filters.firstInstanceOrNull<ExcludeCategoriesFilter>()?.state.orEmpty())
            .toMutableList()

        var orderby: String? = null
        var stype: String? = null
        var licensed: String? = null
        var year: String? = null
        val types = mutableListOf<String>()
        val releaseFilters = mutableListOf<String>()

        filters.forEach { filter ->
            when (filter) {
                is SortFilter -> orderby = filter.value
                is SearchFieldFilter -> stype = filter.value
                is TypeGroup -> filter.state.forEach { if (it.state) types += it.value }
                is ReleaseFiltersGroup -> filter.state.forEach { if (it.state) releaseFilters += it.value }
                is LicensedFilter -> licensed = filter.value
                is YearFilter -> year = filter.state.trim().takeIf { it.isNotEmpty() }?.also {
                    require(YEAR_PATTERN.matches(it)) { "Year must be four digits (YYYY)." }
                }
                is GenreGroup -> filter.state.forEach {
                    when {
                        it.isIncluded() && it.genre !in includedGenres -> includedGenres += it.genre
                        it.isExcluded() && it.genre !in excludedGenres -> excludedGenres += it.genre
                    }
                }
                is CategoryGroup -> filter.state.forEach {
                    when {
                        it.isIncluded() -> includedCategories.addIfMissing(it.category)
                        it.isExcluded() -> excludedCategories.addIfMissing(it.category)
                    }
                }
                else -> {}
            }
        }

        includedCategories.firstOrNull { included -> excludedCategories.any { it.sameName(included) } }?.let {
            throw IllegalArgumentException("Category \"$it\" is both included and excluded.")
        }

        // MangaUpdates excludes a category when its name is prefixed with "-".
        val categories = includedCategories + excludedCategories.map { "-$it" }

        return browse(
            buildSearchRequest(
                page = page,
                query = query.trim().takeIf { it.isNotEmpty() },
                stype = stype?.takeIf { query.isNotBlank() },
                licensed = licensed,
                type = types.takeIf { it.isNotEmpty() },
                year = year,
                category = categories.takeIf { it.isNotEmpty() },
                filters = releaseFilters.takeIf { it.isNotEmpty() },
                genre = includedGenres.takeIf { it.isNotEmpty() },
                excludeGenre = excludedGenres.takeIf { it.isNotEmpty() },
                orderby = orderby,
            ),
        )
    }

    private suspend fun browse(request: SeriesSearchRequest): MangasPage {
        val response = client.post(API_SEARCH_URL, apiHeaders, Fetch.XHR, request.toJsonRequestBody())
            .parseAs<SeriesSearchResponse>()
        val mangas = response.results.asSequence()
            .map { it.record }
            .filter(globalSettings::allows)
            .mapNotNull { it.toSManga() }
            .toList()
        return MangasPage(mangas, response.hasNextPage)
    }

    private suspend fun resolveGenres(typed: String): List<String> {
        val names = typed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return emptyList()
        val genres = loadGenres()
        return names.map { genres.resolveGenre(it).genre }.distinct()
    }

    private suspend fun resolveCategories(typed: String): List<String> {
        val names = typed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) return emptyList()
        return names.map { resolveCategory(it) }.distinct()
    }

    private suspend fun resolveCategory(typed: String): String {
        val request = CategorySearchRequest(
            search = typed.trim(),
            perpage = CATEGORY_PAGE_SIZE,
            orderby = "usage",
        )
        val candidates = client.post(API_CATEGORIES_SEARCH_URL, apiHeaders, Fetch.XHR, request.toJsonRequestBody())
            .parseAs<CategorySearchResponse>()
            .results
            .map { it.record }
        return candidates.resolveCategory(typed)
    }

    private suspend fun loadGenres(): List<GenreInfo> = genreCache
        ?: client.get(API_GENRES_URL, apiHeaders, Fetch.XHR).parseAs<List<GenreInfo>>()
            .also { genreCache = it }

    // Throws on data cached by older versions (a bare genre array), which makes the framework refetch it.
    private fun filterDataFrom(data: JsonElement): FilterData {
        val cached = filterDataCache
        if (cached != null && data === filterDataSource) return cached
        return data.parseAs<FilterData>().also {
            filterDataCache = it
            filterDataSource = data
            genreCache = it.genres
        }
    }

    // Most-used categories first; the whole list is thousands long, which is too heavy for a filter screen.
    private suspend fun fetchCategories(): List<CategoryRecord> {
        val categories = LinkedHashMap<String, CategoryRecord>()

        for (page in 1..MAX_CATEGORY_PAGES) {
            val request = CategorySearchRequest(search = null, perpage = CATEGORY_PAGE_SIZE, orderby = "usage", page = page)
            val results = client.post(API_CATEGORIES_SEARCH_URL, apiHeaders, Fetch.XHR, request.toJsonRequestBody())
                .parseAs<CategorySearchResponse>()
                .results
                .map { it.record }

            // Stop at the end of the list, or if the API ignores the page number and repeats itself
            val before = categories.size
            results.forEach { if (it.category.normalizeName() !in categories) categories[it.category.normalizeName()] = it }
            if (results.isEmpty() || categories.size == before) break
        }

        check(categories.isNotEmpty()) { "MangaUpdates returned no categories" }
        return categories.values.toList()
    }

    override suspend fun getMangaByUrl(url: HttpUrl): SManga? {
        if (url.host != baseUrl.toHttpUrl().host && url.host != API_HOST) return null
        val id = url.queryParameter("id")?.trim()?.takeIf { it.isNumericId() }
            ?: url.pathSegments.firstOrNull { it.isNumericId() }
            ?: return null
        return getSeries(id).toSManga()
    }

    override fun getMangaUrl(manga: SManga): String {
        val pageUrl = manga.memo["page_url"]?.stringOrNull?.takeIf { it.startsWith("http") }
        return pageUrl ?: "$baseUrl/series.html?id=${manga.url}"
    }

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        if (fetchDetails) getSeries(manga.url).applyDetails(manga)
        return SMangaUpdate(manga, emptyList())
    }

    private suspend fun getSeries(id: String): SeriesDetails {
        val url = "$API_URL/v1/series".toHttpUrl().newBuilder()
            .addPathSegment(id)
            .build()
        return client.get(url, apiHeaders, Fetch.XHR).parseAs<SeriesDetails>()
    }

    override val supportsRelatedMangas get() = true

    override suspend fun getRelatedMangaList(manga: SManga): List<SManga> = getSeries(manga.url).relatedMangas()

    override suspend fun getPageList(chapter: SChapter): List<Page> = throw UnsupportedOperationException("MangaUpdates has no chapters")

    override val supportsFilterFetching = true

    // Genres and categories change rarely, so the framework caches them on disk
    override suspend fun fetchFilterData(): JsonElement {
        val genres = client.get(API_GENRES_URL, apiHeaders, Fetch.XHR).parseAs<List<GenreInfo>>()
        val categories = if (FETCH_NEW_CATEGORIES) fetchCategories() else emptyList()
        val data = FilterData(genres = genres, categories = categories)
        return jsonInstance.encodeToJsonElement(FilterData.serializer(), data)
    }

    override fun getFilterList(data: JsonElement?): FilterList {
        val filterData = data?.let(::filterDataFrom)
        val genreGroup = filterData?.genres?.toGenreGroup()
        // Fetched tags come first so they keep their usage counts; the bundled list fills in the rest and
        // makes the tag groups available even before the first fetch has finished.
        val categoryGroups = (filterData?.categories.orEmpty() + BUNDLED_CATEGORIES)
            .toCategoryGroups(globalSettings.categoryListOptions)

        return FilterList(
            listOfNotNull<Filter<*>>(
                SortFilter(),
                SearchFieldFilter(),
                IncludeGenresFilter(),
                ExcludeGenresFilter(),
                IncludeCategoriesFilter(),
                ExcludeCategoriesFilter(),
                Filter.Separator(),
                // MangaUpdates can only require every selected genre and category at once; it has no "any of" matching
                Filter.Header("Selected genres and categories must all match"),
                genreGroup,
            ) + categoryGroups + listOf<Filter<*>>(
                TypeGroup(),
                ReleaseFiltersGroup(),
                LicensedFilter(),
                YearFilter(),
            ),
        )
    }
}

private fun buildSearchRequest(
    page: Int,
    query: String? = null,
    stype: String? = null,
    licensed: String? = null,
    type: List<String>? = null,
    year: String? = null,
    category: List<String>? = null,
    filters: List<String>? = null,
    genre: List<String>? = null,
    excludeGenre: List<String>? = null,
    orderby: String? = null,
): SeriesSearchRequest = SeriesSearchRequest(
    search = query,
    stype = stype,
    licensed = licensed,
    type = type,
    year = year,
    category = category,
    filters = filters,
    genre = genre,
    excludeGenre = excludeGenre,
    orderby = orderby,
    page = page,
    perpage = PAGE_SIZE,
)

private fun String.isNumericId() = isNotEmpty() && all(Char::isDigit)

private fun String.sameName(other: String) = normalizeName() == other.normalizeName()

private fun MutableList<String>.addIfMissing(name: String) {
    if (none { it.sameName(name) }) add(name)
}

private const val API_HOST = "api.mangaupdates.com"
private const val API_URL = "https://$API_HOST"
private const val PAGE_SIZE = 50
private const val CATEGORY_PAGE_SIZE = 50
private const val MAX_CATEGORY_PAGES = 80

// Set to false once every tag is bundled in CategoryAssignments.kt, to stop the ~63 requests that look for new tags.
private const val FETCH_NEW_CATEGORIES = false
private const val USER_AGENT = "WaleedMangaUpdates/0.1 " +
    "(+https://github.com/Nobody412/Waleed-extension-source)"
private val API_SEARCH_URL = "$API_URL/v1/series/search".toHttpUrl()
private val API_CATEGORIES_SEARCH_URL = "$API_URL/v1/categories/search".toHttpUrl()
private val API_GENRES_URL = "$API_URL/v1/genres".toHttpUrl()
private val YEAR_PATTERN = Regex("""\d{4}""")
private val RETRY_CODES = setOf(429, 503)
