package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.window.Guides
import moe.nea.firmament.gui.window.Guides.Rest
import moe.nea.firmament.gui.window.flow

/** All of this is about something 40 wide in a window of 400. */
class GuidesTest {
	private fun rest(start: Int, vararg others: Pair<Int, Int>) = Guides.rest(start, 40, 400, others.toList())
	private fun free(now: Int?, vararg taken: IntRange) = Guides.freePlace(now, 40, 400, taken.toList())

	@Test
	fun `it rests at the edges and in the middle`() {
		assertEquals(Rest(4, 4), rest(6))
		assertEquals(Rest(356, 396), rest(354))
		assertEquals(Rest(180, 200), rest(182))
		assertEquals(Rest(100, null), rest(100))
	}

	@Test
	fun `it rests beside and in line with others`() {
		val other = 100 to 160
		assertEquals(Rest(100, 100), rest(99, other))
		assertEquals(Rest(120, 160), rest(121, other))
		assertEquals(Rest(162, 160), rest(163, other))
		assertEquals(Rest(58, 100), rest(57, other))
	}

	@Test
	fun `it never leaves the window`() {
		assertEquals(Rest(0, null), rest(-30))
		assertEquals(Rest(360, null), rest(500))
		assertEquals(0, Guides.rest(10, 500, 400, listOf()).start)
	}

	@Test
	fun `a free place is as close to the middle as possible`() {
		assertEquals(180, free(null))
		assertEquals(210, free(null, 170..209))
		assertEquals(130, free(null, 170..260))
	}

	@Test
	fun `it stays where it is until something comes there`() {
		assertEquals(120, free(120))
		assertEquals(180, free(120, 100..130))
	}

	@Test
	fun `without any room it stands in the middle`() {
		assertEquals(180, free(null, 0..400))
		assertEquals(180, free(100, 0..400))
	}

	@Test
	fun `things that do not fit go to the next line`() {
		assertEquals(listOf(0 to 0, 32 to 0, 0 to 16), flow(listOf(30, 30, 50), 90, 2, 16))
		assertEquals(listOf(0 to 0, 0 to 16), flow(listOf(200, 30), 90, 2, 16))
	}
}
