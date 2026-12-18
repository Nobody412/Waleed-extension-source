package eu.kanade.tachiyomi.extension.all.mangaupdates

import android.content.SharedPreferences
import androidx.preference.CheckBoxPreference
import androidx.preference.EditTextPreference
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
    }

    val enabled
        get() = preferences.getBoolean(KEY_ENABLED, true)

    val excludedGenres
        get() = preferences.getString(KEY_EXCLUDED_GENRES, "").orEmpty().asNames()

    val demographicBlacklist
        get() = preferences.getString(KEY_DEMOGRAPHICS, "").orEmpty().asNames()

    val hideNsfw
        get() = preferences.getBoolean(KEY_HIDE_NSFW, false)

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
