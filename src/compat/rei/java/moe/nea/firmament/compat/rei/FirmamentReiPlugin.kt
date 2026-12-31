package moe.nea.firmament.compat.rei

import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.plugins.REIClientPlugin
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry
import me.shedaniel.rei.api.client.registry.entry.CollapsibleEntryRegistry
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones
import me.shedaniel.rei.api.client.registry.screen.OverlayDecider
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry
import me.shedaniel.rei.api.client.registry.transfer.TransferHandlerRegistry
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.Firmament
import moe.nea.firmament.compat.rei.recipes.SBCraftingRecipe
import moe.nea.firmament.compat.rei.recipes.SBDisplay
import moe.nea.firmament.compat.rei.recipes.SBEssenceRecipe
import moe.nea.firmament.compat.rei.recipes.SBForgeRecipe
import moe.nea.firmament.compat.rei.recipes.SBKatRecipe
import moe.nea.firmament.compat.rei.recipes.SBLookUpPage
import moe.nea.firmament.compat.rei.recipes.SBMobDropRecipe
import moe.nea.firmament.compat.rei.recipes.SBPage
import moe.nea.firmament.compat.rei.recipes.SBReforgeRecipe
import moe.nea.firmament.compat.rei.recipes.SBShopRecipe
import moe.nea.firmament.events.HandledScreenPushREIEvent
import moe.nea.firmament.features.inventory.storageoverlay.StorageOverlayScreen
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.repo.ItemListChoice
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.skyblockId

class FirmamentReiPlugin : REIClientPlugin {
	companion object {
		val SKYBLOCK_ITEM_TYPE_ID = Firmament.identifier("skyblockitems")

		/** The list of the normal game has more than a thousand items without a name of their own, one of SkyBlock hardly any. */
		private const val NORMAL_ITEMS = 100

		/** REI puts a button next to every page and cannot be talked out of it. Here nobody sees it. */
		private val NOWHERE = Rectangle(-20, -20, 10, 10)
	}

	/** After everybody else, to see what they have put into the list. */
	override fun getPriority(): Double = 100.0

	/** In the order of the tabs: first where to get an item, then what can be done with it. */
	private val pages: List<SBPage<*>>
		get() = when (ItemList.content) {
			ItemList.Content.NONE -> listOf()
			ItemList.Content.OTHER_MOD -> listOf(SBMobDropRecipe, SBEssenceRecipe, SBReforgeRecipe)
			ItemList.Content.OURS -> listOf(
				SBCraftingRecipe,
				SBForgeRecipe,
				SBShopRecipe,
				SBMobDropRecipe,
				SBKatRecipe,
				SBEssenceRecipe,
				SBReforgeRecipe,
				SBLookUpPage,
			)
		}

	/** The first thing to be filled. The pages follow what is decided here. */
	override fun registerEntries(registry: EntryRegistry) {
		val wanted = ItemList.wanted()
		ItemList.source = wanted
		if (wanted != null) ItemList.filledByOtherMod = registry.entryStacks
			.filter { (it.value as? ItemStack)?.has(DataComponents.CUSTOM_NAME) == false }
			.limit(NORMAL_ITEMS.toLong())
			.count() < NORMAL_ITEMS
		ItemList.content = when {
			wanted == null || !RepoManager.itemData.loaded -> ItemList.Content.NONE
			wanted.choice == ItemListChoice.AUTOMATIC && ItemList.filledByOtherMod == true -> ItemList.Content.OTHER_MOD
			else -> ItemList.Content.OURS
		}
		if (ItemList.content != ItemList.Content.OURS) return
		registry.removeEntryIf { true }
		registry.addEntries(
			ItemOrder.sort(RepoManager.neuRepo.items.items.values).map { SBItemEntryDefinition.getEntry(it.skyblockId) }
		)
	}

	override fun registerCollapsibleEntries(registry: CollapsibleEntryRegistry) {
		if (ItemList.content != ItemList.Content.OURS || ItemList.source?.groups != true) return
		RepoManager.neuRepo.constants.parents?.parents?.forEach { (parent, children) ->
			val name = RepoManager.getNEUItem(SkyblockId(parent))?.let { ItemOrder.splitLevel(ItemOrder.nameOf(it)).first }
			registry.group(
				Firmament.identifier(SkyblockId(parent).identifier.path),
				Component.literal(name ?: parent),
				(children + parent).map { SBItemEntryDefinition.getEntry(SkyblockId(it)) }
			)
		}
	}

	override fun registerCategories(registry: CategoryRegistry) {
		pages.forEach { register(registry, it) }
	}

	private fun <T : Any> register(registry: CategoryRegistry, page: SBPage<T>) = registry.add(page) {
		if (page != SBCraftingRecipe) it.setPlusButtonArea { NOWHERE }
	}

	override fun registerDisplays(registry: DisplayRegistry) {
		pages.forEach { register(registry, it) }
	}

	private fun <T : Any> register(registry: DisplayRegistry, page: SBPage<T>) =
		registry.registerDisplayGenerator<SBDisplay<T>>(page.categoryIdentifier, page)

	override fun registerTransferHandlers(registry: TransferHandlerRegistry) {
		registry.register(CraftingButton)
	}

	override fun registerExclusionZones(zones: ExclusionZones) {
		zones.register(AbstractContainerScreen::class.java) { HandledScreenPushREIEvent.publish(HandledScreenPushREIEvent(it)).rectangles }
		zones.register(StorageOverlayScreen::class.java) { it.getBounds() }
	}

	override fun registerScreens(registry: ScreenRegistry) {
		registry.registerDecider(object : OverlayDecider {
			override fun <R : Screen?> isHandingScreen(screen: Class<R>?): Boolean {
				return screen == StorageOverlayScreen::class.java
			}

			override fun <R : Screen?> shouldScreenBeOverlaid(screen: R): InteractionResult {
				return InteractionResult.SUCCESS
			}
		})
		registry.registerFocusedStack(SkyblockItemIdFocusedStackProvider)
	}
}
