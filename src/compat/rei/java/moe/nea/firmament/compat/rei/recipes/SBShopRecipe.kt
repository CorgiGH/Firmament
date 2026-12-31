package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUItem
import io.github.moulberry.repo.data.NEUNpcShopRecipe
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.common.util.EntryStacks
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Items
import moe.nea.firmament.features.world.NavigableWaypoint
import moe.nea.firmament.features.world.NavigationHelper
import moe.nea.firmament.features.world.asPositionView
import moe.nea.firmament.repo.RecipeText
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.WarpUtil
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr

object SBShopRecipe : SBRecipePage<NEUNpcShopRecipe>(
	"npc_shopping",
	tr("firmament.category.shop", "Sold by"),
	90,
	NEUNpcShopRecipe::class.java
) {
	private const val TITLE_WIDTH = PageBuilder.WIDTH - 28 - PageBuilder.MARGIN

	override fun getIcon(): Renderer = EntryStacks.of(Items.EMERALD)

	/** Sellers are items in the list as well. */
	override fun waysToGet(item: SBItemStack): List<NEUNpcShopRecipe> =
		super.waysToGet(item) + sorted(item.neuItem?.recipes.orEmpty())

	override fun inputs(content: NEUNpcShopRecipe) =
		listOf(SBItemStack(content.isSoldBy.skyblockId)) + super.inputs(content)

	override fun PageBuilder.build(content: NEUNpcShopRecipe) {
		val seller = content.isSoldBy
		slot(8, 7, SBItemStack(seller.skyblockId)).disableBackground().unmarkInputOrOutput()
		val title = tr("firmament.recipe.shop.seller", "Sold by ${RecipeText.sellerName(seller.displayName)}")
		text(28, 6, Component.literal(PageBuilder.cut(title.string, TITLE_WIDTH)))
		text(28, 16, placeOf(seller), Ink.SOFT)

		val costs = content.cost.mapNotNull { SBItemStack(it) }
		// Costs, arrow and result stand in the middle of the page together.
		val width = minOf(costs.size, 4) * 18
		val left = (PageBuilder.WIDTH - width - 70) / 2
		grid(left, 47, 4, costs)
		arrow(left + width + 8, 38)
		SBItemStack(content.result)?.let { result(left + width + 47, 39, it) }

		if (hasPlace(seller)) placeButtons(seller)
	}

	private fun hasPlace(seller: NEUItem) =
		!seller.island.isNullOrBlank() && RepoManager.neuRepo.constants.islands != null

	/** Next to the name of a long island there is no room for more. The button shows the way anyway. */
	private fun placeOf(seller: NEUItem): Component {
		if (!hasPlace(seller)) return tr("firmament.recipe.shop.nowhere", "Place unknown")
		val island = NavigableWaypoint.NPCWaypoint(seller).island.userFriendlyName
		val exact = Component.literal("$island · ${seller.x} ${seller.y} ${seller.z}")
		return if (PageBuilder.textWidth(exact) <= TITLE_WIDTH) exact
		else Component.literal(PageBuilder.cut(island, TITLE_WIDTH))
	}

	private fun PageBuilder.placeButtons(seller: NEUItem) {
		val place = NavigableWaypoint.NPCWaypoint(seller)
		val show = tr("firmament.recipe.shop.show", "Show me the way")
		val remove = tr("firmament.recipe.shop.remove", "Remove marker")
		fun label() = if (NavigationHelper.targetWaypoint == place) remove else show
		val width = maxOf(PageBuilder.textWidth(show), PageBuilder.textWidth(remove)) + 12
		button(PageBuilder.MARGIN, 69, width, label()) {
			if (NavigationHelper.targetWaypoint == place) {
				NavigationHelper.targetWaypoint = null
				it.text = label()
			} else {
				NavigationHelper.targetWaypoint = place
				MC.player?.closeContainer()
			}
		}
		if (WarpUtil.findNearestWarp(place.island, place.position.asPositionView()) == null) return
		val warp = tr("firmament.recipe.shop.warp", "Warp close")
		val x = PageBuilder.MARGIN + width + 4
		button(x, 69, PageBuilder.WIDTH - PageBuilder.MARGIN - x, warp) {
			NavigationHelper.targetWaypoint = place
			MC.player?.closeContainer()
			NavigationHelper.tryWarpNear()
		}
	}
}
