/*
 * SPDX-FileCopyrightText: 2018-2023 shedaniel <daniel@shedaniel.me>
 * SPDX-FileCopyrightText: 2023 Linnea Gräf <nea@nea.moe>
 * SPDX-FileCopyrightText: 2024 Linnea Gräf <nea@nea.moe>
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 * SPDX-License-Identifier: MIT
 */

package moe.nea.firmament.compat.rei

import io.github.moulberry.repo.data.NEUItem
import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.entry.renderer.EntryRenderer
import me.shedaniel.rei.api.client.gui.compat.GuiGraphics
import me.shedaniel.rei.api.client.gui.widgets.Tooltip
import me.shedaniel.rei.api.client.gui.widgets.TooltipContext
import me.shedaniel.rei.api.common.entry.EntryStack
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.world.item.TooltipFlag
import net.minecraft.network.chat.Component
import moe.nea.firmament.events.ItemTooltipEvent
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.mc.loreAccordingToNbt
import moe.nea.firmament.util.removeColorCodes

// TODO: make this re implement BatchedEntryRenderer, if possible (likely not, due to no-alloc rendering)
// Also it is probably not even that much faster now, with render layers.
object NEUItemEntryRenderer : EntryRenderer<SBItemStack> {
	@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
	override fun render(
		entry: EntryStack<SBItemStack>,
		context: GuiGraphics,
		bounds: Rectangle,
		mouseX: Int,
		mouseY: Int,
		delta: Float
	) {
		val itemToRender = entry.value.asImmutableItemStack().upgrade()
		context.pose().pushMatrix()
		context.pose().translate(bounds.centerX.toFloat(), bounds.centerY.toFloat())
		context.pose().scale(bounds.width.toFloat() / 16F, bounds.height.toFloat() / 16F)
		context.renderItem(itemToRender, -8, -8)
		context.renderItemDecorations(MC.font, itemToRender, -8, -8)
		context.pose().popMatrix()
	}

	private var canUseVanillaTooltipEvents = true

	/** What the search finds an item by: its name and its description as they stand in the item data. */
	private fun searchText(neuItem: NEUItem): Tooltip =
		Tooltip.create((listOf(neuItem.displayName) + neuItem.lore).map { Component.literal(it.removeColorCodes()) })

	@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
	override fun getTooltip(entry: EntryStack<SBItemStack>, tooltipContext: TooltipContext): Tooltip? {
		val neuItem = entry.value.neuItem
		if (neuItem != null && tooltipContext.isSearch) return searchText(neuItem)

		val stack = entry.value.asImmutableItemStack().upgrade()

		val lore = mutableListOf(stack.accessor().displayNameAccordingToNbt)
		lore.addAll(stack.accessor().loreAccordingToNbt)
		if (canUseVanillaTooltipEvents) {
			try {
				ItemTooltipCallback.EVENT.invoker().getTooltip(
					stack, tooltipContext.vanillaContext(), TooltipFlag.Default.NORMAL, lore
				)
			} catch (ex: Exception) {
				canUseVanillaTooltipEvents = false
				ErrorUtil.softError("Failed to use vanilla tooltips", ex)
			}
		} else {
			ItemTooltipEvent.publish(
				ItemTooltipEvent(
					stack,
					tooltipContext.vanillaContext(),
					TooltipFlag.Default.NORMAL,
					lore
				)
			)
		}
		// TODO: tags aren't sent as early now so some tooltip components that use tags will crash the game
//		stack.getTooltip(
//			Item.TooltipContext.create(
//				tooltipContext.vanillaContext().registryLookup
//					?: MC.defaultRegistries
//			),
//			MC.player,
//			TooltipFlag.Default.NORMAL
//		)
		return Tooltip.create(lore)
	}


}
