
package eu.kanade.tachiyomi.extension.all.mangabaka

import eu.kanade.tachiyomi.source.model.Filter

class SortFilter :
    Filter.Select<String>(
        "Sort by",
        SORTS.map { it.first }.toTypedArray(),
    ) {
    val value get() = SORTS[state].second

    private companion object {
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

fun List<Tag>.toTagGroups(): List<TagGroup> {
    val tags = filter { it.mergedWith == null }
    val byId = tags.associateBy { it.id }
    val nameCounts = tags.groupingBy { it.name }.eachCount()

    fun Tag.label(): String {
        val parentName = parentId?.let { byId[it]?.name }
        val base = if (nameCounts.getValue(name) > 1 && parentName != null) {
            "$name ($parentName)"
        } else {
            name
        }

        return if (isSpoiler == true) "$base (spoiler)" else base
    }

    fun Tag.rootName(): String {
        var current = this

        repeat(MAX_TREE_DEPTH) {
            current = current.parentId?.let { byId[it] } ?: return current.name
        }

        return current.name
    }

    fun group(name: String, members: List<Tag>) = TagGroup(
        name,
        members.sortedBy { it.name.lowercase() }.map { TagTriState(it.label(), it.id) },
    )

    val (genres, others) = tags.partition { it.isGenre == true }

    return listOfNotNull(
        genres.takeIf { it.isNotEmpty() }?.let { group("Genres", it) },
    ) + others
        .groupBy { it.rootName() }
        .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        .map { (root, members) -> group(root, members) }
}

private const val MAX_TREE_DEPTH = 10
