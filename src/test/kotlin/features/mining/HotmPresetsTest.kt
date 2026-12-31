package moe.nea.firmament.test.features.mining

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.mining.HotmPresets

class HotmPresetsTest {
	@Test
	fun `the buttons stay out of the corner where the item list takes every click`() {
		// Upper edge of the menu and lower end of that corner, for windows from 1280x720 to 1920x1080 at menu size 2 to 4
		val corners = mapOf(159 to 57, 114 to 61, 81 to 61, 69 to 66, 64 to 66, 39 to 70, 24 to 70, 9 to 84)
		for ((menuTop, end) in corners) assertTrue(HotmPresets.buttonsTop(menuTop) >= end, "$menuTop")
		assertEquals(69, HotmPresets.buttonsTop(69))
	}
}
