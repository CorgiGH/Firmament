package moe.nea.firmament.repo

import com.mojang.brigadier.arguments.IntegerArgumentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.get
import moe.nea.firmament.commands.thenArgument
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.commands.thenLiteral
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.features.debug.DeveloperFeatures
import moe.nea.firmament.util.tr

/** For working on the item data itself. Everybody else has the button in the settings. */
object RepoCommands {
	@Subscribe
	fun onSubcommand(event: CommandEvent.SubCommand) {
		event.subcommand(DeveloperFeatures.DEVELOPER_SUBCOMMAND) {
			thenLiteral("repo") {
				thenLiteral("checkpr") {
					thenArgument("prnum", IntegerArgumentType.integer(1)) { number ->
						thenExecute {
							val number = this[number]
							source.sendFeedback(tr("firmament.repo.reload.pr", "Temporarily reloading repo from PR #$number."))
							RepoManager.launchUpdate(force = true, branch = "refs/pull/$number/head")
						}
					}
				}
				thenLiteral("reload") {
					thenLiteral("fetch") {
						thenExecute {
							source.sendFeedback(tr("firmament.repo.reload.network", "Getting the newest item list…"))
							RepoManager.launchUpdate(force = true)
						}
					}
					thenExecute {
						source.sendFeedback(tr("firmament.repo.reload.disk", "Reading the item list from the disk again."))
						Firmament.coroutineScope.launch(Dispatchers.IO) { RepoManager.reloadSync() }
					}
				}
			}
		}
	}
}
