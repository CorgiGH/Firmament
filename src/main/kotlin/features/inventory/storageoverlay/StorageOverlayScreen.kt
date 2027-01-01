package moe.nea.firmament.features.inventory.storageoverlay

import com.mojang.blaze3d.platform.InputConstants
import java.util.IdentityHashMap
import kotlin.time.Duration.Companion.seconds
import me.shedaniel.math.Point
import me.shedaniel.math.Rectangle
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.fabricmc.fabric.api.event.Event
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.Firmament
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.customgui.customGui
import moe.nea.firmament.util.mc.FakeSlot
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.mc.loreAccordingToNbt
import moe.nea.firmament.util.render.drawGuiTexture
import moe.nea.firmament.util.render.enableScissorWithoutTranslation
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString

/**
 * All storage pages in one window. It stays the same object while the server swaps the menus behind it, so the search
 * stays; it is also a screen of its own until the first menu comes.
 */
@OptIn(RequiresComponents::class)
class StorageOverlayScreen : Screen(Component.literal("")) {

	companion object {
		const val PLAYER_WIDTH = 184
		const val PLAYER_HEIGHT = 91
		const val PLAYER_Y_INSET = 3
		const val SLOT_SIZE = 18
		const val HOTBAR_X = 12
		const val HOTBAR_Y = 67
		const val MAIN_INVENTORY_Y = 9
		const val SCROLL_BAR_HEIGHT = 16
		const val TOP_HEIGHT = 24
		const val BOTTOM = 6
		const val CARD_HEIGHT = 60
		const val WHEEL_STEP = 36

		/** How long to wait for the server, and when to say so. */
		private val PATIENCE = 2.seconds
		private val SLOW = 1.seconds

		private const val WHITE = 0xFFFFFFFF.toInt()
		private const val YELLOW = 0xFFFFFF00.toInt()
		private const val GREY = 0xFFAAAAAA.toInt()
		private const val RED = 0xFFFF5555.toInt()

		/** Kept from one visit to the next. */
		private var scroll = 0

		/** The card that is held in its place on the screen until the player scrolls. */
		private var held: Held? = null

		/** Where the view goes back to after the search, or on the next visit if the window was closed before that. */
		private var beforeSearch: BeforeSearch? = null

		/** Ahead of Skyblocker, so that Ctrl+F is ours in this window. */
		private val firstPhase: Identifier = Firmament.identifier("storage_keys")
	}

	/** [offset] is how far the card of [page] begins below the upper edge of what can be seen, which was [view] high. */
	private class Held(val page: StoragePageSlot, val offset: Int, val view: Int)

	private class BeforeSearch(val scroll: Int, val held: Held?, val open: StoragePageSlot?)

	private class Card(
		val page: StoragePageSlot,
		val inventory: VirtualInventory?,
		val top: Int,
		val column: Int,
		val height: Int,
	)

	inner class Measurements(pageHeights: List<Int>) {
		private val columns = StorageLayout.columns(width, pageHeights.size, ItemList.shownAt)
		val overviewWidth = StorageLayout.panelWidth(columns)
		private val reserved = if (OtherMods.installed("skyblocker")) 28 else 4
		private val contentHeight = StorageLayout.tops(pageHeights, columns).second
		val overviewHeight = (TOP_HEIGHT + contentHeight + 2 + BOTTOM).coerceAtMost(
			maxOf(TOP_HEIGHT + CARD_HEIGHT + BOTTOM, height - 2 * reserved - (PLAYER_HEIGHT - PLAYER_Y_INSET))
		)
		val x = StorageLayout.panelStart(width, columns, ItemList.shownAt)
		val y = maxOf(reserved, (height - overviewHeight - PLAYER_HEIGHT + PLAYER_Y_INSET) / 2)
		val columnCount = columns
		private val hasBar = TOP_HEIGHT + contentHeight + 2 + BOTTOM > overviewHeight
		val gridX = x + StorageLayout.gridStart(columns, hasBar)
		val playerX = x + (overviewWidth - PLAYER_WIDTH) / 2
		val playerY = y + overviewHeight - PLAYER_Y_INSET
		val totalWidth = overviewWidth
		val totalHeight = overviewHeight - PLAYER_Y_INSET + PLAYER_HEIGHT
	}

