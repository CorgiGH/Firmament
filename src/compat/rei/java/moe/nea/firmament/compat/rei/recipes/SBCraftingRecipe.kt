package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUCraftingRecipe
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.common.util.EntryStacks
import net.minecraft.network.chat.Component
import net.minecraft.world.level.block.Blocks
import moe.nea.firmament.repo.RecipeText
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr

object SBCraftingRecipe : SBRecipePage<NEUCraftingRecipe>(
	"crafting_recipe",
	tr("firmament.category.crafting", "Crafting"),
	80,
	NEUCraftingRecipe::class.java
) {
	override fun getIcon(): Renderer = EntryStacks.of(Blocks.CRAFTING_TABLE)

	override fun PageBuilder.build(content: NEUCraftingRecipe) {
		val condition = content.extraText?.ifBlank { null }
			?: RecipeText.slayer(RepoManager.getItemFile(content.output.skyblockId))
		val lines = needs(condition, bottom = 67)
		val top = (72 - lines * 10 - 54) / 2 + 4
		content.inputs.forEachIndexed { index, ingredient ->
			val x = 33 + index % 3 * 18
			val y = top + 1 + index / 3 * 18
			slot(x, y, listOfNotNull(SBItemStack(ingredient))).markInput()
		}
		arrow(92, top + 18)
		SBItemStack(content.output)?.let { result(127, top + 19, it) }
	}
}

/** What the player must have unlocked, in gold at the lower edge. The result is the number of lines. */
fun PageBuilder.needs(text: String?, bottom: Int): Int {
	val condition = RecipeText.condition(text) ?: return 0
	return centeredAbove(bottom, tr("firmament.recipe.needs", "Needs: $condition"), Ink.GOLD)
}
