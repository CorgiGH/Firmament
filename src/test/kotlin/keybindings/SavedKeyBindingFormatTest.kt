package moe.nea.firmament.test.keybindings

import com.mojang.blaze3d.platform.InputConstants
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.lwjgl.sdl.SDLKeycode
import kotlinx.serialization.json.Json
import net.minecraft.client.input.KeyEvent
import moe.nea.firmament.keybindings.GenericInputButton
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.LegacyGlfwKeys
import moe.nea.firmament.keybindings.SavedKeyBinding

class SavedKeyBindingFormatTest {
	private fun load(json: String) = Json.decodeFromString<GenericInputButton>(json)
	private fun save(button: GenericInputButton) = Json.encodeToString(button)

	@Test
	fun testLoadGlfwKeys() {
		Assertions.assertEquals(GenericInputButton.ofKeyCode(InputConstants.KEY_L), load("""{"keyCode":76}"""))
		Assertions.assertEquals(GenericInputButton.ofKeyCode(InputConstants.KEY_0), load("""{"keyCode":48}"""))
		Assertions.assertEquals(GenericInputButton.ofKeyCode(InputConstants.KEY_F12), load("""{"keyCode":301}"""))
		Assertions.assertEquals(GenericInputButton.ofKeyCode(InputConstants.KEY_RETURN), load("""{"keyCode":257}"""))
		Assertions.assertEquals(GenericInputButton.ofKeyCode(InputConstants.KEY_LSHIFT), load("""{"keyCode":340}"""))
		Assertions.assertEquals(GenericInputButton.ofKeyCode(InputConstants.KEY_RALT), load("""{"keyCode":346}"""))
	}

	@Test
	fun testLoadGlfwMouseButtons() {
		Assertions.assertEquals(GenericInputButton.mouse(InputConstants.MOUSE_BUTTON_LEFT), load("""{"mouse":0}"""))
		Assertions.assertEquals(GenericInputButton.mouse(InputConstants.MOUSE_BUTTON_RIGHT), load("""{"mouse":1}"""))
		Assertions.assertEquals(GenericInputButton.mouse(InputConstants.MOUSE_BUTTON_MIDDLE), load("""{"mouse":2}"""))
		Assertions.assertEquals("key.mouse.4", load("""{"mouse":3}""").toInputKey().name)
	}

	@Test
	fun testLoadGlfwBinding() {
		Assertions.assertEquals(
			SavedKeyBinding.keyWithMods(InputConstants.KEY_L, InputModifiers.of(ctrl = true, shift = true)),
			Json.decodeFromString<SavedKeyBinding>("""{"button":{"keyCode":76},"modifiers":{"modifiers":3}}""")
		)
	}

	@Test
	fun testEveryGlfwKeyStillExists() {
		LegacyGlfwKeys.keyNames.forEach { (glfwKey, name) ->
			val button = LegacyGlfwKeys.convertKey(glfwKey)
			Assertions.assertTrue(button.isBound(), "$name ($glfwKey) does not exist")
			Assertions.assertEquals("key.keyboard.$name", button.toInputKey().name)
		}
	}

	@Test
	fun testUnknownKeysAreUnbound() {
		Assertions.assertEquals(GenericInputButton.unbound(), load("""{"keyCode":-1}"""))
		Assertions.assertEquals(GenericInputButton.unbound(), load("""{"key":"key.keyboard.unknown"}"""))
		Assertions.assertEquals(GenericInputButton.unbound(), load("""{"key":"key.keyboard.does.not.exist"}"""))
		Assertions.assertEquals(GenericInputButton.unbound(), load("null"))
	}

	@Test
	fun testKeysAreSavedByName() {
		Assertions.assertEquals(
			"""{"key":"key.keyboard.l"}""", save(GenericInputButton.ofKeyCode(InputConstants.KEY_L)))
		Assertions.assertEquals(
			"""{"key":"key.mouse.left"}""", save(GenericInputButton.mouse(InputConstants.MOUSE_BUTTON_LEFT)))
		Assertions.assertEquals("null", save(GenericInputButton.unbound()))
	}

	@Test
	fun testSavedKeysCanBeLoaded() {
		listOf(
			GenericInputButton.ofKeyCode(InputConstants.KEY_L),
			GenericInputButton.ofKeyCode(InputConstants.KEY_RSHIFT),
			GenericInputButton.mouse(InputConstants.MOUSE_BUTTON_MIDDLE),
			GenericInputButton.mouse(8),
			GenericInputButton.ofScanCode(1234),
			GenericInputButton.unbound(),
		).forEach { Assertions.assertEquals(it, load(save(it))) }
	}

	@Test
	fun testModifiersOfEvents() {
		val lockKeys = SDLKeycode.SDL_KMOD_NUM or SDLKeycode.SDL_KMOD_CAPS
		Assertions.assertEquals(
			InputModifiers.of(ctrl = true),
			InputModifiers.of(KeyEvent(InputConstants.KEY_L, SDLKeycode.SDLK_L, lockKeys or SDLKeycode.SDL_KMOD_RCTRL))
		)
		Assertions.assertEquals(
			InputModifiers.of(alt = true),
			InputModifiers.of(
				KeyEvent(
					InputConstants.KEY_LSHIFT, SDLKeycode.SDLK_LSHIFT,
					SDLKeycode.SDL_KMOD_LSHIFT or SDLKeycode.SDL_KMOD_LALT
				)
			),
			"The pressed key itself is not one of its modifiers"
		)
	}
}
