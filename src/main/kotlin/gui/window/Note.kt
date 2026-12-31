package moe.nea.firmament.gui.window

import kotlin.time.Duration.Companion.milliseconds
import net.minecraft.client.gui.GuiGraphicsExtractor
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TimeMark

/** A short note where the player is looking: at the mouse in a menu, under the crosshair in the world. */
object Note {
	private var text = ""
	private var bad = false
	private var since = TimeMark.farPast()

	fun show(text: String, bad: Boolean = false) {
		this.text = text
		this.bad = bad
		since = TimeMark.now()
	}

	@Subscribe
	fun onScreen(event: ScreenRenderPostEvent) {
		if (since.passedTime() > 1500.milliseconds) return
		val width = MC.font.width(text) + 6
		val left = event.mouseX - 8 - width
		if (left >= 0) draw(event.drawContext, left, event.mouseY - 6, width)
		else draw(event.drawContext, event.mouseX.coerceAtMost(event.screen.width - width), event.mouseY + 12, width)
	}

	@Subscribe
	fun onHud(event: HudRenderEvent) {
		if (since.passedTime() > 1500.milliseconds || MC.screen != null) return
		val width = MC.font.width(text) + 6
		draw(event.context, (event.context.guiWidth() - width) / 2, event.context.guiHeight() / 2 + 20, width)
	}

	private fun draw(graphics: GuiGraphicsExtractor, x: Int, y: Int, width: Int) {
		graphics.nextStratum()
		graphics.fill(x, y, x + width, y + 13, 0xE0141228.toInt())
		graphics.text(MC.font, text, x + 3, y + 3, if (bad) Theme.BAD else Theme.TEXT, false)
	}
}
