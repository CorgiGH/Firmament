package moe.nea.firmament.features.world

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.brigadier.arguments.IntegerArgumentType
import net.minecraft.commands.arguments.coordinates.BlockPosArgument
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.Vec3
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.RestArgumentType
import moe.nea.firmament.commands.get
import moe.nea.firmament.commands.thenArgument
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.commands.thenLiteral
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.SkyblockServerUpdateEvent
import moe.nea.firmament.events.WorldKeyboardEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.features.world.gui.PlacesPage
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.gui.window.WindowScreen
import moe.nea.firmament.util.CommonSoundEffects
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.center
import moe.nea.firmament.util.mc.asFakeServer
import moe.nea.firmament.util.render.RenderInWorldContext
import moe.nea.firmament.util.tr

/** Saved places in the world, the two keys and the commands. */
object Waypoints {
	@Subscribe
	fun onKey(event: WorldKeyboardEvent) {
		val keys = listOf(Places.TConfig.saveKey, Places.TConfig.sendKey)
		// Shift and Ctrl are held for sneaking and sprinting, so the keys work with them too
		val key = keys.find { event.matches(it) } ?: keys.find { event.matches(it, atLeast = true) } ?: return
		if (MC.screen != null || !SBData.isOnSkyblock) return
		// Keeps the U of Shift+U from opening the window as well.
		event.cancel()
		if (key == Places.TConfig.saveKey) saveHere() else Sharing.here()?.let(Sharing::send)
	}

	/** Whether pressing [key] in the world sends the spot right now. */
	fun sendsWith(key: InputConstants.Key): Boolean {
		val binding = Places.TConfig.sendKey
		return MC.screen == null && SBData.isOnSkyblock && binding.button.toInputKey() == key
			&& binding.modifiers.matches(InputModifiers.current(), atLeast = true)
	}

	/** Saves the spot the player stands on, or adds it to the route being recorded. */
	fun saveHere() {
		val player = MC.player ?: return
		val pos = player.blockPosition()
		if (RouteRunner.recording != null) return RouteRunner.addStop(pos)
		save(pos)
	}

	fun save(pos: BlockPos) {
		Places.at(pos)?.let {
			Note.show(Places.savedText(it, isNew = false))
			return
		}
		val place = Places.add(Places.suggestName(pos), Places.GREEN, pos, Places.island, Places.lobby)
		CommonSoundEffects.playDing()
		val text = Places.savedText(place, isNew = true)
		// The window has the buttons of the chat line itself.
		if (MC.screen is WindowScreen) return Window.say(text) { takeBack(place) }
		Note.show(text)
		val saved = tr("firmament.places.saved", "Saved '${place.name}' (${pos.x} ${pos.y} ${pos.z}).").string
		MC.sendChat(
			Component.literal(saved).append(" ")
				.append(TemporaryWaypoints.chatButton("[Rename]", "/firm spot rename ${place.id}", "Give it your own name"))
				.append(" ")
				.append(TemporaryWaypoints.chatButton("[Send]", "/firm spot send ${place.id}", "Tell a friend"))
				.append(" ")
				.append(TemporaryWaypoints.chatButton("[Undo]", "/firm spot undo ${place.id}", "Delete it again"))
		)
	}

	private fun takeBack(place: Place) {
		Places.data.places.remove(place)
		Places.changed()
	}

	@Subscribe
	fun onRenderPlaces(event: WorldRenderLastEvent) {
		val visible = Places.data.places.filter { Places.isHere(it.island, it.lobby) }
		if (visible.isEmpty()) return
		// A friend may send a spot that is a place already. Two names on one block could not be read.
		val named = TemporaryWaypoints.spots.filter { Places.isHere(it.island, it.lobby) }.map { it.pos }
		RenderInWorldContext.renderInWorld(event) {
			for (place in visible) {
				outline(place.pos, place.color or (0xFF shl 24))
				if (!place.showName || place.pos in named) continue
				withFacingThePlayer(place.pos.center().add(0.0, 1.2, 0.0)) {
					waypoint(place.pos, Component.literal(place.name).withColor(place.color))
				}
			}
		}
	}

	private fun RenderInWorldContext.outline(pos: BlockPos, color: Int) {
		fun corner(x: Int, y: Int, z: Int) = Vec3((pos.x + x).toDouble(), (pos.y + y).toDouble(), (pos.z + z).toDouble())
		for (a in 0..1) for (b in 0..1) {
			line(corner(0, a, b), corner(1, a, b), color = color, lineWidth = 2F)
			line(corner(a, 0, b), corner(a, 1, b), color = color, lineWidth = 2F)
			line(corner(a, b, 0), corner(a, b, 1), color = color, lineWidth = 2F)
		}
	}

