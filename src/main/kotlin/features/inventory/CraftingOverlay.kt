package moe.nea.firmament.features.inventory

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.platform.cursor.CursorTypes
import io.github.moulberry.repo.data.NEUCraftingRecipe
import io.github.moulberry.repo.data.NEUIngredient
import me.shedaniel.math.Rectangle
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenClickEvent
import moe.nea.firmament.events.HandledScreenForegroundEvent
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.mixins.accessor.AccessorHandledScreen
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.skyblockId
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString

/** Shows on Hypixel's crafting table what goes where. The player still puts everything in. */
object CraftingOverlay {
	private val slots = listOf(
		10, 11, 12,
		19, 20, 21,
		28, 29, 30,
	)
	private const val CLOSE = 9

	private var recipe: NEUCraftingRecipe? = null
	private var screen: AbstractContainerScreen<*>? = null

	/** The help comes back if the crafting table is opened again soon, but not hours later. */
	private var lastUse = TimeMark.farPast()
	private var patience = 5.seconds

	val identifier: String
		get() = "crafting-overlay"

	/** Skyblocker and texture packs may draw this window in their own way. */
	fun isCraftingTable(screen: Screen?): Boolean =
		screen is AbstractContainerScreen<*> && screen.menu is ChestMenu && screen.title.unformattedString.trim() == "Craft Item"

	/** Shows the help for this recipe. False if the crafting table has to be opened for it first. */
	fun start(recipe: NEUCraftingRecipe, openScreen: AbstractContainerScreen<*>?): Boolean {
		this.recipe = recipe
		lastUse = TimeMark.now()
		patience = 5.seconds
		screen = openScreen?.takeIf(::isCraftingTable)
		if (screen == null) MC.sendCommand("craft")
		return screen != null
	}

	private fun stop() {
		recipe = null
		screen = null
	}

	@Subscribe
	fun onScreenChange(event: ScreenChangeEvent) {
		if (recipe == null || !isCraftingTable(event.new)) return
		if (lastUse.passedTime() > patience) stop()
		else screen = event.new as AbstractContainerScreen<*>
	}

	private enum class Fit { RIGHT, TOO_FEW, WRONG }

	private fun compare(expected: NEUIngredient, actual: ItemStack): Fit {
		val wanted = if (expected.itemId == NEUIngredient.NEU_SENTINEL_EMPTY) 0 else expected.amount.toInt()
		if (actual.isEmpty) return if (wanted == 0) Fit.RIGHT else Fit.TOO_FEW
		if (wanted == 0 || actual.accessor().skyBlockId != expected.skyblockId) return Fit.WRONG
		return if (actual.count < wanted) Fit.TOO_FEW else Fit.RIGHT
	}

	private fun isReady(screen: AbstractContainerScreen<*>, recipe: NEUCraftingRecipe): Boolean {
		val container = (screen.menu as ChestMenu).container
		return slots.withIndex().all { (index, slot) -> compare(recipe.inputs[index], container.getItem(slot)) == Fit.RIGHT }
	}

	@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
	@Subscribe
	fun onSlotRender(event: SlotRenderEvents.After) {
		val recipe = recipe ?: return
		val slot = event.slot
		if (slot.container !== (screen?.menu as? ChestMenu)?.container) return
		val expected = recipe.inputs[slots.indexOf(slot.containerSlot).takeIf { it >= 0 } ?: return]
		when (compare(expected, slot.item)) {
			Fit.RIGHT -> {}
			Fit.WRONG -> event.context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x80FF0000.toInt())
			Fit.TOO_FEW -> {
				if (slot.item.isEmpty) {
					val item = SBItemStack(expected)?.asImmutableItemStack()?.upgrade() ?: return
					event.context.item(item, slot.x, slot.y)
					event.context.nextStratum()
					event.context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x908B8B8B.toInt())
				}
				val missing = expected.amount.toInt() - slot.item.count
				// The number of what is already there stands at the lower edge.
				val (text, y, color) =
					if (slot.item.isEmpty) Triple("$missing", slot.y + 9, Theme.TEXT)
					else Triple("+$missing", slot.y, Theme.GOLD)
				event.context.text(MC.font, text, slot.x + 17 - MC.font.width(text), y, color, true)
			}
		}
	}

	/** The name of an item that is missing, for whoever does not know it by its picture. */
	@Subscribe
	fun onForeground(event: HandledScreenForegroundEvent) {
		val recipe = recipe ?: return
		if (event.screen !== screen) return
		val slot = (event.screen as AccessorHandledScreen).focusedSlot_Firmament ?: return
		if (slot.container !== (event.screen.menu as ChestMenu).container || !slot.item.isEmpty) return
		val expected = recipe.inputs[slots.indexOf(slot.containerSlot).takeIf { it >= 0 } ?: return]
		val item = RepoManager.getNEUItem(expected.skyblockId) ?: return
		val text = Component.literal("${expected.amount.toInt()}x ${ItemOrder.nameOf(item)}")
		event.context.setTooltipForNextFrame(MC.font, text, event.mouseX, event.mouseY)
	}

	private fun title(screen: AbstractContainerScreen<*>, recipe: NEUCraftingRecipe): Pair<String, Int> =
		if (isReady(screen, recipe)) tr("firmament.crafting-help.ready", "Ready. Take it out on the right.").string to Theme.ON
		else {
			val name = RepoManager.getNEUItem(recipe.output.skyblockId)?.let(ItemOrder::nameOf) ?: recipe.output.itemId
			tr("firmament.crafting-help.making", "Making: $name").string to Theme.TEXT
		}

	/** The line above the window. */
	private fun titleBar(screen: AbstractContainerScreen<*>): Rectangle {
		val window = screen as AccessorHandledScreen
		return Rectangle(window.x_Firmament, maxOf(window.y_Firmament - 14, 0), window.backgroundWidth_Firmament, 13)
	}

	private fun closeButton(bar: Rectangle) = Rectangle(bar.maxX - CLOSE - 2, bar.y + 2, CLOSE, CLOSE)

	@Subscribe
	fun drawTitle(event: ScreenRenderPostEvent) {
		val recipe = recipe ?: return
		val screen = screen?.takeIf { it === event.screen } ?: return
		lastUse = TimeMark.now()
		patience = 2.minutes
		val graphics = event.drawContext
		val bar = titleBar(screen)
		val close = closeButton(bar)
		val (text, color) = title(screen, recipe)
		graphics.nextStratum()
		graphics.fill(bar.x, bar.y, bar.maxX, bar.maxY, Theme.PANEL)
		graphics.text(MC.font, MC.font.plainSubstrByWidth(text, close.x - bar.x - 8), bar.x + 4, bar.y + 3, color, false)
		val pointed = close.contains(event.mouseX, event.mouseY)
		graphics.text(MC.font, "x", close.x + 2, close.y, if (pointed) Theme.TEXT else Theme.SOFT, false)
		if (pointed) graphics.requestCursor(CursorTypes.POINTING_HAND)
	}

	@Subscribe
	fun click(event: HandledScreenClickEvent) {
		val screen = screen?.takeIf { it === event.screen } ?: return
		if (recipe == null || event.button != InputConstants.MOUSE_BUTTON_LEFT) return
		if (!closeButton(titleBar(screen)).contains(event.mouseX, event.mouseY)) return
		event.cancel()
		Ui.clickSound()
		stop()
	}
}
