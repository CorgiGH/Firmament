package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUItem
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.common.util.EntryStacks
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Items
import moe.nea.firmament.features.inventory.ItemHotkeys
import moe.nea.firmament.features.inventory.PriceData
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.HypixelStaticData
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.titleCase
import moe.nea.firmament.util.tr

/** The last page of every item, so that the keys always lead somewhere. */
object SBLookUpPage : SBPage<SBItemStack>("look_up", tr("firmament.category.look-up", "Buy it or look it up"), 88) {
	override fun getIcon(): Renderer = EntryStacks.of(Items.SPYGLASS)
	override fun waysToGet(item: SBItemStack) = listOf(item.copy(stackSize = 1))
	override fun usesOf(item: SBItemStack) = waysToGet(item)
	override fun inputs(content: SBItemStack) = listOf(content)
	override fun outputs(content: SBItemStack) = listOf(content)

	override fun PageBuilder.build(content: SBItemStack) {
		val width = PageBuilder.WIDTH - 2 * PageBuilder.MARGIN
		slot(8, 7, content)
		val name = content.neuItem?.let(ItemOrder::nameOf) ?: titleCase(content.skyblockId.neuItem)
		text(30, 11, Component.literal(PageBuilder.cut(name, width - 24)))
		priceOf(content)?.let(PageBuilder::lines)?.forEachIndexed { index, line ->
			text(PageBuilder.MARGIN, 28 + index * PageBuilder.LINE, line)
		}

		var y = 49
		ItemHotkeys.lookUpCommand(content.skyblockId, name)?.let { command ->
			val label = if (command.startsWith("bz ")) tr("firmament.look-up.bazaar", "Find on the Bazaar")
			else tr("firmament.look-up.auctions", "Find in the auction house")
			button(PageBuilder.MARGIN, y, width, label) { MC.sendCommand(command) }
				.tooltipLine(tr("firmament.look-up.command", "Types /$command for you"))
			y += 18
		}
		content.neuItem?.let(::wikiLink)?.let { link ->
			button(PageBuilder.MARGIN, y, width, tr("firmament.look-up.wiki", "Open the wiki")) { MC.openUrl(link) }
				.tooltipLine(Component.literal(link.removePrefix("https://")))
		}
	}

	@OptIn(ExpensiveItemCacheApi::class)
	private fun priceOf(item: SBItemStack): Component? {
		val price = PriceData.priceOf(item.skyblockId, item.asImmutableItemStack())
		if (price != null) {
			val line = Component.empty().append(price.place.copy().withColor(Ink.GOLD.color)).append(" ").append(price.numbers)
			price.age?.let { line.append(" ").append(it.copy().withColor(Ink.SOFT.color)) }
			return line
		}
		return when (item.neuItem?.let(ItemOrder::kindOf)) {
			ItemOrder.Kind.PERSON, ItemOrder.Kind.MONSTER -> null
			else if HypixelStaticData.hasPrices ->
				tr("firmament.look-up.not-sold", "Not sold on the Bazaar or in the auction house")
			else -> PriceData.nothingNow()
		}
	}

	private fun wikiLink(item: NEUItem): String? {
		val links = item.info.orEmpty().filter { it.startsWith("https://") }
		return links.firstOrNull { "hypixel.net" in it } ?: links.firstOrNull()
	}
}
