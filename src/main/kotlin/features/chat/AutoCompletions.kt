package moe.nea.firmament.features.chat

import com.mojang.brigadier.arguments.StringArgumentType.string
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.CommandSyntaxException
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.suggestsList
import moe.nea.firmament.commands.thenArgument
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.ClientInitEvent
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.MaskCommands
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

object AutoCompletions {

	@Config
	object TConfig : ManagedConfig(identifier, Category.CHAT) {
		val provideWarpTabCompletion by toggle("warp-complete") { OtherMods.free("auto-completions.warp-complete") }
		val replaceWarpIsByWarpIsland by toggle("warp-is") { true }
		override fun onChange(option: ManagedOption<*>) {
			QuickCommands.reloadCommands()
		}
	}

	val identifier: String
		get() = "auto-completions"

	/** Rewrites the command on its way out, so that it works without taking over /warp. */
	@Subscribe
	fun onInit(event: ClientInitEvent) {
		ClientSendMessageEvents.MODIFY_COMMAND.register { command ->
			if (TConfig.replaceWarpIsByWarpIsland && command.trim().equals("warp is", ignoreCase = true)) "warp island"
			else command
		}
	}

	@Subscribe
	fun onMaskCommands(event: MaskCommands) {
		if (TConfig.provideWarpTabCompletion) {
			event.mask("warp")
		}
	}

	@Subscribe
	fun onCommandEvent(event: CommandEvent) {
		if (!TConfig.provideWarpTabCompletion) return
		event.deleteCommand("warp")
		event.register("warp") {
			thenArgument("to", string()) { toArg ->
				suggestsList {
					RepoManager.neuRepo.constants?.islands?.warps?.flatMap { listOf(it.warp) + it.aliases } ?: listOf()
				}
				thenExecute {
					redirectToServer()
				}
			}
		}
	}

	fun CommandContext<*>.redirectToServer() {
		val message = tr(
			"firmament.warp.auto-complete.internal-throw",
			"This is an internal syntax exception that should not show up in gameplay, used to pass on a command to the server"
		)
		throw CommandSyntaxException(CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand(), message)
	}
}
