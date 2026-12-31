package moe.nea.firmament.features.world.gui

import net.minecraft.core.BlockPos
import moe.nea.firmament.features.world.PlaceText
import moe.nea.firmament.features.world.Places
import moe.nea.firmament.features.world.Route
import moe.nea.firmament.features.world.RouteRunner
import moe.nea.firmament.features.world.asPositionView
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

	private var editing: Int? = null

	override fun hint(): String = tr("firmament.routes.hint", "A route leads you from stop to stop.").string

	override fun closed() {
		editing = null
	}

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		val new = tr("firmament.routes.new", "New route").string
		val newWidth = ui.width(new) + 12
		ui.button(new, x, y, newWidth, kind = Kind.MAIN, hint = tr("firmament.routes.new.hint", "Walk it and press ${Places.TConfig.saveKey} at every stop.").string) {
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
				line += inner.wrapped(
					tr("firmament.routes.empty", "No routes yet. Press New route and set the stops with ${Places.TConfig.saveKey}, or paste one.").string,
					x, line + 6, w,
				) + 6
			}
			// This island first
			for (route in routes.sortedBy { !Places.onIsland(it.island) }) {
				line += row(inner, route, x, line, w)
				if (editing == route.id) line += stops(inner, route, x, line, w)
			}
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

	private fun row(ui: Ui, route: Route, x: Int, y: Int, width: Int): Int {
		if (editing == route.id) {
			val done = tr("firmament.places.done", "Done").string
			val doneWidth = ui.width(done) + 12
			ui.fill(x, y, width, 22, Theme.ROW_POINTED)
			ui.field("route-name-${route.id}", route.name, x + 4, y + 4, width - doneWidth - 12, max = 40) {
				if (PlaceText.cleanName(it).isNotEmpty()) route.name = PlaceText.cleanName(it)
				Places.DConfig.markDirty()
			}
			ui.button(done, x + width - doneWidth - 4, y + 4, doneWidth) { editing = null }
			return 23
		}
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
		val detail = tr("firmament.routes.detail", "${route.stops.size} stops").string +
			if (route.island.isEmpty()) "" else "   $where"
		return ui.listRow(
			route.name, x, y, width, route.name, detail,
			listOf(
				start,
				RowButton(tr("firmament.routes.copy", "Copy").string, tr("firmament.routes.copy.hint", "To give it to a friend.").string) {
					val stops = route.stops.map { PlaceText.PastedStop(it.x, it.y, it.z, island = route.island) }
					PlacesPage.copy(PlaceText.share(PlaceText.Shared(stops, route.name)), stops.size)
				},
				RowButton(tr("firmament.places.edit", "Edit").string) {
					Places.changed()
					editing = route.id
				},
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

	private fun stops(ui: Ui, route: Route, x: Int, y: Int, width: Int): Int {
		var line = y
		fun move(from: Int, to: Int) {
			if (to !in route.stops.indices) return
			route.stops.add(to, route.stops.removeAt(from))
			Places.DConfig.markDirty()
		}
		route.stops.forEachIndexed { at, stop ->
			line += ui.listRow(
				"${route.name} stop ${at + 1}", x + 10, line, width - 10,
				"${at + 1}", "${stop.x} ${stop.y} ${stop.z}",
				listOf(
					RowButton("↑", tr("firmament.routes.up", "Earlier").string, enabled = at > 0) { move(at, at - 1) },
					RowButton("↓", tr("firmament.routes.down", "Later").string, enabled = at < route.stops.lastIndex) { move(at, at + 1) },
					PlacesPage.deleteButton {
						Places.changed()
						route.stops.removeAt(at)
						Window.say(tr("firmament.routes.stop-deleted", "Deleted stop ${at + 1}").string) {
							route.stops.add(at.coerceAtMost(route.stops.size), stop)
							Places.changed()
						}
					},
				),
			)
		}
		return line - y
	}

	override fun search(words: String): List<SearchHit> {
		if (PlaceText.typedPosition(words) != null) return emptyList()
		return Places.data.routes.filter { it.name.contains(words, ignoreCase = true) }.map { route ->
			SearchHit(title, 20, ROW + 1, { ui, x, y, width -> row(ui, route, x, y, width) }) { start(route) }
		}
	}
}
