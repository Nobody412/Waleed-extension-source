package eu.kanade.tachiyomi.extension.all.mangaupdates

/**
 * MangaUpdates categories are a flat, user-voted list with no parent/child data,
 * so the groups shown in the filters come from the rules below.
 *
 * The first matching rule wins, so order matters: put narrow groups (Derivative Work, Work Info)
 * before broad ones. Groups are shown alphabetically with [OTHER_GROUP] last, whatever the rule order.
 * To improve the categorization, edit [CATEGORY_RULES] only; anything unmatched lands in [OTHER_GROUP].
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

/** Splits a comma or line separated list into the lowercase set a rule matches against. */
private fun terms(text: String): Set<String> = text.split(',', '\n')
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .toSet()

internal val CATEGORY_RULES: List<CategoryRule> = listOf(
    CategoryRule(
        group = "Derivative Work",
        exact = setOf("parody", "crossover"),
        words = terms(
            """
            parody, parodies, crossover, fanfiction, fan fiction, fan work, fan works, spin off, spinoff,
            alternate universe, doujin
            """,
        ),
    ),
    CategoryRule(
        group = "Work Info",
        prefixes = listOf("based on", "based off", "adapted from", "adapted to", "adaptation"),
        words = terms(
            """
            4 koma, yonkoma, full color, webtoon, long strip, anthology, omnibus, one shot, oneshot, short stories,
            episodic, vertical scroll, award winning, sequel, prequel
            """,
        ),
    ),
    CategoryRule(
        group = "Audiobook",
        words = terms("audiobook, audiobooks, audio drama, drama cd"),
    ),
    CategoryRule(
        group = "Audience Demographics",
        words = terms(
            """
            shounen, shoujo, seinen, josei, kids, children, teen, teens, all ages, boys love, girls love, bl, gl,
            yaoi, yuri, male audience, female audience
            """,
        ),
    ),
    CategoryRule(
        group = "Sexual Content",
        words = terms(
            """
            sex, sexual, nudity, explicit, rape, incest, bdsm, prostitution, erotic, erotica, fetish, masturbation,
            virginity, threesome, orgy, bondage, voyeurism, exhibitionism
            """,
        ),
    ),
    CategoryRule(
        group = "Species & Creatures",
        words = terms(
            """
            monster, monsters, demon, demons, dragon, dragons, vampire, vampires, ghost, ghosts, spirit, spirits,
            youkai, yokai, elf, elves, fairy, fairies, beast, beasts, beastman, werewolf, zombie, zombies, angel,
            angels, oni, kitsune, mermaid, slime, orc, orcs, goblin, goblins, dwarf, dwarves, robot, robots, alien,
            aliens, dinosaur, dinosaurs, cat, cats, dog, dogs, animal, animals, undead, succubus, incubus, wolf, fox
            """,
        ),
    ),
    CategoryRule(
        group = "Character Types",
        words = terms(
            """
            protagonist, protagonists, lead, leads, main character, main characters, ensemble cast, heroine, hero,
            twin, twins, transgender, crossdressing, cross dressing
            """,
        ),
    ),
    CategoryRule(
        group = "Character Archetype",
        words = terms(
            """
            tsundere, yandere, kuudere, dandere, himedere, tomboy, femme fatale, antihero, anti hero, villain,
            villainess, gyaru, ojousama, otaku, delinquent, sadist, masochist, mad scientist, rival, mentor,
            trickster, chuunibyou, brocon, siscon, imouto
            """,
        ),
    ),
    CategoryRule(
        group = "Occupations",
        words = terms(
            """
            chef, doctor, nurse, teacher, detective, police, soldier, military, idol, idols, singer, voice actor,
            actor, actress, model, artist, manga artist, writer, author, office worker, maid, butler, bodyguard,
            assassin, hunter, knight, mercenary, adventurer, pilot, lawyer, scientist, programmer, exorcist, priest,
            monk, ninja, samurai, pirate, thief, bounty hunter, farmer, merchant, shopkeeper, bartender
            """,
        ),
    ),
    CategoryRule(
        group = "Activities",
        words = terms(
            """
            cooking, music, band, sports, baseball, soccer, football, basketball, volleyball, tennis, swimming,
            racing, boxing, fishing, gambling, dancing, martial arts, cycling, running, climbing, camping, travel,
            road trip, cosplay, karaoke, board game, board games, video game, video games, gaming, esports, mahjong,
            golf, skating, skiing, surfing, wrestling, fencing, kendo, judo, karate, archery, drawing, painting,
            photography
            """,
        ),
    ),
    CategoryRule(
        group = "Relationship",
        words = terms(
            """
            love, romance, romantic, marriage, married, couple, couples, harem, reverse harem, boyfriend, girlfriend,
            dating, relationship, relationships, husband, wife, fiance, fiancee, engagement, childhood friend,
            childhood friends, crush, jealousy, love triangle, first love, unrequited love, sibling, siblings,
            brother, sister, family, parent, mother, father, friendship, enemies to lovers, master servant,
            teacher student, age gap, arranged marriage, contract marriage, stepbrother, stepsister, cousin
            """,
        ),
    ),
    CategoryRule(
        group = "Narrative Tropes",
        words = terms(
            """
            time travel, time loop, reincarnation, reincarnated, transmigration, regression, regressor, returner,
            transported, summoned, second chance, amnesia, identity swap, body swap, death game, survival,
            tournament, misunderstanding, plot twist, twist, foreshadowing, unreliable narrator, fish out of water,
            rags to riches, mistaken identity, secret identity, love at first sight, slow burn, rebirth
            """,
        ),
    ),
    CategoryRule(
        group = "Time Period",
        words = terms(
            """
            medieval, ancient, edo, meiji, taisho, showa, heian, sengoku, warring states, victorian, renaissance,
            feudal, future, past, historical, 20th century, 19th century, wwii, world war, 1920s
            """,
        ),
    ),
    CategoryRule(
        group = "Tone",
        words = terms(
            """
            dark, serious, lighthearted, light hearted, comedic, funny, wholesome, heartwarming, bittersweet,
            melancholic, gritty, bleak, tragic, angst, fluff, cute, sweet, hopeful, happy ending, sad ending,
            bad ending, tearjerker, ominous
            """,
        ),
    ),
    CategoryRule(
        group = "Themes",
        words = terms(
            """
            violence, gore, graphic violence, blood, death, torture, murder, suicide, abuse, bullying, war,
            politics, crime, drug, drugs, revenge, betrayal, coming of age, found family, redemption, justice,
            power struggle, identity, loneliness, depression, mental illness, trauma, grief, corruption, capitalism,
            religion, slavery, discrimination, racism, feminism, environment, philosophy, cannibalism, harassment,
            stalking, kidnapping
            """,
        ),
    ),
    CategoryRule(
        group = "World Building",
        words = terms(
            """
            isekai, another world, alternate world, parallel world, post apocalyptic, apocalypse, dystopia, utopia,
            magic system, cultivation, kingdom, empire, nobility, royalty, virtual reality, vrmmo, level system,
            game elements, status window, supernatural powers, superpower, superpowers, super powers, supernatural,
            magic, magical, magician, mage, wizard, witch, mecha, steampunk, cyberpunk, fantasy world, demon lord,
            guild, dungeon, dungeons, tower, elemental, alchemy, space
            """,
        ),
    ),
    CategoryRule(
        group = "Locations",
        words = terms(
            """
            tokyo, japan, china, korea, america, europe, england, london, paris, russia, india, africa, asia, island,
            mountain, forest, desert, ocean, sea, beach, outer space, underwater, hell, heaven, underworld, castle,
            palace, prison, temple, shrine, church, hot springs, onsen, jungle, cave, arctic, city, village,
            countryside, small town, rural
            """,
        ),
    ),
    CategoryRule(
        group = "Settings",
        words = terms(
            """
            school, high school, academy, college, university, workplace, office, boarding school, dormitory,
            hospital, apartment, modern day, modern, urban fantasy, military academy, magic school, all girls school,
            all boys school, student council, cafe, restaurant, shop, store, hotel, farm
            """,
        ),
    ),
    CategoryRule(
        group = "Objects",
        words = terms(
            """
            sword, swords, weapon, weapons, gun, guns, firearm, ring, mirror, book, books, camera, phone,
            smartphone, computer, car, cars, train, motorcycle, bicycle, airplane, ship, artifact, relic,
            cursed object, doll, dolls, puppet, instrument, guitar, piano, violin, drum, uniform, mask, glasses,
            costume, clothing, armor, cake, tea, coffee, alcohol, game console
            """,
        ),
    ),
    CategoryRule(
        group = "Character Traits",
        words = terms(
            """
            personality, intelligent, smart, genius, kind, cold, cheerful, shy, clumsy, lazy, determined, ambitious,
            cunning, ruthless, brave, cowardly, selfish, naive, innocent, stoic, arrogant, sarcastic, overpowered,
            strong, weak, handsome, beautiful, hair
            """,
        ),
    ),
)

