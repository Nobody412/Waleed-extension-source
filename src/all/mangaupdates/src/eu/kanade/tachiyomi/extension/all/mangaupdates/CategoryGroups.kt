package eu.kanade.tachiyomi.extension.all.mangaupdates

/**
 * MangaUpdates categories are a flat, user-voted list with no parent/child data, so there is no
 * automatic grouping here: a tag's group comes only from an exact entry in CategoryAssignments.kt.
 * A tag not listed there goes in [OTHER_GROUP]. Nothing is inferred from a tag's name.
 */
internal const val OTHER_GROUP = "Other"

private val NON_ALPHANUMERIC = Regex("""[^\p{L}\p{N}]+""")

internal fun String.normalizeForMatch(): String = normalizeName().replace(NON_ALPHANUMERIC, " ").trim()

private fun CategoryRecord.groupName(): String = ASSIGNED_GROUPS[category.normalizeName()] ?: OTHER_GROUP

/** Groups categories by the exact assignments in CategoryAssignments.kt; groups are alphabetical with [OTHER_GROUP] last. */
fun List<CategoryRecord>.toCategoryGroups(options: CategoryListOptions = CategoryListOptions()): List<CategoryGroup> {
    val comparator: Comparator<CategoryRecord> = if (options.sortByUsage) {
        compareByDescending<CategoryRecord> { it.usage ?: 0 }.thenBy { it.category.lowercase() }
    } else {
        compareBy { it.category.lowercase() }
    }

    val byGroup = filter {
        it.category.isNotBlank() &&
            it.category.normalizeName() !in options.hidden &&
            (it.usage == null || it.usage >= options.minUsage)
    }
        .distinctBy { it.category.normalizeName() }
        .groupBy { it.groupName() }

    val order = (ASSIGNED_GROUPS.values.distinct() + OTHER_GROUP).distinct()

    return order.mapNotNull { group ->
        byGroup[group]?.let { members ->
            CategoryGroup(
                group,
                members.sortedWith(comparator).map { CategoryTriState(it.category, it.category) },
            )
        }
    }
}

/** User settings that shape the tag groups. They only hide or reorder tags; typed categories still reach every tag. */
class CategoryListOptions(
    /** Normalized names of tags to leave out of the groups. */
    val hidden: Set<String> = emptySet(),
    /** Tags used by fewer series than this are left out. */
    val minUsage: Int = 0,
    val sortByUsage: Boolean = false,
)
