package moe.nea.firmament.events

import moe.nea.firmament.keybindings.GenericInputAction
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.SavedKeyBinding

/** A key goes down in the world. What the keyboard repeats while the key is held is not published. */
data class WorldKeyboardEvent(val action: GenericInputAction, val modifiers: InputModifiers) : FirmamentEvent.Cancellable() {
	fun matches(keyBinding: SavedKeyBinding, atLeast: Boolean = false): Boolean {
		return keyBinding.matches(action, modifiers, atLeast)
	}

	companion object : FirmamentEventBus<WorldKeyboardEvent>() {
		/** The last key, if this mod used it. Its repeats are not for the game either. */
		private var used: GenericInputAction? = null

		/** @return whether the game may use the key too */
		@JvmStatic
		fun keyDown(action: GenericInputAction, modifiers: InputModifiers, isRepeat: Boolean): Boolean {
			if (!isRepeat) used = action.takeIf { publish(WorldKeyboardEvent(action, modifiers)).cancelled }
			return action != used
		}
	}
}
