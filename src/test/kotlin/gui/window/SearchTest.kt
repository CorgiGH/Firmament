package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.gui.window.Catalogue
import moe.nea.firmament.gui.window.OldNames
import moe.nea.firmament.gui.window.SettingsPage
import moe.nea.firmament.gui.window.Words
import moe.nea.firmament.test.testutil.EnglishTexts
import moe.nea.firmament.util.data.ManagedConfig

class SearchTest {
	companion object {
		private val options = Catalogue.sections.flatMap { it.rows }.flatMap { listOf(it.option, *it.more) }

		@JvmStatic
		@BeforeAll
		fun loadSettings() {
			EnglishTexts.load()
			FirmamentConfigLoader.loadConfig()
		}
	}

	private fun find(typed: String) = SettingsPage.find(Words(typed)).sortedBy { it.rank }

	@Test
	fun `capitals, signs, spaces and spelling make no difference`() {
		val name = "Hide the off-hand slot"
		listOf("OFFHAND", "off hand", "slot hide", "slots", "Off-Hand slo").forEach { assertTrue(Words(it).startWordsIn(name), it) }
		assertTrue(Words("item colour").startWordsIn("Rarity color behind items"))
		listOf("and", "hidden slot", "handslo t x").forEach { assertFalse(Words(it).startWordsIn(name), it) }
		assertTrue(Words("and").areIn(name))
		assertFalse(Words("sand").areIn(name))
		assertTrue(Words("off hand").startWordIn(name))
		assertFalse(Words("slot hide").startWordIn(name))
	}

	@Test
	fun `every setting is found by its name, sentence, search words and old name`() {
		val lost = options.mapNotNull(ManagedConfig::findOption).flatMap { option ->
			val typed = listOf(option.labelText.string, option.description?.string.orEmpty()) +
				option.searchWords.split(' ') + OldNames.of(option.id).split(", ")
			typed.filter { it.isNotBlank() }
				.filter { words -> find(words).none { it.option === option } }
				.map { "${option.id}: $it" }
		}
		assertEquals(listOf<String>(), lost)
	}

	@Test
	fun `a name leads straight to its setting`() {
		val hidden = options.mapNotNull(ManagedConfig::findOption)
			.filter { option -> find(option.labelText.string).takeWhile { it.rank == 10 }.none { it.option === option } }
		assertEquals(listOf<String>(), hidden.map { it.id })
	}

	@Test
	fun `what players type finds what they mean`() {
		mapOf(
			"sprint" to "fixes.auto-sprint",
			"toggle sprint" to "fixes.auto-sprint",
			"potions" to "fixes.hide-potion-effects-hud",
			"hurt cam" to "fixes.disable-hurt-cam",
			"fps" to "hud.fps-count",
			"coords" to "hud.coordinates",
			"etherwarp" to "etherwarp-overlay.etherwarp-overlay",
			"offhand" to "fixes.hide-off-hand",
			"Mute Composter" to "composter.no-more-noises",
		).forEach { (typed, option) -> assertEquals(option, find(typed).firstOrNull()?.option?.id, typed) }
		assertEquals(0, find("qwertz").size)
	}

	@Test
	fun `every old name belongs to a setting`() {
		assertEquals(setOf<String>(), OldNames.options - options.toSet())
	}
}
