package moe.nea.firmament.compat.rei.recipes

import me.shedaniel.math.Point
import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.REIRuntime
import me.shedaniel.rei.api.client.gui.widgets.Button
import me.shedaniel.rei.api.client.gui.widgets.Label
import me.shedaniel.rei.api.client.gui.widgets.Slot
import me.shedaniel.rei.api.client.gui.widgets.Widget
import me.shedaniel.rei.api.client.gui.widgets.Widgets
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import moe.nea.firmament.compat.rei.entryOf
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.grey
import moe.nea.firmament.util.reconstitute

/** Colors that can be read on the light pages and on the dark ones. */
enum class Ink(private val light: Int, private val dark: Int) {
	TEXT(0xFF404040.toInt(), 0xFFDDDDDD.toInt()),
	SOFT(0xFF5C5C5C.toInt(), 0xFFA0A0A0.toInt()),
	GOLD(0xFF7A4B00.toInt(), 0xFFFFAA00.toInt()),
	GREEN(0xFF1F6B1F.toInt(), 0xFF55D055.toInt()),
	;

	val color: Int get() = if (REIRuntime.getInstance().isDarkThemeEnabled) dark else light
}

/** Puts one page together. All positions count from the upper left corner of the page. */
class PageBuilder(private val bounds: Rectangle) {
	companion object {
		/** Fits into the smallest window that there is, which is the one around the pages of Skyblocker. */
		const val WIDTH = 180
		const val CENTER = WIDTH / 2
		const val MARGIN = 6
		const val LINE = 10
		private const val SLOT = 18

		fun textWidth(text: Component): Int = MC.font.width(text)

		/** [text], cut with "…" when it is wider than [width]. */
		fun cut(text: String, width: Int): String =
			if (MC.font.width(text) <= width) text
			else MC.font.plainSubstrByWidth(text, width - MC.font.width("…")).trimEnd() + "…"

		/** Goes on in the next line when the width is not enough. */
		fun lines(text: Component, width: Int = WIDTH - 2 * MARGIN): List<Component> =
			MC.font.splitter.splitLines(text, width, Style.EMPTY).map { it.reconstitute() }
	}

	val widgets: MutableList<Widget> = mutableListOf(Widgets.createRecipeBase(bounds))

	fun <W : Widget> add(widget: W): W = widget.also(widgets::add)
	fun at(x: Int, y: Int) = Point(bounds.x + x, bounds.y + y)
	fun area(x: Int, y: Int, width: Int, height: Int) = Rectangle(bounds.x + x, bounds.y + y, width, height)

	/** An item in a frame. [x] and [y] are the corner of the item, the frame is one pixel bigger. Several take turns. */
	fun slot(x: Int, y: Int, vararg items: SBItemStack): Slot = slot(x, y, items.toList())

	fun slot(x: Int, y: Int, items: List<SBItemStack>): Slot {
		val amount = items.singleOrNull()?.getStackSize() ?: 0
		// The game writes numbers of four digits across the item next to it.
		val isLong = amount >= 1000 || items.singleOrNull()?.skyblockId == SkyblockId.COINS
		val slot = add(Widgets.createSlot(at(x, y)))
		slot.entries(items.map { entryOf(if (isLong) withoutAmount(it) else it) })
		if (isLong) amount(x, y, amount)
		return slot
	}

	private fun withoutAmount(item: SBItemStack): SBItemStack {
		// The name of a pile of coins is its amount.
		if (item.skyblockId == SkyblockId.COINS) return item
		val amount = Component.literal(FirmFormatters.formatCommas(item.getStackSize()) + "x").grey()
		return item.copy(stackSize = 1, extraLore = item.extraLore + amount)
	}

	private fun amount(x: Int, y: Int, amount: Int) {
		val text = FirmFormatters.formatShortest(amount.toDouble())
		val width = MC.font.width(text)
		val scale = minOf(1F, SLOT / width.toFloat())
		// Next to the white edge of the slot the last letter cannot be read.
		val right = if (width < SLOT) 16F else 17F
		add(Widgets.createDrawableWidget { graphics, _, _, _ ->
			graphics.pose().pushMatrix()
			graphics.pose().translate(bounds.x + x + right, bounds.y + y + 17F)
			graphics.pose().scale(scale, scale)
			graphics.drawString(MC.font, text, -width, -8, 0xFFFFFFFF.toInt(), true)
			graphics.pose().popMatrix()
		})
	}

	/** Up to [columns] slots in a row, then the next row. [y] is the middle of all rows. */
	fun grid(x: Int, y: Int, columns: Int, items: List<SBItemStack>) {
		val rows = items.chunked(columns)
		val top = y - rows.size * SLOT / 2
		rows.forEachIndexed { row, itemsInRow ->
			itemsInRow.forEachIndexed { column, item ->
				slot(x + 1 + column * SLOT, top + 1 + row * SLOT, item).markInput()
			}
		}
	}

	/** The big slot for what comes out in the end. It reaches four pixels further than [x] and [y] on every side. */
	fun result(x: Int, y: Int, vararg items: SBItemStack): Slot {
		add(Widgets.createResultSlotBackground(at(x, y)))
		return slot(x, y, *items).disableBackground().markOutput()
	}

	fun arrow(x: Int, y: Int) {
		add(Widgets.createArrow(at(x, y)))
	}

	fun text(x: Int, y: Int, text: Component, ink: Ink = Ink.TEXT): Label =
		add(Widgets.createLabel(at(x, y), text).leftAligned().noShadow().color(ink.color))

	fun centered(y: Int, text: Component, ink: Ink = Ink.TEXT): Label =
		add(Widgets.createLabel(at(CENTER, y), text).noShadow().color(ink.color))

	/** Lines below each other, the last one stands at [bottom]. The result is their number. */
	fun centeredAbove(bottom: Int, text: Component, ink: Ink = Ink.TEXT): Int {
		val lines = lines(text)
		lines.forEachIndexed { index, line -> centered(bottom - (lines.size - 1 - index) * LINE, line, ink) }
		return lines.size
	}

	fun tooltip(x: Int, y: Int, width: Int, height: Int, lines: List<Component>) {
		if (lines.isNotEmpty()) add(Widgets.createTooltip(area(x, y, width, height), lines))
	}

	fun button(x: Int, y: Int, width: Int, text: Component, onClick: (Button) -> Unit): Button =
		add(Widgets.createButton(area(x, y, width, 16), text).onClick(onClick))
}
