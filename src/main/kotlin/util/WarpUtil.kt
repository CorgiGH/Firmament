package moe.nea.firmament.util

import io.github.moulberry.repo.constants.Islands
import io.github.moulberry.repo.constants.Islands.Warp
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.seconds
import net.minecraft.network.chat.Component
import net.minecraft.core.Position
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ProfileSpecificDataHolder

object WarpUtil {
	val warps: Sequence<Islands.Warp>
		get() = RepoManager.neuRepo.constants.islands?.warps.orEmpty()
			.asSequence()
			.filter { it.warp !in ignoredWarps }

	val ignoredWarps = setOf("carnival", "")

	@Serializable
	data class Data(
		val excludedWarps: MutableSet<String> = mutableSetOf(),
	)

	@Config
	object DConfig : ProfileSpecificDataHolder<Data>(serializer(), "warp-util", ::Data)

	private var lastAttemptedWarp = ""
	private var lastWarpAttempt = TimeMark.farPast()
	fun findNearestWarp(island: SkyBlockIsland, pos: Position): Islands.Warp? {
		return warps.asSequence().filter { it.mode == island.locrawMode }.minByOrNull {
			if (DConfig.data?.excludedWarps?.contains(it.warp) == true) {
				return@minByOrNull Double.MAX_VALUE
			} else {
				return@minByOrNull squaredDist(pos, it)
			}
		}
	}

	private fun squaredDist(pos: Position, warp: Warp): Double {
		val dx = pos.x() - warp.x
		val dy = pos.y() - warp.y
		val dz = pos.z() - warp.z
		return dx * dx + dy * dy + dz * dz
	}

	/** The command without the slash that goes there, or null when no warp that is unlocked does. */
	private fun warpFor(island: SkyBlockIsland, pos: Position): String? {
		// These have one warp each, whatever the item data says about them.
		if (island == SkyBlockIsland.PRIVATE_ISLAND) return "warp island"
		if (island == SkyBlockIsland.GARDEN) return "warp garden"
		val warp = findNearestWarp(island, pos)?.warp ?: return null
		if (DConfig.data?.excludedWarps?.contains(warp) == true) return null
		return "warp $warp"
	}

	fun canWarp(island: SkyBlockIsland, pos: Position): Boolean = warpFor(island, pos) != null

	fun teleportToNearestWarp(island: SkyBlockIsland, pos: Position) {
		val command = warpFor(island, pos)
		if (command == null) {
			val why = if (RepoManager.itemData.loaded) tr("firmament.warp.none", "No warp goes there")
			else tr("firmament.warp.none-yet", "The list of warps is still missing")
			Note.show(why.string, bad = true)
			return
		}
		val nearestWarp = findNearestWarp(island, pos)
		if (island == SBData.skyblockLocation && nearestWarp != null
			&& sqrt(squaredDist(pos, nearestWarp)) > 1.1 * sqrt(squaredDist((MC.player ?: return).position(), nearestWarp))
		) {
			Note.show(tr("firmament.warp.already-close", "You are closer than the warp would bring you").string)
			return
		}
		lastWarpAttempt = TimeMark.now()
		lastAttemptedWarp = command.removePrefix("warp ")
		MC.sendCommand(command)
	}

	@Subscribe
	fun clearUnlockedWarpsCommand(event: CommandEvent.SubCommand) {
		event.subcommand("clearwarps") {
			thenExecute {
				DConfig.data?.excludedWarps?.clear()
				DConfig.markDirty()
				source.sendFeedback(tr("firmament.warp.forgot-locked", "All warps are tried again."))
			}
		}
	}

	init {
		ProcessChatEvent.subscribe("WarpUtil:processChat") {
			if (it.unformattedString == "You haven't unlocked this fast travel destination!"
				&& lastWarpAttempt.passedTime() < 2.seconds
			) {
				DConfig.data?.excludedWarps?.add(lastAttemptedWarp)
				DConfig.markDirty()
				MC.sendChat(tr("firmament.warp.locked", "You have not unlocked /warp $lastAttemptedWarp yet, it is not used from now on."))
				lastWarpAttempt = TimeMark.farPast()
			}
			if (it.unformattedString.startsWith("You may now Fast Travel to", ignoreCase = true)) {
				DConfig.data?.excludedWarps?.clear()
				DConfig.markDirty()
			}
		}
	}
}
