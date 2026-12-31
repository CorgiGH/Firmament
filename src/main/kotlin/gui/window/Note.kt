package moe.nea.firmament.gui.window

import kotlin.time.Duration.Companion.milliseconds
import net.minecraft.client.gui.GuiGraphicsExtractor
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TimeMark

/**
 * A short note where the player is looking: at the mouse in a menu, under the crosshair in the world. The window has a
 * line of its own for that.
 */
object Note {
	private var text = ""
	private var bad = false
	private var since = TimeMark.farPast()

	/** From where to where the item text of this picture reaches. */
	private var itemText: IntRange? = null

	fun show(text: String, bad: Boolean = false) {
		if (MC.screen is WindowScreen) return Window.say(text)
		this.text = text
		this.bad = bad
		since = TimeMark.now()
	}

	/** Told about every text the game draws at the mouse. A note keeps off it. */
	fun keepOff(left: Int, width: Int) {
		itemText = left - 4..left + width + 4
	}

	/**
	 * From where to where a note can reach: beside the mouse, and never on the [itemText]. On the left if one line of
	 * [width] fits there, otherwise on the side with more room.
	 */
	internal fun room(width: Int, mouseX: Int, screenWidth: Int, itemText: IntRange?): IntRange {
		val left = 0..minOf(mouseX, itemText?.first ?: mouseX) - 8
		val right = maxOf(mouseX + 12, (itemText?.last ?: 0) + 4)..screenWidth
		return if (left.last >= width || left.last >= right.last - right.first) left else right
	}

	private class Box(room: Int) {
		val lines = Lines.of(text, room - 6)
		val width = lines.maxOf { MC.font.width(it) } + 6
		val height = lines.size * Theme.LINE_HEIGHT + 3

		fun draw(graphics: GuiGraphicsExtractor, x: Int, y: Int) {
			graphics.nextStratum()
			graphics.fill(x, y, x + width, y + height, 0xE0141228.toInt())
			lines.forEachIndexed { index, line ->
				graphics.text(MC.font, line, x + 3, y + 3 + index * Theme.LINE_HEIGHT, if (bad) Theme.BAD else Theme.TEXT, false)
			}
		}
	}

	@Subscribe
	fun onScreen(event: ScreenRenderPostEvent) {
		val itemText = itemText
		this.itemText = null
		if (since.passedTime() > 1500.milliseconds) return
		val room = room(MC.font.width(text) + 6, event.mouseX, event.screen.width, itemText)
		val box = Box(maxOf(80, room.last - room.first))
		val x = if (room.first == 0) room.last - box.width else room.first
		box.draw(
			event.drawContext,
			x.coerceIn(0, event.screen.width - box.width),
			(event.mouseY - box.height / 2).coerceIn(0, event.screen.height - box.height),
		)
	}

	@Subscribe
	fun onHud(event: HudRenderEvent) {
		if (since.passedTime() > 1500.milliseconds || MC.screen != null) return
		val box = Box(event.context.guiWidth())
		box.draw(event.context, (event.context.guiWidth() - box.width) / 2, event.context.guiHeight() / 2 + 20)
	}
}
