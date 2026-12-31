package moe.nea.firmament.test.features.macros

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.mojang.blaze3d.platform.InputConstants
import moe.nea.firmament.Firmament
import moe.nea.firmament.features.macros.ComboKeyAction
import moe.nea.firmament.features.macros.CommandAction
import moe.nea.firmament.features.macros.CommandsPage
import moe.nea.firmament.features.macros.MacroData
import moe.nea.firmament.features.macros.MacroWheel
import moe.nea.firmament.features.macros.WheelShape
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.keybindings.SavedKeyBinding

class CommandsTest {
	private val g = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_G)
	private val h = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_H)
	private fun row(command: String, vararg keys: SavedKeyBinding) = ComboKeyAction(CommandAction(command), keys.toList())
	private val data get() = MacroData.DConfig.data

	@BeforeEach
	fun load() = FirmamentConfigLoader.loadConfig()

	@AfterEach
	fun startOver() {
		data.comboActions = listOf()
		data.wheels = listOf()
	}

	@Test
	fun unfinishedAndClashingRowsDoNothing() {
		val good = row("warp hub", g)
		val other = row("pets", h)
		val rows = listOf(
			row("", g),
			row("warp is"),
			row("warp is", SavedKeyBinding.unbound()),
			good,
			row("wardrobe", g),
			row("equipment", g, h),
			other,
		)
		assertEquals(listOf(good, other), MacroData.usable(rows))
	}

	@Test
	fun oldSavedCommandsStillLoad() {
		val data = Firmament.json.decodeFromString(
			MacroData.serializer(),
			"""{"comboActions":[{"action":{"type":"command","command":"warp hub"},"keySequence":[{"button":{"keyCode":71},"modifiers":{"modifiers":0}}]}],
			"wheels":[{"keyBinding":{"button":{"keyCode":72},"modifiers":{"modifiers":0}},"options":[{"type":"command","command":"/pets"}]}]}"""
		)
		assertEquals(listOf(row("warp hub", g)), data.comboActions)
		val entry = data.wheels.single().options.single() as CommandAction
		assertEquals("pets", entry.sent)
		assertEquals("pets", entry.shortName)
	}

	@Test
	fun undoPutsARowBackInItsPlaceBelowNewOnes() {
		val rows = listOf(row("warp hub", g), row("pets", h), row("pets", h), row("wardrobe"))
		data.comboActions = rows
		CommandsPage.deleteRow(2)
		assertEquals(listOf(rows[0], rows[1], rows[3]), data.comboActions)
		CommandsPage.addRow()
		Window.undo()
		assertEquals(listOf(row("", SavedKeyBinding.unbound())) + rows, data.comboActions)
	}

	@Test
	fun undoGivesTheSameRowItsOldKeysBack() {
		data.comboActions = listOf(row("warp hub", g), row("pets", g, h))
		CommandsPage.setKey(1, g)
		assertEquals(listOf(row("warp hub", g), row("pets", g)), data.comboActions)
		CommandsPage.addRow()
		Window.undo()
		assertEquals(listOf(row("", SavedKeyBinding.unbound()), row("warp hub", g), row("pets", g, h)), data.comboActions)
	}

	@Test
	fun undoOfAWheelEntryKeepsWhatWasChangedSince() {
		val pets = CommandAction("pets", "Pets")
		data.wheels = listOf(MacroWheel(g, listOf(pets, CommandAction("warp home", "Home"))))
		CommandsPage.deleteEntry(0, 0)
		val renamed = CommandAction("warp home", "My home")
		data.wheels = listOf(MacroWheel(h, listOf(renamed)))
		Window.undo()
		assertEquals(listOf(MacroWheel(h, listOf(pets, renamed))), data.wheels)
	}

	@Test
	fun aNameOrTheStartOfTheCommand() {
		assertEquals("Wardrobe", CommandAction("wd", "Wardrobe").shortName)
		assertEquals("warp dungeon", CommandAction("/warp dungeon_hub").shortName)
	}

	@Test
	fun theFirstEntryIsAtTheTop() {
		assertEquals(0, WheelShape.chosen(0.0, -40.0, 4))
		assertEquals(1, WheelShape.chosen(40.0, 0.0, 4))
		assertEquals(2, WheelShape.chosen(0.0, 40.0, 4))
		assertEquals(3, WheelShape.chosen(-40.0, 0.0, 4))
		assertEquals(0, WheelShape.chosen(-1.0, -40.0, 8))
		assertNull(WheelShape.chosen(3.0, 3.0, 4))
	}

	@Test
	fun namesNeverRunIntoEachOther() {
		for (count in 1..8) {
			val boxes = (0 until count).map { WheelShape.label(it, count, 100) }
			for ((index, box) in boxes.withIndex()) {
				for (other in boxes.drop(index + 1)) {
					assertTrue(box.within(other) == null, "$count entries: $box and $other overlap")
				}
			}
		}
	}
}
