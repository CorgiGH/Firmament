package moe.nea.firmament.compat.rei

import io.github.moulberry.repo.data.NEUCraftingRecipe
import me.shedaniel.rei.api.client.gui.widgets.Tooltip
import me.shedaniel.rei.api.client.registry.transfer.TransferHandler
import moe.nea.firmament.compat.rei.recipes.SBDisplay
import moe.nea.firmament.features.inventory.CraftingOverlay
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.grey
import moe.nea.firmament.util.guessRecipeId
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.white

/** The + next to a crafting recipe. */
object CraftingButton : TransferHandler {
	/** Hypixel's own page for a recipe. It has none for the recipes of the normal game. */
	@OptIn(ExpensiveItemCacheApi::class)
	private fun pageOf(recipe: NEUCraftingRecipe): String? =
		RepoManager.getNEUItem(recipe.output.skyblockId)?.takeUnless { it.isVanilla }?.guessRecipeId()

	override fun handle(context: TransferHandler.Context): TransferHandler.Result {
		val recipe = (context.display as? SBDisplay<*>)?.content as? NEUCraftingRecipe
			?: return TransferHandler.Result.createNotApplicable()
		val page = pageOf(recipe)
		var goesBack = false
		if (context.isActuallyCrafting) {
			if (page != null && !context.isStackedCrafting) MC.sendCommand("viewrecipe $page")
			else goesBack = CraftingOverlay.start(recipe, context.containerScreen)
		}
		val tooltip = if (page != null) listOf(
			tr("firmament.crafting-button.page", "Open this recipe at Hypixel").white(),
			tr("firmament.crafting-button.page.what", "There you press Supercraft. Nothing is made before that.").grey(),
			tr("firmament.crafting-button.page.shift", "Shift + click: show me where the items go on the crafting table").grey(),
		) else listOf(
			tr("firmament.crafting-button.help", "Show me where the items go").white(),
			tr("firmament.crafting-button.help.what", "Opens the crafting table. You put the items in yourself.").grey(),
		)
		return TransferHandler.Result.createSuccessful()
			.overrideTooltipRenderer { point, sink -> sink.accept(Tooltip.create(point, tooltip)) }
			// Otherwise the page stays until the server opens the next window.
			.blocksFurtherHandling(goesBack)
	}
}
