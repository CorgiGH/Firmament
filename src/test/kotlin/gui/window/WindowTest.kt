package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.gui.window.Window

class WindowTest {
	@Test
	fun `undo takes back what stands beside it, also when something new was said`() {
		val undone = mutableListOf<String>()
		Window.say("FPS: on") { undone += "FPS" }
		val shown = Window.message
		Window.say("Websites I trust: example.com") { undone += "Websites" }
		assertTrue(Window.undo(shown))
		assertFalse(Window.undo(shown), "the second click came before the next picture")
		assertEquals(listOf("FPS"), undone)
		assertTrue(Window.undo())
		assertEquals(listOf("FPS", "Websites"), undone)
		assertFalse(Window.undo())
	}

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
