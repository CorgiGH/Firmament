package moe.nea.firmament.repo

import io.github.moulberry.repo.IReloadable
import io.github.moulberry.repo.NEURepository
import io.github.moulberry.repo.data.NEUItem
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.removeColorCodes
import moe.nea.firmament.util.skyblockId

object ItemNameLookup : IReloadable {
	/** Capital letters and colors do not matter. Items with the same name stand in the order of the item list. */
	private var byName: Map<String, List<SkyblockId>> = mapOf()

	override fun reload(repository: NEURepository) {
		byName = ItemOrder.sort(repository.items.items.values)
			.flatMap { item -> getAllNamesForItem(item).map { it to item.skyblockId } }
			.groupBy({ it.first }, { it.second })
	}

	private fun getAllNamesForItem(item: NEUItem): Set<String> {
		val names = mutableSetOf(clean(item.displayName), clean(ItemOrder.nameOf(item)))
		if (item.displayName.contains("Enchanted Book")) {
			item.lore.firstOrNull()?.let { names.add(clean(it)) }
		}
		return names
	}

	private fun clean(name: String) = name.removeColorCodes().trim().lowercase()

	fun findItemsByName(name: String): List<SkyblockId> = byName[clean(name)] ?: listOf()

	fun guessItemByName(
		/**
		 * The display name of the item. Color codes will be ignored.
		 */
		name: String,
		/**
		 * Whether the [name] may contain other text, such as reforges, master stars and such.
		 */
		mayBeMangled: Boolean
	): SkyblockId? {
		val cleanName = clean(name)
		byName[cleanName]?.let { return it.first() }
		if (!mayBeMangled) return null
		return byName.entries.filter { it.key in cleanName }.maxByOrNull { it.key.length }?.value?.first()
	}

	/** The item whose name looks most like what the player typed. */
	fun findClosest(typed: String): SkyblockId? {
		val cleanName = clean(typed)
		val closest = byName.keys.minByOrNull { distance(cleanName, it) } ?: return null
		// Half of the letters wrong is not a typing mistake any more.
		return if (distance(cleanName, closest) * 2 <= cleanName.length) byName.getValue(closest).first() else null
	}

	/** How many letters have to be added, taken away or exchanged to get from one to the other. */
	private fun distance(from: String, to: String): Int {
		var row = IntArray(to.length + 1) { it }
		for (i in 1..from.length) {
			val next = IntArray(to.length + 1)
			next[0] = i
			for (j in 1..to.length) {
				val exchanged = row[j - 1] + if (from[i - 1] == to[j - 1]) 0 else 1
				next[j] = minOf(exchanged, row[j] + 1, next[j - 1] + 1)
			}
			row = next
		}
		return row.last()
	}

	init {
		RepoManager.initialize()
	}

}
