package moe.nea.firmament.gui.window

import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.tr

/** What this is, who made it, what it loads from the internet, and under which licences. */
object AboutPage : Page {
	override val id = "about"
	override val title get() = tr("firmament.about.title", "About").string
	override val icon = "about"

	private val hasSource by lazy { javaClass.getResource("/META-INF/firmament-source.zip") != null }

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		ui.scroll(id, x, y, width, height) { inner, start, w ->
			var line = start + 2
			val name = inner.text(Firmament.NAME, x, line, Theme.GOLD)
			inner.text(Firmament.version.friendlyString, x + name + 6, line, Theme.SOFT, w - name - 6)
			line += 14
			line += inner.wrapped(
				tr(
					"firmament.about.made-from",
					"A changed version of Firmament by Linnea Gräf and contributors, made since December 2026. They have nothing to do with it. GPL 3 or later.",
				).string,
				x, line, w, Theme.TEXT,
			)
			if (hasSource) line += inner.wrapped(
				tr("firmament.about.source", "Its source code lies inside the file of the mod: META-INF/firmament-source.zip").string,
				x, line, w,
			)
			line += 6
			line += inner.heading(tr("firmament.about.internet", "What it loads from the internet").string, x, line, w)
			for ((what, from) in downloads()) line += put(inner, SettingRow(what, from, listOf(), Control(0), listOf(), w), x, line)
			line += inner.wrapped(
				tr("firmament.about.nothing-sent", "It sends nothing about you, and it never touches your login.").string,
				x + 6, line + 2, w - 12,
			) + 2
			line += 6
			line += inner.heading(tr("firmament.about.libraries", "Made with").string, x, line, w)
			for (library in Library.all) line += put(inner, row(library, w), x, line)
			line - start
		}
	}

	private fun put(ui: Ui, row: SettingRow, x: Int, y: Int): Int {
		row.draw(ui, x, y)
		return row.height + 1
	}

	/** All of it: ServersTest fails when the code names another server. */
	private fun downloads(): List<Pair<String, String>> = listOf(
		tr("firmament.about.items", "Items and recipes").string to "github.com",
		tr("firmament.about.bazaar", "Bazaar prices").string to "api.hypixel.net",
		tr("firmament.about.auctions", "Auction prices").string to "api.eliteskyblock.com",
		tr("firmament.about.pictures", "Pictures from links in chat").string to tr(
			"firmament.about.pictures.from", "When you point at one, and only from websites you allow in the settings.",
		).string,
	)

	private fun row(library: Library, width: Int): SettingRow {
		val label = tr("firmament.about.website", "Website").string
		val button = Control(if (library.website == null) 0 else MC.font.width(label) + 12) { ui, x, y, w ->
			ui.button(label, x, y, w, hint = library.website) { library.website?.let(ui.screen::openWebsite) }
		}
		val about = listOf(library.by, library.licence).filter { it.isNotEmpty() }.joinToString(". ")
		return SettingRow(library.name, about, listOf(), button, listOf(), width)
	}

	@Subscribe
	fun onCommands(event: CommandEvent.SubCommand) {
		event.subcommand("licenses") { thenExecute { Window.open(id) } }
	}
}