	var measurements = Measurements(listOf())
		private set

	/** The page whose menu is open right now. */
	private var openPage: StoragePageSlot? = null

	/** The page that has to come into view as soon as it is known what is in it. */
	private var pageToShow: StoragePageSlot? = null

	/** The page that was clicked last. It is already where the player looks. */
	private var clicked: StoragePageSlot? = null

	/** The page that was clicked and has not arrived yet. */
	private var pending: StoragePageSlot? = null
	private var pendingSince = TimeMark.farPast()
	private var aloneSince = TimeMark.farPast()

	/** What was clicked counts as open at once. */
	private val openOrPending get() = pending ?: openPage
	val isWaitingForPage get() = pending != null

	/** "Normal menu" was clicked last: the Storage menu that comes next is shown as it is. */
	var wantsNormalMenu = false
		private set

	/** Where on its knob the scroll bar is held. */
	private var knobGrip: Double? = null

	private var cards = listOf<Card>()
	private var contentHeight = 0

	/** The screen that holds our text fields. */
	private var host: Screen? = null
	private var searchFocused = false

	private val searchBox = EditBox(MC.font, 0, 0, 150, 14, Component.literal("Search"))
	private val menuButton = Button.builder(tr("firmament.storage-overlay.normal-menu", "Normal menu")) { showNormalMenu() }
		.bounds(0, 0, 70, 14)
		.tooltip(
			Tooltip.create(
				tr(
					"firmament.storage-overlay.normal-menu.hint",
					"Opens Hypixel's own Storage menu. Use it to add or take out a backpack."
				)
			)
		)
		.build()
	private var renaming: StoragePageSlot? = null
	private val renameBox = EditBox(MC.font, 0, 0, StorageLayout.PAGE_WIDTH - 4, 12, Component.literal("Name"))

	init {
		endSearch()
		searchBox.setMaxLength(50)
		searchBox.setHint(tr("firmament.storage-overlay.search-hint", "Search all pages (Ctrl+F)").withStyle(ChatFormatting.DARK_GRAY))
		searchBox.setResponder {
			if (it.isBlank()) return@setResponder endSearch()
			if (beforeSearch == null) beforeSearch = BeforeSearch(scroll, held, openOrPending)
			scroll = 0
			held = null
		}
		renameBox.setMaxLength(24)
	}

	private val search: String get() = searchBox.value.trim()

	private val upperBackgroundSprite = Identifier.parse("firmament:storageoverlay/upper_background")
	private val playerInventorySprite = Identifier.parse("firmament:storageoverlay/player_inventory")
	private val slotRowSprite = Identifier.parse("firmament:storageoverlay/storage_row")
	private val scrollbarBackground = Identifier.parse("firmament:storageoverlay/scroll_bar_background")
	private val scrollbarKnob = Identifier.parse("firmament:storageoverlay/scroll_bar_knob")

	// region search

	private var matchedSearch = ""
	private val matches = IdentityHashMap<VirtualInventory, Int>()

	private fun matchesItem(stack: ItemStack): Boolean {
		if (stack.isEmpty) return false
		val accessor = stack.accessor()
		return StorageLayout.wordsMatch(
			search,
			sequence {
				yield(accessor.displayNameAccordingToNbt.unformattedString)
				accessor.loreAccordingToNbt.forEach { yield(it.unformattedString) }
			})
	}

	fun isFound(stack: ItemStack): Boolean = search.isNotEmpty() && matchesItem(stack)

