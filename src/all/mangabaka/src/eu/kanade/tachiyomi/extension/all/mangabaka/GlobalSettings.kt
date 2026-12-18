
package eu.kanade.tachiyomi.extension.all.mangabaka

import android.content.SharedPreferences
import androidx.preference.CheckBoxPreference
import androidx.preference.EditTextPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.PreferenceScreen

class GlobalSettings(
    private val preferences: SharedPreferences,
) {
    fun setupPreferenceScreen(screen: PreferenceScreen) {
        CheckBoxPreference(screen.context).apply {
            key = KEY_ENABLED
            title = "Enable global filters"
            summary = "Apply global exclusions to popular, latest and search results"
            setDefaultValue(true)
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_EXCLUDED_GENRES
            title = "Excluded genres"
            dialogTitle = title
            dialogMessage = "Enter genre names separated by commas."
            summary = "Comma-separated genre names"
            setDefaultValue("")
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_EXCLUDED_TAGS
            title = "Excluded tags"
            dialogTitle = title
            dialogMessage = "Enter tag names separated by commas."
            summary = "Comma-separated tag names"
            setDefaultValue("")
        }.also(screen::addPreference)

        EditTextPreference(screen.context).apply {
            key = KEY_DEMOGRAPHICS
            title = "Demographic blacklist"
            dialogTitle = title
            dialogMessage = "Enter demographic names separated by commas."
            summary = "Comma-separated demographic names"
            setDefaultValue("")
        }.also(screen::addPreference)

        MultiSelectListPreference(screen.context).apply {
            key = KEY_RATINGS
            title = "Allowed content ratings"
            dialogTitle = title
            entries = RATING_LABELS
            entryValues = RATING_VALUES
            setDefaultValue(DEFAULT_RATINGS)
            summary = "Select the content ratings allowed globally"
        }.also(screen::addPreference)

        CheckBoxPreference(screen.context).apply {
            key = KEY_HIDE_NSFW
            title = "Hide NSFW"
            summary = "Exclude erotica and pornographic content regardless of the rating selection"
            setDefaultValue(false)
        }.also(screen::addPreference)
    }

    val enabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, true)

    val excludedGenres: Set<String>
        get() = preferences.getString(KEY_EXCLUDED_GENRES, "").orEmpty().asNames()

    val excludedTags: Set<String>
        get() = preferences.getString(KEY_EXCLUDED_TAGS, "").orEmpty().asNames()

    val demographicBlacklist: Set<String>
        get() = preferences.getString(KEY_DEMOGRAPHICS, "").orEmpty().asNames()

    val allowedRatings: Set<String>
        get() = preferences.getStringSet(KEY_RATINGS, DEFAULT_RATINGS)?.toSet() ?: emptySet()

    val hideNsfw: Boolean
        get() = preferences.getBoolean(KEY_HIDE_NSFW, false)

    fun allows(series: Series): Boolean {
        if (!enabled) return true

        val rating = series.contentRating?.lowercase()

        if (hideNsfw && rating in NSFW_RATINGS) return false

        if (allowedRatings.isNotEmpty() && rating !in allowedRatings) {
            return false
        }

        val tags = series.tags.orEmpty()

        if (tags.any {
                it.isGenre == true && normalize(it.name) in excludedGenres
            }
        ) {
            return false
        }

        if (tags.any {
                normalize(it.name) in excludedTags
            }
        ) {
            return false
        }

        if (tags.any {
                it.isDemographic == true &&
                    normalize(it.name) in demographicBlacklist
            }
        ) {
            return false
        }

        return true
    }

    private fun String.asNames(): Set<String> = split(',')
        .map { normalize(it) }
        .filter { it.isNotEmpty() }
        .toSet()

    private fun normalize(value: String): String = value.lowercase()
        .replace(NAME_SEPARATORS, " ")
        .trim()

    companion object {
        const val KEY_ENABLED = "global_filters_enabled"
        const val KEY_EXCLUDED_GENRES = "global_excluded_genres"
        const val KEY_EXCLUDED_TAGS = "global_excluded_tags"
        const val KEY_DEMOGRAPHICS = "global_demographic_blacklist"
        const val KEY_RATINGS = "global_allowed_ratings"
        const val KEY_HIDE_NSFW = "global_hide_nsfw"

        private val NAME_SEPARATORS = Regex("[\\s_-]+")

        val RATING_VALUES = arrayOf(
            "safe",
            "suggestive",
            "erotica",
            "pornographic",
        )

        val RATING_LABELS = arrayOf(
            "Safe",
            "Suggestive",
            "Erotica",
            "Pornographic",
        )

        val DEFAULT_RATINGS = setOf("safe", "suggestive")

        val NSFW_RATINGS = setOf("erotica", "pornographic")
    }
}
