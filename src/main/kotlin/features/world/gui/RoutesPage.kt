package moe.nea.firmament.features.world.gui

import net.minecraft.core.BlockPos
import moe.nea.firmament.features.world.PlaceText
import moe.nea.firmament.features.world.Places
import moe.nea.firmament.features.world.Route
import moe.nea.firmament.features.world.RouteRunner
import moe.nea.firmament.features.world.asPositionView
import moe.nea.firmament.features.world.named
import moe.nea.firmament.gui.window.Kind
import moe.nea.firmament.gui.window.Page
import moe.nea.firmament.gui.window.SearchHit
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.gui.window.WindowScreen
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.WarpUtil
import moe.nea.firmament.util.tr

object RoutesPage : Page {
	override val id = "routes"
	override val title get() = tr("firmament.routes.title", "Routes").string
	override val icon = "routes"
	override val needsSkyBlock = true

	/** The route whose row is open for typing, as it was called before. */
	private var editing: Route? = null

	override fun hint(): String = tr("firmament.routes.hint", "A route leads you from stop to stop.").string

	override fun closed() {
		editing = null
	}

	private fun isEdited(route: Route) = editing?.id == route.id

	/** Opens the row of [route] for typing. */
	internal fun edit(route: Route) {
		Places.changed()
		editing = route.copy()
	}

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		val new = tr("firmament.routes.new", "New route").string
		val saveKey = Places.TConfig.saveKey
		val howTo = saveKey.named { tr("firmament.routes.new.hint", "Walk it and press $it at every stop.") }
			?: tr("firmament.routes.new.no-key", "First pick a key for saving a spot under Keys. It sets the stops.")
		ui.button(new, x, y, enabled = saveKey.isBound, kind = Kind.MAIN, hint = howTo.string) {
			MC.screen = null
			RouteRunner.record()
		}
		val paste = tr("firmament.places.paste", "Paste").string
		ui.button(paste, x + width - ui.width(paste) - 12, y, hint = tr("firmament.places.paste.hint", "Adds what you copied: spots or a route.").string) {
			PlacesPage.paste()
			(MC.screen as? WindowScreen)?.show("places")
		}
		ui.scroll("routes", x, y + 19, width, height - 19) { inner, start, w ->
			var line = start
			val routes = Places.data.routes
			if (routes.isEmpty()) {
				val text = saveKey.named { tr("firmament.routes.empty", "No routes yet. Press New route and set the stops with $it, or paste one.") }
					?: tr("firmament.routes.empty.no-key", "No routes yet. Paste one, or first pick a key for saving a spot under Keys. It sets the stops of a new route.")
				line += inner.wrapped(text.string, x, line + 6, w) + 6
			}
			// This island first
			for (route in routes.sortedBy { !Places.onIsland(it.island) }) line += routeRow(inner, route, x, line, w)
			line - start
		}
	}

	private fun start(route: Route) {
		MC.screen = null
		RouteRunner.start(route)
		val first = route.stops.firstOrNull() ?: return
		val island = Places.skyBlockIsland(route.island)
		val pos = BlockPos(first.x, first.y, first.z).asPositionView()
		if (!Places.onIsland(route.island) && WarpUtil.canWarp(island, pos)) WarpUtil.teleportToNearestWarp(island, pos)
	}

	private fun routeRow(ui: Ui, route: Route, x: Int, y: Int, width: Int): Int {
		if (!isEdited(route)) return row(route).draw(ui, x, y, width)
		val done = tr("firmament.places.done", "Done").string
		val doneWidth = ui.width(done) + 12
		ui.fill(x, y, width, EDIT_ROW, Theme.ROW_POINTED)
		ui.field("route-name-${route.id}", route.name, x + 4, y + 4, width - doneWidth - 12, max = 40, done = {
			route.name = PlaceText.cleanName(it).ifEmpty { route.name }
			Places.DConfig.markDirty()
		})
		ui.button(done, x + width - doneWidth - 4, y + 4, doneWidth) { editing = null }
		stops(ui, route, x, y + EDIT_ROW + 1, width)
		return height(route, width)
	}

	private fun height(route: Route, width: Int): Int =
		if (isEdited(route)) EDIT_ROW + 1 + route.stops.size * (ROW + 1) else row(route).height(width)

	private fun row(route: Route): ListRow {
		val running = RouteRunner.active === route
		val here = Places.onIsland(route.island)
		val where = PlaceText.islandName(route.island)
		val start = if (running) RowButton(tr("firmament.places.stop", "Stop").string) { RouteRunner.stop() }
		else RowButton(
			if (here) tr("firmament.routes.start", "Start").string else tr("firmament.places.warp", "Warp").string,
			if (here) tr("firmament.routes.start.hint", "Begins at the closest stop.").string
			else tr("firmament.places.warp.hint", "Warps you there, then shows the way.").string,
			enabled = route.stops.isNotEmpty(),
		) { start(route) }
		val detail = RouteRunner.stops(route.stops.size) +
			if (route.island.isEmpty()) "" else "   $where"
		return ListRow(
			route.name, route.name, detail,
			listOf(
				start,
				RowButton(tr("firmament.routes.copy", "Copy").string, tr("firmament.routes.copy.hint", "To give it to a friend.").string) {
					val stops = route.stops.map { PlaceText.PastedStop(it.x, it.y, it.z, island = route.island) }
					PlacesPage.copy(PlaceText.share(PlaceText.Shared(stops, route.name)), stops.size)
				},
				RowButton(tr("firmament.places.edit", "Edit").string) { edit(route) },
				PlacesPage.deleteButton { delete(route) },
			),
			nameColor = if (running) Theme.ON else Theme.TEXT,
		)
	}

	private fun delete(route: Route) {
		val at = Places.data.routes.indexOf(route)
		if (at < 0) return
		if (RouteRunner.active === route) RouteRunner.stop()
		Places.changed()
		Places.data.routes.removeAt(at)
		Window.say(tr("firmament.places.deleted", "Deleted '${route.name}'").string) {
			Places.data.routes.add(at.coerceAtMost(Places.data.routes.size), route)
			Places.changed()
		}
	}

	private fun stops(ui: Ui, route: Route, x: Int, y: Int, width: Int) {
		var line = y
		fun move(from: Int, to: Int) {
			if (to !in route.stops.indices) return
			route.stops.add(to, route.stops.removeAt(from))
			Places.DConfig.markDirty()
		}
		route.stops.forEachIndexed { at, stop ->
			line += ListRow(
				"${route.name} stop ${at + 1}", "${at + 1}", "${stop.x} ${stop.y} ${stop.z}",
				listOf(
					RowButton("↑", tr("firmament.routes.up", "Move it up").string, enabled = at > 0) { move(at, at - 1) },
					RowButton("↓", tr("firmament.routes.down", "Move it down").string, enabled = at < route.stops.lastIndex) { move(at, at + 1) },
					PlacesPage.deleteButton {
						Places.changed()
						route.stops.removeAt(at)
						Window.say(tr("firmament.routes.stop-deleted", "Deleted stop ${at + 1}").string) {
							route.stops.add(at.coerceAtMost(route.stops.size), stop)
							Places.changed()
						}
					},
				),
			).draw(ui, x + 10, line, width - 10)
		}
	}

	override fun search(words: String): List<SearchHit> {
		if (PlaceText.typedPosition(words) != null) return emptyList()
		// By its old name too, or an open row would vanish while the player is still at it.
		return Places.data.routes.filter { route ->
			listOfNotNull(route, editing?.takeIf { it.id == route.id }).any { it.name.contains(words, ignoreCase = true) }
		}.map { route ->
			SearchHit(title, 20, { height(route, it) }, { ui, x, y, width -> routeRow(ui, route, x, y, width) }) { start(route) }
		}
	}

	private const val EDIT_ROW = 22
}
