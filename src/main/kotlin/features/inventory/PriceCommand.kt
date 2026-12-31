package moe.nea.firmament.features.inventory

import com.mojang.brigadier.context.CommandContext
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.DefaultSource
import moe.nea.firmament.commands.RestArgumentType
import moe.nea.firmament.commands.get
import moe.nea.firmament.commands.suggestsList
import moe.nea.firmament.commands.thenArgument
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.repo.HypixelStaticData
import moe.nea.firmament.repo.ItemNameLookup
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.asBazaarStock
import moe.nea.firmament.util.link
import moe.nea.firmament.util.mc.DataComponentAccessor
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.skyblock.RepoRarity
import moe.nea.firmament.util.titleCase
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString
import moe.nea.firmament.util.white

/** /firm price */
object PriceCommand {
	@Subscribe
	fun onSubcommand(event: CommandEvent.SubCommand) {
		event.subcommand("price") {
			thenExecute {
				val stack = MC.stackInHand.accessor()
				val item = stack.skyBlockId
				if (item == null) source.sendFeedback(
					tr("firmament.price.nothing-in-hand", "Hold an item, or write its name behind the command.").white()
				)
				else answer(item, stack)
			}
			thenArgument("item", RestArgumentType) { name ->
				suggestsList { namesForSale() }
				thenExecute { answer(this[name]) }
			}
		}
	}

	private fun namesForSale(): Iterable<String> {
		val items = RepoManager.neuRepo.items.items ?: return listOf()
		return items.values.filter { isForSale(SkyblockId(it.skyblockItemId)) }.mapTo(sortedSetOf(), ItemOrder::nameOf)
	}

	private fun isForSale(item: SkyblockId) =
		HypixelStaticData.hasBazaarStock(item.asBazaarStock) || HypixelStaticData.hasAuctionHouseOffers(item)

	/** @param typed a name, or one of the codes that this command wanted before */
	private fun CommandContext<DefaultSource>.answer(typed: String) {
		val named = ItemNameLookup.findItemsByName(typed)
		val code = SkyblockId(typed.trim().uppercase().replace(' ', '_'))
		// A pet has the same name in every rarity. The best one is what most people mean.
		val item = named.lastOrNull(::isForSale)
			?: named.firstOrNull()
			?: code.takeIf { RepoManager.getNEUItem(it) != null || isForSale(it) }
		if (item != null) return answer(item)
		val question = tr("firmament.price.unknown-item", "I don't know \"$typed\".").white()
		val closest = ItemNameLookup.findClosest(typed)?.let(RepoManager::getNEUItem)?.let(ItemOrder::nameOf)
		if (closest != null) {
			val link = Component.literal(closest).link(ClickEvent.RunCommand("/firm price $closest"))
			question.append(" ").append(tr("firmament.price.did-you-mean", "Did you mean $link?"))
		}
		source.sendFeedback(question)
	}

	private fun CommandContext<DefaultSource>.answer(item: SkyblockId, stack: DataComponentAccessor? = null) {
		val name = shownName(item, stack)
		val price = PriceData.priceOf(item, stack)
		if (price == null) {
			source.sendFeedback(
				if (HypixelStaticData.hasPrices)
					tr("firmament.price.not-for-sale", "$name is not sold on the Bazaar or in the auction house.").white()
				else Component.literal("$name: ").white().append(PriceData.nothingNow())
			)
			return
		}
		val line = Component.literal("$name: ").white().append(price.numbers)
		if (price.age != null) line.append(" ").append(price.age)
		ItemHotkeys.lookUpCommand(item)?.let { command ->
			val label = if (command.startsWith("bz ")) tr("firmament.price.open-bazaar", "[Open the Bazaar]")
			else tr("firmament.price.open-auctions", "[Open the auction house]")
			line.append(" ").append(label.link(ClickEvent.RunCommand("/$command")))
		}
		source.sendFeedback(line)
	}

	private fun shownName(item: SkyblockId, stack: DataComponentAccessor?): String {
		val data = RepoManager.getNEUItem(item) ?: return titleCase(item.neuItem)
		// The price of this very level or year needs a name that says so.
		val name = stack?.takeIf { PriceData.idsInAuctions(item, it).size > 1 }?.displayNameAccordingToNbt?.unformattedString
			?: ItemOrder.nameOf(data)
		if (ItemOrder.kindOf(data) != ItemOrder.Kind.PET) return name
		val rarity = RepoRarity.entries.getOrNull(item.neuItem.substringAfter(';').toIntOrNull() ?: -1) ?: return name
		return "$name (${titleCase(rarity.name)})"
	}
}
