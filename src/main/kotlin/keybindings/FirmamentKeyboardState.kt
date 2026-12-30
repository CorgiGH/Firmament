package moe.nea.firmament.keybindings

import com.mojang.blaze3d.platform.InputConstants
import java.util.BitSet
import org.lwjgl.sdl.SDL_KeyboardEvent
import net.minecraft.client.input.KeyEvent

object FirmamentKeyboardState {

	const val NO_SCANCODE = -1

	private val pressedScancodes = BitSet()

	/**
	 * The scancode the operating system uses for the key whose event is being handled by minecraft right now, or
	 * [NO_SCANCODE].
	 *
	 * [KeyEvent] only contains the platform independent numbers of SDL, which all keys unknown to SDL share.
	 */
	var currentScancode: Int = NO_SCANCODE
		private set

	@Synchronized
	fun isScancodeDown(scancode: Int): Boolean {
		// TODO: maintain a record of keycodes that were pressed for this scanCode to check if they are still held
		return scancode >= 0 && pressedScancodes.get(scancode)
	}

	fun beginKeyEvent(event: SDL_KeyboardEvent) {
		val rawScancode = event.raw().toInt() and 0xFFFF
		currentScancode = when {
			rawScancode == 0 -> NO_SCANCODE
			// Windows marks extended keys using a prefix. We save those keys using the flag GLFW used for them.
			rawScancode and 0xFF00 == 0xE000 -> rawScancode and 0xFF or 0x100
			else -> rawScancode
		}
	}

	fun endKeyEvent() {
		currentScancode = NO_SCANCODE
	}

	@Synchronized
	fun maintainState(action: Int) {
		if (currentScancode == NO_SCANCODE) return
		when (action) {
			InputConstants.PRESS -> pressedScancodes.set(currentScancode)
			InputConstants.RELEASE -> pressedScancodes.clear(currentScancode)
		}
	}
}
