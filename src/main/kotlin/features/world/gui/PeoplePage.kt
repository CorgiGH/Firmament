package moe.nea.firmament.features.world.gui

import moe.nea.firmament.features.world.NPCWaypoints
import moe.nea.firmament.features.world.NavigableWaypoint
import moe.nea.firmament.features.world.PlaceText
import moe.nea.firmament.features.world.Places
import moe.nea.firmament.gui.window.Page
import moe.nea.firmament.gui.window.SearchHit
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.tr

/** Everybody in SkyBlock who has a place to stand. */
object PeoplePage : Page {
	override val id = "people"
	override val title get() = tr("firmament.people.title", "People").string
	override val icon = "people"
	override val needsSkyBlock = true

	override fun hint(): String = tr("firmament.people.hint", "Click somebody to be shown the way. Type to search.").string

	/** Some people of the Hub stand in the Rift once more. Of two with the same name that one is rarely meant. */
	private val byName = compareBy<NavigableWaypoint> { it.name }.thenBy { it.island == SkyBlockIsland.RIFT }

	/** This island first and closest on top, then the others from A to Z. */
	private fun sorted(): List<NavigableWaypoint> {
		val (here, away) = NPCWaypoints.allNpcWaypoints.partition { Places.onIsland(it.island.locrawMode) }
		return here.sortedBy { Places.distance(it.position) ?: 0.0 } + away.sortedWith(byName)
	}

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		val people = sorted()
		if (people.isEmpty()) {
			ui.wrapped(tr("firmament.people.loading", "The people come with the item list. ${RepoManager.itemData.firstTime}").string, x, y, width)
			return
		}
		ui.scroll("people", x, y, width, height) { inner, start, w ->
			var line = start
			for (person in people) {
				// Only what can be seen is drawn, there are some hundreds of them.
				if (line + ROW * 2 >= y && line <= y + height) row(inner, person, x, line, w)
				line += ROW + 1
			}
			line - start
		}
	}

	private fun row(ui: Ui, person: NavigableWaypoint, x: Int, y: Int, width: Int) {
		val island = person.island.locrawMode
		val distance = if (Places.onIsland(island)) Places.distance(person.position) else null
		val button = PlacesPage.goButton(person)
		val where = PlaceText.islandName(island)
		val detail = if (distance == null) where else where + "   " + FirmFormatters.formatDistance(distance)
		val buttonWidth = button.width + 3
		val pointed = ui.area(person.name, x, y, width, ROW, button.hint, click = button.click)
		ui.fill(x, y, width, ROW, if (pointed) Theme.ROW_POINTED else Theme.ROW)
		val detailX = x + width - buttonWidth - 6 - ui.width(detail)
		ui.text(person.name, x + 6, y + 5, Theme.TEXT, detailX - x - 12)
		ui.text(detail, detailX, y + 5, Theme.SOFT)
		ui.button(button.label, x + width - buttonWidth, y + 2, button.width, hint = button.hint, click = button.click)
	}

	internal fun find(words: String): List<NavigableWaypoint> {
		if (words.length < 2 || PlaceText.typedPosition(words) != null) return emptyList()
		val wanted = words.lowercase().split(' ').filter { it.isNotEmpty() }
		return NPCWaypoints.allNpcWaypoints
			.filter { person -> wanted.all { it in person.name.lowercase() } }
			.sortedWith(compareBy<NavigableWaypoint> { !it.name.startsWith(words, true) }
				            .thenBy { !Places.onIsland(it.island.locrawMode) }
				            .then(byName))
			.take(30)
	}

	override fun search(words: String): List<SearchHit> = find(words).map { person ->
		SearchHit(title, if (person.name.startsWith(words, true)) 9 else 30, ROW + 1, { ui, x, y, width ->
			row(ui, person, x, y, width)
		}) { PlacesPage.go(person) }
	}
}
