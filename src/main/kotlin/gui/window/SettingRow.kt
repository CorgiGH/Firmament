package moe.nea.firmament.gui.window

import kotlin.math.max
import net.minecraft.util.FormattedCharSequence
import moe.nea.firmament.util.MC

/**
 * What changes a setting. It stands on the right of the row, or below the text when it needs the room. [main] is what a
 * click anywhere on the row does, [enter] what Enter does in the search.
 */
internal class Control(
	val width: Int,
	val height: Int = 14,
	val isBelow: Boolean = false,
	val main: (() -> Unit)? = null,
	val enter: (() -> Unit)? = main,
	val draw: (ui: Ui, x: Int, y: Int, width: Int) -> Unit = { _, _, _, _ -> },
)

internal class SideButton(val label: String, val hint: String, val click: () -> Unit) {
	val width get() = MC.font.width(label) + 10
}

/** A row of a list: a name, what it means, notes, and on its right what changes it. */
internal class SettingRow(
	private val name: String,
	about: String?,
	notes: List<Pair<String, Int>>,
	val control: Control,
	private val buttons: List<SideButton>,
	private val width: Int,
) {
	private val lines: List<Pair<FormattedCharSequence, Int>>
	val height: Int

	init {
		val right = buttons.sumOf { it.width + 3 } + (if (control.isBelow || control.width == 0) 0 else control.width + 3)
		val room = width - 12 - right - (if (right > 0) 4 else 0)
		lines = (listOf(name to Theme.TEXT, about.orEmpty() to Theme.SOFT) + notes)
			.filter { it.first.isNotEmpty() }
			.flatMap { (text, color) -> Lines.of(text, max(60, room)).map { it to color } }
		height = 8 + lines.size * Theme.LINE_HEIGHT + (if (control.isBelow) control.height + 4 else 0)
	}

	fun draw(ui: Ui, x: Int, y: Int) {
		if (!ui.isSeen(y, height)) return
		val pointed = ui.area(name, x, y, width, height, click = control.main)
		ui.fill(x, y, width, height, if (pointed) Theme.ROW_POINTED else Theme.ROW)
		lines.forEachIndexed { index, (line, color) ->
			ui.graphics.text(MC.font, line, x + 6, y + 5 + index * Theme.LINE_HEIGHT, color, false)
		}
		val top = y + if (lines.size == 1) 2 else 7
		var right = x + width - 4
		if (control.isBelow) {
			control.draw(ui, x + 6, y + height - control.height - 5, width - 12)
		} else if (control.width > 0) {
			right -= control.width
			control.draw(ui, right, top + (14 - control.height) / 2, control.width)
			right -= 3
		}
		for (button in buttons.asReversed()) {
			right -= button.width
			ui.button(button.label, right, top, button.width, hint = button.hint, click = button.click)
			right -= 3
		}
	}
}

/** Lays things of these [widths] side by side, in as many lines as it takes. Returns where each of them starts. */
internal fun flow(widths: List<Int>, room: Int, gap: Int, lineHeight: Int): List<Pair<Int, Int>> {
	var x = 0
	var y = 0
	return widths.map { width ->
		if (x > 0 && x + width > room) {
			x = 0
			y += lineHeight
		}
		(x to y).also { x += width + gap }
	}
}
