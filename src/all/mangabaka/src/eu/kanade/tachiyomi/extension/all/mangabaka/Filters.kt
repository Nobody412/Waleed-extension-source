package eu.kanade.tachiyomi.extension.all.mangabaka

import eu.kanade.tachiyomi.source.model.Filter

class SortFilter :
    Filter.Select<String>(
        "Sort by",
        SORTS.map { it.first }.toTypedArray(),
    ) {
    val value get() = SORTS[state].second

    private companion object {
        // An empty value means best match when searching and top score when browsing
        val SORTS = listOf(
            "Default" to "",
            "Relevance" to "relevance_desc",
            "Score" to "score_desc",
            "Latest" to "latest",
            "Random" to "random",
        )
    }
}

class ValueCheckBox(name: String, val value: String, default: Boolean = false) : Filter.CheckBox(name, default)

class TypeGroup :
    Filter.Group<ValueCheckBox>(
        "Type",
        listOf(
            ValueCheckBox("Manga", "manga"),
            ValueCheckBox("Manhwa", "manhwa"),
            ValueCheckBox("Manhua", "manhua"),
            ValueCheckBox("Novel", "novel"),
            ValueCheckBox("OEL", "oel"),
            ValueCheckBox("Other", "other"),
        ),
    )

class StatusGroup :
    Filter.Group<ValueCheckBox>(
        "Status",
        listOf(
            ValueCheckBox("Releasing", "releasing"),
            ValueCheckBox("Completed", "completed"),
            ValueCheckBox("Hiatus", "hiatus"),
            ValueCheckBox("Cancelled", "cancelled"),
            ValueCheckBox("Upcoming", "upcoming"),
        ),
    )

class ContentRatingGroup :
    Filter.Group<ValueCheckBox>(
        "Content rating",
        listOf(
            ValueCheckBox("Safe", "safe", true),
            ValueCheckBox("Suggestive", "suggestive", true),
            ValueCheckBox("Erotica", "erotica"),
            ValueCheckBox("Pornographic", "pornographic"),
        ),
    )

class TagModeFilter :
    Filter.Select<String>(
        "Included tags must match",
        MODES.map { it.first }.toTypedArray(),
    ) {
    val value get() = MODES[state].second

    private companion object {
        val MODES = listOf(
            "All selected tags" to "and",
            "Any selected tag" to "or",
        )
    }
}

class AnimeFilter :
    Filter.Select<String>(
        "Anime adaptation",
        OPTIONS.map { it.first }.toTypedArray(),
    ) {
    val value get() = OPTIONS[state].second

    private companion object {
        val OPTIONS = listOf(
            "Any" to null,
            "Has one" to "true",
            "Doesn't have one" to "false",
        )
    }
}

class StaffFilter : Filter.Text("Author or artist")

class YearFromFilter : Filter.Text("Published from year (YYYY)")

class YearToFilter : Filter.Text("Published until year (YYYY)")

class MinRatingFilter : Filter.Text("Minimum rating (0-100)")

class TagTriState(name: String, val id: Int) : Filter.TriState(name)

class TagGroup(name: String, tags: List<TagTriState>) : Filter.Group<TagTriState>(name, tags)

class IncludeTagsFilter : Filter.Text("Include tags (comma separated)")

class ExcludeTagsFilter : Filter.Text("Exclude tags (comma separated)")

fun List<Tag>.toGenreGroup(): TagGroup? = filter { it.isGenre == true }
    .sortedBy { it.name.lowercase() }
    .map { TagTriState(it.name, it.id) }
    .takeIf { it.isNotEmpty() }
    ?.let { TagGroup("Genres", it) }

private const val MAX_SUGGESTIONS = 5

private val SEPARATORS = Regex("[\\s_-]+")

private fun String.normalized() = lowercase().replace(SEPARATORS, " ").trim()

/**
 * Finds the tag a typed name refers to. An exact name wins; otherwise a single prefix or substring match is used.
 * Anything unclear throws with up to five suggestions, which the app shows as the error.
 */
fun List<Tag>.resolveTag(typed: String): Tag {
    val query = typed.normalized()
    filter { it.name.normalized() == query }
        .maxByOrNull { it.seriesCount ?: 0.0 }
        ?.let { return it }

    val candidates = filter { it.name.normalized().startsWith(query) }
        .ifEmpty { filter { it.name.normalized().contains(query) } }
    if (candidates.size == 1) return candidates.single()

    require(candidates.isNotEmpty()) { "No tag matches \"$typed\"" }
    val suggestions = candidates
        .sortedByDescending { it.seriesCount ?: 0.0 }
        .map { it.name }
        .distinct()
        .take(MAX_SUGGESTIONS)
    throw IllegalArgumentException("\"$typed\" matches several tags, did you mean: ${suggestions.joinToString()}?")
}
