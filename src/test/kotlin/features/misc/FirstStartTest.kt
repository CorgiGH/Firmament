package moe.nea.firmament.test.features.misc

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.misc.FirstStart

class FirstStartTest {
	@Test
	fun `it says at three starts how to open the window`() {
		val data = FirstStart.Data()
		assertEquals(listOf(true, true, true, false, false), List(5) { data.greets() })
	}

	@Test
	fun `whoever knows the window is not told again`() {
		val data = FirstStart.Data()
		data.greets()
		data.isWindowKnown = true
		assertFalse(data.greets())
	}
}
