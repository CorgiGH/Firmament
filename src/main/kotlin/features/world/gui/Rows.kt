package moe.nea.firmament.features.world.gui

import kotlin.math.max
import moe.nea.firmament.gui.window.Kind
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.util.MC

class RowButton(
	val label: String,
	val hint: String? = null,
	val kind: Kind = Kind.NORMAL,
	val enabled: Boolean = true,
	val click: () -> Unit,
) {
	val width get() = max(14, MC.font.width(label) + 8)
}

const val ROW = 18
private const val TALL_ROW = 26

/**
 * One row of a list: a colour square, a name, numbers and buttons. Where the row is too narrow for all of that, the
 * numbers go under the name.
 */
class ListRow(
	private val id: String,
	private val name: String,
	private val detail: String,
	private val buttons: List<RowButton>,
	private val color: Int? = null,
	private val colorClick: (() -> Unit)? = null,
	private val nameColor: Int = Theme.TEXT,
	private val hint: String? = null,
	private val double: (() -> Unit)? = null,
) {
	private val buttonWidth = buttons.sumOf { it.width + 3 }
	private val indent = if (color == null) 6 else 18

	private fun room(width: Int) = width - buttonWidth - indent - 6

	private fun isTall(width: Int) = room(width) - MC.font.width(detail) - 8 < minOf(MC.font.width(name), 90)

	/** How high it will be, including the line between rows. */
	fun height(width: Int): Int = (if (isTall(width)) TALL_ROW else ROW) + 1

	/** Returns [height]. */
	fun draw(ui: Ui, x: Int, y: Int, width: Int): Int {
		val left = x + indent
		val room = room(width)
		val height = height(width) - 1
		val pointed = ui.area(id, x, y, width, height, hint, double = double)
		ui.fill(x, y, width, height, if (pointed) Theme.ROW_POINTED else Theme.ROW)
		if (color != null) {
			val top = y + (height - 8) / 2
			if (colorClick != null) ui.area("Color of $id", x + 4, top - 2, 12, 12, "Click for the next color.", click = colorClick)
			ui.fill(x + 6, top, 8, 8, color or (0xFF shl 24))
		}
		if (isTall(width)) {
			ui.text(name, left, y + 4, nameColor, room)
			ui.text(detail, left, y + 15, Theme.SOFT, room)
		} else {
			ui.text(name, left, y + 5, nameColor, room - ui.width(detail) - 8)
			ui.text(detail, x + width - buttonWidth - 6 - ui.width(detail), y + 5, Theme.SOFT)
		}
		var right = x + width - buttonWidth
		for (button in buttons) {
			ui.button(
				button.label, right, y + (height - 14) / 2, button.width,
				enabled = button.enabled, kind = button.kind, hint = button.hint, click = button.click,
			)
			right += button.width + 3
		}
		return height + 1
	}
}

/** A heading above a group of rows. */
fun Ui.heading(text: String, x: Int, y: Int, width: Int): Int {
	text(text.uppercase(), x, y + 3, Theme.GOLD, width)
	return 13
}
