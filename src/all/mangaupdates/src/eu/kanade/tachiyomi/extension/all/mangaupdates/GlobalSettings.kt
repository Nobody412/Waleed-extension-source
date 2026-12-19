package eu.kanade.tachiyomi.extension.all.mangaupdates

import android.content.SharedPreferences
import android.text.InputType
import androidx.preference.CheckBoxPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen

/** Preferences shared by every MangaUpdates catalogue view. */
class GlobalSettings(private val preferences: SharedPreferences) {

    fun setupPreferenceScreen(screen: PreferenceScreen) {
        CheckBoxPreference(screen.context).apply {
            key = KEY_ENABLED
            title = "Enable global filters"
            summary = "Apply these exclusions to popular, latest and search results"
            setDefaultValue(true)
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_EXCLUDED_GENRES
            title = "Excluded genres"
            dialogTitle = title
            dialogMessage = "Enter genre names separated by commas. Names are matched without regard to case."
            summary = "Comma-separated genre names; leave empty for none"
            setDefaultValue("")
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_DEMOGRAPHICS
            title = "Demographic blacklist"
            dialogTitle = title
            dialogMessage = "Enter demographic genre names separated by commas (for example, Shounen or Josei)."
            summary = "Comma-separated demographic names; leave empty for none"
            setDefaultValue("")
        }.also(screen::addPreference)

        CheckBoxPreference(screen.context).apply {
            key = KEY_HIDE_NSFW
            title = "Hide NSFW content"
            summary = "Exclude titles tagged with Adult, Hentai, Doujinshi, Lolicon, Shotacon, Smut, Ecchi or Mature"
            setDefaultValue(false)
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_HIDDEN_CATEGORIES
            title = "Hidden categories"
            dialogTitle = title
            dialogMessage = "Category names to leave out of the filter list, separated by commas. " +
                "Typing them in the include/exclude boxes still works."
            summary = "Comma-separated category names; leave empty to show all"
            setDefaultValue("")
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_MIN_CATEGORY_USAGE
            title = "Minimum category usage"
            dialogTitle = title
            dialogMessage = "Hide categories used by fewer series than this. Use 0 to show every category."
            summary = "Hide categories used by few series; 0 shows all"
            setDefaultValue("0")
            setOnBindEditTextListener { it.inputType = InputType.TYPE_CLASS_NUMBER }
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = KEY_CATEGORY_SORT
            title = "Sort categories by"
            entries = arrayOf("Name", "Most used")
            entryValues = arrayOf(SORT_NAME, SORT_USAGE)
            summary = "%s"
            setDefaultValue(SORT_NAME)
        }.also(screen::addPreference)
    }

    val enabled
        get() = preferences.getBoolean(KEY_ENABLED, true)

    val excludedGenres
        get() = preferences.getString(KEY_EXCLUDED_GENRES, "").orEmpty().asNames()

    val demographicBlacklist
        get() = preferences.getString(KEY_DEMOGRAPHICS, "").orEmpty().asNames()

    val hideNsfw
        get() = preferences.getBoolean(KEY_HIDE_NSFW, false)

    val categoryListOptions
        get() = CategoryListOptions(
            hidden = preferences.getString(KEY_HIDDEN_CATEGORIES, "").orEmpty().asNames(),
            minUsage = preferences.getString(KEY_MIN_CATEGORY_USAGE, "0")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            sortByUsage = preferences.getString(KEY_CATEGORY_SORT, SORT_NAME) == SORT_USAGE,
        )

    fun allows(series: SeriesRecord): Boolean {
        if (!enabled) return true

        val genres = series.genreNames.map { it.normalizeName() }
        if (hideNsfw && genres.any { it in NSFW_GENRES }) return false

        val excludedGenreSet = excludedGenres
        val demographicSet = demographicBlacklist
        return genres.none { name ->
            name in excludedGenreSet || (name in DEMOGRAPHIC_GENRES && name in demographicSet)
        }
    }

    private fun String.asNames() = split(',')
        .map { it.trim().normalizeName() }
        .filter { it.isNotEmpty() }
        .toSet()

    companion object {
        const val KEY_ENABLED = "global_filters_enabled"
        const val KEY_EXCLUDED_GENRES = "global_excluded_genres"
        const val KEY_DEMOGRAPHICS = "global_demographic_blacklist"
        const val KEY_HIDE_NSFW = "global_hide_nsfw"
        const val KEY_HIDDEN_CATEGORIES = "hidden_categories"
        const val KEY_MIN_CATEGORY_USAGE = "min_category_usage"
        const val KEY_CATEGORY_SORT = "category_sort"
        private const val SORT_NAME = "name"
        private const val SORT_USAGE = "usage"
    }
}

internal val DEMOGRAPHIC_GENRES = setOf(
    "josei",
    "lolicon",
    "seinen",
    "shotacon",
    "shoujo",
    "shoujo ai",
    "shounen",
    "shounen ai",
    "yaoi",
    "yuri",
)

internal val NSFW_GENRES = setOf(
    "adult",
    "hentai",
    "doujinshi",
    "lolicon",
    "shotacon",
    "smut",
    "ecchi",
    "mature",
)
