package moe.nea.firmament.features.macros

import org.joml.Vector2f
import kotlin.math.roundToInt
import kotlin.math.sqrt
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.gui.GuiGraphicsExtractor
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ClientInitEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.events.WorldKeyboardEvent
import moe.nea.firmament.events.WorldMouseMoveEvent
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.keybindings.WindowKey
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.tr

/** Hold the key, move the mouse to a name, let go. */
object RadialMacros {
	private var wheels = listOf<MacroWheel>()
	private var open: MacroWheel? = null
	private var entries = listOf<CommandAction>()
	private val mouse = Vector2f()

	fun setWheels(wheels: List<MacroWheel>) {
		this.wheels = wheels
		open = null
	}

	@Subscribe
	fun onOpen(event: WorldKeyboardEvent) {
		if (open != null) return
		val wheel = wheels.find { event.matches(it.keyBinding, atLeast = true) } ?: return
		event.cancel()
		entries = wheel.options.filterIsInstance<CommandAction>().filter { it.sent.isNotBlank() }
		if (entries.isEmpty()) {
			val key = WindowKey.key
			val text =
				if (key.isBound) tr("firmament.commands.wheel-empty", "Your wheel is empty. Press $key, then Commands.")
				else tr("firmament.commands.wheel-empty-no-key", "Your wheel is empty. Fill it on the page Commands.")
			Note.show(text.string)
			return
		}
		mouse.zero()
		open = wheel
	}

	@Subscribe
	fun onMouseMotion(event: WorldMouseMoveEvent) {
		if (open == null) return
		event.cancel()
		mouse.add(event.deltaX.toFloat(), event.deltaY.toFloat())
		val length = sqrt(mouse.lengthSquared())
		if (length > WheelShape.OUTER) mouse.mul(WheelShape.OUTER / length)
	}

	@Subscribe
	fun onTick(event: TickEvent) {
		val wheel = open ?: return
		if (MC.screen != null) {
			open = null
			return
		}
		if (wheel.keyBinding.isPressed(true)) return
		open = null
		WheelShape.chosen(mouse.x.toDouble(), mouse.y.toDouble(), entries.size)?.let { entries[it].execute() }
	}

	/** The last thing drawn on the HUD, so that chat lines never lie over the wheel and its names. */
	@Subscribe
	fun onInit(event: ClientInitEvent) {
		HudElementRegistry.addLast(Firmament.identifier("command_wheel")) { graphics, _ -> draw(graphics) }
	}

	private fun draw(graphics: GuiGraphicsExtractor) {
		if (open == null || MC.inGameHud.isHidden) return
		val x = graphics.guiWidth() / 2
		val y = graphics.guiHeight() / 2
		val chosen = WheelShape.chosen(mouse.x.toDouble(), mouse.y.toDouble(), entries.size)
		disc(graphics, x, y, chosen)
		entries.forEachIndexed { index, entry ->
			val box = WheelShape.label(index, entries.size, MC.font.width(entry.shortName))
			graphics.fill(x + box.x, y + box.y, x + box.x + box.width, y + box.y + box.height, Theme.PANEL)
			graphics.text(
				MC.font, entry.shortName, x + box.x + 3, y + box.y + 2,
				if (index == chosen) Theme.GOLD else Theme.TEXT, false
			)
		}
		val dotX = x + mouse.x.roundToInt()
		val dotY = y + mouse.y.roundToInt()
		graphics.fill(dotX - 2, dotY - 2, dotX + 2, dotY + 2, Theme.GOLD)
	}

	/** The ring with one slice per entry, line by line: equal colours next to each other are filled in one go. */
	private fun disc(graphics: GuiGraphicsExtractor, x: Int, y: Int, chosen: Int?) {
		val outer = WheelShape.OUTER
		for (row in -outer until outer) {
			var start = -outer
			var color = 0
			for (column in -outer..outer) {
				val dx = column + 0.5
				val dy = row + 0.5
				val next = if (column == outer || dx * dx + dy * dy > outer * outer) 0
				else when (val slice = WheelShape.chosen(dx, dy, entries.size)) {
					null -> 0
					chosen -> 0xC0FFFFFF.toInt()
					// Every other one a little darker, so that neighbours can be told apart
					else -> if (slice % 2 == 0) 0x70808080 else 0x70606060
				}
				if (next != color) {
					if (color != 0) graphics.fill(x + start, y + row, x + column, y + row + 1, color)
					start = column
					color = next
				}
			}
		}
	}
}
