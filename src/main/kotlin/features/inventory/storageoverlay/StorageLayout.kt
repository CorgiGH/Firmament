package moe.nea.firmament.features.inventory.storageoverlay

import me.shedaniel.math.Rectangle
import moe.nea.firmament.repo.ItemList

/** The arithmetic of the storage window, apart from the drawing. */
object StorageLayout {
	const val PAGE_WIDTH = 166
	const val GAP = 10
	const val PADDING = 10
	const val ROW_GAP = 6

	/** Kept free left and right of the window. */
	const val SIDE_FREE = 4

	/** The room for an item list: always [LIST_LEAST], and [LIST_FREE] as long as that leaves [ENOUGH] columns. */
	const val LIST_LEAST = 60
	const val LIST_FREE = 110
	const val ENOUGH = 3

	const val BAR_WIDTH = 8

	/** What the window is wider than its pages: the padding and the scroll bar. */
	const val EXTRA_WIDTH = 3 * PADDING + BAR_WIDTH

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

	private fun fitting(width: Int) = (width - EXTRA_WIDTH + GAP) / (PAGE_WIDTH + GAP)

	fun columns(screenWidth: Int, pages: Int, list: ItemList.Side?): Int {
		val columns = if (list == null) fitting(screenWidth - 2 * SIDE_FREE)
		else maxOf(minOf(fitting(screenWidth - SIDE_FREE - LIST_LEAST), ENOUGH), fitting(screenWidth - 2 * LIST_FREE))
		return columns.coerceIn(1, maxOf(1, pages))
	}

	fun gridWidth(columns: Int) = columns * PAGE_WIDTH + (columns - 1) * GAP

	fun panelWidth(columns: Int) = maxOf(MIN_WIDTH, gridWidth(columns) + EXTRA_WIDTH)

	/**
	 * Where the window begins: in the middle, or as far from [list] as it takes to make room for that. Beside a window
	 * in the middle of a small screen it would be two items wide.
	 */
	fun panelStart(screenWidth: Int, columns: Int, list: ItemList.Side?): Int {
		val free = screenWidth - panelWidth(columns)
		if (list == null) return free / 2
		val start = (free - LIST_FREE).coerceIn(minOf(SIDE_FREE, free / 2), free / 2)
		return if (list == ItemList.Side.LEFT) free - start else start
	}

	/** Where the scroll bar begins, from the left edge of the window. */
	fun barStart(columns: Int) = panelWidth(columns) - PADDING - BAR_WIDTH

	/**
	 * Where the first column begins, from the left edge of the window. The last one must not end right beside the
	 * scroll bar: who misses the last slots of a page by a little would throw the view away.
	 */
	fun gridStart(columns: Int, hasBar: Boolean): Int {
		val sides = panelWidth(columns) - gridWidth(columns)
		return if (hasBar) (sides - EXTRA_WIDTH) / 2 + PADDING else sides / 2
	}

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
	 * Where to scroll so that a card stays [offset] below the upper edge, where it was when the view was [oldView] high.
	 * A smaller view takes it along with its lower edge.
	 */
	fun scrollToKeep(top: Int, height: Int, offset: Int, oldView: Int, view: Int): Int {
		val same = top - offset
		return if (view < oldView) maxOf(same, minOf(top, top + height - view)) else same
	}

	/**
	 * Whether all of [other] lies in one of [panels]. Asked for a whole rectangle, `contains` of this library takes the
	 * width and height for a second point.
	 */
	fun covers(panels: List<Rectangle>, other: Rectangle): Boolean =
		panels.any { it.contains(other.x, other.y) && it.contains(other.maxX, other.maxY) }
}
