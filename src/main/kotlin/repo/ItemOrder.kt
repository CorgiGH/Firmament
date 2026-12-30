package moe.nea.firmament.repo

import io.github.moulberry.repo.data.NEUItem
import moe.nea.firmament.util.removeColorCodes

/** The order of the item list: what a player looks for most often comes first, people and monsters come last. */
object ItemOrder {
	enum class Kind { ITEM, PET, BOOK, MINION, SHARD, LOOKS, PERSON, MONSTER }

	private val personTags = listOf("npc", "mayor")
	private val monsterTags = listOf("monster", "creature", "boss", "animal", "pest")

	private val minionId = "_GENERATOR_[0-9]+$".toRegex()

	fun kindOf(item: NEUItem): Kind {
		val id = item.skyblockItemId
		val name = item.displayName.removeColorCodes()
		// "Rosetta (NPC)", "Night Squid (Sea Creature)"
		val tag = if (name.endsWith(")")) name.substringAfterLast('(').lowercase() else ""
		return when {
			name.startsWith("[Lvl") -> Kind.PET
			item.minecraftItemId == "minecraft:enchanted_book" && ";" in id -> Kind.BOOK
			minionId in id -> Kind.MINION
			id.startsWith("ATTRIBUTE_SHARD") -> Kind.SHARD
			personTags.any { it in tag } -> Kind.PERSON
			monsterTags.any { it in tag } -> Kind.MONSTER
			id.startsWith("DYE_") || id.startsWith("PET_SKIN_") || "_RUNE;" in id -> Kind.LOOKS
			"COSMETIC" in item.lore.lastOrNull { it.removeColorCodes().isNotBlank() }.orEmpty() -> Kind.LOOKS
			else -> Kind.ITEM
		}
	}

	private val petLevel = "^\\[Lvl [^]]*] ".toRegex()

	/** What the player calls it: without colors and symbols. A book has the name of its enchant. */
	fun nameOf(item: NEUItem): String {
		val name = item.lore.firstOrNull()?.takeIf { kindOf(item) == Kind.BOOK } ?: item.displayName
		return name.removeColorCodes()
			.replace(petLevel, "")
			.trimStart { !it.isLetterOrDigit() }
			.trimEnd()
	}

	private val nameWithLevel = "(.*) ([IVXLC]+|[0-9]+)".toRegex()

	/** "Sharpness VII" is the seventh of all that are called "Sharpness". */
	fun splitLevel(name: String): Pair<String, Int> {
		val (family, level) = nameWithLevel.matchEntire(name)?.destructured ?: return name to 0
		return family to (level.toIntOrNull() ?: parseRoman(level))
	}

	private fun parseRoman(numeral: String): Int {
		val values = numeral.map { "IVXLC".indexOf(it) }.map { listOf(1, 5, 10, 50, 100)[it] }
		return values.withIndex().sumOf { (index, value) -> if (value < (values.getOrNull(index + 1) ?: 0)) -value else value }
	}

	/** Hypixel writes the name in the color of the rarity. In front of the name of a pet there is a level in grey. */
	private val rarityColor = "§([fa956dbc])".toRegex()

	private class Entry<T>(val thing: T, val item: NEUItem?) {
		val kind = item?.let(::kindOf) ?: Kind.ITEM
		val family: String
		val level: Int
		val rarity = "fa956dbc".indexOf(rarityColor.find(item?.displayName.orEmpty())?.groupValues?.get(1) ?: "f")

		init {
			val (family, level) = splitLevel(item?.let(::nameOf).orEmpty())
			this.family = family.lowercase()
			this.level = level
		}
	}

	fun sort(items: Collection<NEUItem>): List<NEUItem> = sortBy(items) { it }

	/** Puts things in the order of the items that they belong to. */
	fun <T> sortBy(things: Collection<T>, item: (T) -> NEUItem?): List<T> =
		things.map { Entry(it, item(it)) }
			.sortedWith(compareBy({ it.kind }, { it.family }, { it.level }, { it.rarity }, { it.item?.skyblockItemId }))
			.map { it.thing }
}
