package eu.kanade.tachiyomi.extension.all.mangaupdates

/**
 * The bundled tag list, and the easiest place to sort tags by hand.
 *
 * Put each tag on its own line under the group it belongs to. Tags listed here:
 *  - show up in the filters straight away, without waiting for MangaUpdates to be fetched,
 *  - always go in the group you put them under, overriding the keyword rules in CategoryGroups.kt.
 *
 * Rules for editing:
 *  - A line like [Themes] starts a group. A name that isn't one of the existing groups makes a new group.
 *  - Every other line is one tag name, spelled as on MangaUpdates (capitals don't matter).
 *  - Lines starting with # and blank lines are ignored.
 *  - Tags before the first [Group] line are ignored, so you can paste a raw list there and move lines down later.
 *  - Use [Other] to keep a tag out of every other group.
 *
 * To get every tag on the site, run tools/export_categories.py (see that file).
 */
internal val CATEGORY_ASSIGNMENTS = """
# Examples; replace or extend with your own list.
[Derivative Work]
Parody
Crossover

[Work Info]
Full Color
Webtoon
""".trimIndent()

/** Tag name (normalized) to group name, parsed from [CATEGORY_ASSIGNMENTS]. */
internal val ASSIGNED_GROUPS: Map<String, String> by lazy { parseAssignments(CATEGORY_ASSIGNMENTS) }

/** Tags written in [CATEGORY_ASSIGNMENTS], with their original spelling. */
internal val BUNDLED_CATEGORIES: List<CategoryRecord> by lazy { parseBundledNames(CATEGORY_ASSIGNMENTS).map { CategoryRecord(it, null) } }

private fun assignmentLines(text: String) = text.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() && !it.startsWith("#") }

private fun heading(line: String): String? = if (line.startsWith("[") && line.endsWith("]")) {
    line.substring(1, line.length - 1).trim()
} else {
    null
}

/** Reuses an existing group's spelling so "[themes]" and "[Themes]" don't make two groups. */
private fun canonicalGroup(name: String): String = (CATEGORY_RULES.map { it.group } + OTHER_GROUP)
    .firstOrNull { it.equals(name, ignoreCase = true) } ?: name

internal fun parseAssignments(text: String): Map<String, String> {
    val result = HashMap<String, String>()
    var group: String? = null
    assignmentLines(text).forEach { line ->
        val title = heading(line)
        if (title != null) {
            group = title.takeIf { it.isNotEmpty() }?.let(::canonicalGroup)
        } else {
            group?.let { result[line.normalizeName()] = it }
        }
    }
    return result
}

internal fun parseBundledNames(text: String): List<String> {
    val names = mutableListOf<String>()
    var inGroup = false
    assignmentLines(text).forEach { line ->
        val title = heading(line)
        if (title != null) {
            inGroup = title.isNotEmpty()
        } else if (inGroup) {
            names += line
        }
    }
    return names
}
