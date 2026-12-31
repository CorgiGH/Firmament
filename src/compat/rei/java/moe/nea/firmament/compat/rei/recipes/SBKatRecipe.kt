package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUKatUpgradeRecipe
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.common.util.EntryStacks
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds
import net.minecraft.network.chat.Component
import net.minecraft.world.item.Items
import moe.nea.firmament.repo.PetData
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr

object SBKatRecipe : SBRecipePage<NEUKatUpgradeRecipe>(
	"kat_recipe",
	tr("firmament.category.kat", "Upgrade a pet at Kat"),
	106,
	NEUKatUpgradeRecipe::class.java
) {
	override fun getIcon(): Renderer = EntryStacks.of(Items.BONE)

	override fun PageBuilder.build(content: NEUKatUpgradeRecipe) {
		val before = SBItemStack(content.input.skyblockId)
		val after = SBItemStack(content.output.skyblockId)
		val items = content.items.mapNotNull { SBItemStack(it) }
		grid(PageBuilder.CENTER - items.size * 9, 16, maxOf(items.size, 1), items)
		slot(22, 31, before).markInput()
		arrow(PageBuilder.CENTER - 12, 31)
		result(142, 31, after)
		centered(53, tr("firmament.recipe.kat.time", "Takes ${FirmFormatters.formatTimespan(content.seconds.seconds)}"))

		val price = centered(82, priceAt(content, 1))
		showLevel(1, before, after)
		add(SliderWidget(area(PageBuilder.CENTER - 60, 67, 120, 11), 1..100) { level ->
			price.message = priceAt(content, level)
			showLevel(level, before, after)
		})
		centered(93, tr("firmament.recipe.kat.cheaper", "A higher level makes it cheaper."), Ink.SOFT)
	}

	private fun priceAt(recipe: NEUKatUpgradeRecipe, level: Int): Component {
		val coins = FirmFormatters.formatCommas((recipe.coins * (1 - 0.003 * level)).roundToLong())
		return tr("firmament.recipe.kat.price", "Pet level $level: $coins coins")
	}

	/** The pet keeps its experience, which is worth less levels in a better rarity. */
	private fun showLevel(level: Int, before: SBItemStack, after: SBItemStack) {
		val pet = before.getPetData() ?: return
		val betterPet = after.getPetData() ?: return
		val atLevel = PetData.forLevel(pet.petId, pet.rarity, level)
		before.setPetData(atLevel)
		after.setPetData(PetData(betterPet.rarity, betterPet.petId, atLevel.exp))
	}
}
