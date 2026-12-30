package moe.nea.firmament.features.inventory

import java.net.URI
import net.minecraft.SharedConstants
import net.minecraft.network.chat.ClickEvent
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.SkyblockServerUpdateEvent
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.repo.ItemListChoice
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.link
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.white

/** The mod that shows the item list is part of ours. This is for the player who has removed it. */
object REIDependencyWarner {
	private var hasTold = false

	@Subscribe
	fun checkREIDependency(event: SkyblockServerUpdateEvent) {
		if (!SBData.isOnSkyblock || ItemList.hasViewer || hasTold) return
		if (ItemList.DConfig.data.knowsMissingMod || RepoManager.TConfig.itemList == ItemListChoice.OFF) return
		hasTold = true
		val page = "https://modrinth.com/mod/rei/versions?g=${SharedConstants.getCurrentVersion().name()}&l=fabric"
		MC.sendChat(
			tr("firmament.item-list.missing", "The SkyBlock item list needs the mod Roughly Enough Items.").white()
				.append(" ")
				.append(tr("firmament.item-list.missing.get", "[Get it]").link(ClickEvent.OpenUrl(URI(page))))
				.append(" ")
				.append(
					tr("firmament.item-list.missing.quiet", "[Don't tell me again]")
						.link(ClickEvent.RunCommand("/firm disablereiwarning"))
				)
		)
	}

	@Subscribe
	fun onSubcommand(event: CommandEvent.SubCommand) {
		if (ItemList.hasViewer) return
		event.subcommand("disablereiwarning") {
			thenExecute {
				ItemList.DConfig.data.knowsMissingMod = true
				ItemList.DConfig.markDirty()
				MC.sendChat(tr("firmament.item-list.missing.done", "OK. This will not show again.").white())
			}
		}
	}
}
