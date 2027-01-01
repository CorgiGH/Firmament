package moe.nea.firmament.test.features.inventory

import me.shedaniel.math.Rectangle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.inventory.CraftingOverlay
import moe.nea.firmament.features.inventory.JunkHighlighter
import moe.nea.firmament.features.inventory.PetParser
import moe.nea.firmament.features.inventory.SlotLocking
import moe.nea.firmament.features.inventory.SlotLocking.Tap
import moe.nea.firmament.features.inventory.buttons.InventoryButton
import moe.nea.firmament.features.inventory.buttons.InventoryButtonTemplates
import moe.nea.firmament.features.inventory.buttons.InventoryButtons
import moe.nea.firmament.features.inventory.storageoverlay.StorageLayout
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.repo.ItemList.Side
import moe.nea.firmament.test.FirmTestBootstrap
import moe.nea.firmament.test.testutil.EnglishTexts

class StorageAndInventoryTest {
	@Test
	fun columnsFollowTheScreen() {
		val widths = listOf(320, 480, 640, 853, 960, 1280)
		// without an item list as many as there is room for
		assertEquals(listOf(1, 2, 3, 4, 5, 7), widths.map { StorageLayout.columns(it, 27, null) })
		// with one it keeps its place, but three pages side by side come first
		assertEquals(listOf(1, 2, 3, 3, 4, 5), widths.map { StorageLayout.columns(it, 27, Side.RIGHT) })
		assertEquals(3, StorageLayout.columns(960, 3, null))
		assertEquals(1, StorageLayout.columns(960, 0, Side.RIGHT))
	}

	@Test
	fun theWindowMakesRoomForTheItemList() {
		// the middle, where there is enough room beside it
		assertEquals(114, StorageLayout.panelStart(960, 4, Side.RIGHT))
		assertEquals(42, StorageLayout.panelStart(640, 3, null))
		assertEquals(4, StorageLayout.panelStart(640, 3, Side.RIGHT))
		assertEquals(80, StorageLayout.panelStart(640, 3, Side.LEFT))
		for (width in 320..2560) for (list in listOf(null, Side.LEFT, Side.RIGHT)) {
			val columns = StorageLayout.columns(width, 27, list)
			val start = StorageLayout.panelStart(width, columns, list)
			val end = width - start - StorageLayout.panelWidth(columns)
			assertTrue(start >= StorageLayout.SIDE_FREE && end >= StorageLayout.SIDE_FREE, "$width $list: $start, $end")
			if (list != null && columns > 1)
				assertTrue((if (list == Side.LEFT) start else end) >= StorageLayout.LIST_LEAST, "$width $list: $start, $end")
		}
	}

	@Test
	fun theScrollBarKeepsAwayFromThePages() {
		for (columns in 1..8) {
			val end = StorageLayout.gridStart(columns, true) + StorageLayout.gridWidth(columns)
			assertTrue(StorageLayout.gridStart(columns, true) >= StorageLayout.PADDING)
			assertTrue(StorageLayout.barStart(columns) - end >= StorageLayout.PADDING, "$columns columns")
			// without one the pages stand in the middle
			val left = StorageLayout.gridStart(columns, false)
			assertEquals(left, StorageLayout.panelWidth(columns) - StorageLayout.gridWidth(columns) - left)
		}
	}

	@Test
	fun cardsFillRows() {
		val (tops, height) = StorageLayout.tops(listOf(60, 106, 60, 60), 2)
		assertEquals(listOf(0, 0, 112, 112), tops)
		assertEquals(172, height)
		assertEquals(0, StorageLayout.tops(listOf(), 3).second)
	}

	@Test
	fun scrollsOnlyWhenThePageIsNotVisible() {
		assertEquals(10, StorageLayout.scrollToShow(10, 20, 60, 100))
		assertEquals(5, StorageLayout.scrollToShow(10, 5, 60, 100))
		assertEquals(60, StorageLayout.scrollToShow(10, 100, 60, 100))
		assertEquals(100, StorageLayout.scrollToShow(0, 100, 160, 100))
	}

	@Test
	fun theClickedPageStaysWhenTheViewChanges() {
		// At the same place in the same view or a larger one, even if its end cannot be seen.
		assertEquals(40, StorageLayout.scrollToKeep(100, 60, 60, 100, 100))
		assertEquals(40, StorageLayout.scrollToKeep(100, 60, 60, 100, 200))
		// A smaller one goes along only as far as it must, and a page larger than the view begins at its upper edge.
		assertEquals(40, StorageLayout.scrollToKeep(100, 60, 60, 200, 120))
		assertEquals(80, StorageLayout.scrollToKeep(100, 60, 60, 200, 80))
		assertEquals(100, StorageLayout.scrollToKeep(100, 160, 60, 200, 100))
		// What had gone out of the view above does not come back.
		assertEquals(130, StorageLayout.scrollToKeep(100, 60, -30, 200, 80))
	}

	/** Skyblocker's "$" stands where the old menu had its corner, its tabs reach into the window from outside. */
	@Test
	fun buttonsOfOthersOnTheWindowAreCovered() {
		val window = listOf(Rectangle(114, 147, 732, 158), Rectangle(388, 302, 184, 91))
		assertTrue(StorageLayout.covers(window, Rectangle(594, 214, 12, 12)))
		assertTrue(StorageLayout.covers(window, Rectangle(830, 151, 12, 12)))
		assertTrue(StorageLayout.covers(window, Rectangle(560, 380, 12, 12)))
		assertFalse(StorageLayout.covers(window, Rectangle(543, 120, 26, 32)))
		assertFalse(StorageLayout.covers(window, Rectangle(543, 389, 26, 32)))
		assertFalse(StorageLayout.covers(window, Rectangle(840, 200, 12, 12)))
	}

