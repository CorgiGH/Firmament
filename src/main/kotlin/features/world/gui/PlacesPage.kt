package moe.nea.firmament.features.world.gui

import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import moe.nea.firmament.features.world.NavigableWaypoint
import moe.nea.firmament.features.world.NavigationHelper
import moe.nea.firmament.features.world.Place
import moe.nea.firmament.features.world.PlaceText
import moe.nea.firmament.features.world.Places
import moe.nea.firmament.features.world.Route
import moe.nea.firmament.features.world.Sharing
import moe.nea.firmament.features.world.TemporaryWaypoints
import moe.nea.firmament.features.world.Waypoints
import moe.nea.firmament.features.world.asPositionView
import moe.nea.firmament.gui.window.Kind
import moe.nea.firmament.gui.window.Page
import moe.nea.firmament.gui.window.SearchHit
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.gui.window.WindowScreen
import moe.nea.firmament.util.ClipboardUtils
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.WarpUtil
import moe.nea.firmament.util.tr

object PlacesPage : Page {
	override val id = "places"
	override val title get() = tr("firmament.places.title", "Places").string
	override val icon = "places"
	override val needsSkyBlock = true

	private var editing: Int? = null
	private var focusName = false
	private var pasted: PlaceText.Pasted? = null

	override fun hint(): String = tr(
		"firmament.places.hint",
		"${Places.TConfig.saveKey} saves the spot you stand on. ${Places.TConfig.sendKey} sends it.",
	).string

	/** Opens the row of [place] for typing, with the cursor in its name. */
	fun edit(place: Place) {
		Places.changed()
		editing = place.id
		focusName = true
	}

	override fun closed() {
		editing = null
		pasted = null
	}

	/** Reads what was copied and asks what to do with it. */
	fun paste(relative: Boolean = false) {
		val found = PlaceText.paste(ClipboardUtils.getTextContents())
		if (found == null) {
			Window.say(tr("firmament.places.paste.nothing", "There are no coordinates in what you copied.").string)
		}
		pasted = found?.let { if (relative) it.copy(relative = true) else it }
	}

