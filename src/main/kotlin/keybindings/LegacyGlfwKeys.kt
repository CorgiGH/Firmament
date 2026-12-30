package moe.nea.firmament.keybindings

import com.mojang.blaze3d.platform.InputConstants

/**
 * Up to Minecraft 26.2 the game used GLFW for its input, and our configs contain the numbers GLFW uses for keys and mouse
 * buttons. This converts those numbers to the ones used by the current version of the game.
 */
object LegacyGlfwKeys {
	/**
	 * The current name of each key, without the leading `key.keyboard.`. These are the names Minecraft 26.2 used for those
	 * keys, with the exception of `keypad.decimal`, `menu` and `world.2`, which were renamed.
	 *
	 * F25 (314) is missing, since that key no longer exists.
	 */
	val keyNames: Map<Int, String> = mapOf(
		32 to "space",
		39 to "apostrophe",
		44 to "comma",
		45 to "minus",
		46 to "period",
		47 to "slash",
		59 to "semicolon",
		61 to "equal",
		91 to "left.bracket",
		92 to "backslash",
		93 to "right.bracket",
		96 to "grave.accent",
		// The additional key next to the left shift key. Which of the two numbers it had depended on the operating system.
		161 to "world.1",
		162 to "world.1",
		256 to "escape",
		257 to "enter",
		258 to "tab",
		259 to "backspace",
		260 to "insert",
		261 to "delete",
		262 to "right",
		263 to "left",
		264 to "down",
		265 to "up",
		266 to "page.up",
		267 to "page.down",
		268 to "home",
		269 to "end",
		280 to "caps.lock",
		281 to "scroll.lock",
		282 to "num.lock",
		283 to "print.screen",
		284 to "pause",
		330 to "keypad.period",
		331 to "keypad.divide",
		332 to "keypad.multiply",
		333 to "keypad.subtract",
		334 to "keypad.add",
		335 to "keypad.enter",
		336 to "keypad.equal",
		340 to "left.shift",
		341 to "left.control",
		342 to "left.alt",
		343 to "left.win",
		344 to "right.shift",
		345 to "right.control",
		346 to "right.alt",
		347 to "right.win",
		348 to "application",
	) + ('0'..'9').associate { it.code to it.toString() } +
		('A'..'Z').associate { it.code to it.lowercase() } +
		(1..24).associate { 289 + it to "f$it" } +
		(0..9).associate { 320 + it to "keypad.$it" }

	fun convertKey(glfwKey: Int): GenericInputButton {
		val name = keyNames[glfwKey] ?: return GenericInputButton.unbound()
		return GenericInputButton.ofKeyName("key.keyboard.$name")
	}

	fun convertMouseButton(glfwMouseButton: Int): GenericInputButton = GenericInputButton.mouse(
		when (glfwMouseButton) {
			0 -> InputConstants.MOUSE_BUTTON_LEFT
			1 -> InputConstants.MOUSE_BUTTON_RIGHT
			2 -> InputConstants.MOUSE_BUTTON_MIDDLE
			else -> glfwMouseButton + 1
		}
	)
}
