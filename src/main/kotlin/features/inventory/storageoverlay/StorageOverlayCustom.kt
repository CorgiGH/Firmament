package moe.nea.firmament.features.inventory.storageoverlay

import me.shedaniel.math.Point
import me.shedaniel.math.Rectangle
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.Slot
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.accessors.castAccessor
import moe.nea.firmament.util.customgui.CustomGui
import moe.nea.firmament.util.customgui.customGui

class StorageOverlayCustom(
	val handler: StorageBackingHandle,
	val screen: ContainerScreen,
	val overview: StorageOverlayScreen,
) : CustomGui() {
	private val vanillaWidth = screen.castAccessor().backgroundWidth_Firmament
	private val vanillaHeight = screen.castAccessor().backgroundHeight_Firmament

	/** Between two pages, [screen] shows one that the server has already closed. */
	val isMenuOpen get() = MC.player?.containerMenu === screen.menu

	/** Gives the menu back the size and place of an ordinary one. */
	fun detach() {
		val accessor = screen.castAccessor()
		accessor.backgroundWidth_Firmament = vanillaWidth
		accessor.backgroundHeight_Firmament = vanillaHeight
		screen.customGui = null
	}

	override fun getBounds(): List<Rectangle> {
		return overview.getBounds()
	}

	override fun afterSlotRender(context: GuiGraphicsExtractor, slot: Slot) {
		if (slot.container !is Inventory)
			context.disableScissor()
	}

	override fun beforeSlotRender(context: GuiGraphicsExtractor, slot: Slot) {
		if (slot.container !is Inventory)
			overview.createScissors(context)
	}

	/** The menu gets the size of the whole window, which is what other mods put their tabs and buttons around. */
	private fun takeSize() {
		val accessor = screen.castAccessor()
		val measurements = overview.measurements
		accessor.x_Firmament = measurements.x
		accessor.y_Firmament = measurements.y
		accessor.backgroundWidth_Firmament = measurements.totalWidth
		accessor.backgroundHeight_Firmament = measurements.totalHeight
	}

	override fun onInit() {
		overview.width = screen.width
		overview.height = screen.height
		overview.showing((handler as? StorageBackingHandle.Page)?.storagePageSlot)
		overview.relayout()
		takeSize()
		overview.attach(screen)
	}

	override fun isPointOverSlot(slot: Slot, xOffset: Int, yOffset: Int, pointX: Double, pointY: Double): Boolean {
		if (!super.isPointOverSlot(slot, xOffset, yOffset, pointX, pointY))
			return false
		if (slot.container !is Inventory) {
			if (!overview.getScrollPanelInner().contains(pointX, pointY))
				return false
		}
		return true
	}

	override fun shouldDrawForeground(): Boolean {
		return false
	}

	/** What was clicked counts as open at once, but until it is, the items would still go into the old page. */
	override fun canMoveItems(): Boolean {
		return !overview.isWaitingForPage
	}

	override fun mouseReleased(click: MouseButtonEvent): Boolean {
		return overview.releaseKnob()
	}

	override fun mouseDragged(click: MouseButtonEvent, offsetX: Double, offsetY: Double): Boolean {
		return overview.drag(click)
	}

	override fun keyPressed(input: KeyEvent): Boolean {
		return overview.typeKey(input)
	}

	override fun mouseClick(click: MouseButtonEvent, doubled: Boolean): Boolean {
		return overview.press(click)
	}

	override fun render(drawContext: GuiGraphicsExtractor, delta: Float, mouseX: Int, mouseY: Int) {
		if (!isMenuOpen) overview.closeWhenNothingComes(screen)
		hideCoveredWidgets()
		overview.draw(
			drawContext,
			mouseX,
			mouseY,
			// Until its items come the page shows what was in it the last time.
			if (StorageOverlay.hasItems(screen.menu)) screen.menu.slots.take(screen.menu.rowCount * 9).drop(9) else null,
			Point(screen.castAccessor().x_Firmament, screen.castAccessor().y_Firmament)
		)
	}

	/** Buttons other mods put into the middle of the menu would lie on top of our pages. */
	private fun hideCoveredWidgets() {
		val bounds = getBounds()
		for (widget in Screens.getWidgets(screen)) {
			if (overview.isOurs(widget)) continue
			if (StorageLayout.covers(bounds, Rectangle(widget.x, widget.y, widget.width, widget.height)))
				widget.visible = false
		}
	}

	override fun moveSlot(slot: Slot) {
		// The menu reads its place right after moving the slots, so this is the last moment to change it.
		if (slot.index == 0) {
			overview.relayout()
			takeSize()
		}
		val index = slot.containerSlot
		if (slot.container is Inventory && index in 0..<36) {
			val (x, y) = overview.getPlayerInventorySlotPosition(index)
			slot.x = x - screen.castAccessor().x_Firmament
			slot.y = y - screen.castAccessor().y_Firmament
		} else {
			slot.x = -100000
			slot.y = -100000
		}
	}

	override fun mouseScrolled(
		mouseX: Double,
		mouseY: Double,
		horizontalAmount: Double,
		verticalAmount: Double
	): Boolean {
		return overview.scrollBy(verticalAmount)
	}
}
