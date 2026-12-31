package moe.nea.firmament.features.macros

import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import com.mojang.blaze3d.platform.InputConstants
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.gui.window.Kind
import moe.nea.firmament.gui.window.Page
import moe.nea.firmament.gui.window.SearchHit
import moe.nea.firmament.gui.window.SettingRows
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.gui.window.WindowScreen
import moe.nea.firmament.keybindings.GenericInputButton
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.KeyUses
import moe.nea.firmament.keybindings.OwnKey
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.tr

/** The page where keys get commands and the wheel gets its entries. */
object CommandsPage : Page {
	override val id get() = "commands"
	override val title get() = tr("firmament.commands.title", "Commands").string
	override val icon get() = "commands"

	const val WHEEL_SIZE = 8

	private val data get() = MacroData.DConfig.data

	private var capture: Capture? = null

	/** The field that gets the cursor as soon as it is drawn. */
	private var edit: String? = null

	@Subscribe
	fun onCommands(event: CommandEvent.SubCommand) {
		for (name in listOf("commands", "macros")) {
			event.subcommand(name) {
				thenExecute { Window.open(id) }
			}
		}
	}

	private fun save() {
		MacroData.DConfig.markDirty()
		MacroData.DConfig.apply()
	}

	private val SavedKeyBinding.shown get() = format().string

	private fun setRow(index: Int, row: ComboKeyAction) {
		data.comboActions = data.comboActions.toMutableList().also { it[index] = row }
		save()
	}

	/** On top, right below its button: at the end of a long list nobody would see it. */
	internal fun addRow() {
		data.comboActions = listOf(ComboKeyAction(CommandAction(""), listOf(SavedKeyBinding.unbound()))) + data.comboActions
		save()
		edit = "key-command-0"
	}

	/** Gives a row one key instead of all it had. */
	internal fun setKey(index: Int, key: SavedKeyBinding) {
		val old = data.comboActions[index].keySequence
		setRow(index, data.comboActions[index].copy(keySequence = listOf(key)))
		if (old.size < 2) return
		val fromEnd = data.comboActions.size - index
		Window.say(tr("firmament.commands.replaced", "It takes one key now.").string) {
			// New rows come in at the top, so the place of an old one is counted from the end.
			val now = data.comboActions.size - fromEnd
			data.comboActions.getOrNull(now)?.let { setRow(now, it.copy(keySequence = old)) }
		}
	}

	internal fun deleteRow(index: Int) {
		val old = data.comboActions[index]
		data.comboActions = data.comboActions.filterIndexed { i, _ -> i != index }
		save()
		val below = data.comboActions.size - index
		sayDeleted(old.action as CommandAction) {
			data.comboActions = data.comboActions.toMutableList().also { it.add(maxOf(0, it.size - below), old) }
			save()
		}
	}

	private fun wheel(index: Int) = data.wheels.getOrNull(index) ?: MacroWheel(SavedKeyBinding.unbound(), listOf())

	private fun setWheel(index: Int, wheel: MacroWheel) {
		data.wheels = data.wheels.toMutableList().also { if (index < it.size) it[index] = wheel else it.add(wheel) }
		save()
	}

	private fun changeEntries(number: Int, change: MutableList<HotkeyAction>.() -> Unit) =
		setWheel(number, wheel(number).copy(options = wheel(number).options.toMutableList().apply(change)))

	/** Undo puts back only this entry: the others may have been changed since. */
	internal fun deleteEntry(number: Int, index: Int) {
		val old = wheel(number).options[index]
		changeEntries(number) { removeAt(index) }
		sayDeleted(old as CommandAction) { changeEntries(number) { add(minOf(index, size), old) } }
	}

	private fun sayDeleted(action: CommandAction, undo: () -> Unit) {
		if (action.sent.isNotBlank()) Window.say(tr("firmament.commands.deleted", "Deleted '/${action.sent}'.").string, undo)
	}

	override fun hint(): String =
		if (capture != null && (MC.screen as? UiScreen)?.grab === capture)
			tr("firmament.commands.press-hint", "Press the key you want. Esc: no key.").string
		else tr("firmament.commands.hint", "One press sends one command. Pick keys the game does not use.").string

