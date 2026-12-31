package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUMobDropRecipe
import io.github.moulberry.repo.data.NEURecipe
import me.shedaniel.math.FloatingDimension
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.common.util.EntryStacks
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.Items
import moe.nea.firmament.compat.rei.EntityWidget
import moe.nea.firmament.gui.entity.EntityRenderer
import moe.nea.firmament.repo.RecipeText
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.removeColorCodes
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.trResolved

object SBMobDropRecipe : SBPage<SBMobDropRecipe.Drops>("mob_drop_recipe", tr("firmament.category.drops", "Mob drops"), 126) {
	/** Some of the things that a monster drops. A few monsters drop more than fits on one page. */
	data class Drops(
		val recipe: NEUMobDropRecipe,
		val drops: List<NEUMobDropRecipe.Drop>,
		val part: Int,
		val parts: Int,
	)

	private const val ROWS = 5
	private const val COLUMNS = 2

	override fun getIcon(): Renderer = EntryStacks.of(Items.DIAMOND_SWORD)

	/** From which monster it drops most often comes first. */
	override fun waysToGet(item: SBItemStack): List<Drops> {
		fun chance(recipe: NEUMobDropRecipe) =
			recipe.drops.filter { it.isFor(item.skyblockId) }.maxOfOrNull { RecipeText.percent(it.chance) ?: 0.0 } ?: 0.0
		return drops(RepoManager.getRecipesFor(item.skyblockId)).sortedByDescending(::chance)
			.flatMap { recipe -> split(recipe).sortedByDescending { part -> part.drops.any { it.isFor(item.skyblockId) } } }
			.plus(usesOf(item))
	}

	/** Monsters are items in the list as well. */
	override fun usesOf(item: SBItemStack): List<Drops> = drops(item.neuItem?.recipes.orEmpty()).flatMap(::split)

	private fun drops(recipes: Collection<NEURecipe>) = recipes.filterIsInstance<NEUMobDropRecipe>()
	private fun NEUMobDropRecipe.Drop.isFor(item: SkyblockId) = dropItem.skyblockId == item

	private fun split(recipe: NEUMobDropRecipe): List<Drops> {
		val parts = recipe.drops.sortedByDescending { RecipeText.percent(it.chance) ?: -1.0 }.chunked(ROWS * COLUMNS)
		return parts.mapIndexed { index, drops -> Drops(recipe, drops, index + 1, parts.size) }
	}

	override fun inputs(content: Drops) = listOfNotNull(content.recipe.dropsFrom?.let { SBItemStack(it.skyblockId) })
	override fun outputs(content: Drops) = content.drops.mapNotNull { SBItemStack(it.dropItem) }

	override fun PageBuilder.build(content: Drops) {
		val recipe = content.recipe
		text(PageBuilder.MARGIN, 6, Component.literal(title(content)))
		text(PageBuilder.MARGIN, 16, Component.literal(worth(recipe)), Ink.SOFT)

		val entity = entityFor(recipe)
		if (entity != null) add(EntityWidget(entity, at(4, 28), FloatingDimension(36.0, 92.0)))
		else inputs(content).forEach { slot(14, 60, it).disableBackground() }
		tooltip(4, 28, 36, 92, details(recipe))

		content.drops.forEachIndexed { index, drop ->
			val x = 44 + index % COLUMNS * 68
			val y = 28 + index / COLUMNS * 19
			val chance: String? = drop.chance
			val lore = drop.extra.orEmpty().map { Component.literal(it) } +
				listOfNotNull(chance?.let { trResolved("firmament.recipe.mobs.drops", it) })
			SBItemStack(drop.dropItem)?.let { slot(x, y, it.copy(extraLore = lore)).markOutput() }
			text(x + 20, y + 4, Component.literal(RecipeText.shortChance(chance)))
		}
	}

	private fun title(content: Drops): String {
		val part = if (content.parts == 1) ""
		else " " + tr("firmament.recipe.mobs.part", "(${content.part} of ${content.parts})").string
		val width = PageBuilder.WIDTH - 2 * PageBuilder.MARGIN - PageBuilder.textWidth(Component.literal(part))
		return PageBuilder.cut(content.recipe.name.removeColorCodes(), width) + part
	}

	private fun worth(recipe: NEUMobDropRecipe): String = listOfNotNull(
		recipe.level.takeIf { it > 0 }?.let { tr("firmament.recipe.mobs.level", "Level $it").string },
		recipe.coins.takeIf { it > 0 }?.let {
			tr("firmament.recipe.mobs.worth", "${FirmFormatters.formatCommas(it)} coins").string
		},
	).joinToString(" · ")

	private fun entityFor(recipe: NEUMobDropRecipe): LivingEntity? =
		if (recipe.render.startsWith("@")) EntityRenderer.constructEntity(Identifier.parse(recipe.render.substring(1)))
		else EntityRenderer.applyModifiers(recipe.render, listOf())

	private fun details(recipe: NEUMobDropRecipe): List<Component> = buildList {
		add(Component.literal(recipe.name))
		mapOf(
			"coins" to recipe.coins,
			"combat" to recipe.combatExperience,
			"alchemy" to recipe.alchemyExperience,
			"farming" to recipe.farmingExperience,
			"taming" to recipe.tamingExperience,
			"foraging" to recipe.foragingExperience,
			"carpentry" to recipe.carpentryExperience,
			"fishing" to recipe.fishingExperience,
			"runecrafting" to recipe.runecraftingExperience,
			"mining" to recipe.miningExperience,
			"enchanting" to recipe.enchantingExperience,
			"exp" to recipe.experienceOrbs,
		).forEach { (key, amount) -> if (amount > 0) add(trResolved("firmament.recipe.mobs.$key", amount)) }
		recipe.extra.orEmpty().mapTo(this) { Component.literal(it) }
	}
}
