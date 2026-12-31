package moe.nea.firmament.features.world

import me.shedaniel.math.Color
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import moe.nea.firmament.util.center
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.events.WorldReadyEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.gui.window.WindowScreen
import moe.nea.firmament.keybindings.WindowKey
import moe.nea.firmament.util.CommonSoundEffects
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.render.RenderInWorldContext
import moe.nea.firmament.util.tr

/** Walking a route, and recording a new one. */
object RouteRunner {
	var active: Route? = null
		private set
	var index = 0
		private set

	/** The route Shift+U adds stops to, until the window is opened. It is saved from its first stop on. */
	var recording: Route? = null
		private set

	/** Ticks to wait before looking for the closest stop, so that a warp has arrived. Negative once it was found. */
	private var seek = -1

	fun start(route: Route) {
		NavigationHelper.targetWaypoint = null
		active = route
		index = 0
		seek = 0
	}

	fun stop() {
		active = null
	}

	fun skip() {
		val route = active ?: return
		index = (index + 1) % route.stops.size.coerceAtLeast(1)
	}

	fun restart() {
		index = 0
		seek = -1
	}

	fun record() {
		NavigationHelper.targetWaypoint = null
		stop()
		val name = PlaceText.freeName("Route", Places.data.routes.map { it.name }, numberFirst = true)
		recording = Route(Places.nextRouteId(), name, Places.island)
	}

	fun addStop(pos: BlockPos) {
		val route = recording ?: return
		val stop = PlaceText.Position(pos.x, pos.y, pos.z)
		if (route.stops.lastOrNull() == stop) return
		Places.changed()
		if (route.stops.isEmpty()) Places.data.routes.add(route)
		route.stops.add(stop)
		CommonSoundEffects.playDing()
		Note.show(tr("firmament.places.route.added", "Stop ${route.stops.size} added").string)
	}

	fun stops(count: Int): String =
		if (count == 1) tr("firmament.places.route.one-stop", "1 stop").string
		else tr("firmament.places.route.stops", "$count stops").string

	fun finishRecording() {
		val route = recording ?: return
		recording = null
		if (route.stops.isEmpty()) return
		Window.say(tr("firmament.places.route.saved", "Saved '${route.name}', ${stops(route.stops.size)}.").string) {
			Places.data.routes.remove(route)
			Places.changed()
		}
	}

	@Subscribe
	fun onScreen(event: ScreenChangeEvent) {
		if (event.new is WindowScreen) finishRecording()
	}

	@Subscribe
	fun onWorld(event: WorldReadyEvent) {
		seek = 40
	}

	/** The route being walked, when it can be walked here. */
	private fun walking(): Route? = active?.takeIf { it.stops.isNotEmpty() && Places.onIsland(it.island) }

	@Subscribe
	fun onTick(event: TickEvent) {
		val route = walking() ?: return
		val player = MC.player ?: return
		if (index >= route.stops.size) index = 0
		if (seek > 0) {
			seek--
			return
		}
		if (seek == 0) {
			seek = -1
			index = PlaceText.closestStop(route.stops, player.x, player.y, player.z)
		}
		index = PlaceText.nextStop(route.stops, index, player.x, player.y, player.z)
	}

	fun topLine(): NavigationHelper.TopLine? {
		recording?.let { route ->
			val text = listOfNotNull(
				tr("firmament.places.route.recording", "New route: ${stops(route.stops.size)}."),
				Places.TConfig.saveKey.named { tr("firmament.places.route.recording.add", "$it adds a stop here.") },
				WindowKey.key.named { tr("firmament.places.route.recording.finish", "$it finishes.") }
					?: tr("firmament.places.route.recording.finish-no-key", "Open the window to finish."),
			).joinToString(" ") { it.string }
			return NavigationHelper.TopLine(text, Places.GREEN)
		}
		val route = active ?: return null
		if (!Places.onIsland(route.island)) {
			val where = PlaceText.islandName(route.island)
			val text = tr("firmament.places.route.elsewhere", "${route.name} is in the $where.")
			return NavigationHelper.TopLine(text.string.replace("the The ", "the "), Places.GREEN)
		}
		val stop = route.stops.getOrNull(index) ?: return null
		val player = MC.player ?: return null
		val to = BlockPos(stop.x, stop.y, stop.z).center()
		val arrow = PlaceText.arrow(to.x - player.x, to.z - player.z, player.yRot)
		val distance = FirmFormatters.formatDistance(player.position().distanceTo(to))
		val text = tr("firmament.places.route.stop", "Stop ${index + 1} of ${route.stops.size}, $distance")
		return NavigationHelper.TopLine(text.string, Places.GREEN, arrow)
	}

	@Subscribe
	fun onRender(event: WorldRenderLastEvent) {
		recording?.let { route ->
			if (!Places.onIsland(route.island)) return
			RenderInWorldContext.renderInWorld(event) {
				route.stops.forEachIndexed { at, stop -> numbered(stop, at, Color.ofRGBA(0, 200, 40, 150)) }
			}
			return
		}
		val route = walking() ?: return
		if (index >= route.stops.size) return
		val colors = listOf(
			Color.ofRGBA(0, 200, 40, 180),
			Color.ofRGBA(180, 200, 40, 150),
			Color.ofRGBA(180, 80, 20, 140),
		)
		RenderInWorldContext.renderInWorld(event) {
			val next = route.stops[index]
			tracer(BlockPos(next.x, next.y, next.z).center(), color = colors[0].color, lineWidth = 3f)
			for (ahead in minOf(colors.size, route.stops.size) - 1 downTo 0) {
				val at = (index + ahead) % route.stops.size
				numbered(route.stops[at], at, colors[ahead])
			}
		}
	}

	private fun RenderInWorldContext.numbered(stop: PlaceText.Position, at: Int, color: Color) {
		val pos = BlockPos(stop.x, stop.y, stop.z)
		block(pos, color.color)
		withFacingThePlayer(pos.center()) {
			text(Component.literal((at + 1).toString()))
		}
	}
}
