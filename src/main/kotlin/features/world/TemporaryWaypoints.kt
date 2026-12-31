package moe.nea.firmament.features.world

import kotlin.time.Duration.Companion.minutes
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ModifyChatEvent
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.features.world.NavigationHelper.beam
import moe.nea.firmament.util.CommonSoundEffects
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.center
import moe.nea.firmament.util.gold
import moe.nea.firmament.util.render.FacingThePlayerContext
import moe.nea.firmament.util.render.RenderInWorldContext
import moe.nea.firmament.util.unformattedString

/** Spots that others write into chat. Those of friends show up by themselves and stay for a while. */
object TemporaryWaypoints {
	data class FriendSpot(
		val id: Int,
		val sender: String,
		val name: String?,
		val pos: BlockPos,
		val island: String,
		/** Empty when it is on a friend's own island and nobody knows in which lobby: that is never this one. */
		val lobby: String?,
		val needsVisit: Boolean = false,
		val since: TimeMark = TimeMark.now(),
	) {
		val label get() = if (name == null) sender else "$sender: $name"

		fun waypoint() =
			NavigableWaypoint.Spot(label, pos, Places.skyBlockIsland(island), Places.YELLOW, lobby, needsVisit)
	}

	val spots = mutableListOf<FriendSpot>()

	/** Spots that have a [Go] and a [Save] behind their chat line, by number. */
	private val offered = LinkedHashMap<Int, FriendSpot>()
	private var lastId = 0
	private var lastLine: Pair<String, Int>? = null

	private val rareMobs = listOf("Vanquisher", "Minos Inquisitor", "Manticore", "King Minos", "Sphinx")

	/** The spot somebody else wrote in [line], with the channel it came through. */
	private fun read(line: String): Pair<PlaceText.ChatLine, PlaceText.Spot>? {
		val chat = PlaceText.chatLine(line) ?: return null
		if (chat.channel == PlaceText.Channel.SENT || chat.name == MC.playerName) return null
		if (chat.message.startsWith("[SBO]") || chat.message.startsWith("[SkyHanni]")) return null
		val spot = PlaceText.spotIn(chat.message) ?: return null
		if ((OtherMods.installed("skyhanni") || OtherMods.installed("sbo")) &&
			rareMobs.any { spot.name?.contains(it, ignoreCase = true) == true }
		) return null
		return chat to spot
	}

	@Subscribe
	fun onProcessChat(it: ProcessChatEvent) {
		val line = it.unformattedString
		PlaceText.chatLine(line)?.let { chat ->
			if (chat.channel == PlaceText.Channel.SENT || chat.channel == PlaceText.Channel.PRIVATE)
				Sharing.wroteWith(chat.name)
		}
		val (chat, found) = read(line) ?: return
		val onOwnIsland = found.island in PlaceText.ownIslands
		// The members of a co-op share one island
		val sharesIsland = onOwnIsland && chat.channel == PlaceText.Channel.COOP
		val needsVisit = onOwnIsland && !sharesIsland
		val spot = FriendSpot(
			++lastId,
			chat.name,
			found.name,
			BlockPos(found.position.x, found.position.y, found.position.z),
			found.island ?: Places.island,
			if (needsVisit) found.lobby.orEmpty() else found.lobby.takeUnless { sharesIsland },
			needsVisit,
		)
		offered[spot.id] = spot
		if (offered.size > 50) offered.remove(offered.keys.first())
		lastLine = line to spot.id
		if (chat.channel.trusted && Places.TConfig.friendSpots) show(spot)
	}

	/** Puts a spot into the world. The top line takes it unless the player is on the way to something else. */
	fun show(spot: FriendSpot) {
		val before = spots.filter { it.sender == spot.sender }
		spots.removeAll(before.filter { it.pos == spot.pos })
		spots.add(spot)
		spots.filter { it.sender == spot.sender }.dropLast(5).forEach(spots::remove)
		val target = NavigationHelper.targetWaypoint
		val replaces = target == null || before.any { it.waypoint() == target }
		if (replaces && RouteRunner.active == null && RouteRunner.recording == null)
			NavigationHelper.targetWaypoint = spot.waypoint()
		CommonSoundEffects.playDing()
	}

