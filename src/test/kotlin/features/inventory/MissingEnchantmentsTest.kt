package moe.nea.firmament.test.features.inventory

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.inventory.MissingEnchantments

class MissingEnchantmentsTest {
	private val possible = listOf("sharpness", "smite", "looting", "ultimate_wise", "ultimate_chimera")
	private val groups = listOf(setOf("sharpness", "smite", "bane_of_arthropods"), setOf("ultimate_wise", "ultimate_chimera"))
	private fun missing(vararg applied: String) = MissingEnchantments.findMissing(possible, applied.toSet(), groups)

	@Test
	fun `enchants that exclude each other count as one`() {
		assertEquals(
			listOf(listOf("sharpness", "smite"), listOf("looting"), listOf("ultimate_wise", "ultimate_chimera")),
			missing()
		)
	}

	@Test
	fun `one of a group is enough`() {
		assertEquals(listOf(listOf("looting")), missing("smite", "ultimate_wise"))
		assertEquals(listOf(listOf("looting")), missing("bane_of_arthropods", "ultimate_wise"))
		assertEquals(listOf<List<String>>(), missing("smite", "ultimate_wise", "looting", "scavenger"))
	}

	@Test
	fun `Looting has another id on items than in the lists`() {
		val possible = listOf("SHARPNESS", "LOOTING").map(MissingEnchantments::idOnItems)
		assertEquals(
			listOf(listOf("sharpness")),
			MissingEnchantments.findMissing(possible, setOf("looting_new"), listOf())
		)
	}

	@Test
	fun `every enchant has the name that the player knows`() {
		assertEquals("Sharpness", MissingEnchantments.enchantIdToText("sharpness"))
		assertEquals("Ultimate Wise", MissingEnchantments.enchantIdToText("ultimate_wise"))
		assertEquals("Big Brain", MissingEnchantments.enchantIdToText("BIG_BRAIN"))
		assertNull(MissingEnchantments.enchantIdToText("no_such_enchant"))
	}
}
