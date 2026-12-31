package moe.nea.firmament.features.inventory

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.world.item.Items
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.mc.SlotUtils.clickLeftMouseButton

object WardrobeKeybinds {
	@Config
	object TConfig : ManagedConfig("wardrobe-keybinds") {
		val wardrobeKeybinds by toggle("wardrobe-keybinds") { OtherMods.free("wardrobe-keybinds.wardrobe-keybinds") }
	}

	private val menuTitle = Regex("\\([0-9]+/[0-9]+\\) (?:Armor|Equipment) Sets")

	private fun key(code: Int) = SavedKeyBinding.keyWithoutMods(code)
	private val pageKey = key(InputConstants.KEY_RETURN)
	private val nextKey = key(InputConstants.KEY_D)
	private val previousKey = key(InputConstants.KEY_A)

	/** The keys 1 to 9 and the slot with the button of each set. */
	private val setKeys = (0..8).map { key(InputConstants.KEY_1 + it) to 36 + it }

	@Subscribe
	fun switchSlot(event: HandledScreenKeyPressedEvent) {
		if (MC.player == null || MC.world == null || MC.interactionManager == null) return
		val screen = event.screen as? AbstractContainerScreen<*> ?: return
		if (!TConfig.wardrobeKeybinds) return
		if (!menuTitle.matches(screen.title.string)) return
		val handler = screen.menu

		val either = event.matches(pageKey)
		val back = either || event.matches(previousKey)
		val next = either || event.matches(nextKey)
		if (back || next) {
			event.cancel()
			if (event.isRepeat) return
			val previousSlot = handler.getSlot(45)
			val nextSlot = handler.getSlot(53)
			if (back && previousSlot.item.item == Items.ARROW) {
				previousSlot.clickLeftMouseButton(handler)
			} else if (next && nextSlot.item.item == Items.ARROW) {
				nextSlot.clickLeftMouseButton(handler)
			}
			return
		}

		val slot = setKeys.find { event.matches(it.first) }?.second ?: return
		event.cancel()
		if (event.isRepeat) return
		// A grey dye puts its set on. The green one would take off what is worn, which no key does.
		val button = handler.getSlot(slot)
		if (button.item.item == Items.DYE.gray)
			button.clickLeftMouseButton(handler)
	}

}
