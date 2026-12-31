package moe.nea.firmament.gui.window

import kotlin.math.abs

/** Lines that help to put things in order: at the edges and in the middle of the window, and beside other things. */
object Guides {
	private const val MARGIN = 4
	private const val GAP = 2
	private const val REACH = 3

	/** Where it comes to rest, and the line it rests on, if there is one close enough. */
	data class Rest(val start: Int, val line: Int?)

	/**
	 * The same for left to right and for top to bottom.
	 *
	 * @param others where the other things start and end
	 */
	fun rest(start: Int, size: Int, window: Int, others: List<Pair<Int, Int>>): Rest {
		val free = start.coerceIn(0, (window - size).coerceAtLeast(0))
		val rests = listOf(
			Rest(MARGIN, MARGIN),
			Rest(window - MARGIN - size, window - MARGIN),
			Rest((window - size) / 2, window / 2),
		) + others.flatMap { (from, to) ->
			listOf(Rest(from, from), Rest(to - size, to), Rest(to + GAP, to), Rest(from - GAP - size, from))
		}
		return rests.filter { abs(it.start - free) <= REACH && it.start >= 0 && it.start + size <= window }
			.minByOrNull { abs(it.start - free) } ?: Rest(free, null)
	}

	/**
	 * Where something of this [size] hides nothing: where it stands [now], else as close to the middle as possible, and
	 * in the middle if there is no room at all.
	 */
	fun freePlace(now: Int?, size: Int, window: Int, taken: List<IntRange>): Int {
		val middle = (window - size) / 2
		fun isFree(start: Int) =
			start >= MARGIN && start + size <= window - MARGIN && taken.none { start <= it.last && start + size > it.first }
		if (now != null && isFree(now)) return now
		return (0..middle).asSequence().flatMap { sequenceOf(middle + it, middle - it) }.firstOrNull(::isFree) ?: middle
	}
}
