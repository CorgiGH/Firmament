package moe.nea.firmament.features.world

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.roundToInt
import moe.nea.firmament.Firmament
import moe.nea.firmament.util.TemplateUtil

/** Everything about places that is only text and numbers: what is typed, sent, received, copied and pasted. */
object PlaceText {
	/** Islands as Hypixel names them, and as players do. The first name of a mode is the one that is written. */
	private val islandNames = listOf(
		"dynamic" to "Private Island",
		"garden" to "Garden",
		"hub" to "Hub",
		"dark_auction" to "Dark Auction",
		"farming_1" to "The Farming Islands",
		"foraging_1" to "The Park",
		"foraging_2" to "Moonglade Marsh",
		"foraging_3" to "Torrhus Canyon",
		"combat_1" to "Spider's Den",
		"combat_3" to "The End",
		"crimson_isle" to "Crimson Isle",
		"mining_1" to "Golemforge",
		"mining_2" to "Deep Caverns",
		"mining_3" to "Dwarven Mines",
		"crystal_hollows" to "Crystal Hollows",
		"mineshaft" to "Glacite Mineshafts",
		"mineshaft" to "Mineshaft",
		"dungeon_hub" to "Dungeon Hub",
		"dungeon" to "Catacombs",
		"dungeon" to "Dungeon",
		"kuudra" to "Kuudra",
		"rift" to "The Rift",
		"rift" to "Rift",
		"winter" to "Jerry's Workshop",
		"fishing_1" to "Backwater Bayou",
		"lotus_atoll" to "Lotus Atoll",
		"safari" to "Safari",
		"farming_1" to "The Barn",
		"farming_1" to "Farming Islands",
		"foraging_1" to "Park",
		"foraging_2" to "Galatea",
		"mining_1" to "Gold Mine",
		"combat_3" to "End",
	)

	/** Islands whose map is different in every lobby. */
	val lobbyIslands = setOf("crystal_hollows", "mineshaft", "dungeon")

	/** Islands that every player has one of. Only the lobby tells whose it is. */
	val ownIslands = setOf("dynamic", "garden")

	fun islandName(mode: String): String = islandNames.firstOrNull { it.first == mode }?.second ?: mode

	fun islandMode(name: String): String? {
		val wanted = name.trim().replace('’', '\'')
		return islandNames.firstOrNull { it.second.equals(wanted, ignoreCase = true) }?.first
	}

	@kotlinx.serialization.Serializable
	data class Position(val x: Int, val y: Int, val z: Int)

	private const val NUMBER = "(-?\\d{1,7})(?:\\.\\d+)?"
	private val typed = Regex(
		"\\s*(?:x\\s*[:=]?\\s*)?$NUMBER(?:\\s*[,;/]\\s*|\\s+)(?:y\\s*[:=]?\\s*)?$NUMBER(?:\\s*[,;/]\\s*|\\s+)(?:z\\s*[:=]?\\s*)?$NUMBER\\s*",
		RegexOption.IGNORE_CASE,
	)

	/** "129 187 50", "129,187,50" or "x: 129, y: 187, z: 50", and nothing else. */
	fun typedPosition(text: String): Position? = typed.matchEntire(text)?.let { position(it, 1) }

	private fun position(match: MatchResult, first: Int): Position? {
		val (x, y, z) = (first..first + 2).map { match.groupValues[it].toIntOrNull() ?: return null }
		return Position(x, y, z)
	}

	enum class Channel(val trusted: Boolean) {
		PARTY(true), COOP(true), PRIVATE(true), SENT(false), GUILD(false), PUBLIC(false)
	}

	data class ChatLine(val channel: Channel, val name: String, val message: String)

	private val channels = listOf(
		"Party > " to Channel.PARTY,
		"Co-op > " to Channel.COOP,
		"From " to Channel.PRIVATE,
		"To " to Channel.SENT,
		"Guild > " to Channel.GUILD,
		"Officer > " to Channel.GUILD,
	)
	private val brackets = Regex("\\[[^\\]]*]")
	private val playerName = Regex("\\w{1,16}")

	/** Who wrote a line of chat, and where. Null for lines that no player wrote. */
	fun chatLine(line: String): ChatLine? {
		val colon = line.indexOf(": ")
		if (colon <= 0) return null
		var head = line.substring(0, colon)
		if (head.startsWith("[SBO]") || head.startsWith("[SkyHanni]") || head.startsWith("[NPC]")) return null
		// "From stash: Ender Pearl" is an item coming back
		if (head == "From stash") return null
		val channel = channels.firstOrNull { head.startsWith(it.first) }
		if (channel != null) head = head.removePrefix(channel.first)
		else if (head.contains('>')) return null
		val name = head.replace(brackets, " ").split(' ').lastOrNull { playerName.matches(it) } ?: return null
		return ChatLine(channel?.second ?: Channel.PUBLIC, name, line.substring(colon + 2).trim())
	}

