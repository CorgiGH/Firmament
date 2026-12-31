package moe.nea.firmament.features.inventory.storageoverlay

import me.shedaniel.math.Rectangle

/** The arithmetic of the storage window, apart from the drawing. */
object StorageLayout {
	const val PAGE_WIDTH = 166
	const val GAP = 10
	const val PADDING = 10
	const val ROW_GAP = 6

	/** Kept free left and right of the window, for an item list. */
	const val SIDE_FREE = 110

	/** What the window is wider than its pages: the padding and the scroll bar. */
	const val EXTRA_WIDTH = 3 * PADDING + 8

	/** So the search field and the button next to it always fit. */
	const val MIN_WIDTH = 260

	/** Whether every word of [search] is somewhere in one of [texts]. */
	fun wordsMatch(search: String, texts: Sequence<String>): Boolean {
		val missing = search.split(" ").filterTo(mutableListOf()) { it.isNotEmpty() }
		for (text in texts) {
			missing.removeIf { text.contains(it, ignoreCase = true) }
			if (missing.isEmpty()) return true
		}
		return missing.isEmpty()
	}

	fun columns(screenWidth: Int, pages: Int): Int =
		((screenWidth - 2 * SIDE_FREE - EXTRA_WIDTH + GAP) / (PAGE_WIDTH + GAP))
			.coerceIn(1, maxOf(1, pages))

	fun gridWidth(columns: Int) = columns * PAGE_WIDTH + (columns - 1) * GAP

	fun panelWidth(columns: Int) = maxOf(MIN_WIDTH, gridWidth(columns) + EXTRA_WIDTH)

	/** The distance of every card from the top, filling [columns] columns row by row, and the height of all of them. */
	fun tops(heights: List<Int>, columns: Int): Pair<List<Int>, Int> {
		val tops = mutableListOf<Int>()
		var top = 0
		var rowHeight = 0
		heights.forEachIndexed { index, height ->
			if (index > 0 && index % columns == 0) {
				top += rowHeight + ROW_GAP
				rowHeight = 0
			}
			tops.add(top)
			rowHeight = maxOf(rowHeight, height)
		}
		return tops to top + rowHeight
	}

	/** Where to scroll so that the card can be seen; [scroll] itself when it already is. */
	fun scrollToShow(scroll: Int, top: Int, height: Int, view: Int): Int = when {
		top < scroll -> top
		top + height > scroll + view -> minOf(top, top + height - view)
		else -> scroll
	}

	/**
	 * Whether all of [other] lies in one of [panels]. Asked for a whole rectangle, `contains` of this library takes the
	 * width and height for a second point.
	 */
	fun covers(panels: List<Rectangle>, other: Rectangle): Boolean =
		panels.any { it.contains(other.x, other.y) && it.contains(other.maxX, other.maxY) }
}