	@Subscribe
	fun onLobby(event: SkyblockServerUpdateEvent) {
		if (event.newLocraw?.skyblockLocation != null) Places.forgetOldLobbies()
	}

	@Subscribe
	fun onCommand(event: CommandEvent.SubCommand) {
		event.subcommand("places") { thenExecute { Window.open("places") } }
		event.subcommand("routes") { thenExecute { Window.open("routes") } }
		event.subcommand("npcs") { thenExecute { Window.open("people") } }
		event.subcommand("sendcoords") {
			thenExecute { Sharing.here()?.let(Sharing::send) }
			thenArgument("rest", RestArgumentType) { rest ->
				thenExecute { Sharing.here()?.let { Sharing.send(it.copy(name = get(rest))) } }
			}
		}
		event.subcommand("spot") {
			fun action(name: String, block: (Int) -> Unit) {
				thenLiteral(name) {
					thenArgument("id", IntegerArgumentType.integer()) { id -> thenExecute { block(get(id)) } }
				}
			}
			action("go") { id -> TemporaryWaypoints.offered(id)?.let(::goToFriend) ?: gone() }
			action("keep") { id ->
				val spot = TemporaryWaypoints.offered(id) ?: return@action gone()
				Note.show(TemporaryWaypoints.save(spot))
			}
			action("rename") { id ->
				val place = Places.byId(id) ?: return@action gone()
				PlacesPage.edit(place)
				Window.open("places")
			}
			action("send") { id -> Places.byId(id)?.let { Sharing.send(Sharing.of(it)) } ?: gone() }
			action("undo") { id ->
				val place = Places.byId(id) ?: return@action gone()
				takeBack(place)
				Note.show(tr("firmament.places.deleted", "Deleted '${place.name}'").string)
			}
		}
		event.subcommand("waypoint") {
			thenArgument("pos", BlockPosArgument.blockPos()) { pos ->
				thenExecute {
					val position = get(pos).getBlockPos(source.asFakeServer())
					if (RouteRunner.recording != null) RouteRunner.addStop(position) else save(position)
				}
			}
		}
		// The commands of the original mod, as far as they still mean something.
		event.subcommand("waypoints") {
			thenExecute { Window.open("places") }
			for (name in listOf("import", "importcw", "importrelativecw")) {
				thenLiteral(name) {
					thenExecute {
						PlacesPage.paste(relative = name == "importrelativecw")
						Window.open("places")
					}
				}
			}
			thenLiteral("export") { thenExecute { export(coleWeight = false) } }
			thenLiteral("exportcw") { thenExecute { export(coleWeight = true) } }
			thenLiteral("exportrelativecw") { thenExecute { export(coleWeight = true, relative = true) } }
			thenLiteral("skip") { thenExecute { RouteRunner.skip() } }
			thenLiteral("reset") { thenExecute { RouteRunner.restart() } }
			thenLiteral("clear") { thenExecute { RouteRunner.stop() } }
			thenLiteral("toggleordered") { thenExecute { Window.open("routes") } }
		}
	}

	private fun gone() = Note.show(tr("firmament.places.gone", "That spot is not there any more").string, bad = true)

	fun goToFriend(spot: TemporaryWaypoints.FriendSpot) {
		TemporaryWaypoints.savedAs(spot)?.let {
			NavigationHelper.targetWaypoint = it.waypoint()
			return
		}
		val fresh = spot.copy(since = TimeMark.now())
		TemporaryWaypoints.show(fresh)
		NavigationHelper.targetWaypoint = fresh.waypoint()
	}

	/** Copies the route being walked, or else the places of this island. */
	private fun export(coleWeight: Boolean, relative: Boolean = false) {
		val route = RouteRunner.active
		val stops = route?.stops?.map { PlaceText.PastedStop(it.x, it.y, it.z, island = route.island) }
			?: Places.data.places.filter { Places.isHere(it.island, it.lobby) }
				.map { PlaceText.PastedStop(it.x, it.y, it.z, it.name, it.island, it.color, it.lobby) }
		if (stops.isEmpty()) return Note.show(tr("firmament.places.nothing-to-copy", "Nothing to copy").string)
		val origin = if (relative) MC.player?.blockPosition() ?: BlockPos.ZERO else BlockPos.ZERO
		PlacesPage.copy(
			if (coleWeight) PlaceText.coleWeight(stops.map {
				PlaceText.Position(it.x - origin.x, it.y - origin.y, it.z - origin.z)
			}) else PlaceText.share(PlaceText.Shared(stops, route?.name)),
			stops.size,
		)
	}
}