	private fun matchCount(inventory: VirtualInventory?): Int {
		inventory ?: return 0
		if (matchedSearch != search) {
			matches.clear()
			matchedSearch = search
		}
		return matches.getOrPut(inventory) { inventory.stacks.count { matchesItem(it.upgrade()) } }
	}

	private fun nameMatches(page: StoragePageSlot) =
		StorageLayout.wordsMatch(search, sequenceOf(StorageOverlay.Data.data.displayName(page)))

	/** Back to where the view was. Only a page that was opened from what was found comes into view. */
	private fun endSearch() {
		val before = beforeSearch ?: return
		beforeSearch = null
		scroll = before.scroll
		held = before.held
		if (openOrPending != before.open) pageToShow = openOrPending
	}

	// endregion

	// region layout

	private fun pages(): List<Pair<StoragePageSlot, VirtualInventory?>> {
		val known = StorageOverlay.Data.data.storageInventories
		val pages = known.entries.map { it.key to it.value.inventory }
		val open = openPage
		return if (open == null || open in known) pages else (pages + (open to null)).sortedBy { it.first }
	}

	private fun heightOf(inventory: VirtualInventory?) =
		inventory?.let { 16 + it.rows * SLOT_SIZE } ?: CARD_HEIGHT

	fun relayout() {
		val all = pages()
		measurements = Measurements(all.map { heightOf(it.second) })
		val shown =
			if (search.isEmpty()) all
			else all.filter { it.second != null && (matchCount(it.second) > 0 || nameMatches(it.first)) } +
				all.filter { it.second == null }
		val (tops, height) = StorageLayout.tops(shown.map { heightOf(it.second) }, measurements.columnCount)
		cards = shown.mapIndexed { index, (page, inventory) ->
			Card(page, inventory, tops[index], index % measurements.columnCount, heightOf(inventory))
		}
		contentHeight = height + 2
		val view = getScrollPanelInner().height
		// The pages above can grow, come and go, and for a moment the window can be of another size: this one stays.
		held?.let { held ->
			cards.find { it.page == held.page }?.let {
				scroll = StorageLayout.scrollToKeep(it.top, it.height + 2, held.offset, held.view, view)
			}
		}
		scroll = scroll.coerceIn(0, getMaxScroll())
		cards.find { it.page == pageToShow && it.inventory != null }?.let {
			scroll = StorageLayout.scrollToShow(scroll, it.top, it.height + 2, view).coerceIn(0, getMaxScroll())
			hold(it)
			pageToShow = null
		}
		placeWidgets()
	}

	private fun hold(card: Card?) {
		held = card?.let { Held(it.page, it.top - scroll, getScrollPanelInner().height) }
	}

	private fun scrollTo(place: Int) {
		pageToShow = null
		scroll = place.coerceIn(0, getMaxScroll())
		hold(cards.find { it.top + it.height > scroll })
	}

	private fun getMaxScroll() = maxOf(0, contentHeight - getScrollPanelInner().height)

	fun getScrollPanelInner() = Rectangle(
		measurements.x + 4,
		measurements.y + TOP_HEIGHT,
		StorageLayout.barStart(measurements.columnCount) - 2 - 4,
		measurements.overviewHeight - TOP_HEIGHT - BOTTOM
	)

	private fun getScrollBarRect() = Rectangle(
		measurements.x + StorageLayout.barStart(measurements.columnCount),
		measurements.y + TOP_HEIGHT,
		StorageLayout.BAR_WIDTH,
		measurements.overviewHeight - TOP_HEIGHT - BOTTOM
	)

	private fun cardRect(card: Card) = Rectangle(
		measurements.gridX + card.column * (StorageLayout.PAGE_WIDTH + StorageLayout.GAP),
		measurements.y + TOP_HEIGHT + 1 + card.top - scroll,
		StorageLayout.PAGE_WIDTH,
		card.height
	)

