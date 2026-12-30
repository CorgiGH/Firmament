package moe.nea.firmament.keybindings

import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.sdl.SDLScancode
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.put
import net.minecraft.client.Minecraft
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.InputWithModifiers
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonInfo
import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.MacosUtil
import net.minecraft.network.chat.Component
import moe.nea.firmament.Firmament
import moe.nea.firmament.util.mc.InitLevel

@Serializable(with = GenericInputButton.Serializer::class)
sealed interface GenericInputButton {

	/**
	 * Keys and mouse buttons are saved using the names minecraft itself uses for saving keybindings
	 * (`{"key": "key.keyboard.l"}`), since the numbers behind those names depend on the version of the game. Up to
	 * Minecraft 26.2 we saved the numbers instead, which are always the ones of GLFW (see [LegacyGlfwKeys]).
	 */
	object Serializer : KSerializer<GenericInputButton> {
		override val descriptor: SerialDescriptor
			get() = SerialDescriptor("Firmament:GenericInputButton", JsonElement.serializer().descriptor)

		override fun serialize(
			encoder: Encoder,
			value: GenericInputButton
		) {
			JsonElement.serializer().serialize(
				encoder,
				when (value) {
					is KeyCodeButton, is MouseButton -> buildJsonObject { put("key", value.toInputKey().name) }
					is ScanCodeButton -> buildJsonObject { put("scanCode", value.scanCode) }
					Unbound -> JsonNull
				})
		}

		override fun deserialize(decoder: Decoder): GenericInputButton {
			val element = JsonElement.serializer().deserialize(decoder)
			if (element is JsonNull)
				return Unbound
			require(element is JsonObject)
			(element["key"] as? JsonPrimitive)?.contentOrNull?.let {
				return ofKeyName(it)
			}
			(element["keyCode"] as? JsonPrimitive)?.let {
				return LegacyGlfwKeys.convertKey(it.int)
			}
			(element["mouse"] as? JsonPrimitive)?.let {
				return LegacyGlfwKeys.convertMouseButton(it.int)
			}
			(element["scanCode"] as? JsonPrimitive)?.let {
				return ScanCodeButton(it.int)
			}
			error("Could not parse GenericInputButton: $element")
		}
	}

	companion object {

		fun of(event: KeyEvent) = ofCurrentKeyEvent(event.input())
		fun escape() = ofKeyCode(InputConstants.KEY_ESCAPE)
		fun ofKeyCode(keyCode: Int): GenericInputButton = KeyCodeButton(keyCode)
		fun ofScanCode(scanCode: Int): GenericInputButton = ScanCodeButton(scanCode)
		fun unbound(): GenericInputButton = Unbound
		fun mouse(mouseButton: Int): GenericInputButton = MouseButton(mouseButton)

		/**
		 * The key with the given [keyCode], for use while minecraft handles an event of that key.
		 */
		fun ofCurrentKeyEvent(keyCode: Int): GenericInputButton =
			ofKeyAndScan(keyCode, FirmamentKeyboardState.currentScancode)

		fun ofKeyAndScan(keyCode: Int, scanCode: Int): GenericInputButton {
			if (keyCode == InputConstants.UNKNOWN.value)
				return ofScanCode(scanCode)
			return ofKeyCode(keyCode) // TODO: should i always upgrade to a scanCode?
		}

		/**
		 * @param name the name of a key, as saved by minecraft in the `options.txt`
		 */
		fun ofKeyName(name: String): GenericInputButton {
			val key = try {
				InputConstants.getKey(name)
			} catch (e: IllegalArgumentException) {
				Firmament.logger.error("Could not find the key $name used in a keybinding", e)
				return Unbound
			}
			return when (key.type) {
				InputConstants.Type.MOUSE -> MouseButton(key.value)
				InputConstants.Type.KEYBOARD ->
					if (key.value in 1..<SDLScancode.SDL_SCANCODE_COUNT) KeyCodeButton(key.value)
					else Unbound // 0 is the unknown key, everything else does not exist
			}
		}
	}

	data object Unbound : GenericInputButton {
		override fun toInputKey(): InputConstants.Key {
			return InputConstants.UNKNOWN
		}

		override fun isBound(): Boolean {
			return false
		}

		override fun isPressed(): Boolean {
			return false
		}
	}

	/**
	 * @param mouseButton the number of the button, as used by minecraft (for example [InputConstants.MOUSE_BUTTON_LEFT]).
	 */
	data class MouseButton(
		val mouseButton: Int
	) : GenericInputButton {
		override fun toInputKey(): InputConstants.Key {
			return InputConstants.Type.MOUSE.getOrCreate(mouseButton)
		}

		override fun isPressed(): Boolean {
			return SDLMouse.SDL_GetMouseState(null, null) and (1 shl (mouseButton - 1)) != 0
		}
	}