	fun copy(text: String, stops: Int) {
		ClipboardUtils.setTextContent(text)
		val said = tr(
			"firmament.places.copied",
			"Copied $stops stops. Paste it to your friend in Discord. Your friend presses U, then Paste.",
		).string
		Window.say(said)
		if (MC.screen == null) MC.sendChat(Component.literal(said))
	}

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		val top = header(ui, x, y, width)
		ui.scroll("places", x, top, width, y + height - top) { inner, start, w -> list(inner, x, start, w) }
	}

	/** Everything above the list. Returns where the list starts. */
	private fun header(ui: Ui, x: Int, y: Int, width: Int): Int {
		var line = y
		val player = MC.player ?: return line
		val pos = player.blockPosition()
		val island = if (Places.island.isEmpty()) "" else ", " + PlaceText.islandName(Places.island)
		ui.text(tr("firmament.places.at", "You are at ${pos.x} ${pos.y} ${pos.z}$island").string, x, line, Theme.SOFT, width)
		line += 13
		val found = pasted
		if (found != null) {
			line = pastePrompt(ui, found, x, line, width)
		} else {
			val save = tr("firmament.places.save", "Save this spot").string
			val send = tr("firmament.places.send-mine", "Send my spot").string
			val saveWidth = ui.width(save) + 12
			ui.button(save, x, line, saveWidth, kind = Kind.MAIN) { Waypoints.saveHere() }
			ui.button(send, x + saveWidth + 4, line) { Sharing.here()?.let(Sharing::send) }
			val paste = tr("firmament.places.paste", "Paste").string
			val pasteX = x + width - ui.width(paste) - 12
			ui.button(paste, pasteX, line, hint = tr("firmament.places.paste.hint", "Adds what you copied: spots or a route.").string) { paste() }
			val all = tr("firmament.places.copy-all", "Copy all").string
			if (Places.data.places.isNotEmpty()) {
				ui.button(all, pasteX - ui.width(all) - 16, line, hint = tr("firmament.places.copy-all.hint", "Copies all your places, to give them to a friend.").string) {
					val stops = Places.data.places.map { PlaceText.PastedStop(it.x, it.y, it.z, it.name, it.island, it.color) }
					copy(PlaceText.share(PlaceText.Shared(stops)), stops.size)
				}
			}
			line += 18
		}
		NavigationHelper.targetWaypoint?.let { line = targetLine(ui, it, x, line, width) }
		return line
	}

	private fun targetLine(ui: Ui, target: NavigableWaypoint, x: Int, y: Int, width: Int): Int {
		val stop = tr("firmament.places.stop", "Stop").string
		var right = x + width - ui.width(stop) - 12
		ui.button(stop, right, y, hint = tr("firmament.places.stop.hint", "Takes the beam and the line away.").string) {
			NavigationHelper.targetWaypoint = null
		}
		val elsewhere = !Places.onIsland(target.island.locrawMode)
		if (elsewhere && WarpUtil.canWarp(target.island, target.position.asPositionView())) {
			val warp = tr("firmament.places.warp", "Warp").string
			right -= ui.width(warp) + 16
			ui.button(warp, right, y) {
				MC.screen = null
				NavigationHelper.tryWarpNear()
			}
		}
		ui.text(tr("firmament.places.leading", "Showing the way to ${target.name}").string, x, y + 3, Theme.TEXT, right - x - 6)
		return y + 18
	}

	private fun pastePrompt(ui: Ui, found: PlaceText.Pasted, x: Int, y: Int, width: Int): Int {
		val count = found.stops.size
		val first = found.stops.first()
		val what = if (count == 1) tr("firmament.places.paste.one", "Found 1 spot: ${first.x} ${first.y} ${first.z}").string
		else tr("firmament.places.paste.many", "Found $count stops.").string
		ui.text(what, x, y + 3, Theme.TEXT, width)
		var left = x
		var line = y + 15
		fun choice(label: String, kind: Kind, click: () -> Unit) {
			val w = ui.width(label) + 12
			ui.button(label, left, line, w, kind = kind, click = click)
			left += w + 4
		}
		if (count > 1) {
			choice(tr("firmament.places.paste.route", "Add as route").string, if (found.isRoute) Kind.MAIN else Kind.NORMAL) {
				addAsRoute(found)
			}
		}
		val places = if (count == 1) tr("firmament.places.paste.add", "Add").string
		else tr("firmament.places.paste.places", "Add as places").string
		choice(places, if (found.isRoute && count > 1) Kind.NORMAL else Kind.MAIN) { addAsPlaces(found) }
		choice(tr("firmament.places.cancel", "Cancel").string, Kind.NORMAL) { pasted = null }
		line += 18
		return line
	}

	/** Where the pasted stops lie, counted from the player for a list that says so. */
	private fun positions(found: PlaceText.Pasted): List<PlaceText.PastedStop> {
		val origin = MC.player?.blockPosition()?.takeIf { found.relative } ?: return found.stops
		return found.stops.map { it.copy(x = it.x + origin.x, y = it.y + origin.y, z = it.z + origin.z) }
	}

	private fun addAsPlaces(found: PlaceText.Pasted) {
		Places.changed()
		val added = positions(found).map { stop ->
			val island = stop.island ?: Places.island
			val taken = Places.data.places.filter { it.island == island }.map { it.name }
			val name = if (stop.name != null) PlaceText.freeName(stop.name, taken)
			else PlaceText.freeName("Spot", taken, numberFirst = true)
			Place(Places.nextId(), name, stop.color ?: Places.GREEN, island, stop.x, stop.y, stop.z)
				.also { Places.data.places.add(it) }
		}
		pasted = null
		Window.say(tr("firmament.places.paste.added", "Added ${added.size} places.").string) {
			Places.data.places.removeAll(added.toSet())
			Places.changed()
		}
	}

	private fun addAsRoute(found: PlaceText.Pasted) {
		val stops = positions(found)
		val name = found.route ?: PlaceText.freeName("Route", Places.data.routes.map { it.name }, numberFirst = true)
		val route = Route(
			Places.nextRouteId(), name, stops.first().island ?: Places.island,
			stops.map { PlaceText.Position(it.x, it.y, it.z) }.toMutableList(),
		)
		Places.data.routes.add(route)
		Places.changed()
		pasted = null
		(MC.screen as? WindowScreen)?.show("routes")
		Window.say(tr("firmament.places.paste.added-route", "Added '$name', ${stops.size} stops.").string) {
			Places.data.routes.remove(route)
			Places.changed()
		}
	}

	private fun list(ui: Ui, x: Int, y: Int, width: Int): Int {
		var line = y
		val all = Places.data.places
		val here = all.filter { Places.isHere(it.island, it.lobby) }.sortedBy { Places.distance(it.pos) ?: 0.0 }
		val old = all.filter(Places::isOldLobby)
		val elsewhere = all.filter { it !in here && it !in old }
			.sortedWith(compareBy<Place> { PlaceText.islandName(it.island) }.thenBy { it.name })
		val spots = TemporaryWaypoints.spots.toList()
		if (all.isEmpty() && spots.isEmpty()) {
			return ui.wrapped(
				tr("firmament.places.empty", "Nothing saved yet. Stand on a good spot and press ${Places.TConfig.saveKey}.").string,
				x, line + 6, width,
			) + 6
		}
		if (here.isNotEmpty()) {
			val where = if (Places.island.isEmpty()) "" else ": " + PlaceText.islandName(Places.island)
			line += ui.heading(tr("firmament.places.here", "Here$where").string, x, line, width)
			here.forEach { line += placeRow(ui, it, x, line, width) }
		}
		if (spots.isNotEmpty()) {
			line += ui.heading(tr("firmament.places.from-friends", "From friends").string, x, line, width)
			spots.forEach { line += friendRow(ui, it, x, line, width) }
		}
		if (elsewhere.isNotEmpty()) {
			line += ui.heading(tr("firmament.places.elsewhere", "Other islands").string, x, line, width)
			elsewhere.forEach { line += placeRow(ui, it, x, line, width) }
		}
		if (old.isNotEmpty()) {
			line += ui.heading(tr("firmament.places.old-lobby", "Old lobby").string, x, line, width)
			old.forEach { line += placeRow(ui, it, x, line, width) }
		}
		return line - y
	}

	private fun numbers(x: Int, y: Int, z: Int) = "$x $y $z"

	/** Numbers and, where it can be measured, the distance. Otherwise the island. */
	private fun detail(x: Int, y: Int, z: Int, island: String, lobby: String?): String {
		val distance = if (Places.isHere(island, lobby)) Places.distance(BlockPos(x, y, z)) else null
		return when {
			distance != null -> numbers(x, y, z) + "   " + FirmFormatters.formatDistance(distance)
			Places.onIsland(island) -> numbers(x, y, z)
			else -> PlaceText.islandName(island)
		}
	}

	/** Go when the spot can be seen here, Warp when a warp leads to its island. */
	fun goButton(target: NavigableWaypoint): RowButton {
		val island = target.island.locrawMode
		val warp = !Places.onIsland(island) && WarpUtil.canWarp(target.island, target.position.asPositionView())
		val label = if (warp) tr("firmament.places.warp", "Warp").string else tr("firmament.places.go", "Go").string
		val hint = when {
			warp -> tr("firmament.places.warp.hint", "Warps you there, then shows the way.").string
			Places.onIsland(island) -> tr("firmament.places.go.hint", "Shows the way with a beam.").string
			else -> tr("firmament.places.go.no-warp", "No warp goes there. The beam shows up once you are on that island.").string
		}
		return RowButton(label, hint) { go(target) }
	}

	fun go(target: NavigableWaypoint) {
		NavigationHelper.targetWaypoint = target
		MC.screen = null
		if (!Places.onIsland(target.island.locrawMode) && WarpUtil.canWarp(target.island, target.position.asPositionView()))
			NavigationHelper.tryWarpNear()
	}

	private fun waypoint(place: Place) =
		NavigableWaypoint.Spot(place.name, place.pos, Places.skyBlockIsland(place.island.ifEmpty { Places.island }), place.color, place.lobby)

	private fun placeRow(ui: Ui, place: Place, x: Int, y: Int, width: Int): Int {
		if (editing == place.id) return editRow(ui, place, x, y, width)
		val old = Places.isOldLobby(place)
		val buttons = buildList {
			if (!old) {
				add(goButton(waypoint(place)))
				add(RowButton(tr("firmament.places.send", "Send").string, tr("firmament.places.send.hint", "To your party, or to a friend you pick.").string) {
					Sharing.send(Sharing.of(place))
				})
			}
			add(RowButton(tr("firmament.places.edit", "Edit").string) { edit(place) })
			add(deleteButton { delete(place) })
		}
		return ui.listRow(
			place.name, x, y, width, place.name, detail(place.x, place.y, place.z, place.island, place.lobby), buttons,
			color = place.color,
			colorClick = {
				Places.changed()
				place.color = Places.colors[(Places.colors.indexOf(place.color) + 1) % Places.colors.size]
			},
			nameColor = if (old) Theme.OFF else Theme.TEXT,
			hint = tr("firmament.places.row.hint", "Double click to go there.").string.takeUnless { old },
			double = if (old) null else ({ go(waypoint(place)) }),
		)
	}

	fun deleteButton(click: () -> Unit) =
		RowButton("x", tr("firmament.places.delete", "Delete").string, Kind.DANGER, click = click)

	private fun delete(place: Place) {
		val at = Places.data.places.indexOf(place)
		if (at < 0) return
		Places.changed()
		Places.data.places.removeAt(at)
		Window.say(tr("firmament.places.deleted", "Deleted '${place.name}'").string) {
			Places.data.places.add(at.coerceAtMost(Places.data.places.size), place)
			Places.changed()
		}
	}

	private fun editRow(ui: Ui, place: Place, x: Int, y: Int, width: Int): Int {
		val height = 40
		ui.fill(x, y, width, height, Theme.ROW_POINTED)
		val done = tr("firmament.places.done", "Done").string
		val doneWidth = ui.width(done) + 12
		val nameKey = "place-name-${place.id}"
		ui.field(nameKey, place.name, x + 4, y + 4, width - doneWidth - 12, max = 40, done = {
			if (it.isBlank()) place.name = Places.suggestName()
		}) {
			if (PlaceText.cleanName(it).isNotEmpty()) place.name = PlaceText.cleanName(it)
			Places.DConfig.markDirty()
		}
		if (focusName) {
			(MC.screen as? UiScreen)?.edit(nameKey)
			focusName = false
		}
		ui.button(done, x + width - doneWidth - 4, y + 4, doneWidth) { editing = null }
		var left = x + 4
		for (color in Places.colors) {
			ui.area("Color $color of ${place.name}", left, y + 24, 11, 11) {
				place.color = color
				Places.DConfig.markDirty()
			}
			if (color == place.color) ui.outline(left, y + 24, 11, 11, Theme.TEXT)
			ui.fill(left + 2, y + 26, 7, 7, color or (0xFF shl 24))
			left += 12
		}
		left += 4
		for ((axis, value, set) in listOf<Triple<String, Int, (Int) -> Unit>>(
			Triple("x", place.x) { place.x = it },
			Triple("y", place.y) { place.y = it },
			Triple("z", place.z) { place.z = it },
		)) {
			ui.text(axis, left, y + 26, Theme.SOFT)
			ui.field("place-$axis-${place.id}", value.toString(), left + 8, y + 22, 42, max = 7) { typed ->
				typed.toIntOrNull()?.let {
					set(it)
					Places.DConfig.markDirty()
				}
			}
			left += 53
		}
		val label = tr("firmament.places.show-name", "Name").string
		if (left + ui.width(label) + 32 <= x + width) {
			ui.text(label, left + 2, y + 26, Theme.SOFT)
			ui.switch(place.showName, left + ui.width(label) + 6, y + 24, label) {
				place.showName = !place.showName
				Places.DConfig.markDirty()
			}
		}
		return height + 1
	}

	private fun friendRow(ui: Ui, spot: TemporaryWaypoints.FriendSpot, x: Int, y: Int, width: Int): Int {
		val target = spot.waypoint()
		return ui.listRow(
			spot.label, x, y, width, spot.label,
			detail(spot.pos.x, spot.pos.y, spot.pos.z, spot.island, spot.lobby),
			listOf(
				goButton(target),
				RowButton(tr("firmament.places.keep", "Save").string, tr("firmament.places.keep.hint", "Adds it to your places.").string) {
					val place = TemporaryWaypoints.save(spot)
					TemporaryWaypoints.remove(spot)
					Window.say(tr("firmament.places.saved-short", "Saved '${place.name}'").string)
				},
				deleteButton { TemporaryWaypoints.remove(spot) },
			),
			color = Places.YELLOW,
			double = { go(target) },
		)
	}

	override fun search(words: String): List<SearchHit> {
		val group = title
		val typed = PlaceText.typedPosition(words)
		if (typed != null) return listOf(typedHit(typed))
		val wanted = words.lowercase().split(' ').filter { it.isNotEmpty() }
		fun matches(text: String) = wanted.all { it in text.lowercase() }
		val places = Places.data.places.filter { matches(it.name + " " + PlaceText.islandName(it.island)) }
			.map { place ->
				val old = Places.isOldLobby(place)
				SearchHit(group, if (place.name.startsWith(words, true)) 10 else 11, ROW + 1, { ui, x, y, width ->
					placeRow(ui, place, x, y, width)
				}) { if (!old) go(waypoint(place)) }
			}
		val friends = TemporaryWaypoints.spots.filter { matches(it.label) }.map { spot ->
			SearchHit(group, 12, ROW + 1, { ui, x, y, width -> friendRow(ui, spot, x, y, width) }) { go(spot.waypoint()) }
		}
		return places + friends
	}

	/** Three numbers typed into the search field. */
	private fun typedHit(typed: PlaceText.Position): SearchHit {
		val pos = BlockPos(typed.x, typed.y, typed.z)
		val name = "${typed.x} ${typed.y} ${typed.z}"
		val target = NavigableWaypoint.Spot(name, pos, Places.skyBlockIsland(Places.island), Places.BLUE)
		return SearchHit(title, 0, ROW + 1, { ui, x, y, width ->
			val away = Places.distance(pos)
				?.let { tr("firmament.places.away", "${FirmFormatters.formatDistance(it)} away").string } ?: ""
			ui.listRow(
				name, x, y, width, name, away,
				listOf(
					goButton(target),
					RowButton(tr("firmament.places.keep", "Save").string) {
						val place = Places.add(Places.suggestName(), Places.GREEN, pos, Places.island, Places.lobby)
						Window.say(tr("firmament.places.saved-short", "Saved '${place.name}'").string)
					},
					RowButton(tr("firmament.places.send", "Send").string) {
						Sharing.send(Sharing.Outgoing("Spot", pos, Places.island, Places.lobby))
					},
				),
			)
		}) { go(target) }
	}
}
