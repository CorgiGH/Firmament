package moe.nea.firmament.gui.window

import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.gui.config.BooleanHandler
import moe.nea.firmament.gui.config.ChoiceHandler
import moe.nea.firmament.gui.config.ClickHandler
import moe.nea.firmament.gui.config.DurationHandler
import moe.nea.firmament.gui.config.IntegerHandler
import moe.nea.firmament.gui.config.KeyBindingHandler
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.gui.config.StringHandler
import moe.nea.firmament.keybindings.KeyUses
import moe.nea.firmament.keybindings.OwnKey
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.tr

/** Makes a row out of every kind of setting. Each change can be taken back in the bottom line of the window. */
internal object SettingRows {
	private const val KEY_WIDTH = 92
	private const val SLIDER_WIDTH = 80

	/** What a slider stood at before it was pulled. */
	private var pulledFrom: Any? = null

	/** @param name differs from the name of the setting where the row it belongs to is not in sight */
	@Suppress("UNCHECKED_CAST")
	fun of(
		option: ManagedOption<*>, width: Int,
		name: String = option.labelText.string,
		buttons: List<SideButton> = listOf(),
	): SettingRow {
		if (option.handler == KeyBindingHandler) return of(OwnKey.of(option, name), width, buttons, otherMod(option))
		val any = option as ManagedOption<Any>
		val control = when (val handler = option.handler) {
			BooleanHandler -> switch(option as ManagedOption<Boolean>, name)
			is ChoiceHandler<*> -> choices(any, name, handler.named(option), width)
			is DurationHandler -> slider(
				option as ManagedOption<Duration>, name, ((handler.max - handler.min) / 5.seconds).roundToInt(),
				{ handler.min + 5.seconds * it }, { (it - handler.min) / 5.seconds },
			)
			is IntegerHandler -> slider(
				option as ManagedOption<Int>, name, handler.max - handler.min,
				{ handler.min + it }, { (it - handler.min).toDouble() },
			)
			StringHandler -> text(option as ManagedOption<String>, name)
			is ClickHandler -> button(option.buttonText.string, handler)
			else -> Control(0)
		}
		// A switch and a choice show at once how to get back.
		val reset = when (option.handler) {
			is DurationHandler, is IntegerHandler, StringHandler -> reset(shown(option, any.default())) { change(any, name, any.default()) }
			else -> null
		}
		val note = otherMod(option)?.let { it to Theme.NOTE }
		return SettingRow(
			name, option.description?.string, listOfNotNull(note), control,
			buttons + listOfNotNull(reset.takeIf { option.isChosen }), width,
		)
	}

	/** A key, with what else listens to it. */
	fun of(key: OwnKey, width: Int, buttons: List<SideButton> = listOf(), note: String? = null): SettingRow {
		val now = key.value
		val others = KeyUses.others(key)
		// A key that somebody else had first starts empty.
		val taken = if (now.isBound || !key.start.isBound) listOf() else KeyUses.others(key, key.start)
		val notes = listOfNotNull(
			note?.let { it to Theme.NOTE },
			if (others.isEmpty()) null
			else tr("firmament.key.also-used", "Also used by: ${andMore(others)}").string to Theme.BAD,
			if (taken.isEmpty()) null
			else tr("firmament.key.taken", "${key.start} is already used by: ${andMore(taken)}").string to Theme.NOTE,
		)
		val pick = { (MC.screen as? UiScreen)?.grab = KeyCapture(key.id) { change(key, it) } }
		val control = Control(KEY_WIDTH, main = pick) { ui, x, y, w ->
			ui.keyButton(key.id, now, x, y, w) { change(key, it) }
		}
		val reset = if (now == key.start) null else reset(shown(key.start)) { change(key, key.start) }
		return SettingRow(key.name, key.about, notes, control, buttons + listOfNotNull(reset), width)
	}

	private fun andMore(names: List<String>): String =
		if (names.size == 1) names.first()
		else tr("firmament.key.and-more", "${names.first()} and ${names.size - 1} more").string

	private fun change(key: OwnKey, value: SavedKeyBinding) {
		val before = key.value
		key.value = value
		if (key.value != before) say(key.name, shown(key.value)) { key.value = before }
	}

	private fun <T : Any> change(option: ManagedOption<T>, name: String, value: T) {
		val before = option.value
		if (value == before) return
		option.value = value
		say(name, shown(option, value)) { option.value = before }
	}

