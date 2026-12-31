package moe.nea.firmament.features.world.gui

import kotlin.math.max
import moe.nea.firmament.gui.window.Kind
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui

class RowButton(
	val label: String,
	val hint: String? = null,
	val kind: Kind = Kind.NORMAL,
	val enabled: Boolean = true,
	val click: () -> Unit,
) {
	fun width(ui: Ui) = max(14, ui.width(label) + 8)
}

const val ROW = 18
private const val TALL_ROW = 26

/**
 * One row of a list: a colour square, a name, numbers and buttons. Where the row is too narrow for all of that, the
 * numbers go under the name. Returns how high it was, including the line between rows.
 */
fun Ui.listRow(
	id: String,
	x: Int, y: Int, width: Int,
	name: String,
	detail: String,
	buttons: List<RowButton>,
	color: Int? = null,
	colorClick: (() -> Unit)? = null,
	nameColor: Int = Theme.TEXT,
	hint: String? = null,
	click: (() -> Unit)? = null,
	double: (() -> Unit)? = null,
): Int {
	val buttonWidth = buttons.sumOf { it.width(this) + 3 }
	val left = x + if (color == null) 6 else 18
	val room = x + width - buttonWidth - left - 6
	val tall = room - width(detail) - 8 < minOf(width(name), 90)
	val height = if (tall) TALL_ROW else ROW
	val pointed = area(id, x, y, width, height, hint, double = double, click = click)
	fill(x, y, width, height, if (pointed) Theme.ROW_POINTED else Theme.ROW)
	if (color != null) {
		val top = y + (height - 8) / 2
		if (colorClick != null) area("Color of $id", x + 4, top - 2, 12, 12, "Click for the next color.", click = colorClick)
		fill(x + 6, top, 8, 8, color or (0xFF shl 24))
	}
	if (tall) {
		text(name, left, y + 4, nameColor, room)
		text(detail, left, y + 15, Theme.SOFT, room)
	} else {
		text(name, left, y + 5, nameColor, room - width(detail) - 8)
		text(detail, x + width - buttonWidth - 6 - width(detail), y + 5, Theme.SOFT)
	}
	var right = x + width - buttonWidth
	for (button in buttons) {
		val w = button.width(this)
		button(
			button.label, right, y + (height - 14) / 2, w,
			enabled = button.enabled, kind = button.kind, hint = button.hint, click = button.click,
		)
		right += w + 3
	}
	return height + 1
}

/** A heading above a group of rows. */
fun Ui.heading(text: String, x: Int, y: Int, width: Int): Int {
	text(text.uppercase(), x, y + 3, Theme.GOLD, width)
	return 13
}
