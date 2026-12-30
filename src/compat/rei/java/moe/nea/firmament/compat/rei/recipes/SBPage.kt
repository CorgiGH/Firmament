package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEURecipe
import java.util.Optional
import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.gui.widgets.Widget
import me.shedaniel.rei.api.client.registry.display.DisplayCategory
import me.shedaniel.rei.api.client.registry.display.DynamicDisplayGenerator
import me.shedaniel.rei.api.common.category.CategoryIdentifier
import me.shedaniel.rei.api.common.display.Display
import me.shedaniel.rei.api.common.display.DisplaySerializer
import me.shedaniel.rei.api.common.entry.EntryIngredient
import me.shedaniel.rei.api.common.entry.EntryStack
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import moe.nea.firmament.Firmament
import moe.nea.firmament.compat.rei.asSkyBlockItem
import moe.nea.firmament.compat.rei.entryOf
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.skyblockId

/** One page about [content], for example about one recipe. */
class SBDisplay<T : Any>(private val page: SBPage<T>, val content: T) : Display {
	override fun getCategoryIdentifier(): CategoryIdentifier<*> = page.categoryIdentifier
	override fun getInputEntries(): List<EntryIngredient> = page.inputs(content).map { EntryIngredient.of(entryOf(it)) }
	override fun getOutputEntries(): List<EntryIngredient> = page.outputs(content).map { EntryIngredient.of(entryOf(it)) }

	/** Data packs of the normal game have nothing to do with our pages. */
	override fun getDisplayLocation(): Optional<Identifier> = Optional.empty()

	/** Never travels through the network. */
	override fun getSerializer(): DisplaySerializer<out Display>? = null
}

/** A kind of page, which is a tab at the top of the window. */
abstract class SBPage<T : Any>(
	id: String,
	private val title: Component,
	private val height: Int,
) : DisplayCategory<SBDisplay<T>>, DynamicDisplayGenerator<SBDisplay<T>> {
	private val id: CategoryIdentifier<SBDisplay<T>> = CategoryIdentifier.of(Firmament.MOD_ID, id)

	/** What to show for "how do I get this". */
	abstract fun waysToGet(item: SBItemStack): List<T>

	/** What to show for "what is this used for". */
	abstract fun usesOf(item: SBItemStack): List<T>

	abstract fun inputs(content: T): List<SBItemStack>
	abstract fun outputs(content: T): List<SBItemStack>
	abstract fun PageBuilder.build(content: T)

	override fun getCategoryIdentifier() = id
	override fun getTitle() = title
	override fun getDisplayHeight() = height

	/** The same for all, so that the window has the same size for every item. */
	override fun getDisplayWidth(display: SBDisplay<T>) = PageBuilder.WIDTH

	override fun setupDisplay(display: SBDisplay<T>, bounds: Rectangle): List<Widget> =
		PageBuilder(bounds).apply { build(display.content) }.widgets

	override fun getRecipeFor(entry: EntryStack<*>) = pagesFor(entry, ::waysToGet)
	override fun getUsageFor(entry: EntryStack<*>) = pagesFor(entry, ::usesOf)

	private fun pagesFor(entry: EntryStack<*>, find: (SBItemStack) -> List<T>): Optional<List<SBDisplay<T>>> =
		Optional.ofNullable(entry.asSkyBlockItem()?.let(find)?.map { SBDisplay(this, it) })
}

/** A kind of page for one kind of recipe in the item data. */
abstract class SBRecipePage<T : NEURecipe>(
	id: String,
	title: Component,
	height: Int,
	private val type: Class<T>,
) : SBPage<T>(id, title, height) {
	override fun waysToGet(item: SBItemStack) = sorted(RepoManager.getRecipesFor(item.skyblockId))
	override fun usesOf(item: SBItemStack) = sorted(RepoManager.getUsagesFor(item.skyblockId))

	protected fun sorted(recipes: Collection<NEURecipe>): List<T> =
		ItemOrder.sortBy(recipes.filterIsInstance(type)) { recipe ->
			recipe.allOutputs.firstOrNull()?.let { RepoManager.getNEUItem(it.skyblockId) }
		}

	override fun inputs(content: T) = content.allInputs.mapNotNull { SBItemStack(it) }
	override fun outputs(content: T) = content.allOutputs.mapNotNull { SBItemStack(it) }
}
