package moe.nea.firmament.test.gui.window

import com.mojang.blaze3d.platform.InputConstants
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lwjgl.sdl.SDLKeycode
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import moe.nea.firmament.gui.window.KeyCapture
import moe.nea.firmament.keybindings.GenericInputButton
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.SavedKeyBinding

class KeyCaptureTest {
	private val shift = KeyEvent(InputConstants.KEY_LSHIFT, SDLKeycode.SDLK_LSHIFT, SDLKeycode.SDL_KMOD_LSHIFT)
	private val picked = mutableListOf<SavedKeyBinding>()
	private val capture = KeyCapture("test", picked::add)

	private fun click(button: Int) = capture.clicked(MouseButtonEvent(0.0, 0.0, MouseButtonInfo(button, 0)))

	@Test
	fun `a key with others held`() {
		assertFalse(capture.pressed(shift))
		assertTrue(capture.pressed(KeyEvent(InputConstants.KEY_K, SDLKeycode.SDLK_K, SDLKeycode.SDL_KMOD_LSHIFT)))
		assertEquals(listOf(SavedKeyBinding.keyWithMods(InputConstants.KEY_K, InputModifiers.of(shift = true))), picked)
	}

	@Test
	fun `shift alone counts when it is let go`() {
		assertFalse(capture.pressed(shift))
		assertTrue(capture.released(shift))
		assertEquals(listOf(SavedKeyBinding.keyWithoutMods(InputConstants.KEY_LSHIFT)), picked)
	}

	@Test
	fun `letting go of what was held before picks nothing`() {
		assertFalse(capture.released(shift))
		assertEquals(listOf<SavedKeyBinding>(), picked)
	}

	@Test
	fun `escape means no key`() {
		assertTrue(capture.pressed(KeyEvent(InputConstants.KEY_ESCAPE, SDLKeycode.SDLK_ESCAPE, 0)))
		assertEquals(listOf(SavedKeyBinding.unbound()), picked)
	}

	@Test
	fun `left and right click keep the old key, other buttons are taken`() {
		assertTrue(click(InputConstants.MOUSE_BUTTON_LEFT))
		assertTrue(click(InputConstants.MOUSE_BUTTON_RIGHT))
		assertEquals(listOf<SavedKeyBinding>(), picked)
		assertTrue(click(InputConstants.MOUSE_BUTTON_MIDDLE))
		assertEquals(listOf(SavedKeyBinding.withoutMods(GenericInputButton.mouse(InputConstants.MOUSE_BUTTON_MIDDLE))), picked)
	}
}
