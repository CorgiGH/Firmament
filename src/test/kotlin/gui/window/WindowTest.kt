package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.window.UiScreen

class WindowTest {
	@Test
	fun `after a deletion a click only counts once the new picture was there for a moment`() {
		val pause = UiScreen.DeletePause()
		assertFalse(pause.isOn(0))
		pause.drawn(0)
		assertFalse(pause.isOn(0))
		pause.start()
		assertTrue(pause.isOn(5000), "the game hangs, the old picture is still there")
		pause.drawn(5000)
		pause.drawn(5100)
		assertTrue(pause.isOn(5249))
		assertFalse(pause.isOn(5250))
	}
}
