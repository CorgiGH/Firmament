package moe.nea.firmament.features.inventory.storageoverlay

import java.util.SortedMap
import kotlinx.serialization.serializer
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ChestInventoryUpdateEvent
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.async.discard
import moe.nea.firmament.util.customgui.customGui
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.data.ProfileSpecificDataHolder
import moe.nea.firmament.util.mc.LazyItemStack

object StorageOverlay {

	@Config
	object Data : ProfileSpecificDataHolder<StorageData>(serializer(), "storage-data", ::StorageData)

	val identifier: String
		get() = "storage-overlay"

	@Config
	object TConfig : ManagedConfig(identifier, Category.INVENTORY) {
		val alwaysReplace by toggle("always-replace") { true }
	}

	private val searchHighlight = 0xFF00B000.toInt()

	/** What Hypixel puts into the Storage menu where there is no page. */
	private val emptyStorageSlotItems by lazy {
		listOf<Item>(
			Blocks.STAINED_GLASS_PANE.red.asItem(),
			Blocks.STAINED_GLASS_PANE.brown.asItem(),
			Items.DYE.gray
		)
	}

	/** The storage window, when it is the one on screen. */
	val openWindow: StorageOverlayScreen?
		get() = (MC.screen as? StorageOverlayScreen)
			?: (MC.handledScreen?.customGui as? StorageOverlayCustom)?.overview

	@Subscribe
	fun highlightSlots(event: SlotRenderEvents.Before) {
		val window = openWindow ?: return
		if (!window.isFound(event.slot.item)) return
		event.context.fill(
			event.slot.x,
			event.slot.y,
			event.slot.x + 16,
			event.slot.y + 16,
			searchHighlight
		)
	}

	var currentHandler: StorageBackingHandle? = null

	@Subscribe
	fun onChestContentUpdate(event: ChestInventoryUpdateEvent) {
		rememberContent(currentHandler)
	}

	@Subscribe
	fun onScreenChange(it: ScreenChangeEvent) {
		if (it.old == null && it.new == null) return
		val window = it.old as? StorageOverlayScreen
			?: ((it.old as? AbstractContainerScreen<*>)?.customGui as? StorageOverlayCustom)?.overview
		val screen = it.new as? ContainerScreen
		rememberContent(currentHandler)
		currentHandler = StorageBackingHandle.fromScreen(screen)
		// The server closes the old page before it opens the next one: keep the window up in between.
		if (it.new == null && window != null && !window.isExiting) {
			it.overrideScreen = window
			return
		}
		screen ?: return
		if (window?.isExiting == true) return
		screen.customGui = StorageOverlayCustom(
			currentHandler ?: return,
			screen,
			window ?: (if (TConfig.alwaysReplace) StorageOverlayScreen() else return)
		)
	}

	fun rememberContent(handler: StorageBackingHandle?) {
		handler ?: return
		val data = Data.data.storageInventories
		when (handler) {
			is StorageBackingHandle.Overview -> rememberStorageOverview(handler, data)
			is StorageBackingHandle.Page -> rememberPage(handler, data)
		}
	}

	private fun rememberStorageOverview(
		handler: StorageBackingHandle.Overview,
		data: SortedMap<StoragePageSlot, StorageData.StorageInventory>
	) {
		for ((index, stack) in handler.handler.items.withIndex()) { // TODO: replace with slot iteration
			// Ignore unloaded item stacks
			if (stack.isEmpty) continue
			val slot = StoragePageSlot.fromOverviewSlotIndex(index) ?: continue
			val isEmpty = stack.item in emptyStorageSlotItems
			if (slot in data) {
				if (isEmpty)
					data.remove(slot)
				continue
			}
			if (!isEmpty) {
				data[slot] = StorageData.StorageInventory(slot, null)
			}
		}
		Data.markDirty()
	}

	private fun rememberPage(
		handler: StorageBackingHandle.Page,
		data: SortedMap<StoragePageSlot, StorageData.StorageInventory>
	) {
		val newStacks =
			VirtualInventory(handler.handler.items.take(handler.handler.rowCount * 9).drop(9).map { LazyItemStack.fromItemStack(it.copy()) })
		data.compute(handler.storagePageSlot) { slot, existingInventory ->
			(existingInventory ?: StorageData.StorageInventory(
				slot,
				null
			)).also {
				it.inventory = newStacks
			}
		}
		Data.markDirty(newStacks.serializationCache.discard())
	}
}
