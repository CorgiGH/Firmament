package moe.nea.firmament.features.world

import kotlin.time.Duration.Companion.seconds
import net.minecraft.core.BlockPos
import moe.nea.firmament.features.world.gui.SendScreen
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.ScoreboardUtil
import moe.nea.firmament.util.ScreenUtil
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.skyblock.PartyUtil
import moe.nea.firmament.util.tr

/** Telling others where a spot is: to the party, or privately to one friend. Never to public chat. */
object Sharing {
	/** A spot that is about to be sent. */
	data class Outgoing(val name: String, val pos: BlockPos, val island: String, val lobby: String?) {
		val message get() = PlaceText.message(pos.x, pos.y, pos.z, name, island, lobby)
	}

	private var lastSent = TimeMark.farPast()

	fun here(): Outgoing? {
		val player = MC.player ?: return null
		val pos = player.blockPosition()
		val saved = Places.at(pos)
		val name = saved?.name ?: PlaceText.areaName(ScoreboardUtil.simplifiedScoreboardLines)
			?: "My spot"
		return Outgoing(name, pos, Places.island, Places.server)
	}

	/** Everybody has a private island and a garden. Only the lobby tells whose is meant. */
	fun of(place: Place): Outgoing {
		val own = Places.server.takeIf { place.island in PlaceText.ownIslands && Places.onIsland(place.island) }
		return Outgoing(place.name, place.pos, place.island, place.lobby ?: own)
	}

	val inParty get() = PartyUtil.party?.members?.isNotEmpty() == true

	/** One press, one message. Without a party the player picks who gets it. */
	fun send(spot: Outgoing) {
		if (inParty) {
			if (command("pc ${spot.message}")) told(tr("firmament.places.sent-party", "Sent to your party").string)
		} else {
			openPicker(spot)
		}
	}

	private fun openPicker(spot: Outgoing) {
		// From a button of the window Esc leads back to it. From a key or a chat line the screen stands alone.
		val window = MC.screen as? UiScreen
		if (window == null) ScreenUtil.setScreenLater(SendScreen(spot, null))
		else MC.screen = SendScreen(spot, window)
	}

	fun sendTo(name: String, spot: Outgoing): Boolean {
		if (!command("msg $name ${spot.message}")) return false
		wroteWith(name)
		told(tr("firmament.places.sent-to", "Sent to $name").string)
		return true
	}

	private fun told(text: String) {
		Note.show(text)
		Window.say(text)
	}

	private fun command(command: String): Boolean {
		if (lastSent.passedTime() < 2.seconds) {
			Note.show(tr("firmament.places.too-fast", "Wait a moment").string, bad = true)
			return false
		}
		lastSent = TimeMark.now()
		MC.sendCommand(command)
		return true
	}

	/** Remembers the last five people written with. */
	fun wroteWith(name: String) {
		val people = Places.data.people
		if (people.firstOrNull() == name || name == MC.playerName) return
		people.remove(name)
		people.add(0, name)
		while (people.size > 5) people.removeAt(people.lastIndex)
		Places.changed()
	}
}
