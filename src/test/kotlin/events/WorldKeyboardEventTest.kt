package moe.nea.firmament.test.events

import com.mojang.blaze3d.platform.InputConstants
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.events.WorldKeyboardEvent
import moe.nea.firmament.keybindings.GenericInputAction
import moe.nea.firmament.keybindings.InputModifiers

class WorldKeyboardEventTest {
	private val ours = GenericInputAction.key(InputConstants.KEY_O, 18)
	private val other = GenericInputAction.key(InputConstants.KEY_W, 26)

	private fun down(key: GenericInputAction, isRepeat: Boolean = false) =
		WorldKeyboardEvent.keyDown(key, InputModifiers.none(), isRepeat)

	@Test
	fun aHeldKeyIsPressedOnce() {
		var presses = 0
		WorldKeyboardEvent.subscribe("WorldKeyboardEventTest") {
			presses++
			if (it.action == ours) it.cancel()
		}
		// What the keyboard repeats goes where the press went
		assertFalse(down(ours))
		assertFalse(down(ours, isRepeat = true))
		assertFalse(down(ours, isRepeat = true))
		assertEquals(1, presses)
		assertTrue(down(other))
		assertTrue(down(other, isRepeat = true))
		assertEquals(2, presses)
		assertFalse(down(ours))
		assertEquals(3, presses)
	}
}
