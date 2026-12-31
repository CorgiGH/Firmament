package moe.nea.firmament.repo

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import me.shedaniel.math.Rectangle
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenClickEvent
import moe.nea.firmament.events.HandledScreenPushREIEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.util.MC

/** Says next to the inventory that the item list is still on its way, or why there is none. */
object ItemDataBox {
	private const val WIDTH = 160
	private const val PADDING = 4
	private const val BUTTON_HEIGHT = 14

	private class Box(val area: Rectangle, val text: List<FormattedCharSequence>, val percent: Int?, val button: Rectangle?)

	private fun box(screen: Screen): Box? {
		if (screen !is AbstractContainerScreen<*>) return null
		val why = ItemList.whyMissing ?: return null
		val data = RepoManager.itemData
		val text = MC.font.split(Component.literal(why), WIDTH - 2 * PADDING)
		val percent = (data.work as? ItemData.Work.Unpacking)?.percent
		val hasButton = why == data.firstTime && data.failed && data.canUpdate
		val height = 2 * PADDING + text.size * Theme.LINE_HEIGHT + (if (hasButton) BUTTON_HEIGHT + 2 else if (percent != null) 6 else 0)
		// The search bar of the list is below.
		val area = Rectangle(screen.width - WIDTH - 4, screen.height - 26 - height, WIDTH, height)
		val button = Rectangle(area.x + PADDING, area.maxY - PADDING - BUTTON_HEIGHT, MC.font.width(ItemData.tryAgain) + 12, BUTTON_HEIGHT)
		return Box(area, text, percent, button.takeIf { hasButton })
	}

	@Subscribe
	fun draw(event: ScreenRenderPostEvent) {
		val box = box(event.screen) ?: return
		val graphics = event.drawContext
		graphics.nextStratum()
		graphics.fill(box.area.x, box.area.y, box.area.maxX, box.area.maxY, Theme.PANEL)
		graphics.outline(box.area.x, box.area.y, box.area.width, box.area.height, Theme.LINE)
		box.text.forEachIndexed { index, line ->
			graphics.text(MC.font, line, box.area.x + PADDING, box.area.y + PADDING + 1 + index * Theme.LINE_HEIGHT, Theme.TEXT, false)
		}
		if (box.percent != null) {
			val x = box.area.x + PADDING
			val y = box.area.maxY - PADDING - 4
			val width = box.area.width - 2 * PADDING
			graphics.fill(x, y, x + width, y + 4, Theme.LINE)
			graphics.fill(x, y, x + width * box.percent / 100, y + 4, Theme.ON)
		}
		if (box.button != null) {
			val pointed = box.button.contains(event.mouseX, event.mouseY)
			graphics.fill(box.button.x, box.button.y, box.button.maxX, box.button.maxY, if (pointed) Theme.LINE else Theme.ROW_POINTED)
			graphics.outline(box.button.x, box.button.y, box.button.width, box.button.height, if (pointed) Theme.SOFT else Theme.LINE)
			graphics.text(MC.font, ItemData.tryAgain, box.button.x + 6, box.button.y + 3, Theme.TEXT, false)
			if (pointed) graphics.requestCursor(CursorTypes.POINTING_HAND)
		}
	}

	/** A click beside the inventory would throw away what is on the mouse. */
	@Subscribe
	fun click(event: HandledScreenClickEvent) {
		val box = box(event.screen) ?: return
		if (!box.area.contains(event.mouseX, event.mouseY)) return
		event.cancel()
		if (box.button?.contains(event.mouseX, event.mouseY) == true && event.button == InputConstants.MOUSE_BUTTON_LEFT) {
			Ui.clickSound()
			RepoManager.launchUpdate()
		}
	}

	@Subscribe
	fun makeRoom(event: HandledScreenPushREIEvent) {
		box(event.screen)?.let { event.block(it.area) }
	}
}
