package eu.kanade.tachiyomi.extension.all.mangabaka

import android.content.SharedPreferences
import androidx.preference.CheckBoxPreference
import androidx.preference.EditTextPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.PreferenceScreen

/** Preferences shared by every MangaBaka catalogue view. */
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
            key = KEY_EXCLUDED_TAGS
            title = "Excluded tags"
            dialogTitle = title
            dialogMessage = "Enter tag names separated by commas. Names are matched without regard to case."
            summary = "Comma-separated tag names; leave empty for none"
            setDefaultValue("")
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_DEMOGRAPHICS
            title = "Demographic blacklist"
            dialogTitle = title
            dialogMessage = "Enter demographic tag names separated by commas (for example, Shounen or Josei)."
            summary = "Comma-separated demographic names; leave empty for none"
            setDefaultValue("")
        }.also(screen::addPreference)

        MultiSelectListPreference(screen.context).apply {
            key = KEY_RATINGS
            title = "Allowed content ratings"
            dialogTitle = title
            entries = RATING_LABELS
            entryValues = RATING_VALUES
            setDefaultValue(setOf("safe", "suggestive"))
            summary = "Select allowed ratings; clear all to allow every rating (unless Hide NSFW is enabled)"
        }.also(screen::addPreference)

        CheckBoxPreference(screen.context).apply {
            key = KEY_HIDE_NSFW
            title = "Hide NSFW content"
            summary = "Always exclude erotica and pornographic titles, regardless of the allowed ratings above"
            setDefaultValue(false)
        }.also(screen::addPreference)
    }

    val enabled
        get() = preferences.getBoolean(KEY_ENABLED, true)

    val excludedGenres
        get() = preferences.getString(KEY_EXCLUDED_GENRES, "").orEmpty().asNames()

    val excludedTags
        get() = preferences.getString(KEY_EXCLUDED_TAGS, "").orEmpty().asNames()

    val demographicBlacklist
        get() = preferences.getString(KEY_DEMOGRAPHICS, "").orEmpty().asNames()

    val allowedRatings
        get() = preferences.getStringSet(KEY_RATINGS, setOf("safe", "suggestive")) ?: emptySet()

    val hideNsfw
        get() = preferences.getBoolean(KEY_HIDE_NSFW, false)

    fun allows(series: Series): Boolean {
        if (!enabled) return true

        val rating = series.contentRating
        if (rating == null) return false
        if (hideNsfw && rating in NSFW_RATINGS) return false
        if (allowedRatings.isNotEmpty() && rating !in allowedRatings) return false

        val seriesTags = series.tags.orEmpty()
        val excludedGenreSet = excludedGenres
        val excludedTagSet = excludedTags
        val excludedDemographicSet = demographicBlacklist

        return seriesTags.none { tag ->
            val name = tag.name.normalized()
            (tag.isGenre == true && name in excludedGenreSet) ||
                name in excludedTagSet ||
                (tag.isDemographic == true && name in excludedDemographicSet)
        }
    }

    private fun String.asNames() =
        split(',')
            .map { it.trim().normalized() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun String.normalized() =
        lowercase().replace(Regex("[\\s_-]+"), " ").trim()

    companion object {
        const val KEY_ENABLED = "global_filters_enabled"
        const val KEY_EXCLUDED_GENRES = "global_excluded_genres"
        const val KEY_EXCLUDED_TAGS = "global_excluded_tags"
        const val KEY_DEMOGRAPHICS = "global_demographic_blacklist"
        const val KEY_RATINGS = "global_allowed_ratings"
        const val KEY_HIDE_NSFW = "global_hide_nsfw"

        val RATING_VALUES = arrayOf("safe", "suggestive", "erotica", "pornographic")
        val RATING_LABELS = arrayOf("Safe", "Suggestive", "Erotica", "Pornographic")
        val NSFW_RATINGS = setOf("erotica", "pornographic")
    }
}
