package moe.nea.firmament.compat.rei

import me.shedaniel.rei.RoughlyEnoughItemsCoreClient
import me.shedaniel.rei.api.client.REIRuntime
import me.shedaniel.rei.api.client.config.ConfigObject
import me.shedaniel.rei.api.client.gui.screen.DisplayScreen
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry
import me.shedaniel.rei.api.common.plugins.PluginManager
import me.shedaniel.rei.impl.client.registry.screen.ScreenRegistryImpl
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.LateItemTooltipEvent
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.darkGrey
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.tr

/** Keeps the item list in step with the server, the settings and the item data, and tells about its keys. */
object ItemListUpkeep {
	private var wanted: ItemList.Source? = null
	private var wantedSince = TimeMark.farPast()
	private var hasAsked = false

	@Subscribe
	fun onTick(event: TickEvent) {
		val isBeingMade = PluginManager.areAnyReloading()
		if (ItemList.isBeingMade && !isBeingMade) showInOpenWindow()
		ItemList.isBeingMade = isBeingMade
		ItemList.isHidden = !REIRuntime.getInstance().isOverlayVisible
		ItemList.side =
			if (ConfigObject.getInstance().isLeftHandSidePanel) ItemList.Side.LEFT else ItemList.Side.RIGHT

		val now = ItemList.wanted()
		if (now != wanted) {
			wanted = now
			wantedSince = TimeMark.now()
			hasAsked = false
		}
		if (hasAsked || MC.world == null || isBeingMade) return
		// The list is made anew on every join anyway, and nobody is on SkyBlock for a moment between two servers.
		if (wantedSince.passedTime() < if (now == null) 5.seconds else 1.seconds) return
		hasAsked = true
		if (now != ItemList.source) RoughlyEnoughItemsCoreClient.reloadPlugins(null, null)
	}

	/** On its own, the list would only come back when the player opens the inventory the next time. */
	private fun showInOpenWindow() {
		val window = MC.screen ?: return
		(ScreenRegistry.getInstance() as ScreenRegistryImpl).getLastRendererProvider(window)
	}

	/** Who has opened this many pages knows the keys. */
	private const val ENOUGH = 3

	@Subscribe
	fun countLookUps(event: ScreenChangeEvent) {
		if (event.new !is DisplayScreen || event.old is DisplayScreen) return
		if (ItemList.content == ItemList.Content.NONE || ItemList.DConfig.data.lookUps >= ENOUGH) return
		ItemList.DConfig.data.lookUps++
		ItemList.DConfig.markDirty()
	}

	@Subscribe
	fun tellKeys(event: LateItemTooltipEvent) {
		if (ItemList.content == ItemList.Content.NONE || ItemList.DConfig.data.lookUps >= ENOUGH) return
		// The keys only work where the list is.
		if (RoughlyEnoughItemsCoreClient.shouldReturn(MC.screen) || !REIRuntime.getInstance().isOverlayVisible) return
		if (event.stack.accessor().skyBlockId?.let(RepoManager::getNEUItem) == null) return
		if (REIRuntime.getInstance().searchTextField?.isFocused == true) return tellClick(event)
		val keys = ConfigObject.getInstance()
		val recipes = keys.recipeKeybind.localizedName
		val uses = keys.usageKeybind.localizedName
		event.lastLine =
			tr("firmament.item-list.keys", "$recipes: how to get it   $uses: what it is used for").darkGrey()
	}

	/** While the player types, the keys only write into the search field. A click works, but only in the list. */
	private fun tellClick(event: LateItemTooltipEvent) {
		if (REIRuntime.getInstance().overlay.getOrNull()?.entryList?.focusedStack?.isEmpty != false) return
		event.lastLine = tr("firmament.item-list.click", "Click: how to get it").darkGrey()
	}
}