	fun remove(spot: FriendSpot) {
		spots.remove(spot)
		if (NavigationHelper.targetWaypoint == spot.waypoint()) NavigationHelper.targetWaypoint = null
	}

	fun offered(id: Int): FriendSpot? = offered[id]

	/** The place at this spot, if the player has saved it. */
	fun savedAs(spot: FriendSpot): Place? =
		Places.data.places.find { it.pos == spot.pos && it.island == spot.island && it.lobby == spot.lobby }

	/**
	 * Turns a spot into a place. Whatever friends have sent for that block goes away, and the way that led there leads to
	 * the place from now on. Returns what to tell the player.
	 */
	fun save(spot: FriendSpot): String {
		val known = savedAs(spot)
		val place = known ?: add(spot)
		val sent = spots.filter { it.pos == spot.pos && it.island == spot.island && it.lobby == spot.lobby }
		spots.removeAll(sent)
		if ((sent + spot).any { it.waypoint() == NavigationHelper.targetWaypoint })
			NavigationHelper.targetWaypoint = place.waypoint()
		return Places.savedText(place, isNew = known == null)
	}

	private fun add(spot: FriendSpot): Place {
		val name = spot.name ?: "${spot.sender}'s spot"
		val taken = Places.data.places.filter { it.island == spot.island }.map { it.name }
		return Places.add(PlaceText.freeName(name, taken), Places.YELLOW, spot.pos, spot.island, spot.lobby)
	}

	@Subscribe
	fun onModifyChat(event: ModifyChatEvent) {
		val (line, id) = lastLine ?: return
		if (event.originalText.unformattedString != line) return
		lastLine = null
		event.replaceWith = Component.empty()
			.append(event.replaceWith)
			.append(" ")
			.append(chatButton("[Go]", "/firm spot go $id", "Show me the way"))
			.append(" ")
			.append(chatButton("[Save]", "/firm spot keep $id", "Add it to my places"))
	}

	fun chatButton(label: String, command: String, hint: String): Component =
		Component.literal(label).gold().withStyle {
			it.withClickEvent(ClickEvent.RunCommand(command))
				.withHoverEvent(HoverEvent.ShowText(Component.literal(hint)))
		}

	@Subscribe
	fun onTick(event: TickEvent) {
		if (spots.isEmpty()) return
		spots.filter {
			it.since.passedTime() > 10.minutes ||
				Places.isHere(it.island, it.lobby) && (Places.distance(it.pos) ?: 5.0) < 5
		}.forEach {
			// Arriving at the target dings by itself.
			if (NavigationHelper.targetWaypoint == it.waypoint() && it.since.passedTime() < 10.minutes)
				CommonSoundEffects.playDing()
			remove(it)
		}
	}

	@Subscribe
	fun onRender(event: WorldRenderLastEvent) {
		val visible = spots.filter { Places.isHere(it.island, it.lobby) }
		if (visible.isEmpty()) return
		RenderInWorldContext.renderInWorld(event) {
			for (spot in visible) {
				val waypoint = spot.waypoint()
				if (waypoint != NavigationHelper.targetWaypoint) beam(spot.pos, Places.YELLOW)
				withFacingThePlayer(spot.pos.center()) {
					waypoint(spot.pos, Component.literal(spot.label).withColor(Places.YELLOW))
					head(spot.sender)
				}
			}
		}
	}

	private fun FacingThePlayerContext.head(name: String) {
		val skin = MC.networkHandler?.listedOnlinePlayers?.find { it.profile.name == name }?.skin?.body ?: return
		matrixStack.translate(0F, -20F, 0F)
		// Head front, then the layer over it
		texture(skin.id(), 16, 16, 1 / 8f, 1 / 8f, 2 / 8f, 2 / 8f)
		texture(skin.id(), 16, 16, 5 / 8f, 1 / 8f, 6 / 8f, 2 / 8f)
	}
}
