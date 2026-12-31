package moe.nea.firmament.features.world

import io.github.moulberry.repo.data.Coordinate
import me.shedaniel.math.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.events.ProfileSwitchEvent
import moe.nea.firmament.events.ReloadRegistrationEvent
import moe.nea.firmament.events.SkyblockServerUpdateEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.blockPos
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.data.ProfileSpecificDataHolder
import moe.nea.firmament.util.render.RenderInWorldContext.Companion.renderInWorld
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString


object FairySouls {


	@Serializable
	data class Data(
		val foundSouls: MutableMap<SkyBlockIsland, MutableSet<Int>> = mutableMapOf()
	)

	@Config
	object DConfig : ProfileSpecificDataHolder<Data>(serializer(), "found-fairysouls", ::Data)

	@Config
	object TConfig : ManagedConfig("fairy-souls") {
		val displaySouls by toggle("show") { false }
		val foundHere by button("found-here") { markIslandFound() }
		val resetSouls by button("reset") { forgetFoundSouls() }
	}

	private var forgetAsked = TimeMark.farPast()

	private fun markIslandFound() {
		val found = DConfig.data?.foundSouls ?: return
		val island = currentLocationName
		if (island == null || currentLocationSouls.isEmpty()) {
			tell(tr("firmament.fairy-souls.none-here", "Stand on an island that has fairy souls first.").string)
			return
		}
		found[island] = currentLocationSouls.indices.toMutableSet()
		DConfig.markDirty()
		updateMissingSouls()
		tell(tr("firmament.fairy-souls.all-found", "All souls of this island are marked as found.").string)
	}

	/** Takes a second press, because there is no way back. */
	private fun forgetFoundSouls() {
		if (forgetAsked.passedTime() > 5.seconds) {
			forgetAsked = TimeMark.now()
			tell(tr("firmament.fairy-souls.press-again", "Press again to forget all found souls.").string)
			return
		}
		forgetAsked = TimeMark.farPast()
		DConfig.data?.foundSouls?.clear()
		DConfig.markDirty()
		updateMissingSouls()
		tell(tr("firmament.fairy-souls.forgotten", "Forgot all found souls.").string)
	}

	private fun tell(text: String) {
		Note.show(text)
		Window.say(text)
	}

	val identifier: String get() = "fairy-souls"

	val playerReach = 5
	val playerReachSquared = playerReach * playerReach

	var currentLocationName: SkyBlockIsland? = null
	var currentLocationSouls: List<Coordinate> = emptyList()
	var currentMissingSouls: List<Coordinate> = emptyList()

	fun updateMissingSouls() {
		currentMissingSouls = emptyList()
		val c = DConfig.data ?: return
		val fi = c.foundSouls[currentLocationName] ?: setOf()
		val cms = currentLocationSouls.toMutableList()
		fi.asSequence().sortedDescending().filter { it in cms.indices }.forEach { cms.removeAt(it) }
		currentMissingSouls = cms
	}

	fun updateWorldSouls() {
		currentLocationSouls = emptyList()
		val loc = currentLocationName ?: return
		currentLocationSouls = soulsOn(loc) ?: return
	}

	private fun soulsOn(island: SkyBlockIsland): List<Coordinate>? =
		RepoManager.neuRepo.constants.fairySouls?.soulLocations?.get(island.locrawMode) // Missing until there is item data

	fun findNearestClickableSoul(): Coordinate? {
		val player = MC.player ?: return null
		val pos = player.position()
		val location = SBData.skyblockLocation ?: return null
		val soulLocations = soulsOn(location) ?: return null
		return soulLocations
			.map { it to it.blockPos.distToCenterSqr(pos) }
			.filter { it.second < playerReachSquared }
			.minByOrNull { it.second }
			?.first
	}

	private fun markNearestSoul() {
		val nearestSoul = findNearestClickableSoul() ?: return
		val c = DConfig.data ?: return
		val loc = currentLocationName ?: return
		val idx = currentLocationSouls.indexOf(nearestSoul)
		if (idx < 0) return
		c.foundSouls.computeIfAbsent(loc) { mutableSetOf() }.add(idx)
		DConfig.markDirty()
		updateMissingSouls()
	}

	@Subscribe
	fun onWorldRender(it: WorldRenderLastEvent) {
		if (!TConfig.displaySouls) return
		renderInWorld(it) {
			currentMissingSouls.forEach {
				block(it.blockPos, Color.ofRGBA(176, 0, 255, 128).color)
			}
			currentLocationSouls.forEach {
				wireframeCube(it.blockPos)
			}
		}
	}

	@Subscribe
	fun onProcessChat(it: ProcessChatEvent) {
		when (it.text.unformattedString) {
			"You have already found that Fairy Soul!" -> {
				markNearestSoul()
			}

			"SOUL! You found a Fairy Soul!" -> {
				markNearestSoul()
			}
		}
	}

	@Subscribe
	fun onLocationChange(it: SkyblockServerUpdateEvent) {
		currentLocationName = it.newLocraw?.skyblockLocation
		updateWorldSouls()
		updateMissingSouls()
	}

	/** On the first start, the island is known before the item data. */
	@Subscribe
	fun onItemData(event: ReloadRegistrationEvent) = event.repo.registerReloadListener {
		MC.onMainThread {
			updateWorldSouls()
			updateMissingSouls()
		}
	}

	/** After joining, the island is known before the profile. */
	@Subscribe
	fun onProfileSwitch(event: ProfileSwitchEvent) = updateMissingSouls()
}
