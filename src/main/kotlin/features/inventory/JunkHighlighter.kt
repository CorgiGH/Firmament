package moe.nea.firmament.features.inventory

import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.skyblock.SBItemUtil.getSearchName

object JunkHighlighter {
	val identifier: String
		get() = "junk-highlighter"

	@Config
	object TConfig : ManagedConfig(identifier, Category.INVENTORY) {
		val highlightBind by keyBindingWithOutDefaultModifiers("highlight") { SavedKeyBinding.unbound() }
		val words by string("words") { "" }
	}

	/** Whether one of the comma separated [words] is a part of [name]. */
	fun isJunk(words: String, name: String): Boolean =
		words.split(",").any { it.isNotBlank() && name.contains(it.trim(), ignoreCase = true) }

	@OptIn(RequiresComponents::class)
	@Subscribe
	fun onDrawSlot(event: SlotRenderEvents.After) {
		if (!TConfig.highlightBind.isPressed()) return
		if (MC.screen?.let(HandledScreenKeyPressedEvent::isTyping) == true) return
		val slot = event.slot
		if (slot.item.isEmpty) return
		if (isJunk(TConfig.words, slot.item.accessor().getSearchName()))
			event.context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xffff0000.toInt())
	}
}