private val NON_ALPHANUMERIC = Regex("""[^\p{L}\p{N}]+""")

private fun CategoryRecord.groupName(): String {
    val normalized = category.normalizeName()
    ASSIGNED_GROUPS[normalized]?.let { return it }
    val padded = " " + normalized.replace(NON_ALPHANUMERIC, " ").trim() + " "
    return CATEGORY_RULES.firstOrNull { it.matches(normalized, padded) }?.group ?: OTHER_GROUP
}

/** User settings that shape the tag groups. They only hide or reorder tags; typed categories still reach every tag. */
class CategoryListOptions(
    /** Normalized names of tags to leave out of the groups. */
    val hidden: Set<String> = emptySet(),
    /** Tags used by fewer series than this are left out. */
    val minUsage: Int = 0,
    val sortByUsage: Boolean = false,
)

/** Groups categories by [CATEGORY_RULES]; groups are listed alphabetically with [OTHER_GROUP] last. */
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

    val order = (CATEGORY_RULES.map { it.group } + ASSIGNED_GROUPS.values)
        .distinct()
        .filter { it != OTHER_GROUP }
        .sorted() + OTHER_GROUP

    return order.mapNotNull { group ->
        byGroup[group]?.let { members ->
            CategoryGroup(
                group,
                members.sortedWith(comparator).map { CategoryTriState(it.category, it.category) },
            )
        }
    }
}
