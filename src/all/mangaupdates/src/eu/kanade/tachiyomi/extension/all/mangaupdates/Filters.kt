package eu.kanade.tachiyomi.extension.all.mangaupdates

import eu.kanade.tachiyomi.source.model.Filter

class SortFilter :
    Filter.Select<String>(
        "Sort by",
        SORTS.map { it.first }.toTypedArray(),
    ) {
    val value get() = SORTS[state].second

    private companion object {
        val SORTS: List<Pair<String, String?>> = listOf<Pair<String, String?>>(
            "Default" to null,
            "Score" to "score",
            "Rating" to "rating",
            "Title" to "title",
            "Newest" to "date_added",
            "Year" to "year",
            "Most reading" to "list_reading",
            "Most wishlisted" to "list_wish",
        )
    }
}

class SearchFieldFilter :
    Filter.Select<String>(
        "Search in",
        OPTIONS.map { it.first }.toTypedArray(),
    ) {
    val value get() = OPTIONS[state].second

    private companion object {
        val OPTIONS: List<Pair<String, String?>> = listOf<Pair<String, String?>>(
            "Title" to null,
            "Description" to "description",
        )
    }
}

class LicensedFilter :
    Filter.Select<String>(
        "Licensed",
        OPTIONS.map { it.first }.toTypedArray(),
    ) {
    val value get() = OPTIONS[state].second

    private companion object {
        val OPTIONS: List<Pair<String, String?>> = listOf<Pair<String, String?>>(
            "Any" to null,
            "Licensed" to "yes",
            "Unlicensed" to "no",
        )
    }
}

class ValueCheckBox(name: String, val value: String, default: Boolean = false) : Filter.CheckBox(name, default)

class TypeGroup :
    Filter.Group<ValueCheckBox>(
        "Type",
        listOf(
            ValueCheckBox("Artbook", "Artbook"),
            ValueCheckBox("Doujinshi", "Doujinshi"),
            ValueCheckBox("Drama CD", "Drama CD"),
            ValueCheckBox("Filipino", "Filipino"),
            ValueCheckBox("French", "French"),
            ValueCheckBox("German", "German"),
            ValueCheckBox("Indonesian", "Indonesian"),
            ValueCheckBox("Malaysian", "Malaysian"),
            ValueCheckBox("Manga", "Manga"),
            ValueCheckBox("Manhua", "Manhua"),
            ValueCheckBox("Manhwa", "Manhwa"),
            ValueCheckBox("Nordic", "Nordic"),
            ValueCheckBox("Novel", "Novel"),
            ValueCheckBox("OEL", "OEL"),
            ValueCheckBox("Russian", "Russian"),
            ValueCheckBox("Spanish", "Spanish"),
            ValueCheckBox("Thai", "Thai"),
            ValueCheckBox("Vietnamese", "Vietnamese"),
        ),
    )

class ReleaseFiltersGroup :
    Filter.Group<ValueCheckBox>(
        "Status and releases",
        listOf(
            ValueCheckBox("Completed", "completed"),
            ValueCheckBox("Scanlated", "scanlated"),
            ValueCheckBox("One-shots", "oneshots"),
            ValueCheckBox("Not one-shots", "no_oneshots"),
            ValueCheckBox("Has releases", "some_releases"),
            ValueCheckBox("No releases", "no_releases"),
        ),
    )

class YearFilter : Filter.Text("Year (YYYY)")

class IncludeGenresFilter : Filter.Text("Include genres (comma separated)")

class ExcludeGenresFilter : Filter.Text("Exclude genres (comma separated)")

class IncludeCategoriesFilter : Filter.Text("Include categories (comma separated)")

class ExcludeCategoriesFilter : Filter.Text("Exclude categories (comma separated)")

class GenreTriState(name: String, val genre: String) : Filter.TriState(name)

class GenreGroup(name: String, genres: List<GenreTriState>) : Filter.Group<GenreTriState>(name, genres)

/** Neutral = ignored, included = category, excluded = "-category" in the search request. */
class CategoryTriState(name: String, val category: String) : Filter.TriState(name)

class CategoryGroup(name: String, categories: List<CategoryTriState>) : Filter.Group<CategoryTriState>(name, categories)

fun List<GenreInfo>.toGenreGroup(): GenreGroup? = sortedBy { it.genre.lowercase() }
    .map { GenreTriState(it.genre, it.genre) }
    .takeIf { it.isNotEmpty() }
    ?.let { GenreGroup("Genres", it) }

private const val MAX_SUGGESTIONS = 8

private val NAME_SEPARATORS = Regex("""[\s_-]+""")

internal fun String.normalizeName(): String = lowercase().replace(NAME_SEPARATORS, " ").trim()

/**
 * Resolves user-entered genre names.
 * Exact matches win, then unique prefix/substring matches.
 * Ambiguous matches produce suggestions.
 */
fun List<GenreInfo>.resolveGenre(typed: String): GenreInfo {
    val query = typed.normalizeName()
    require(query.isNotEmpty()) { "Enter a genre name." }

    filter { it.genre.normalizeName() == query }
        .maxByOrNull { it.seriesCount }
        ?.let { return it }

    val candidates = filter { it.genre.normalizeName().startsWith(query) }
        .ifEmpty { filter { it.genre.normalizeName().contains(query) } }

    if (candidates.size == 1) return candidates.single()

    require(candidates.isNotEmpty()) {
        "No genre found for \"$typed\". Check the spelling or pick one from the Genres filter."
    }

    val suggestions = candidates
        .sortedByDescending { it.seriesCount }
        .map { it.genre }
        .distinct()
        .take(MAX_SUGGESTIONS)

    throw IllegalArgumentException(
        "Genre \"$typed\" is ambiguous. Try one of: ${suggestions.joinToString()}. Use the exact genre name.",
    )
}

/**
 * Resolves a user-entered category name from the API's search suggestions.
 * Exact matches win, then unique prefix/substring matches.
 * Ambiguous matches produce suggestions.
 */
fun List<CategoryRecord>.resolveCategory(typed: String): String {
    val query = typed.normalizeName()
    require(query.isNotEmpty()) { "Enter a category name." }

    filter { it.category.normalizeName() == query }
        .maxByOrNull { it.usage ?: 0 }
        ?.let { return it.category }

    val candidates = filter { it.category.normalizeName().startsWith(query) }
        .ifEmpty { filter { it.category.normalizeName().contains(query) } }

    if (candidates.size == 1) return candidates.single().category

    require(candidates.isNotEmpty()) {
        "No category found for \"$typed\". Check the spelling or use fewer words."
    }

    val suggestions = candidates
        .sortedByDescending { it.usage ?: 0 }
        .map { it.category }
        .distinct()
        .take(MAX_SUGGESTIONS)

    throw IllegalArgumentException(
        "Category \"$typed\" is ambiguous. Try one of: ${suggestions.joinToString()}. Use the exact category name.",
    )
}
