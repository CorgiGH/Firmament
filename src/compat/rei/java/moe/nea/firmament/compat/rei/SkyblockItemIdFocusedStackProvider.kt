package moe.nea.firmament.compat.rei

import dev.architectury.event.CompoundEventResult
import me.shedaniel.math.Point
import me.shedaniel.rei.api.client.gui.screen.DisplayScreen
import me.shedaniel.rei.api.client.registry.screen.FocusedStackProvider
import me.shedaniel.rei.api.common.entry.EntryStack
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes
import kotlin.time.Duration.Companion.milliseconds
import net.minecraft.client.gui.screens.Screen
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.LateItemTooltipEvent
import moe.nea.firmament.mixins.accessor.AccessorHandledScreen
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.util.TimeMark

/** Which item the keys of the item list are for. */
object SkyblockItemIdFocusedStackProvider : FocusedStackProvider {
	private var described = ItemStack.EMPTY
	private var describedAt = TimeMark.farPast()

	@Subscribe
	fun onDescription(event: LateItemTooltipEvent) {
		described = event.stack
		describedAt = TimeMark.now()
	}

	/** The item whose description is on the screen right now. */
	fun lastDescribed(): ItemStack? =
		described.takeIf { !it.isEmpty && describedAt.passedTime() < 300.milliseconds }

	override fun provide(screen: Screen?, mouse: Point?): CompoundEventResult<EntryStack<*>> {
		if (ItemList.content == ItemList.Content.NONE || screen is DisplayScreen) return CompoundEventResult.pass()
		val inSlot = (screen as? AccessorHandledScreen)?.focusedSlot_Firmament?.item?.takeUnless { it.isEmpty }
		// Not everything that the player can point at is in a slot, for example the closed pages of the storage.
		val item = inSlot ?: lastDescribed()
		return when {
			item == null -> CompoundEventResult.pass()
			ItemList.content == ItemList.Content.OURS -> CompoundEventResult.interruptTrue(SBItemEntryDefinition.getEntry(item))
			inSlot == null -> CompoundEventResult.interruptTrue(EntryStack.of(VanillaEntryTypes.ITEM, item))
			// The other mod looks into the slots itself.
			else -> CompoundEventResult.pass()
		}
	}

	override fun getPriority(): Double = 1_000_000.0
}