	private fun say(name: String, value: String, undo: () -> Unit) = Window.say("$name: $value", undo)

	private fun shown(key: SavedKeyBinding): String =
		if (key.isBound) key.toString() else tr("firmament.key.none", "No key").string.lowercase()

	private fun shown(option: ManagedOption<*>, value: Any): String {
		val handler = option.handler
		return when {
			handler is ChoiceHandler<*> -> handler.named(option).first { it.first == value }.second
			value == true -> tr("firmament.setting.on", "on").string
			value == false -> tr("firmament.setting.off", "off").string
			value is Duration -> tr("firmament.setting.seconds", "${value.inWholeSeconds} s").string
			value == "" -> tr("firmament.setting.empty", "empty").string
			else -> value.toString()
		}
	}

	/** Says why a setting is off, or why there may be two of the same. */
	fun otherMod(option: ManagedOption<*>): String? {
		val mod = OtherMods.sameAs(option.id) ?: return null
		return when (option.value) {
			false -> tr("firmament.setting.other-off", "$mod does this too, so it starts off.")
			true -> tr("firmament.setting.other-on", "$mod does this too, so you may see it twice.")
			else -> tr("firmament.setting.other", "$mod does this too.")
		}.string
	}

	private fun switch(option: ManagedOption<Boolean>, name: String): Control {
		val turn = { change(option, name, !option.value) }
		return Control(Ui.SWITCH_WIDTH, Ui.SWITCH_HEIGHT, main = turn) { ui, x, y, _ -> ui.switch(option.value, x, y, name, click = turn) }
	}

	private fun choices(option: ManagedOption<Any>, name: String, all: List<Pair<Any, String>>, width: Int): Control {
		val widths = all.map { Ui.choiceWidth(it.second) }
		val total = widths.sum() + 2 * (all.size - 1)
		val isBelow = total > width / 2
		val places = flow(widths, if (isBelow) width - 12 else total, 2, Ui.CHOICE_HEIGHT + 2)
		val next = { change(option, name, all[(all.indexOfFirst { it.first == option.value } + 1) % all.size].first) }
		return Control(total, places.last().second + Ui.CHOICE_HEIGHT, isBelow, enter = next) { ui, x, y, _ ->
			all.zip(places).forEach { (choice, place) ->
				val (value, label) = choice
				ui.choice(label, value == option.value, x + place.first, y + place.second) { change(option, name, value) }
			}
		}
	}

	/** @param at what the slider means at each of its [steps], and [stepOf] the way back */
	private fun <T : Any> slider(
		option: ManagedOption<T>, name: String, steps: Int, at: (step: Int) -> T, stepOf: (T) -> Double,
	): Control {
		val next = { change(option, name, at((stepOf(option.value).roundToInt() + 1) % (steps + 1))) }
		return Control(SLIDER_WIDTH + 34, enter = next) { ui, x, y, _ ->
			ui.slider(name, stepOf(option.value) / steps, x, y, SLIDER_WIDTH) { part, done ->
				@Suppress("UNCHECKED_CAST")
				val old = (pulledFrom ?: option.value) as T
				val value = at((part * steps).roundToInt())
				if (value != option.value) option.value = value
				pulledFrom = old.takeUnless { done }
				if (done && old != value) say(name, shown(option, value)) { option.value = old }
			}
			ui.text(shown(option, option.value), x + SLIDER_WIDTH + 6, y + 3)
		}
	}

	private fun text(option: ManagedOption<String>, name: String) =
		Control(0, isBelow = true, main = { (MC.screen as? UiScreen)?.edit(option.id) }) { ui, x, y, width ->
			ui.field(
				option.id, option.value, x, y, width,
				hint = option.hint?.string.orEmpty(), max = 1000, done = { change(option, name, it.trim()) },
			)
		}

	private fun button(label: String, handler: ClickHandler) =
		Control(MC.font.width(label) + 12, enter = handler.runnable) { ui, x, y, width ->
			ui.button(label, x, y, width, click = handler.runnable)
		}

	private fun reset(start: String, click: () -> Unit) = SideButton(
		tr("firmament.setting.reset", "Reset").string,
		tr("firmament.setting.back-to", "Back to: $start").string,
		click,
	)
}