	fun getBounds(): List<Rectangle> {
		return listOf(
			Rectangle(
				measurements.x,
				measurements.y,
				measurements.overviewWidth,
				measurements.overviewHeight
			),
			Rectangle(
				measurements.playerX,
				measurements.playerY,
				PLAYER_WIDTH,
				PLAYER_HEIGHT
			)
		)
	}

	fun getPlayerInventorySlotPosition(int: Int): Pair<Int, Int> {
		if (int < 9) {
			return Pair(measurements.playerX + int * SLOT_SIZE + HOTBAR_X, HOTBAR_Y + measurements.playerY)
		}
		return Pair(
			measurements.playerX + (int % 9) * SLOT_SIZE + HOTBAR_X,
			measurements.playerY + (int / 9 - 1) * SLOT_SIZE + MAIN_INVENTORY_Y
		)
	}

	// endregion

	// region widgets

	private fun countText(): Component? {
		if (search.isEmpty()) return null
		val items = cards.sumOf { matchCount(it.inventory) }
		return when {
			items == 1 -> tr("firmament.storage-overlay.found-one", "1 item found")
			items > 1 -> tr("firmament.storage-overlay.found", "$items items found")
			cards.any { it.inventory != null } -> tr("firmament.storage-overlay.found-name", "Page found")
			else -> tr("firmament.storage-overlay.found-nothing", "Nothing found").withStyle(ChatFormatting.RED)
		}
	}

	/** The part of the top row for the field, the x and the count: everything left of the button. */
	private val topRowWidth get() = measurements.overviewWidth - 2 * StorageLayout.PADDING - menuButton.width - 6

	private fun clearRect() = Rectangle(searchBox.x + searchBox.width + 2, searchBox.y, 12, 14)

	private fun placeWidgets() {
		val x = measurements.x + StorageLayout.PADDING
		val y = measurements.y + 6
		menuButton.setPosition(measurements.x + measurements.overviewWidth - StorageLayout.PADDING - menuButton.width, y)
		val count = countText()?.let { MC.font.width(it) + 6 } ?: 0
		val field = minOf(166, topRowWidth - 14)
		searchBox.setPosition(x, y)
		searchBox.width = if (field + 14 + count <= topRowWidth) field else topRowWidth - 14 - count
		val card = cards.find { it.page == renaming }
		if (card != null) {
			val rect = cardRect(card)
			renameBox.setPosition(rect.x + 2, rect.y)
		}
		renameBox.visible = card != null && getScrollPanelInner().contains(renameBox.x, renameBox.y + 6)
	}

	/** Puts our fields on [screen]. Called for every menu that opens behind the window. */
	fun attach(screen: Screen) {
		host = screen
		val widgets = Screens.getWidgets(screen)
		if (searchBox in widgets) return
		val focus = searchFocused
		widgets.add(searchBox)
		widgets.add(menuButton)
		if (renaming != null) {
			widgets.add(renameBox)
			focus(screen, renameBox)
		} else if (focus) {
			focus(screen, searchBox)
		}
		val keys = ScreenKeyboardEvents.allowKeyPress(screen)
		keys.addPhaseOrdering(firstPhase, Event.DEFAULT_PHASE)
		keys.register(firstPhase, ScreenKeyboardEvents.AllowKeyPress { _, event -> !takeKey(screen, event) })
	}

	private fun focus(screen: Screen, box: EditBox?) {
		// Minecraft only switches typing on when a field gets the focus, not when it already had it.
		screen.focused = null
		searchBox.isFocused = false
		renameBox.isFocused = false
		screen.focused = box
		searchFocused = box === searchBox
	}

	private fun takeKey(screen: Screen, event: KeyEvent): Boolean {
		if (screen !== MC.screen || host !== screen) return false
		val window = (screen as? AbstractContainerScreen<*>)?.customGui
		if (screen !== this && (window as? StorageOverlayCustom)?.overview !== this) return false
		if (screen.focused === renameBox) {
			if (event.isEscape) stopRenaming(false)
			else if (event.isConfirmation) stopRenaming(true)
			else return false
			return true
		}
		if (event.input() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
			focus(screen, searchBox)
			searchBox.moveCursorToEnd(false)
			searchBox.setHighlightPos(0)
			return true
		}
		if (event.isEscape && searchBox.value.isNotEmpty()) {
			searchBox.value = ""
			return true
		}
		return false
	}