	override fun closed() {
		capture = null
		val rows = data.comboActions.filterNot {
			(it.action as CommandAction).sent.isBlank() && it.keySequence.none { key -> key.isBound }
		}
		val wheels = data.wheels.map { wheel ->
			wheel.copy(options = wheel.options.filterNot { (it as CommandAction).sent.isBlank() && it.name.isBlank() })
		}.filterNot { it.options.isEmpty() && !it.keyBinding.isBound }
		if (rows != data.comboActions || wheels != data.wheels) {
			data.comboActions = rows
			data.wheels = wheels
			save()
		}
	}

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		ui.scroll("commands", x, y, width, height) { inner, top, w ->
			var line = keys(inner, x, top, w)
			line += 10
			repeat(maxOf(1, data.wheels.size)) {
				line = wheel(inner, it, x, line, w) + 8
			}
			line - top
		}
	}

	private fun keys(ui: Ui, x: Int, y: Int, width: Int): Int {
		val add = tr("firmament.commands.add", "Add a key").string
		ui.text(tr("firmament.commands.keys", "KEYS THAT TYPE A COMMAND").string, x, y + 3, Theme.GOLD)
		ui.button(add, x + width - ui.width(add) - 12, y, click = ::addRow)
		var line = y + 18
		if (data.comboActions.isEmpty()) {
			line += ui.wrapped(
				tr("firmament.commands.empty", "Nothing yet. Press \"Add a key\", type a command, then pick its key.").string,
				x, line, width,
			)
		}
		data.comboActions.forEachIndexed { index, row ->
			val action = row.action as CommandAction
			ui.fill(x, line, width, 18, Theme.ROW)
			keyButton(ui, row.keySequence, x + 2, line + 2) { setKey(index, it) }
			commandField(ui, "key-command-$index", action.command, x + 84, line + 2, width - 84 - 20) {
				setRow(index, data.comboActions[index].copy(action = action.copy(command = it)))
			}
			delete(ui, x + width - 17, line + 2) { deleteRow(index) }
			line += 19
			val other = row.keySequence.singleOrNull()?.let { usedBy(it, action.label.string) }
			if (other != null) line += warning(ui, other, x, line, width)
		}
		return line
	}

	private fun wheel(ui: Ui, number: Int, x: Int, y: Int, width: Int): Int {
		val wheel = wheel(number)
		val heading =
			if (number == 0) tr("firmament.commands.wheel", "THE WHEEL").string
			else tr("firmament.commands.wheel-number", "WHEEL ${number + 1}").string
		ui.text(heading, x, y, Theme.GOLD)
		var line = y + 12
		line += ui.wrapped(
			tr("firmament.commands.wheel-help", "Hold its key, move the mouse to a name and let go.").string,
			x, line, width,
		) + 3
		keyButton(ui, listOf(wheel.keyBinding), x + 2, line) { setWheel(number, wheel(number).copy(keyBinding = it)) }
		if (wheel.keyBinding.isBound) ui.text(tr("firmament.commands.wheel-key", "opens it").string, x + 84, line + 3, Theme.SOFT)
		line += 17
		usedBy(wheel.keyBinding, tr("firmament.key.wheel", "The wheel with commands").string)
			?.let { line += warning(ui, it, x, line, width) }
		val nameWidth = minOf(96, width / 3)
		wheel.options.filterIsInstance<CommandAction>().forEachIndexed { index, action ->
			fun change(new: CommandAction) = changeEntries(number) { set(index, new) }
			ui.fill(x, line, width, 18, Theme.ROW)
			ui.field(
				"wheel-$number-name-$index", action.name, x + 2, line + 2, nameWidth,
				hint = tr("firmament.commands.name-hint", "name").string, max = 16,
			) { change(action.copy(name = it)) }
			commandField(ui, "wheel-$number-command-$index", action.command, x + nameWidth + 6, line + 2, width - nameWidth - 26) {
				change(action.copy(command = it))
			}
			delete(ui, x + width - 17, line + 2) { deleteEntry(number, index) }
			line += 19
		}
		val add = tr("firmament.commands.wheel-add", "Add to the wheel").string
		val full = wheel.options.size >= WHEEL_SIZE
		ui.button(add, x, line, enabled = !full) {
			changeEntries(number) { add(CommandAction("")) }
			edit = "wheel-$number-command-${wheel(number).options.lastIndex}"
		}
		ui.text(
			tr("firmament.commands.wheel-count", "${wheel.options.size} of $WHEEL_SIZE").string,
			x + ui.width(add) + 18, line + 3, Theme.SOFT,
		)
		return line + 14
	}

	private fun commandField(ui: Ui, key: String, value: String, x: Int, y: Int, width: Int, changed: (String) -> Unit) {
		ui.field(
			key, value, x, y, width,
			hint = tr("firmament.commands.command-hint", "for example: warp hub").string,
			changed = changed,
		)
		if (edit == key) {
			(MC.screen as? UiScreen)?.edit(key)
			edit = null
		}
	}

	private fun delete(ui: Ui, x: Int, y: Int, click: () -> Unit) {
		ui.button("x", x, y, 14, kind = Kind.DANGER, hint = tr("firmament.commands.delete", "Delete").string, click = click)
	}

	private fun keyButton(ui: Ui, keys: List<SavedKeyBinding>, x: Int, y: Int, picked: (SavedKeyBinding) -> Unit) {
		val screen = MC.screen as? UiScreen ?: return
		val waiting = capture?.takeIf { screen.grab === it && it.x == x && it.y == y }
		val bound = keys.filter { it.isBound }
		val label = when {
			waiting != null -> tr("firmament.commands.press", "Press a key").string
			bound.isEmpty() -> tr("firmament.commands.pick", "Pick a key").string
			else -> bound.joinToString(" > ") { it.shown }
		}
		ui.button(label, x, y, 78, kind = if (waiting != null) Kind.MAIN else Kind.NORMAL) {
			Capture(x, y, picked).also {
				capture = it
				screen.grab = it
			}
		}
	}

	private fun warning(ui: Ui, other: String, x: Int, y: Int, width: Int): Int =
		ui.wrapped(tr("firmament.commands.also-used", "Also used by: $other").string, x + 2, y + 1, width, Theme.BAD) + 2

	/**
	 * What else listens to this key, so that a key does not quietly stop doing its old job. [own] is the name of what the
	 * key belongs to, which is among them.
	 */
	private fun usedBy(key: SavedKeyBinding, own: String): String? {
		val others = KeyUses.others(OwnKey(id, title, null, true, key, { key }, {})) - own
		return if (others.isEmpty()) null else SettingRows.andMore(others)
	}

	override fun search(words: String): List<SearchHit> {
		val wanted = words.lowercase().removePrefix("/")
		// Without a world there is nobody to send them to.
		val all = if (MC.player == null) listOf() else data.comboActions.map { it.action as CommandAction } +
			data.wheels.flatMap { it.options }.filterIsInstance<CommandAction>()
		val hits = all.filter { it.sent.isNotBlank() && ("/${it.sent} ${it.name}").lowercase().contains(wanted) }
			.distinctBy { it.sent }
			.map { action ->
				val run = {
					MC.screen = null
					action.execute()
				}
				SearchHit(title, 50, 19, { ui, x, y, width ->
					val label = tr("firmament.commands.run", "Run").string
					ui.fill(x, y, width, 18, Theme.ROW)
					ui.text("/${action.sent}", x + 6, y + 5, Theme.TEXT, width - 60)
					ui.button(label, x + width - ui.width(label) - 14, y + 2) { run() }
				}, run)
			}
		if (wanted.length < 3 || listOf(title, "keys", "wheel", "shortcuts").none { it.lowercase().contains(wanted) }) return hits
		return hits + SearchHit(title, 80, 19, { ui, x, y, width ->
			val label = tr("firmament.commands.open", "Open").string
			ui.fill(x, y, width, 18, Theme.ROW)
			ui.text(tr("firmament.commands.page", "Keys that type a command, and the wheel").string, x + 6, y + 5, Theme.TEXT, width - 60)
			ui.button(label, x + width - ui.width(label) - 14, y + 2) { show() }
		}, ::show)
	}

	private fun show() {
		(MC.screen as? WindowScreen)?.show(id)
	}

	/** Waits for the next key. A modifier alone counts once it is let go. */
	private class Capture(val x: Int, val y: Int, private val picked: (SavedKeyBinding) -> Unit) : UiScreen.Grab {
		private var modifier: GenericInputButton? = null

		override fun pressed(event: KeyEvent): Boolean {
			if (event.isEscape) {
				picked(SavedKeyBinding.unbound())
				return true
			}
			val button = GenericInputButton.of(event)
			if (button.isModifier()) {
				modifier = button
				return false
			}
			picked(SavedKeyBinding(button, InputModifiers.of(event)))
			return true
		}

		override fun released(event: KeyEvent): Boolean {
			val button = GenericInputButton.of(event)
			if (button != modifier) return false
			picked(SavedKeyBinding.withoutMods(button))
			return true
		}

		/** Left and right mouse are never taken: they cancel. */
		override fun clicked(event: MouseButtonEvent): Boolean {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT && event.button() != InputConstants.MOUSE_BUTTON_RIGHT)
				picked(SavedKeyBinding.withoutMods(GenericInputButton.mouse(event.button())))
			return true
		}
	}
}
