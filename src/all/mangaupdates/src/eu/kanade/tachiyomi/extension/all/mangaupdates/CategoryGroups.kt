package eu.kanade.tachiyomi.extension.all.mangaupdates

/**
 * MangaUpdates categories are a flat, user-voted list with no parent/child data,
 * so the groups shown in the filters come from the rules below.
 *
 * The first matching rule wins, so order matters: put narrow groups (Parody, Based On)
 * before broad keyword groups. To improve the categorization, edit [CATEGORY_RULES] only;
 * anything unmatched lands in [OTHER_GROUP].
 */
internal class CategoryRule(
    val group: String,
    /** Whole normalized names, e.g. "parody". */
    val exact: Set<String> = emptySet(),
    /** Normalized names that start with one of these, e.g. "based on". */
    val prefixes: List<String> = emptyList(),
    /** Whole words or phrases anywhere in the name, e.g. "protagonist". Plurals must be listed. */
    val words: Set<String> = emptySet(),
) {
    fun matches(normalized: String, padded: String): Boolean = normalized in exact ||
        prefixes.any { normalized.startsWith(it) } ||
        words.any { " $it " in padded }
}

internal const val OTHER_GROUP = "Other"

internal val CATEGORY_RULES: List<CategoryRule> = listOf(
    CategoryRule(
        group = "Based On",
        prefixes = listOf("based on", "based off", "adapted from"),
    ),
    CategoryRule(
        group = "Adaptations",
        prefixes = listOf("adapted to", "adaptation"),
    ),
    CategoryRule(
        group = "Parody & Crossover",
        exact = setOf("parody", "crossover"),
        words = setOf("parody", "parodies", "crossover", "fanfiction", "fan fiction", "fan work", "fan works"),
    ),
    CategoryRule(
        group = "Isekai & Rebirth",
        words = setOf(
            "isekai", "another world", "reincarnation", "reincarnated", "transmigration", "transported",
            "summoned", "regression", "regressor", "returner", "time travel", "time loop", "rebirth", "second chance",
        ),
    ),
    CategoryRule(
        group = "Mature & Dark Themes",
        words = setOf(
            "gore", "violence", "nudity", "sex", "sexual", "explicit", "rape", "incest", "bdsm", "prostitution",
            "abuse", "torture", "murder", "suicide", "drug", "drugs", "cannibalism", "harassment", "bullying",
            "stalking", "kidnapping",
        ),
    ),
    CategoryRule(
        group = "Protagonist & Characters",
        words = setOf(
            "protagonist", "protagonists", "lead", "leads", "heroine", "hero", "villain", "villainess", "antihero",
            "anti hero", "genius", "overpowered", "mc",
        ),
    ),
    CategoryRule(
        group = "Romance & Relationships",
        words = setOf(
            "love", "romance", "romantic", "marriage", "married", "couple", "couples", "harem", "reverse harem",
            "boyfriend", "girlfriend", "dating", "relationship", "relationships", "husband", "wife", "fiance",
            "fiancee", "engagement", "childhood friend", "childhood friends", "crush", "jealousy", "love triangle",
            "first love", "unrequited love",
        ),
    ),
    CategoryRule(
        group = "Game Elements",
        words = setOf(
            "game", "games", "gamer", "gamers", "video game", "video games", "level", "levels", "skill", "skills",
            "status window", "mmorpg", "vrmmo", "dungeon", "dungeons", "tower", "virtual reality",
        ),
    ),
    CategoryRule(
        group = "Supernatural & Fantasy",
        words = setOf(
            "magic", "magical", "magician", "mage", "wizard", "witch", "superpower", "superpowers", "super powers",
            "supernatural", "monster", "monsters", "demon", "demons", "dragon", "dragons", "vampire", "vampires",
            "ghost", "ghosts", "spirit", "spirits", "youkai", "yokai", "elf", "elves", "fairy", "cultivation",
            "martial arts", "sword", "swords", "swordsman", "swordplay", "god", "gods", "angel", "angels",
            "zombie", "zombies", "werewolf", "beast", "beasts", "curse", "curses", "exorcist", "alchemy",
            "necromancer",
        ),
    ),
    CategoryRule(
        group = "Work, Hobbies & Sports",
        words = setOf(
            "cooking", "chef", "food", "restaurant", "music", "band", "idol", "idols", "singer", "sports", "baseball",
            "soccer", "basketball", "volleyball", "tennis", "swimming", "racing", "boxing", "fishing", "gambling",
            "medical", "doctor", "hospital", "detective", "police", "military", "soldier", "office", "workplace",
            "company", "artist", "voice actor", "entertainment industry", "show business",
        ),
    ),
    CategoryRule(
        group = "Format & Style",
        words = setOf(
            "4 koma", "yonkoma", "full color", "webtoon", "long strip", "anthology", "omnibus", "one shot", "oneshot",
            "short stories", "episodic", "vertical scroll",
        ),
    ),
    CategoryRule(
        group = "Setting & World",
        words = setOf(
            "school", "academy", "high school", "college", "university", "medieval", "modern", "historical",
            "post apocalyptic", "apocalypse", "dystopia", "alternate world", "parallel world", "kingdom", "empire",
            "royalty", "nobility", "palace", "space", "future", "ancient",
        ),
    ),
)

private val NON_ALPHANUMERIC = Regex("""[^\p{L}\p{N}]+""")

private fun CategoryRecord.groupName(): String {
    val normalized = category.normalizeName()
    val padded = " " + normalized.replace(NON_ALPHANUMERIC, " ").trim() + " "
    return CATEGORY_RULES.firstOrNull { it.matches(normalized, padded) }?.group ?: OTHER_GROUP
}

/** Groups categories by [CATEGORY_RULES]; groups follow rule order with [OTHER_GROUP] last, tags are sorted by name. */
fun List<CategoryRecord>.toCategoryGroups(): List<CategoryGroup> {
    val byGroup = filter { it.category.isNotBlank() }
        .distinctBy { it.category.normalizeName() }
        .groupBy { it.groupName() }

    val order = CATEGORY_RULES.map { it.group } + OTHER_GROUP

    return order.mapNotNull { group ->
        byGroup[group]?.let { members ->
            CategoryGroup(
                group,
                members.sortedBy { it.category.lowercase() }.map { CategoryTriState(it.category, it.category) },
            )
        }
    }
}
