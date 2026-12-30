package moe.nea.firmament.compat.rei

import me.shedaniel.math.FloatingDimension
import me.shedaniel.math.Point
import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.gui.compat.GuiGraphics
import me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.world.entity.LivingEntity
import moe.nea.firmament.gui.entity.EntityRenderer
import moe.nea.firmament.util.ErrorUtil


class EntityWidget(
	private val entity: LivingEntity,
	private val point: Point,
	private val size: FloatingDimension,
) : WidgetWithBounds() {
	override fun children(): List<GuiEventListener> {
		return emptyList()
	}

	private var hasErrored = false

	override fun render(context: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
		if (hasErrored) return
		try {
			EntityRenderer.renderEntity(
				entity,
				context,
				point.x, point.y,
				size.width, size.height,
				mouseX.toDouble(),
				mouseY.toDouble())
		} catch (ex: Exception) {
			ErrorUtil.softError("Failed to render constructed entity: $entity", ex)
			hasErrored = true
		}
	}

	override fun getBounds(): Rectangle {
		return Rectangle(point, size)
	}
}
