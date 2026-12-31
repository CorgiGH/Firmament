package moe.nea.firmament.features.inventory

import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.repo.HypixelStaticData
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.asBazaarStock
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.focusedItemStack
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString

object ItemHotkeys {
	@Config
	object TConfig : ManagedConfig("item-hotkeys") {
		val openGlobalTradeInterface by keyBindingWithDefaultUnbound("global-trade-interface")
	}

	/**
	 * The command that shows all offers for an item, or null if it is not for sale.
	 * @param shownName for new items that are not in the item data yet
	 */
	fun lookUpCommand(item: SkyblockId, shownName: String = item.neuItem): String? {
		val name = RepoManager.getNEUItem(item)?.let(ItemOrder::nameOf) ?: shownName
		return when {
			HypixelStaticData.hasBazaarStock(item.asBazaarStock) -> "bz $name"
			HypixelStaticData.hasAuctionHouseOffers(item) -> "ahs $name"
			else -> null
		}
	}

	@Subscribe
	fun onHandledInventoryPress(event: HandledScreenKeyPressedEvent) {
		if (!event.matches(TConfig.openGlobalTradeInterface)) return
		val stack = event.screen.focusedItemStack?.accessor() ?: return
		val item = stack.skyBlockId ?: return
		event.cancel()
		if (event.isRepeat) return
		val command = lookUpCommand(item, stack.displayNameAccordingToNbt.unformattedString)
		if (command != null) MC.sendCommand(command)
		else if (!HypixelStaticData.hasPrices) Note.show(PriceData.nothingNow().string)
		else Note.show(tr("firmament.item-hotkeys.not-sold", "Not sold on the Bazaar or Auction House.").string)
	}
}
