package moe.nea.firmament.compat.rei.recipes

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.gui.compat.GuiGraphics
import me.shedaniel.rei.api.client.gui.drag.DraggingContext
import me.shedaniel.rei.api.client.gui.drag.component.DraggableComponent
import me.shedaniel.rei.api.client.gui.drag.component.DraggableComponentProviderWidget
import me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds
import kotlin.math.roundToInt
import kotlin.math.sign
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent

/** A handle to pull from the first value to the last one. */
class SliderWidget(
	private val bounds: Rectangle,
	private val values: IntRange,
	private val onChange: (Int) -> Unit,
) : WidgetWithBounds(), DraggableComponentProviderWidget<Unit> {
	private companion object {
		const val HANDLE = 6
	}

	/** REI lets the player drag a whole page into the favorites. Who pulls the handle does not want that. */
	private object NotThePage : DraggableComponent<Unit> {
		override fun getWidth() = 1
		override fun getHeight() = 1
		override fun get() = Unit
	}

	override fun getHovered(context: DraggingContext<Screen>, mouseX: Double, mouseY: Double): DraggableComponent<Unit>? =
		NotThePage.takeIf { containsMouse(mouseX, mouseY) }

	private var value = values.first
	private var isPulled = false

	override fun getBounds() = bounds
	override fun children() = listOf<GuiEventListener>()

	override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
		val way = (bounds.width - HANDLE) * (value - values.first) / (values.last - values.first)
		val handle = bounds.x + way
		val isPointed = isPulled || containsMouse(mouseX, mouseY)
		graphics.fill(bounds.x, bounds.centerY - 2, bounds.maxX, bounds.centerY + 2, 0xFF373737.toInt())
		graphics.fill(bounds.x + 1, bounds.centerY - 1, handle, bounds.centerY + 1, 0xFF5BD66B.toInt())
		graphics.fill(handle, bounds.y, handle + HANDLE, bounds.maxY, 0xFF000000.toInt())
		graphics.fill(handle + 1, bounds.y + 1, handle + HANDLE - 1, bounds.maxY - 1, if (isPointed) -1 else 0xFFC6C6C6.toInt())
		if (isPointed) graphics.requestCursor(CursorTypes.RESIZE_EW)
	}

	private fun change(newValue: Int) {
		val allowed = newValue.coerceIn(values)
		if (allowed == value) return
		value = allowed
		onChange(allowed)
	}

	private fun pullTo(mouseX: Double) {
		val part = (mouseX - bounds.x - HANDLE / 2) / (bounds.width - HANDLE)
		change(values.first + (part * (values.last - values.first)).roundToInt())
	}

	override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !containsMouse(event.x(), event.y())) return false
		isPulled = true
		pullTo(event.x())
		return true
	}

	override fun mouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
		if (isPulled) pullTo(event.x())
		return isPulled
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean {
		isPulled = false
		return false
	}

	override fun mouseScrolled(mouseX: Double, mouseY: Double, amountX: Double, amountY: Double): Boolean {
		if (!containsMouse(mouseX, mouseY)) return false
		change(value + amountY.sign.toInt())
		return true
	}
}
