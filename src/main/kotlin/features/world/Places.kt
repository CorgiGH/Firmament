package moe.nea.firmament.features.world

import com.mojang.blaze3d.platform.InputConstants
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.io.path.copyTo
import kotlin.io.path.exists
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import moe.nea.firmament.util.center
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.ScoreboardUtil
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

@Serializable
data class Place(
	var id: Int,
	var name: String,
	var color: Int,
	/** The mode of the island, or empty for a pasted spot that did not say. */
	var island: String,
	var x: Int,
	var y: Int,
	var z: Int,
	/** Only set where every lobby has another map, and on the own island of a friend. */
	var lobby: String? = null,
	var showName: Boolean = true,
	var savedAt: Long = System.currentTimeMillis(),
) {
	val pos get() = BlockPos(x, y, z)

	fun waypoint() = NavigableWaypoint.Spot(
		name, pos, Places.skyBlockIsland(island.ifEmpty { Places.island }), color, lobby,
		needsVisit = lobby != null && island in PlaceText.ownIslands,
	)
}

@Serializable
data class Route(
	var id: Int,
	var name: String,
	var island: String,
	val stops: MutableList<PlaceText.Position> = mutableListOf(),
)

/** The places, routes and people of places.json. */
object Places {
	val colors = listOf(0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55AAFF, 0xFF7EDB)
	const val GREEN = 0x55FF55
	const val YELLOW = 0xFFFF55
	const val BLUE = 0x55AAFF

	@Serializable
	data class Data(
		val places: MutableList<Place> = mutableListOf(),
		val routes: MutableList<Route> = mutableListOf(),
		/** The people written with privately, the last one first. */
		val people: MutableList<String> = mutableListOf(),
	)

	@Config
	object DConfig : DataHolder<Data>(serializer(), "places", ::Data)

	@Config
	object TConfig : ManagedConfig("places") {
		val friendSpots by toggle("friend-spots") { true }
		val saveKey by keyBindingWithOutDefaultModifiers("save-key") {
			SavedKeyBinding.keyWithMods(InputConstants.KEY_U, InputModifiers.of(shift = true))
		}
		val sendKey by keyBinding("send-key") { InputConstants.KEY_O }
	}

	val data get() = DConfig.data

	/** Keeps the file of the last change as places.json.old and saves. */
	fun changed() {
		val file = FirmamentConfigLoader.storageFolder.resolve("places.json")
		if (file.exists())
			runCatching { file.copyTo(file.resolveSibling("places.json.old"), StandardCopyOption.REPLACE_EXISTING) }
		DConfig.markDirty()
	}

	val island: String get() = SBData.skyblockLocation?.locrawMode ?: ""
	val server: String? get() = SBData.locraw?.server
	val lobby: String? get() = server.takeIf { island in PlaceText.lobbyIslands }

	fun onIsland(island: String) = island.isEmpty() || island == this.island

	/** Whether a spot can be seen right now. */
	fun isHere(island: String, lobby: String?) = onIsland(island) && (lobby == null || lobby == server)

	/** A spot in a lobby that is not this one, of an island where the map differs. */
	fun isOldLobby(place: Place) = place.lobby != null && !isHere(place.island, place.lobby)

	/** Spots of other lobbies are worth nothing after a day. Those on a friend's own island stay: that one keeps its map. */
	fun forgetOldLobbies(now: Long = System.currentTimeMillis()) {
		val isAnyGone = data.places.removeIf {
			it.island in PlaceText.lobbyIslands && isOldLobby(it) && now - it.savedAt > 24 * 60 * 60 * 1000
		}
		if (isAnyGone) changed()
	}

	fun nextId(): Int = (data.places.maxOfOrNull { it.id } ?: 0) + 1
	fun nextRouteId(): Int = (data.routes.maxOfOrNull { it.id } ?: 0) + 1

	fun byId(id: Int): Place? = data.places.find { it.id == id }

	fun at(pos: BlockPos): Place? = data.places.find { it.pos == pos && isHere(it.island, it.lobby) }

	/** What to say after somebody pressed Save. [isNew] is false when the spot was one of the places before. */
	fun savedText(place: Place, isNew: Boolean): String =
		if (isNew) tr("firmament.places.saved-short", "Saved '${place.name}'").string
		else tr("firmament.places.already", "Already saved as '${place.name}'").string

	/** The name a new spot gets: the area of the scoreboard, but that is only true for where the player stands. */
	fun suggestName(pos: BlockPos): String {
		val taken = data.places.filter { onIsland(it.island) }.map { it.name }
		val area = if (pos == MC.player?.blockPosition()) PlaceText.areaName(ScoreboardUtil.simplifiedScoreboardLines) else null
		return if (area != null) PlaceText.freeName(area, taken)
		else PlaceText.freeName("Spot", taken, numberFirst = true)
	}

	fun add(name: String, color: Int, pos: BlockPos, island: String, lobby: String?): Place {
		val place = Place(nextId(), name, color, island, pos.x, pos.y, pos.z, lobby)
		data.places.add(place)
		changed()
		return place
	}

	fun distance(pos: BlockPos): Double? = MC.player?.position()?.distanceTo(pos.center())

	fun skyBlockIsland(island: String) = SkyBlockIsland.forMode(island)
}

/** A text that names this key, or null while the player has none. Then other words are needed. */
inline fun SavedKeyBinding.named(text: (key: String) -> Component): Component? = if (isBound) text(toString()) else null
