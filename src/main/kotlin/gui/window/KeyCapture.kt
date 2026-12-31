package moe.nea.firmament.gui.window

import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import com.mojang.blaze3d.platform.InputConstants
import moe.nea.firmament.keybindings.GenericInputButton
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.tr

/** Waits for the next key. Shift, Ctrl and Alt alone count once they are let go, Esc means no key. */
class KeyCapture(val id: String, private val picked: (SavedKeyBinding) -> Unit) : UiScreen.Grab {
	companion object {
		/** What can be done while it waits. */
		val help: String
			get() = tr("firmament.key.help", "Press the new key. Esc: no key. A click anywhere keeps the old one.").string
	}

	private var modifier: GenericInputButton? = null

	override fun pressed(event: KeyEvent): Boolean {
		val button = GenericInputButton.of(event)
		modifier = button.takeIf { it.isModifier() }
		if (modifier != null) return false
		picked(if (event.isEscape) SavedKeyBinding.unbound() else SavedKeyBinding(button, InputModifiers.of(event)))
		return true
	}

	override fun released(event: KeyEvent): Boolean {
		val button = GenericInputButton.of(event)
		if (button != modifier) return false
		picked(SavedKeyBinding.withoutMods(button))
		return true
	}

	/** Left and right are never taken, they cancel. */
	override fun clicked(event: MouseButtonEvent): Boolean {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT && event.button() != InputConstants.MOUSE_BUTTON_RIGHT)
			picked(SavedKeyBinding(GenericInputButton.mouse(event.button()), InputModifiers.of(event)))
		return true
	}
}

/** A button that shows a key and takes another one. [id] tells it from the others on the screen. */
fun Ui.keyButton(id: String, key: SavedKeyBinding, x: Int, y: Int, width: Int, picked: (SavedKeyBinding) -> Unit) {
	val isWaiting = (screen.grab as? KeyCapture)?.id == id
	val held = InputModifiers.current()
	val label = when {
		isWaiting && held.isEmpty() -> tr("firmament.key.press", "Press a key").string
		isWaiting -> "$held + ..."
		key.isBound -> key.toString()
		else -> tr("firmament.key.none", "No key").string
	}
	val hint = tr("firmament.key.hint", "Click, then press the new key.").string
	button(label, x, y, width, kind = if (isWaiting) Kind.MAIN else Kind.NORMAL, hint = hint) {
		screen.grab = KeyCapture(id, picked)
	}
}
