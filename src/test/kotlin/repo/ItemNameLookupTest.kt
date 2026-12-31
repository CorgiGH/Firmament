package moe.nea.firmament.test.repo

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import moe.nea.firmament.repo.ItemNameLookup
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.SkyblockId

class ItemNameLookupTest {
	@BeforeEach
	fun loadItems() = RepoManager.initialize()

	@Test
	fun `capital letters and colors do not matter`() {
		assertEquals(SkyblockId("ENCHANTED_DIAMOND"), ItemNameLookup.guessItemByName("enchanted diamond", false))
		assertEquals(SkyblockId("ENCHANTED_DIAMOND"), ItemNameLookup.guessItemByName("§9Enchanted Diamond", false))
		assertEquals(SkyblockId("SHARPNESS;7"), ItemNameLookup.guessItemByName("Sharpness VII", false))
	}

	@Test
	fun `a pet has the same name in every rarity`() {
		val pets = ItemNameLookup.findItemsByName("enderman").map { it.neuItem }
		assertTrue(pets.isNotEmpty() && pets.all { it.startsWith("ENDERMAN;") }) { pets.toString() }
	}

	@Test
	fun `other words around a name are only allowed on request`() {
		assertEquals(SkyblockId("HYPERION"), ItemNameLookup.guessItemByName("Heroic Hyperion ✪✪✪✪✪", true))
		assertNull(ItemNameLookup.guessItemByName("Heroic Hyperion ✪✪✪✪✪", false))
		assertNull(ItemNameLookup.guessItemByName("Go Back", false))
	}

	@Test
	fun `typing mistakes are recognized, nonsense is not`() {
		assertEquals(SkyblockId("ENCHANTED_DIAMOND"), ItemNameLookup.findClosest("enchnted diamnd"))
		assertNull(ItemNameLookup.findClosest("xqzwvkjq"))
	}
}
