package moe.nea.firmament.features.chat

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.context.CommandContext
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals
import net.minecraft.commands.CommandBuildContext
import net.minecraft.network.protocol.game.ClientboundCommandsPacket
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.DefaultSource
import moe.nea.firmament.commands.RestArgumentType
import moe.nea.firmament.commands.get
import moe.nea.firmament.commands.thenArgument
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.features.chat.AutoCompletions.redirectToServer
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

object QuickCommands {
	val identifier: String
		get() = "quick-commands"

	@Config
	object TConfig : ManagedConfig("quick-commands", Category.CHAT) {
		val enableJoin by toggle("join") { true }
		val enableDh by toggle("dh") { true }
		override fun onChange(option: ManagedOption<*>) {
			reloadCommands()
		}
	}

	fun reloadCommands() {
		val lastPacket = lastReceivedTreePacket ?: return
		val network = MC.networkHandler ?: return
		val fallback = ClientCommandInternals.getActiveDispatcher()
		try {
			val dispatcher = CommandDispatcher<FabricClientCommandSource>()
			ClientCommandInternals.setActiveDispatcher(dispatcher)
			ClientCommandRegistrationCallback.EVENT.invoker()
				.register(
					dispatcher, CommandBuildContext.simple(
						network.registryAccess,
						network.enabledFeatures()
					)
				)
			ClientCommandInternals.finalizeInit()
			network.handleCommands(lastPacket)
		} catch (ex: Exception) {
			ClientCommandInternals.setActiveDispatcher(fallback)
			throw ex
		}
	}


	var lastReceivedTreePacket: ClientboundCommandsPacket? = null

	@Subscribe
	fun registerDh(event: CommandEvent) {
		if (!TConfig.enableDh) return
		event.register("dh") {
			thenExecute {
				MC.sendCommand("warp dhub")
			}
		}
	}

	@Subscribe
	fun registerJoin(event: CommandEvent) {
		if (!TConfig.enableJoin) return
		event.register("join") {
			thenArgument("what", RestArgumentType) { argument ->
				thenExecute {
					if (!SBData.isOnSkyblock) redirectToServer()
					join(this[argument])
				}
			}
			thenExecute {
				if (!SBData.isOnSkyblock) redirectToServer()
				source.sendFeedback(
					tr(
						"firmament.quick-commands.join.explain",
						"Type the floor behind it: /join f7 (Floor 7), /join m3 (Master Mode 3) or /join k5 (Infernal Kuudra)."
					)
				)
			}
		}
	}

	private fun CommandContext<DefaultSource>.join(what: String) {
		when (val target = JoinTarget.parse(what)) {
			is JoinTarget.Instance -> {
				source.sendFeedback(tr("firmament.quick-commands.join.success", "Going to ${target.name}..."))
				MC.sendCommand("joininstance ${target.id}")
			}

			is JoinTarget.NoFloor -> source.sendError(
				tr(
					"firmament.quick-commands.join.unknown-catacombs",
					"There is no Floor ${target.floor}. Floors go from f1 to f7 and from m1 to m7."
				)
			)

			is JoinTarget.NoKuudra -> source.sendError(
				tr(
					"firmament.quick-commands.join.unknown-kuudra",
					"There is no Kuudra tier ${target.tier}. Kuudra goes from k1 to k5."
				)
			)

			JoinTarget.Unknown -> source.sendError(
				tr("firmament.quick-commands.join.unknown", "I do not know '$what'. Try /join f7, /join m3 or /join k5.")
			)
		}
	}
}
