package moe.nea.firmament.test.keybindings

import com.mojang.blaze3d.platform.InputConstants
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.keybindings.InputModifiers
import moe.nea.firmament.keybindings.KeyUses
import moe.nea.firmament.keybindings.OwnKey
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.test.testutil.EnglishTexts

class OwnKeyTest {
	private val u = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_U)
	private val shiftU = SavedKeyBinding.keyWithMods(InputConstants.KEY_U, InputModifiers.of(shift = true))

	private fun key(name: String, value: SavedKeyBinding, isInWorld: Boolean = true) =
		OwnKey(name, name, null, isInWorld, value, { value }, {})

	@Test
	fun `only the same press in the same place is a clash`() {
		val open = key("open", u)
		val all = listOf(open, key("save", shiftU), key("link", u, isInWorld = false), key("warp", u))
		assertEquals(listOf("warp"), KeyUses.ours(open, u, all))
		assertEquals(listOf("save"), KeyUses.ours(open, shiftU, all))
		assertEquals(listOf<String>(), KeyUses.ours(all[2], u, all))
	}

	@Test
	fun `keys of the settings stand with the name of what they belong to`() {
		EnglishTexts.load()
		FirmamentConfigLoader.loadConfig()
		val keys = OwnKey.all()
		assertEquals(keys.map { it.id }.distinct(), keys.map { it.id })
		assertEquals(OwnKey.window().id, keys.first().id)
		assertEquals("Always sprint: Turn it on or off", keys.single { it.id == "fixes.auto-sprint-keybinding" }.name)
		assertEquals(
			setOf("item-hotkeys.global-trade-interface", "junk-highlighter.highlight", "slot-locking.bind"),
			keys.filter { !it.isInWorld }.map { it.id }.toSet(),
		)
	}
}
