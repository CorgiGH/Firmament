package moe.nea.firmament.events

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.fabricmc.fabric.api.event.Event
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.util.MC

/** The text of an item after all other mods have added theirs. What must not stand there twice is added here. */
data class LateItemTooltipEvent(val stack: ItemStack, val lines: MutableList<Component>) : FirmamentEvent() {
	/** Stands below everything else. */
	var lastLine: Component? = null

	companion object : FirmamentEventBus<LateItemTooltipEvent>()
}

object LateItemTooltips {
	@Subscribe
	fun onInit(event: ClientInitEvent) {
		val late = Firmament.identifier("after_other_mods")
		ItemTooltipCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late)
		ItemTooltipCallback.EVENT.register(late) { stack, _, _, lines ->
			// Search fields read the text of all items in the background. What we add would match every search.
			if (!MC.instance.isSameThread) return@register
			LateItemTooltipEvent.publish(LateItemTooltipEvent(stack, lines)).lastLine?.let(lines::add)
		}
	}
}
