package moe.nea.firmament.features.macros

import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.events.WorldKeyboardEvent
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.keybindings.GenericInputButton
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TimeMark

/** Keys that type a command. Older saved ones can take several keys in a row. */
object ComboProcessor {

	var rootTrie: Branch = Branch(mapOf())
		private set

	var activeTrie: Branch = rootTrie
		private set

	var isInputting = false
	var lastInput = TimeMark.farPast()
	val breadCrumbs = mutableListOf<SavedKeyBinding>()

	/** The key that just did something. While it stays down the game repeats it, which must not send again. */
	private var held: GenericInputButton? = null

	fun setActions(actions: List<ComboKeyAction>) {
		rootTrie = KeyComboTrie.fromComboList(actions)
		reset()
	}

	fun reset() {
		activeTrie = rootTrie
		lastInput = TimeMark.now()
		isInputting = false
		breadCrumbs.clear()
	}

	@Subscribe
	fun onTick(event: TickEvent) {
		if (held?.isPressed() == false) held = null
		if (isInputting && lastInput.passedTime() > 3.seconds)
			reset()
	}


	@Subscribe
	fun onRender(event: HudRenderEvent) {
		if (!isInputting) return
		val lines = mutableListOf(breadCrumbs.joinToString(" > ") { it.format().string } + " >")
		for ((key, value) in activeTrie.nodes) {
			lines.add("  ${key.format().string}  ${value.label.string}")
		}
		val width = lines.maxOf { MC.font.width(it) } + 8
		val x = (event.context.guiWidth() - width) / 2
		val y = event.context.guiHeight() / 2 + 12
		event.context.fill(x, y, x + width, y + lines.size * Theme.LINE_HEIGHT + 5, Theme.PANEL)
		lines.forEachIndexed { index, line ->
			event.context.text(MC.font, line, x + 4, y + 4 + index * Theme.LINE_HEIGHT, Theme.TEXT, false)
		}
	}

	@Subscribe
	fun onKeyBinding(event: WorldKeyboardEvent) {
		if (held?.let(event.action::matches) == true) {
			event.cancel()
			return
		}
		// Shift and Ctrl are held for sneaking and sprinting, so a plain key works with them too
		val nextEntry = activeTrie.nodes.entries.find { event.matches(it.key) }
			?: activeTrie.nodes.entries.find { it.key.modifiers.isEmpty() && event.matches(it.key, atLeast = true) }
		if (nextEntry == null) {
			reset()
			return
		}
		event.cancel()
		held = nextEntry.key.button
		breadCrumbs.add(nextEntry.key)
		lastInput = TimeMark.now()
		isInputting = true
		when (val value = nextEntry.value) {
			is Branch -> activeTrie = value
			is Leaf -> {
				value.execute()
				reset()
			}
		}
	}
}
