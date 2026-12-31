package moe.nea.firmament.gui.window

import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.gui.config.MovableHud
import moe.nea.firmament.keybindings.OwnKey
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

/** All settings in one list, with the names of its parts on top to jump there. */
object SettingsPage : Page {
	override val id = "settings"
	override val title get() = tr("firmament.settings.title", "Settings").string
	override val icon = "settings"

	/** The part that also has the key which is no option of ours. */
	private const val KEYS = "places"
	private const val INDENT = 10

	/** The rows whose rare settings are shown. */
	private val opened = HashSet<String>()

	/** The row whose rare settings were just asked for. They have to be in sight. */
	private var justOpened: String? = null

	/** Where each part starts in the list. */
	private var starts = listOf<Int>()

	/** The part that was jumped to, and how far the list is scrolled for it. */
	private var jumped: Pair<Int, Int>? = null

	/** The part to show as soon as the page is drawn. */
	private var wanted: String? = null

	/** Shows the part with this id from the [Catalogue]. */
	fun goTo(section: String) {
		wanted = section
	}

	override fun hint() = tr("firmament.settings.hint", "Click a row to switch it. Type to search.").string

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		val scroll = ui.screen.scroll(id)
		val top = y + jumps(ui, scroll, x, y, width) + 4
		ui.scroll(id, x, top, width, y + height - top) { inner, start, w ->
			var line = start
			starts = Catalogue.sections.map { section ->
				val from = line - start
				line += inner.heading(section.title, x, line, w)
				for (row in section.rows) {
					val height = block(inner, row, x, line, w)
					if (row.option == justOpened) scroll.reveal(line - start, height)
					line += height
				}
				if (section.id == KEYS) line += put(inner, SettingRows.of(OwnKey.window(), w), x, line)
				line += 6
				from
			}
			justOpened = null
			line - 6 - start
		}
		wanted?.let { wanted -> jump(scroll, Catalogue.sections.indexOfFirst { it.id == wanted }) }
		wanted = null
	}

	private fun jump(scroll: UiScreen.Scroll, section: Int) {
		scroll.glide(starts.getOrElse(section) { 0 })
		jumped = section to scroll.goal
	}

	private fun jumps(ui: Ui, scroll: UiScreen.Scroll, x: Int, y: Int, width: Int): Int {
		if (jumped?.second != scroll.goal) jumped = null
		// The last parts cannot come to the top of the list. There the one that was clicked stays marked.
		val now = jumped?.first ?: starts.indexOfLast { it <= scroll.offset + 20 }
		val sections = Catalogue.sections
		val places = flow(sections.map { Ui.choiceWidth(it.shortTitle) }, width, 2, Ui.CHOICE_HEIGHT + 2)
		sections.zip(places).forEachIndexed { index, (section, place) ->
			val hint = section.title.takeIf { it != section.shortTitle }
			ui.choice(section.shortTitle, index == now, x + place.first, y + place.second, hint) { jump(scroll, index) }
		}
		return places.last().second + Ui.CHOICE_HEIGHT
	}

	private fun put(ui: Ui, row: SettingRow, x: Int, y: Int): Int {
		row.draw(ui, x, y)
		return row.height + 1
	}

	/** A row of the catalogue, with its rare settings below when they are asked for. */
	private fun block(ui: Ui, row: Catalogue.Row, x: Int, y: Int, width: Int): Int {
		val option = ManagedConfig.findOption(row.option) ?: return 0
		val rare = row.more.mapNotNull(ManagedConfig::findOption)
		val more = if (rare.isEmpty()) null else more(row.option)
		var line = y + put(ui, SettingRows.of(option, width, buttons = listOfNotNull(move(row), more)), x, y)
		if (row.option !in opened || rare.isEmpty()) return line - y
		val from = line
		for (extra in rare) line += put(ui, SettingRows.of(extra, width - INDENT), x + INDENT, line)
		ui.fill(x + INDENT - 6, from, 2, line - from - 1, Theme.LINE)
		return line - y
	}

	private fun more(option: String): SideButton {
		if (option in opened) return SideButton(
			tr("firmament.settings.less", "Less").string, tr("firmament.settings.less.hint", "Closes the rare settings.").string,
		) { opened.remove(option) }
		return SideButton(
			tr("firmament.settings.more", "More").string, tr("firmament.settings.more.hint", "Rare settings for this.").string,
		) {
			opened.add(option)
			justOpened = option
		}
	}

	private fun move(row: Catalogue.Row): SideButton? {
		val thing = row.move?.let(MovableHud::find)?.takeIf { it.isEnabled } ?: return null
		return SideButton(
			tr("firmament.settings.move", "Move").string,
			tr("firmament.settings.move.hint", "Put it somewhere else on your screen.").string,
		) { MC.screen = MoveScreen(MC.screen, thing.option.id) }
	}

	override fun search(words: String): List<SearchHit> {
		val typed = Words(words)
		if (typed.text.isEmpty()) return listOf()
		val key = OwnKey.window()
		val window = when {
			typed.startWordIn(key.name) -> 12
			typed.startWordsIn("${key.name} ${key.value} key menu gui") -> 25
			else -> null
		}?.let { rank -> hit(rank) { SettingRows.of(key, it) } }
		return listOfNotNull(window) + find(typed).map { found ->
			val name = Catalogue.fullName(found.row, found.option)
			val buttons = listOfNotNull(if (found.option.id == found.row.option) move(found.row) else null)
			hit(found.rank) { SettingRows.of(found.option, it, name, buttons) }
		}
	}

	private fun hit(rank: Int, row: (width: Int) -> SettingRow) = SearchHit(
		title, rank,
		height = { row(it).height + 1 },
		draw = { ui, x, y, width -> row(width).draw(ui, x, y) },
		main = { row(MIN_WIDTH).control.enter?.invoke() },
	)

	/** A setting that fits to what was typed, the better the lower its [rank]. */
	internal class Found(val rank: Int, val row: Catalogue.Row, val option: ManagedOption<*>)

	/** The rare ones stand by themselves here. */
	internal fun find(typed: Words): List<Found> = Catalogue.sections.flatMap { section ->
		section.rows.flatMap { row ->
			listOf(row.option, *row.more).mapNotNull(ManagedConfig::findOption).mapNotNull { option ->
				rank(typed, section, row, option)?.let { Found(it, row, option) }
			}
		}
	}

	/**
	 * By its name, other words for it, its old name, what it does, then by what it belongs to. What only stands in the
	 * middle of a word comes last.
	 */
	private fun rank(typed: Words, section: Catalogue.Section, row: Catalogue.Row, option: ManagedOption<*>): Int? {
		val name = option.labelText.string
		val key = (option.value as? SavedKeyBinding)?.takeIf { it.isBound }?.toString().orEmpty()
		val known = "$name ${option.searchWords} $key"
		val before = "$known ${OldNames.of(option.id)}"
		val about = "$before ${option.description?.string.orEmpty()} ${SettingRows.otherMod(option).orEmpty()}"
		val around = "$about ${section.title} ${Catalogue.fullName(row, option)}"
		if (!typed.startWordsIn(around)) return 60.takeIf { typed.text.length > 2 && typed.areIn(around) }
		return when {
			Words.plain(name).startsWith(typed.text) -> 10
			typed.startWordIn(name) -> 12
			typed.startWordsIn(name) -> 15
			typed.startWordsIn(known) -> 25
			typed.startWordsIn(before) -> 28
			typed.startWordsIn(about) -> 40
			else -> 50
		}
	}

	private const val MIN_WIDTH = 300
}