	/**
	 * @param keyCode the number of the key, as used by minecraft (for example [InputConstants.KEY_L]).
	 */
	data class KeyCodeButton(
		val keyCode: Int
	) : GenericInputButton {
		override fun toInputKey(): InputConstants.Key {
			return InputConstants.Type.KEYBOARD.getOrCreate(keyCode)
		}

		override fun isPressed(): Boolean {
			return InputConstants.isKeyDown(keyCode)
		}

		override fun isCtrl(): Boolean {
			return keyCode in InputModifiers.controlKeys
		}

		override fun isAlt(): Boolean {
			return keyCode in InputModifiers.altKeys
		}

		override fun isShift(): Boolean {
			return keyCode in InputModifiers.shiftKeys
		}

		override fun isSuper(): Boolean {
			return keyCode in InputModifiers.superKeys
		}
	}

	/**
	 * A key that minecraft does not know.
	 *
	 * @param scanCode the number the operating system uses for that key, see [FirmamentKeyboardState.currentScancode]
	 */
	data class ScanCodeButton(
		val scanCode: Int
	) : GenericInputButton {
		override fun toInputKey(): InputConstants.Key {
			return InputConstants.UNKNOWN
		}

		override fun format(): Component {
			return Component.literal("scancode.$scanCode")
		}

		override fun isPressed(): Boolean {
			return FirmamentKeyboardState.isScancodeDown(scanCode)
		}
	}

	fun isBound() = true

	fun isModifier() = isCtrl() || isAlt() || isSuper() || isShift()
	fun isCtrl() = false
	fun isAlt() = false
	fun isSuper() = false
	fun isShift() = false

	fun toInputKey(): InputConstants.Key
	fun format(): Component =
		if (InitLevel.isAtLeast(InitLevel.RENDER_INIT)) {
			toInputKey().displayName
		} else {
			Component.nullToEmpty(toString())
		}

	fun matches(inputAction: GenericInputAction) = inputAction.matches(this)
	fun isPressed(): Boolean
}

sealed interface GenericInputAction {
	fun matches(inputButton: GenericInputButton): Boolean

	data class MouseInput(
		val mouseButton: Int
	) : GenericInputAction {
		override fun matches(inputButton: GenericInputButton): Boolean {
			return inputButton is GenericInputButton.MouseButton && inputButton.mouseButton == mouseButton
		}
	}

	data class KeyboardInput(
		val keyCode: Int,
		val scanCode: Int,
	) : GenericInputAction {
		override fun matches(inputButton: GenericInputButton): Boolean {
			return when (inputButton) {
				is GenericInputButton.KeyCodeButton -> inputButton.keyCode == keyCode
				is GenericInputButton.ScanCodeButton -> inputButton.scanCode == scanCode
				else -> false
			}
		}
	}

	companion object {
		@JvmStatic
		fun mouse(mouseButton: Int): GenericInputAction = MouseInput(mouseButton)

		@JvmStatic
		fun mouse(click: MouseButtonEvent): GenericInputAction = mouse(click.button())

		@JvmStatic
		fun of(input: net.minecraft.client.input.MouseButtonInfo): GenericInputAction = mouse(input.button)
		@JvmStatic
		fun of(input: KeyEvent): GenericInputAction = key(input.input(), FirmamentKeyboardState.currentScancode)

		@JvmStatic
		fun key(keyCode: Int, scanCode: Int): GenericInputAction = KeyboardInput(keyCode, scanCode)
	}
}

/**
 * @param modifiers a combination of the flags found in the companion object. These flags are saved in the config, and
 *   therefore independent of the numbers minecraft uses for its modifiers.
 */
