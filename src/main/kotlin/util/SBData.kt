@file:UseSerializers(DashlessUUIDSerializer::class)

package moe.nea.firmament.util

import java.time.ZoneId
import java.util.UUID
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.hypixel.modapi.HypixelModAPI
import net.hypixel.modapi.packet.impl.clientbound.ClientboundHelloPacket
import net.hypixel.modapi.packet.impl.clientbound.event.ClientboundLocationPacket
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.serializer
import kotlin.io.path.exists
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.events.ProfileSwitchEvent
import moe.nea.firmament.events.SkyblockServerUpdateEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.json.DashlessUUIDSerializer
import moe.nea.firmament.util.skyblock.TabListAPI

object SBData {
	private val profileIdRegex = "Profile ID: ([0-9a-f]{8}(?:-?[0-9a-f]{4}){3}-?[0-9a-f]{12})".toRegex()
	private val profileNameRegex = "(?:You are playing on profile|Your profile was changed to): (.+)".toRegex()

	@Serializable
	data class ProfileIds(val ids: MutableMap<String, UUID> = mutableMapOf())

	@Config
	object ProfileIdStorage : DataHolder<ProfileIds>(serializer(), "profile-ids", ::ProfileIds)

	private val profiles by lazy {
		ProfileTracker(
			ProfileIdStorage.data.ids,
			hasFiles = { FirmamentConfigLoader.profilePath.resolve(it.toString()).exists() },
			save = { ProfileIdStorage.markDirty() }
		)
	}

	val NULL_UUID = UUID(0L, 0L)
	val profileIdOrNil get() = profileId ?: NULL_UUID

	// TODO: allow unfiltered access to this somehow
	val profileId: UUID? get() = if (isOnSkyblock) profiles.id else null

	/**
	 * Source: https://hypixel-skyblock.fandom.com/wiki/Time_Systems
	 */
	val hypixelTimeZone = ZoneId.of("US/Eastern")
	var locraw: Locraw? = null

	/**
	 * The current server location the player is in. This will be null outside of SkyBlock.
	 */
	val skyblockLocation: SkyBlockIsland? get() = locraw?.skyblockLocation
	val hasValidLocraw get() = locraw?.server !in listOf("limbo", null)

	/**
	 * Check if the player is currently on skyblock.
	 *
	 * Nota bene: We don't generally disable features outside of SkyBlock unless they could lead to bans.
	 */
	val isOnSkyblock get() = locraw?.gametype == "SKYBLOCK"
	var isOnHypixel: Boolean = false
		private set
	private var lastServerChange = TimeMark.farPast()
	private var lastProfileMessage = TimeMark.farPast()
	fun init() {
		ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
			isOnHypixel = false
			locraw = null
			profiles.leave()
		}
		HypixelModAPI.getInstance().createHandler(ClientboundHelloPacket::class.java) {
			isOnHypixel = true
			HypixelModAPI.getInstance().subscribeToEventPacket(ClientboundLocationPacket::class.java)
		}
		HypixelModAPI.getInstance().createHandler(ClientboundLocationPacket::class.java) {
			MC.onMainThread {
				val lastLocraw = locraw
				val oldProfileId = profileId
				locraw = Locraw(it.serverName,
				                it.serverType.getOrNull()?.name?.uppercase(),
				                it.mode.getOrNull(),
				                it.map.getOrNull())
				lastServerChange = TimeMark.now()
				// What the server says on arrival may come before this packet.
				if (lastProfileMessage.passedTime() > 5.seconds) profiles.changeServer()
				SkyblockServerUpdateEvent.publish(SkyblockServerUpdateEvent(lastLocraw, locraw))
				publishProfileSwitch(oldProfileId)
			}
		}
		ProcessChatEvent.subscribe(receivesCancelled = true, "SBData:loadProfile") { event ->
			val oldProfileId = profileId
			profileNameRegex.matchEntire(event.unformattedString)?.let {
				lastProfileMessage = TimeMark.now()
				profiles.changeServer()
				profiles.hearName(MC.instance.user.profileId, it.groupValues[1])
			}
			profileIdRegex.matchEntire(event.unformattedString)?.let {
				lastProfileMessage = TimeMark.now()
				profiles.hearRealId(parsePotentiallyDashlessUUID(it.groupValues[1]))
			}
			publishProfileSwitch(oldProfileId)
		}
	}

	private fun publishProfileSwitch(oldProfileId: UUID?) {
		if (oldProfileId != profileId) {
			ProfileSwitchEvent.publish(ProfileSwitchEvent(oldProfileId, profileId))
		}
	}

	@Subscribe
	fun readProfileFromTabList(event: TickEvent) {
		if (event.tickCount % 20 != 0 || !isOnSkyblock) return
		// Right after a warp the list may still be the one of the last server.
		if (lastServerChange.passedTime() < 3.seconds) return
		val oldProfileId = profileId
		if (!profiles.hasName) {
			val title = TabListAPI.getWidgetLines(TabListAPI.WidgetName.PROFILE, includeTitle = true).firstOrNull()
			title?.unformattedString?.removePrefix("Profile: ")?.let {
				// In the Rift, names stand there backwards.
				profiles.hearName(MC.instance.user.profileId, if (skyblockLocation == SkyBlockIsland.RIFT) it.reversed() else it)
			}
		}
		if (lastServerChange.passedTime() > 10.seconds) profiles.stopWaiting()
		publishProfileSwitch(oldProfileId)
	}
}