	fun isOurs(widget: Any) = widget === searchBox || widget === menuButton || widget === renameBox

	/** A key press while one of our fields has the cursor belongs to that field and nothing else. */
	fun typeKey(event: KeyEvent): Boolean {
		val box = host?.focused as? EditBox ?: return false
		if (box !== searchBox && box !== renameBox) return false
		box.keyPressed(event)
		return true
	}

	private fun startRenaming(page: StoragePageSlot) {
		stopRenaming(true)
		val screen = host ?: return
		renaming = page
		renameBox.value = StorageOverlay.Data.data.displayName(page)
		Screens.getWidgets(screen).add(renameBox)
		placeWidgets()
		focus(screen, renameBox)
		renameBox.moveCursorToEnd(false)
		renameBox.setHighlightPos(0)
	}

	fun stopRenaming(save: Boolean) {
		val page = renaming ?: return
		renaming = null
		if (save) {
			val name = renameBox.value.trim()
			val names = StorageOverlay.Data.data.customNames
			if (name.isEmpty() || name == page.defaultName()) names.remove(page)
			else names[page] = name
			StorageOverlay.Data.markDirty()
		}
		host?.let {
			if (it.focused === renameBox) focus(it, null)
			Screens.getWidgets(it).remove(renameBox)
		}
	}

	// endregion

	/** A menu has arrived behind the window. */
	fun showing(page: StoragePageSlot?) {
		if (page != null && page != openPage && page != clicked) {
			pageToShow = page
			clicked = null
		}
		openPage = page
		if (page == pending) pending = null
	}

	override fun init() {
		super.init()
		// The window is also set up without being shown, to place it behind a menu.
		if (MC.screen !== this) return
		showing(null)
		aloneSince = TimeMark.now()
		relayout()
		attach(this)
	}

	override fun isInGameUi() = true

	/** The server has closed the menu, and as a rule opens the next one right away. */
	fun waitForMenu() {
		aloneSince = TimeMark.now()
	}

	/** To be asked while there is no menu behind [screen], which shows us. When none comes, do what the server did. */
	fun closeWhenNothingComes(screen: Screen) {
		if (aloneSince.passedTime() > PATIENCE) MC.instance.schedule {
			if (MC.screen === screen) MC.screen = null
		}
	}

	private fun showNormalMenu() {
		MC.instance.schedule {
			val window = MC.handledScreen?.customGui as? StorageOverlayCustom
			if (window != null && window.handler is StorageBackingHandle.Overview && window.isMenuOpen && pending == null) {
				window.detach()
				window.screen.init(window.screen.width, window.screen.height)
			} else if (!wantsNormalMenu || pendingSince.passedTime() > PATIENCE) {
				// A double click asks once. The second Storage menu would have our window again.
				wantsNormalMenu = true
				pendingSince = TimeMark.now()
				aloneSince = TimeMark.now()
				MC.sendCommand("storage")
			}
		}
	}

	// region drawing