	/** A spot as written in a message: coordinates, then maybe "| name (island lobby)". */
	data class Spot(val position: Position, val name: String?, val island: String?, val lobby: String?)

	private val inChat = Regex("x: ?$NUMBER,? ?y: ?$NUMBER,? ?z: ?$NUMBER", RegexOption.IGNORE_CASE)
	private val lobbyName = Regex("(?:mini|mega|m)\\d+[A-Z]*", RegexOption.IGNORE_CASE)
	private val inBrackets = Regex("(.*?)\\s*\\(([^()]*)\\)")

	fun spotIn(message: String): Spot? {
		val match = inChat.find(message) ?: return null
		val position = position(match, 1) ?: return null
		val rest = message.substring(match.range.last + 1).trim()
		if (!rest.startsWith("|")) return Spot(position, null, null, null)
		var name = rest.drop(1).trim()
		var island: String? = null
		var lobby: String? = null
		inBrackets.matchEntire(name)?.let { found ->
			val words = found.groupValues[2].trim().split(' ')
			val last = words.last().takeIf(lobbyName::matches)
			val mode = islandMode((if (last == null) words else words.dropLast(1)).joinToString(" "))
			if (mode != null) {
				name = found.groupValues[1].trim()
				island = mode
				lobby = last
			}
		}
		return Spot(position, nameOrNull(name), island, lobby)
	}

	/** A name that can be sent. The server throws out whoever sends a tab or a line break. */
	fun cleanName(name: String): String = name.replace("|", "").replace(Regex("§.?"), "")
		.replace(Regex("\\p{Cntrl}"), " ").trim().take(40).trim()

	/** The message that tells somebody where a spot is. Skyblocker reads the same form. */
	fun message(x: Int, y: Int, z: Int, name: String, island: String, lobby: String?): String {
		val where = if (island.isEmpty()) ""
		else " (" + islandName(island) + (if (lobby != null && island in lobbyIslands + ownIslands) " $lobby" else "") + ")"
		return "x: $x, y: $y, z: $z | ${cleanName(name)}$where"
	}

	/**
	 * Where a spot lies, seen from where the player looks, in eighths of a turn: 0 is ahead, 2 right, 4 behind and 6 left.
	 * [yaw] is Minecraft's: 0 is south, 90 is west.
	 */
	fun arrow(dx: Double, dz: Double, yaw: Float): Int {
		val towards = Math.toDegrees(atan2(-dx, dz))
		return ((towards - yaw) / 45).roundToInt().mod(8)
	}

	private val clock = Regex("\\b\\d{1,2}:\\d{2}[ap]m\\b")

	/** The pictures Hypixel puts before the area. The first is of its own resource pack, the last of the Rift. */
	private const val AREA_SIGNS = "\uE067⏣ф"

	/**
	 * The area line of the scoreboard without its picture, for example "Royal Mines". It stands under the clock. The
	 * picture alone does not tell it: goals further down have it too.
	 */
	fun areaName(scoreboard: List<String>): String? {
		val line = scoreboard.zipWithNext().firstOrNull { (above, _) -> clock.containsMatchIn(above) }?.second
			?: scoreboard.firstOrNull { line -> line.any { it in AREA_SIGNS } }
			?: return null
		return line.filter { it.code < 128 && (it.isLetterOrDigit() || it in " '-.()") }
			.replace(Regex(" +"), " ").trim().ifEmpty { null }
	}

	/** [wanted], or "wanted 2", "wanted 3" and so on when it is taken. */
	fun freeName(wanted: String, taken: Collection<String>, numberFirst: Boolean = false): String {
		if (!numberFirst && wanted !in taken) return wanted
		return generateSequence(if (numberFirst) 1 else 2) { it + 1 }.map { "$wanted $it" }.first { it !in taken }
	}

	private const val SHARE_PREFIX = "FIRM_PLACES/"

	/** The codes of the original mod. */
	private const val OLD_PREFIX = "FIRM_WAYPOINTS/"

	enum class Kind { OWN, OLD, COLE_WEIGHT, PLAIN }

	/** What was found in a copied text. [relative] stops are counted from where the player stands. */
	data class Pasted(
		val kind: Kind,
		val stops: List<PastedStop>,
		val route: String? = null,
		val relative: Boolean = false,
	) {
		val isRoute get() = kind == Kind.COLE_WEIGHT || route != null
	}

	@kotlinx.serialization.Serializable
	data class PastedStop(
		val x: Int,
		val y: Int,
		val z: Int,
		val name: String? = null,
		val island: String? = null,
		val color: Int? = null,
		val lobby: String? = null,
	)

	@kotlinx.serialization.Serializable
	data class Shared(val stops: List<PastedStop>, val route: String? = null)