	@Test
	fun searchNeedsEveryWord() {
		val texts = sequenceOf("Heroic Hyperion", "Damage: +260")
		assertTrue(StorageLayout.wordsMatch("hyper dam", texts))
		assertFalse(StorageLayout.wordsMatch("hyper bow", texts))
		assertTrue(StorageLayout.wordsMatch("", texts))
	}

	@Test
	fun junkWords() {
		assertTrue(JunkHighlighter.isJunk("rotten, string", "Rotten Flesh"))
		assertFalse(JunkHighlighter.isJunk("", "Rotten Flesh"))
		assertFalse(JunkHighlighter.isJunk(" , ", "Rotten Flesh"))
	}

	private fun tap(
		ownSlot: Boolean = true,
		slotLocked: Boolean = false,
		hasId: Boolean = false,
		itemLocked: Boolean = false,
		tapLocks: Boolean = true,
		box: Boolean = false,
		boxesLocked: Boolean = false,
	) = SlotLocking.decideTap(ownSlot, slotLocked, box, boxesLocked, hasId, itemLocked, tapLocks)

	@Test
	fun tapLocksItemsWithAnIdAndOtherwiseTheSlot() {
		assertEquals(Tap.LOCK_ITEM, tap(hasId = true))
		assertEquals(Tap.LOCK_SLOT, tap())
		assertEquals(Tap.NOT_LOCKABLE, tap(ownSlot = false))
		assertEquals(Tap.LOCK_BOXES, tap(box = true, hasId = true))
		assertEquals(Tap.UNLOCK_BOXES, tap(box = true, boxesLocked = true))
	}

	@Test
	fun oldLocksComeOffWithTappingSwitchedOff() {
		assertEquals(Tap.UNLOCK_SLOT, tap(slotLocked = true, tapLocks = false))
		assertEquals(Tap.UNLOCK_ITEM, tap(hasId = true, itemLocked = true, tapLocks = false))
		assertEquals(Tap.LOCKING_OFF, tap(hasId = true, tapLocks = false))
	}

	private val gui = Rectangle(100, 100, 176, 166)

	@Test
	fun buttonsSnapAroundTheInventory() {
		val button = InventoryButton(0, 0, false, false)
		val above = InventoryButtonTemplates.snap(button, gui, 123, 77)
		assertEquals(20 to -20, above.x to above.y)
		val right = InventoryButtonTemplates.snap(button, gui, 280, 141)
		assertTrue(right.anchorRight)
		assertEquals(2 to 40, right.x to right.y)
		val left = InventoryButtonTemplates.snap(button, gui, 79, 100)
		assertEquals(-20 to 0, left.x to left.y)
		assertFalse(InventoryButtonTemplates.fits(InventoryButtonTemplates.snap(button, gui, 150, 150), listOf(), gui))
	}

	@Test
	fun takenPlacesMoveAButtonToAFreeOne() {
		val first = InventoryButton(0, -20, false, false)
		val second = InventoryButtonTemplates.place(first.copy(), listOf(first), gui)!!
		assertTrue(InventoryButtonTemplates.fits(second, listOf(first), gui))
	}

	/** In the main menu the game cannot draw items yet and closed when the buttons were drawn. */
	@Test
	fun buttonsAreNotEditedInTheMainMenu() {
		EnglishTexts.load()
		InventoryButtons.openEditor()
		assertEquals("Join SkyBlock first, then this works.", Window.message?.text)
	}

	@Test
	fun lineOfTheCraftingHelpLeavesSlotsAndButtonsFree() {
		val chest = (0..<54).map { 8 + it % 9 * 18 to 18 + it / 9 * 18 }
		assertEquals(176, CraftingOverlay.lineEnd(176, chest))
		// The crafting window of Skyblocker: grid, result and three slots for quick crafting.
		assertEquals(152, CraftingOverlay.lineEnd(176, listOf(-20 to -20, 30 to 17, 124 to 35, 152 to 8, 152 to 26, 152 to 44)))
		assertEquals(160, CraftingOverlay.lineEnd(176, chest + (160 to 4)))
		// Beside or above the window nothing is in the way.
		assertEquals(176, CraftingOverlay.lineEnd(176, chest + listOf(-122 to 0, 180 to 4, 100 to -20)))
	}

	/** Over and under the inventory the tabs of Skyblocker take 28 pixels, the search field of the item list 23 at the lower edge. */
	@Test
	fun lockHintHasAPlaceOfItsOwn() {
		for (height in listOf(540, 360, 270, 256)) {
			val top = (height - 166) / 2
			val y = SlotLocking.hintHeight(top, top + 166, height)
			assertTrue(y - 3 >= 0 && y + 11 <= height - 23, "$height")
			assertTrue(y + 11 <= top - 28 || y - 3 >= top + 166 + 28, "$height")
		}
	}

	/** With no highest level a full pet showed how far it is to one level more: 0/0, NaN%. */
	@Test
	fun petFromTheChatKnowsItsHighestLevel() {
		FirmTestBootstrap.bootstrapMinecraft()
		assertEquals(100, PetParser.parsePetChatMessage("Black Cat", "6", 100)?.maxLevel)
		assertEquals(200, PetParser.parsePetChatMessage("Golden Dragon", "6", 100)?.maxLevel)
	}
}
