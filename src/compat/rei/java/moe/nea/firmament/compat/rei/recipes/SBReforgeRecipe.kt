@file:OptIn(ExpensiveItemCacheApi::class)

package moe.nea.firmament.compat.rei.recipes

import java.math.BigDecimal
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.client.gui.widgets.Label
import net.minecraft.network.chat.Component
import moe.nea.firmament.compat.rei.entryOf
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.Reforge
import moe.nea.firmament.repo.ReforgeStore
import moe.nea.firmament.repo.RepoItemTypeCache
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.skyblock.ItemType
import moe.nea.firmament.util.skyblock.Rarity
import moe.nea.firmament.util.skyblock.SkyBlockItems
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr

/** A reforge on one item, or on every item that can have it. */
data class ReforgeOffer(val reforge: Reforge, val items: List<SBItemStack>)

object SBReforgeRecipe : SBPage<ReforgeOffer>("reforge_recipe", tr("firmament.category.reforge", "Reforges"), 118) {
	/** They take turns, one every second. Nobody watches longer than this. */
	private const val EXAMPLES = 60

	override fun getIcon(): Renderer = entryOf(SBItemStack(SkyBlockItems.REFORGE_ANVIL))

	/** Those that the player can choose come first. */
	override fun waysToGet(item: SBItemStack): List<ReforgeOffer> {
		val reforges = ReforgeStore.findEligibleForInternalName(item.skyblockId) +
			ReforgeStore.findEligibleForItem(item.itemType ?: ItemType.NIL)
		return reforges.distinct()
			.sortedWith(compareBy({ it.reforgeStone == null }, { it.reforgeName }))
			.map { ReforgeOffer(it, listOf(item.copy(stackSize = 1))) }
	}

	override fun usesOf(item: SBItemStack): List<ReforgeOffer> {
		val reforge = ReforgeStore.byReforgeStone[item.skyblockId] ?: return waysToGet(item)
		return listOf(ReforgeOffer(reforge, examplesFor(reforge)))
	}

	private fun examplesFor(reforge: Reforge): List<SBItemStack> {
		val items = reforge.eligibleItems.flatMap { filter ->
			when (filter) {
				is Reforge.ReforgeEligibilityFilter.AllowsInternalName ->
					listOfNotNull(RepoManager.getNEUItem(filter.internalName))

				is Reforge.ReforgeEligibilityFilter.AllowsItemType ->
					ReforgeStore.resolveItemType(filter.itemType).flatMap { type ->
						RepoItemTypeCache.byItemType[type].orEmpty() +
							RepoItemTypeCache.byItemType[type.dungeonVariant].orEmpty()
					}

				is Reforge.ReforgeEligibilityFilter.AllowsVanillaItemType -> listOf()
			}
		}
		// Similar items stand next to each other in the list. Take some from everywhere.
		val sorted = ItemOrder.sort(items.toSet())
		val step = (sorted.size + EXAMPLES - 1) / EXAMPLES
		return sorted.filterIndexed { index, _ -> index % maxOf(step, 1) == 0 }.map { SBItemStack(it.skyblockId) }
	}

	private fun result(content: ReforgeOffer) = content.items.map { it.copy(reforge = content.reforge.reforgeId) }

	override fun inputs(content: ReforgeOffer) =
		content.items.take(1) + listOfNotNull(content.reforge.reforgeStone?.let { SBItemStack(it) })

	override fun outputs(content: ReforgeOffer) = result(content).take(1)

	override fun PageBuilder.build(content: ReforgeOffer) {
		val reforge = content.reforge
		text(PageBuilder.MARGIN, 6, Component.literal(reforge.reforgeName), Ink.GOLD)

		val stone = reforge.reforgeStone
		val top = if (stone == null) 34 else 20
		val item = slot(9, top, content.items).markInput()
		if (stone != null) {
			text(14, top + 18, Component.literal("+"))
			slot(9, top + 28, SBItemStack(stone)).markInput()
		}
		val bottom = if (stone == null) top + 28 else top + 56
		text(14, bottom - 10, Component.literal("="))
		slot(9, bottom, result(content)).markOutput()

		val stats = reforge.statUniverse.mapIndexed { index, stat -> stat to text(32, 20 + index * 9, Component.empty()) }
		val price = List(2) { centered(96 + it * PageBuilder.LINE, Component.empty()) }
		fun update() {
			val shown = item.entries.indexOfFirst { it === item.currentEntry }
			val rarity = content.items.getOrNull(shown)?.rarity
			stats.forEach { (stat, label) -> label.message = statLine(stat, reforge.reforgeStats?.get(rarity)?.get(stat)) }
			showIn(price, placeAndPrice(reforge, rarity))
		}
		update()
		item.withEntriesListener { update() }
	}

	private fun statLine(stat: String, value: Double?): Component {
		if (value == null) return Component.empty()
		val name = SBItemStack.statIdToName(stat)
		val sign = if (value >= 0) "+" else ""
		val unit = SBItemStack.formattingOverrides[name]?.postFix.orEmpty()
		val number = Component.literal(sign + BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() + unit)
		return Component.literal("$name: ").append(number.withColor(Ink.GREEN.color))
	}

	private fun placeAndPrice(reforge: Reforge, rarity: Rarity?): Component {
		if (reforge.reforgeStone == null)
			return tr("firmament.recipe.reforge.blacksmith", "At the Blacksmith. You get a random one.")
		val coins = reforge.reforgeCosts?.get(rarity)?.let { FirmFormatters.formatCommas(it, 0) }
			?: return tr("firmament.recipe.reforge.anvil.unknown", "At a Reforge Anvil")
		return tr("firmament.recipe.reforge.anvil", "At a Reforge Anvil, costs $coins coins")
	}

	private fun showIn(labels: List<Label>, text: Component) {
		val lines = PageBuilder.lines(text)
		labels.forEachIndexed { index, label -> label.message = lines.getOrNull(index) ?: Component.empty() }
	}
}