	override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
		relayout()
		draw(context, mouseX, mouseY, null, Point())
		drawPlayerItems(context)
		super.extractRenderState(context, mouseX, mouseY, delta)
		closeWhenNothingComes(this)
	}

	private fun drawPlayerItems(context: GuiGraphicsExtractor) {
		val items = MC.player?.inventory?.nonEquipmentItems ?: return
		items.withIndex().forEach { (index, item) ->
			val (x, y) = getPlayerInventorySlotPosition(index)
			context.item(item, x, y, 0)
			context.itemDecorations(MC.font, item, x, y)
		}
	}

	/** [slots] are the slots of the open menu, [offset] is the position of its screen. */
	fun draw(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, slots: List<Slot>?, offset: Point) {
		if (pending != null && pendingSince.passedTime() > PATIENCE) pending = null
		// Not when the next menu comes: by then the game has taken the cursor out of the field.
		searchFocused = host?.focused === searchBox
		val m = measurements
		context.drawGuiTexture(upperBackgroundSprite, m.x, m.y, m.overviewWidth, m.overviewHeight)
		context.drawGuiTexture(playerInventorySprite, m.playerX, m.playerY, PLAYER_WIDTH, PLAYER_HEIGHT)
		createScissors(context)
		val panel = getScrollPanelInner()
		val pointed = panel.contains(mouseX, mouseY)
		for (card in cards) {
			val rect = cardRect(card)
			if (rect.maxY < panel.y || rect.y > panel.maxY) continue
			drawCard(context, card, rect, slots.takeIf { card.page == openPage }, offset, mouseX, mouseY, pointed)
		}
		if (cards.isEmpty()) {
			val text = if (search.isEmpty())
				tr("firmament.storage-overlay.no-pages", "Click Normal menu once, so your pages are known.")
			else tr("firmament.storage-overlay.no-match", "No page has that.")
			drawCentered(context, text, panel.centerX, panel.y + 10, panel.width, GREY)
		}
		context.disableScissor()
		drawScrollBar(context)
		drawTop(context, mouseX, mouseY)
	}

	fun createScissors(context: GuiGraphicsExtractor) {
		val rect = getScrollPanelInner()
		// As wide as the pages, or the outline of the last column would lose its right side.
		context.enableScissorWithoutTranslation(
			minOf(rect.minX, measurements.gridX).toFloat(), rect.minY.toFloat(),
			maxOf(rect.maxX, measurements.gridX + StorageLayout.gridWidth(measurements.columnCount)).toFloat(), rect.maxY.toFloat(),
		)
	}

	private fun drawCentered(context: GuiGraphicsExtractor, text: Component, x: Int, y: Int, width: Int, color: Int) {
		MC.font.split(text, width).forEachIndexed { index, line ->
			context.text(MC.font, line, x - MC.font.width(line) / 2, y + index * 10, color, false)
		}
	}

	private fun drawCard(
		context: GuiGraphicsExtractor,
		card: Card,
		rect: Rectangle,
		slots: List<Slot>?,
		offset: Point,
		mouseX: Int,
		mouseY: Int,
		pointed: Boolean,
	) {
		val hovered = pointed && rect.contains(mouseX, mouseY)
		val open = card.page == openOrPending
		val data = StorageOverlay.Data.data
		val name =
			// Only a slow server is worth a word.
			if (card.page == pending && pendingSince.passedTime() > SLOW) tr("firmament.storage-overlay.opening", "Opening...").string
			else data.displayName(card.page)
		if (card.page != renaming) {
			// White on the light grey of the window alone is hard to read.
			context.fill(rect.x, rect.y, rect.maxX, rect.y + 12, 0x70000000)
			context.text(MC.font, name, rect.x + 6, rect.y + 2, if (open) YELLOW else WHITE, true)
		}
		if (hovered && mouseY < rect.y + 12 && card.page != renaming) {
			val lines = mutableListOf<Component>()
			if (card.page in data.customNames)
				lines.add(Component.literal(card.page.defaultName()).withStyle(ChatFormatting.GRAY))
			lines.add(tr("firmament.storage-overlay.rename-hint", "Right-click to rename"))
			context.setComponentTooltipForNextFrame(MC.font, lines, mouseX, mouseY)
		}
		val outline = if (open) YELLOW else if (hovered) WHITE else null
		val inventory = card.inventory
		if (inventory == null) {
			context.fill(rect.x, rect.y + 13, rect.maxX, rect.maxY, 0x80000000.toInt())
			val text = when {
				open -> tr("firmament.storage-overlay.opening", "Opening...")
				search.isNotEmpty() -> tr("firmament.storage-overlay.not-searched", "Not opened yet, so not searched. Click to open.")
				else -> tr("firmament.storage-overlay.never-opened", "Click to see what's inside")
			}
			val lines = MC.font.split(text, rect.width - 8).size
			drawCentered(context, text, rect.centerX, rect.y + 13 + (rect.height - 13 - lines * 10) / 2 + 1, rect.width - 8, GREY)
			outline?.let { context.outline(rect.x, rect.y + 13, rect.width, rect.height - 13, it) }
			return
		}
		context.drawGuiTexture(slotRowSprite, rect.x + 2, rect.y + 14, 9 * SLOT_SIZE, inventory.rows * SLOT_SIZE)
		outline?.let { context.outline(rect.x, rect.y + 12, rect.width, inventory.rows * SLOT_SIZE + 4, it) }
		// The menu can be of another size than what was saved, until its items arrive.
		val live = slots?.takeIf { it.size == inventory.stacks.size }
		inventory.stacks.forEachIndexed { index, lazyStack ->
			val slotX = (index % 9) * SLOT_SIZE + rect.x + 3
			val slotY = (index / 9) * SLOT_SIZE + rect.y + 15
			if (live != null) {
				live[index].x = slotX - offset.x
				live[index].y = slotY - offset.y
				return@forEachIndexed
			}
			val stack = lazyStack.upgrade()
			val fakeSlot = FakeSlot(stack, slotX, slotY)
			SlotRenderEvents.Before.publish(SlotRenderEvents.Before(context, fakeSlot))
			context.item(stack, slotX, slotY)
			context.itemDecorations(MC.font, stack, slotX, slotY)
			SlotRenderEvents.After.publish(SlotRenderEvents.After(context, fakeSlot))
			if (pointed && !stack.isEmpty && mouseX >= slotX - 1 && mouseY >= slotY - 1 &&
				mouseX < slotX + 17 && mouseY < slotY + 17
			) {
				val lines = try {
					getTooltipFromItem(MC.instance, stack).toMutableList()
				} catch (e: Exception) {
					Firmament.logger.warn("Could not make the text of an item on another page", e)
					mutableListOf(stack.hoverName)
				}
				if (card.page != pending) {
					lines.add(Component.empty())
					lines.add(
						tr("firmament.storage-overlay.click-to-open", "Click to open this page")
							.withStyle(ChatFormatting.GRAY)
					)
				}
				context.setComponentTooltipForNextFrame(MC.font, lines, mouseX, mouseY)
			}
		}
	}

	private fun drawScrollBar(context: GuiGraphicsExtractor) {
		if (getMaxScroll() == 0) return
		val bar = getScrollBarRect()
		context.drawGuiTexture(scrollbarBackground, bar.minX, bar.minY, bar.width, bar.height)
		context.drawGuiTexture(
			scrollbarKnob,
			bar.minX, getKnobY(),
			bar.width, SCROLL_BAR_HEIGHT
		)
	}

	private fun drawTop(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
		if (searchBox.value.isEmpty()) return
		val clear = clearRect()
		val pointed = clear.contains(mouseX, mouseY)
		context.text(MC.font, "x", clear.x + 3, clear.y + 3, if (pointed) YELLOW else WHITE, true)
		val count = countText() ?: return
		context.text(MC.font, count, clear.maxX + 4, clear.y + 3, WHITE, true)
	}

	// endregion

	// region input

	/** Whether the wheel was for us: only when there is something to scroll, so long item texts can use it otherwise. */
	fun scrollBy(amount: Double): Boolean {
		if (getMaxScroll() == 0) return false
		scrollTo(scroll - (amount * WHEEL_STEP).toInt())
		return true
	}

	override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
		return scrollBy(verticalAmount)
	}

	private fun getKnobY() =
		getScrollBarRect().let { it.minY + scroll * (it.height - SCROLL_BAR_HEIGHT) / maxOf(1, getMaxScroll()) }

	private fun dragKnob(mouseY: Double, grip: Double) {
		val bar = getScrollBarRect()
		val part = (mouseY - grip - bar.y) / (bar.height - SCROLL_BAR_HEIGHT)
		scrollTo((part * getMaxScroll()).toInt())
	}

	fun releaseKnob(): Boolean {
		val was = knobGrip != null
		knobGrip = null
		return was
	}

	fun drag(click: MouseButtonEvent): Boolean {
		dragKnob(click.y, knobGrip ?: return false)
		return true
	}

	/** Whether the click was for the window. Clicks on the open page and on our widgets go on to the game. */
	fun press(click: MouseButtonEvent): Boolean {
		val mouseX = click.x.toInt()
		val mouseY = click.y.toInt()
		val screen = host ?: return false
		if (renaming != null && !(renameBox.visible && renameBox.isMouseOver(click.x, click.y)))
			stopRenaming(true)
		if (renaming != null) return false
		if (screen.focused === searchBox && !searchBox.isMouseOver(click.x, click.y))
			focus(screen, null)
		val left = click.button() == InputConstants.MOUSE_BUTTON_LEFT
		// Where the button was let go may have been the business of another mod, and we never heard of it.
		knobGrip = null
		if (left && searchBox.value.isNotEmpty() && clearRect().contains(mouseX, mouseY)) {
			searchBox.value = ""
			return true
		}
		if (left && getMaxScroll() > 0 && getScrollBarRect().contains(mouseX, mouseY)) {
			val onKnob = click.y - getKnobY()
			if (onKnob in 0.0..SCROLL_BAR_HEIGHT.toDouble()) {
				knobGrip = onKnob
			} else {
				knobGrip = SCROLL_BAR_HEIGHT / 2.0
				dragKnob(click.y, SCROLL_BAR_HEIGHT / 2.0)
			}
			return true
		}
		if (!getScrollPanelInner().contains(mouseX, mouseY)) return false
		val card = cards.find { cardRect(it).contains(mouseX, mouseY) } ?: return false
		val onName = mouseY < cardRect(card).y + 12
		if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT && onName) {
			startRenaming(card.page)
			return true
		}
		if (card.page == openPage) return false
		if (!left) return true
		val carried = (screen as? AbstractContainerScreen<*>)?.menu?.carried
		if (carried != null && !carried.isEmpty) {
			Note.show(tr("firmament.storage-overlay.carrying", "Put the item down first").string, bad = true)
			return true
		}
		if (pending == null) {
			hold(card)
			pageToShow = null
			clicked = card.page
			pending = card.page
			wantsNormalMenu = false
			pendingSince = TimeMark.now()
			aloneSince = TimeMark.now()
			card.page.navigateTo()
		}
		return true
	}

	override fun mouseClicked(click: MouseButtonEvent, doubled: Boolean): Boolean {
		return press(click) || super.mouseClicked(click, doubled)
	}

	override fun mouseReleased(click: MouseButtonEvent): Boolean {
		return releaseKnob() || super.mouseReleased(click)
	}

	override fun mouseDragged(click: MouseButtonEvent, offsetX: Double, offsetY: Double): Boolean {
		return drag(click) || super.mouseDragged(click, offsetX, offsetY)
	}

	override fun shouldCloseOnEsc(): Boolean {
		return this === MC.screen // Fixes this UI closing the handled screen on Escape press.
	}

	override fun keyPressed(input: KeyEvent): Boolean {
		if (!input.isEscape) {
			if (typeKey(input)) return true
			// Without a menu behind it this is no container screen, so the inventory key has to be handled here.
			if (MC.options.keyInventory.matches(input)) {
				onClose()
				return true
			}
		}
		return super.keyPressed(input)
	}

	// endregion
}
