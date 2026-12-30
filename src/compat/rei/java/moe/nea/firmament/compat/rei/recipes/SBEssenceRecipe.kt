package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUIngredient
import me.shedaniel.rei.api.client.gui.Renderer
import moe.nea.firmament.compat.rei.entryOf
import moe.nea.firmament.repo.EssenceRecipeProvider.EssenceUpgradeRecipe
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.tr

/** One more star on an item. [item] is the one that the player pointed at, with everything that is on it. */
data class EssenceUpgrade(val recipe: EssenceUpgradeRecipe, val item: SBItemStack)

object SBEssenceRecipe : SBPage<EssenceUpgrade>(
	"essence_upgrade",
	tr("firmament.category.essence", "Essence upgrades"),
	66
) {
	override fun getIcon(): Renderer = entryOf(SBItemStack(SkyblockId("ESSENCE_WITHER")))

	override fun waysToGet(item: SBItemStack): List<EssenceUpgrade> =
		upgrades(RepoManager.getRecipesFor(item.skyblockId), item)

	override fun usesOf(item: SBItemStack): List<EssenceUpgrade> =
		upgrades(RepoManager.getUsagesFor(item.skyblockId), item)

	private fun upgrades(recipes: Collection<Any>, item: SBItemStack): List<EssenceUpgrade> =
		ItemOrder.sortBy(recipes.filterIsInstance<EssenceUpgradeRecipe>().sortedBy { it.starCountAfter }) {
			RepoManager.getNEUItem(it.itemId)
		}.map { EssenceUpgrade(it, if (it.itemId == item.skyblockId) item else SBItemStack(it.itemId)) }

	private fun costs(content: EssenceUpgrade) = content.recipe.allUpgradeComponents.mapNotNull(::costOf)
	private fun costOf(ingredient: NEUIngredient) = SBItemStack(ingredient)

	override fun inputs(content: EssenceUpgrade) = listOf(content.item) + costs(content)
	override fun outputs(content: EssenceUpgrade) = listOf(content.item)

	override fun PageBuilder.build(content: EssenceUpgrade) {
		val stars = content.recipe.starCountAfter
		val title = if (stars == 1) tr("firmament.recipe.essence.first", "Upgrade to 1 star")
		else tr("firmament.recipe.essence.stars", "Upgrade to $stars stars")
		centered(6, title)
		val middle = 40
		val item = content.item.copy(stackSize = 1)
		slot(9, middle - 8, item.copy(stars = stars - 1)).markInput()
		grid(34, middle, 4, costs(content))
		arrow(112, middle - 9)
		result(148, middle - 8, item.copy(stars = stars))
	}
}