	fun share(shared: Shared): String = TemplateUtil.encodeTemplate(SHARE_PREFIX, shared, Shared.serializer())

	fun coleWeight(stops: List<Position>): String = stops.withIndex().joinToString(",", "[", "]") { (index, it) ->
		"""{"x":${it.x},"y":${it.y},"z":${it.z},"r":0,"g":1,"b":0,"options":{"name":${index + 1}}}"""
	}

	/** Recognises every known format. Null when there are no coordinates in [text]. */
	fun paste(text: String): Pasted? {
		val trimmed = text.trim()
		return (own(trimmed) ?: old(trimmed) ?: coleWeightList(trimmed) ?: plain(trimmed))
			?.takeIf { it.stops.isNotEmpty() }
	}

	private val islandInCode = Regex("[a-z0-9_]{0,20}")

	/** Anybody can write such a code, and its texts may be sent on to others later. */
	private fun own(text: String): Pasted? {
		val shared = TemplateUtil.maybeDecodeTemplate(SHARE_PREFIX, text, Shared.serializer()) ?: return null
		val stops = shared.stops.map {
			it.copy(
				name = it.name?.let(::nameOrNull),
				island = it.island?.takeIf(islandInCode::matches),
				lobby = it.lobby?.takeIf(lobbyName::matches),
			)
		}
		return Pasted(Kind.OWN, stops, shared.route?.let(::nameOrNull))
	}

	private fun nameOrNull(name: String): String? = cleanName(name).ifEmpty { null }

	private fun old(text: String): Pasted? {
		val data = TemplateUtil.maybeDecodeTemplate(OLD_PREFIX, text, JsonElement.serializer()) as? JsonObject
			?: return null
		val stops = stops(data["waypoints"] as? JsonArray ?: return null)
		val route = data.text("label")?.let(::nameOrNull)
			?.takeIf { (data["isOrdered"] as? JsonPrimitive)?.contentOrNull == "true" }
		return Pasted(Kind.OLD, stops, route, relative = data.text("isRelativeTo") != null)
	}

	private fun coleWeightList(text: String): Pasted? {
		if (!text.startsWith("[")) return null
		val list = runCatching { Firmament.json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: return null
		return Pasted(Kind.COLE_WEIGHT, stops(list))
	}

	private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

	private fun stops(list: JsonArray): List<PastedStop> = list.mapNotNull { element ->
		val entry = element as? JsonObject ?: return@mapNotNull null
		val (x, y, z) = listOf("x", "y", "z").map { key ->
			val number = (entry[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: return@mapNotNull null
			floor(number).toInt()
		}
		PastedStop(x, y, z)
	}

	/** One spot per line: with a name after "|" as sent in chat, or a name before or after the three numbers. */
	private fun plain(text: String): Pasted? {
		val stops = text.lineSequence().mapNotNull { raw ->
			// Long rows of spaces would keep the patterns busy for minutes
			val line = raw.replace(Regex("\\s+"), " ")
			spotIn(line)?.let {
				return@mapNotNull PastedStop(it.position.x, it.position.y, it.position.z, it.name, it.island, lobby = it.lobby)
			}
			val match = plainLine.matchEntire(line) ?: return@mapNotNull null
			val position = position(match, 2) ?: return@mapNotNull null
			val name = nameOrNull(match.groupValues[1].ifBlank { match.groupValues[5] })
			PastedStop(position.x, position.y, position.z, name)
		}.toList()
		return Pasted(Kind.PLAIN, stops)
	}

	private val plainLine = Regex(
		"\\s*(?:([^0-9|:-][^|:]*?)\\s*[:|]?\\s+)?$NUMBER(?:\\s*[,;/]\\s*|\\s+)$NUMBER(?:\\s*[,;/]\\s*|\\s+)$NUMBER(?:\\s+\\|?\\s*(\\D.*?))?\\s*",
	)

	/**
	 * Which stop of a route to walk to, when the player is at [position] and was on the way to [index]. A stop counts
	 * within 3 blocks. Reaching a later one first goes on from there.
	 */
	fun nextStop(stops: List<Position>, index: Int, x: Double, y: Double, z: Double): Int {
		for (offset in stops.indices) {
			val candidate = (index + offset) % stops.size
			if (distanceSquared(stops[candidate], x, y, z) <= 3 * 3) return (candidate + 1) % stops.size
		}
		return index
	}

	fun closestStop(stops: List<Position>, x: Double, y: Double, z: Double): Int =
		stops.indices.minByOrNull { distanceSquared(stops[it], x, y, z) } ?: 0

	/** Distance to the middle of the block, measured from the feet. */
	private fun distanceSquared(stop: Position, x: Double, y: Double, z: Double): Double {
		val dx = stop.x + 0.5 - x
		val dy = stop.y - y
		val dz = stop.z + 0.5 - z
		return dx * dx + dy * dy + dz * dz
	}
}
