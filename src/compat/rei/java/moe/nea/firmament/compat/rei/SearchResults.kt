package moe.nea.firmament.compat.rei

import me.shedaniel.rei.api.common.entry.EntryStack
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.repo.ItemOrder

object SearchResults {
	/** REI looks for the words in the descriptions as well and leaves everything in the order of the list. */
	@JvmStatic
	fun <T> namesFirst(typed: String, found: List<T>, entry: (T) -> EntryStack<*>): List<T> {
		if (ItemList.content != ItemList.Content.OURS) return found
		return ItemOrder.namesFirst(typed, found) { entry(it).asSkyBlockItem()?.neuItem }
	}
}
