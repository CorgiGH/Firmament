package moe.nea.firmament.compat.rei.recipes

import io.github.moulberry.repo.data.NEUForgeRecipe
import me.shedaniel.rei.api.client.gui.Renderer
import me.shedaniel.rei.api.client.gui.widgets.Widgets
import me.shedaniel.rei.api.common.util.EntryStacks
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds
import net.minecraft.world.level.block.Blocks
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.tr

object SBForgeRecipe : SBRecipePage<NEUForgeRecipe>(
	"forge_recipe",
	tr("firmament.category.forge", "Forge"),
	116,
	NEUForgeRecipe::class.java
) {
	override fun getIcon(): Renderer = EntryStacks.of(Blocks.FURNACE)

	override fun PageBuilder.build(content: NEUForgeRecipe) {
		val fireX = 48
		val fireY = 38
		add(Widgets.createBurningFire(at(fireX, fireY)).animationDurationTicks(25.0))
		val inputs = content.inputs.mapNotNull { SBItemStack(it) }
		val radius = if (inputs.size == 1) 18 else 30
		inputs.forEachIndexed { index, item ->
			// All around the fire, the first one above it.
			val angle = PI * 2 * index / inputs.size - PI / 2
			slot(fireX + (cos(angle) * radius).roundToInt(), fireY + (sin(angle) * radius).roundToInt(), item).markInput()
		}
		arrow(98, fireY)
		SBItemStack(content.outputStack)?.let { result(138, fireY, it) }

		val time = tr(
			"firmament.recipe.forge.time",
			"Takes ${FirmFormatters.formatTimespan(content.duration.seconds)} in the Forge"
		)
		needs(content.extraText, bottom = 91)
		centered(102, time).tooltip(tr("firmament.recipe.forge.quick", "Shorter with the Quick Forge perk."))
	}
}