@Serializable
data class InputModifiers(
	val modifiers: Int
) {
	companion object {
		private const val SHIFT = 1
		private const val CONTROL = 2
		private const val ALT = 4
		private const val SUPER = 8

		@JvmStatic
		fun current(): InputModifiers {
			fun isAnyDown(keys: List<Int>) = keys.any { InputConstants.isKeyDown(it) }
			val ctrl = isAnyDown(controlKeys)
			val shift = isAnyDown(shiftKeys)
			val alt = isAnyDown(altKeys)
			val `super` = isAnyDown(superKeys)
			return of(
				ctrl = ctrl,
				shift = shift,
				alt = alt,
				`super` = `super`,
			)
		}


		val superKeys = listOf(InputConstants.KEY_LGUI, InputConstants.KEY_RGUI)
		val controlKeys = if (MacosUtil.IS_MACOS) {
			listOf(InputConstants.KEY_LGUI, InputConstants.KEY_RGUI)
		} else {
			listOf(InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL)
		}
		val shiftKeys = listOf(InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT)
		val altKeys = listOf(InputConstants.KEY_LALT, InputConstants.KEY_RALT)

		fun of(
			vararg useNamedArgs: Boolean,
			ctrl: Boolean = false,
			shift: Boolean = false,
			alt: Boolean = false,
			`super`: Boolean = false
		): InputModifiers {
			require(useNamedArgs.isEmpty())
			return InputModifiers(
				(if (ctrl) CONTROL else 0)
					or (if (shift) SHIFT else 0)
					or (if (alt) ALT else 0)
					or (if (`super`) SUPER else 0)
			)
		}

		fun ofKeyCodes(vararg keys: Int): InputModifiers {
			var mods = 0
			for (key in keys) {
				if (key in superKeys)
					mods = mods or SUPER
				if (key in controlKeys)
					mods = mods or CONTROL
				if (key in altKeys)
					mods = mods or ALT
				if (key in shiftKeys)
					mods = mods or SHIFT
			}
			return InputModifiers(mods)
		}

		/**
		 * @param modifiers the modifiers as used by minecraft, which also contain the lock keys and the side of each modifier
		 */
		private fun ofGameModifiers(modifiers: Int) = of(
			ctrl = modifiers and InputConstants.MOD_CONTROL != 0,
			shift = modifiers and InputConstants.MOD_SHIFT != 0,
			alt = modifiers and InputConstants.MOD_ALT != 0,
			`super` = modifiers and InputConstants.MOD_SUPER != 0,
		)

		/**
		 * The modifiers held down in addition to the [input] itself.
		 */
		@JvmStatic
		fun of(input: InputWithModifiers): InputModifiers {
			// While a modifier key is being pressed, SDL already counts that key as held.
			val ownModifier = if (input is KeyEvent) getModifierOfKey(input.input()) else 0
			return ofGameModifiers(input.modifiers() and ownModifier.inv())
		}

		private fun getModifierOfKey(keyCode: Int): Int = when (keyCode) {
			InputConstants.KEY_LSHIFT -> SDLKeycode.SDL_KMOD_LSHIFT
			InputConstants.KEY_RSHIFT -> SDLKeycode.SDL_KMOD_RSHIFT
			InputConstants.KEY_LCONTROL -> SDLKeycode.SDL_KMOD_LCTRL
			InputConstants.KEY_RCONTROL -> SDLKeycode.SDL_KMOD_RCTRL
			InputConstants.KEY_LALT -> SDLKeycode.SDL_KMOD_LALT
			InputConstants.KEY_RALT -> SDLKeycode.SDL_KMOD_RALT
			InputConstants.KEY_LGUI -> SDLKeycode.SDL_KMOD_LGUI
			InputConstants.KEY_RGUI -> SDLKeycode.SDL_KMOD_RGUI
			else -> 0
		}

		fun none(): InputModifiers {
			return InputModifiers(0)
		}

		fun ofKey(button: GenericInputButton): InputModifiers {
			return when (button) {
				is GenericInputButton.KeyCodeButton -> ofKeyCodes(button.keyCode)
				else -> none()
			}
		}
	}

	fun isAtLeast(other: InputModifiers): Boolean {
		return this.modifiers and other.modifiers == this.modifiers
	}

	fun without(other: InputModifiers): InputModifiers {
		return InputModifiers(this.modifiers and other.modifiers.inv())
	}

	fun isEmpty() = modifiers == 0

	fun getFlag(flag: Int) = modifiers and flag != 0
	val ctrl get() = getFlag(CONTROL) // TODO: consult someone on control vs command again
	val shift get() = getFlag(SHIFT)
	val alt get() = getFlag(ALT)
	val `super` get() = getFlag(SUPER)

	override fun toString(): String {
		return listOfNotNull(
			if (ctrl) "CTRL" else null,
			if (shift) "SHIFT" else null,
			if (alt) "ALT" else null,
			if (`super`) "SUPER" else null,
		).joinToString(" + ")
	}

	fun matches(other: InputModifiers, atLeast: Boolean): Boolean {
		if (atLeast)
			return isAtLeast(other)
		return this == other
	}

	fun format(): Component { // TODO: translation for mods
		return Component.nullToEmpty(toString())
	}

}
