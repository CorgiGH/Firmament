package moe.nea.firmament.test.repo

import com.google.gson.Gson
import io.github.moulberry.repo.data.NEUItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.ItemOrder.Kind
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.SkyblockId

class ItemOrderTest {
	private fun item(id: String) = RepoManager.getNEUItem(SkyblockId(id)) ?: error("$id is not in the test data")
	private val sorted by lazy { ItemOrder.sort(RepoManager.neuRepo.items.items.values) }

	@Test
	fun `every item has its place`() {
		assertEquals(Kind.ITEM, ItemOrder.kindOf(item("ENCHANTED_DIAMOND")))
		assertEquals(Kind.PET, ItemOrder.kindOf(item("ENDERMAN;4")))
		assertEquals(Kind.BOOK, ItemOrder.kindOf(item("SHARPNESS;7")))
		assertEquals(Kind.MINION, ItemOrder.kindOf(item("DIAMOND_GENERATOR_10")))
		assertEquals(Kind.LOOKS, ItemOrder.kindOf(item("DYE_BONE")))
		assertEquals(Kind.PERSON, ItemOrder.kindOf(item("ROSETTA_NPC")))
	}

	@Test
	fun `kinds stand together, people and monsters at the end`() {
		assertEquals(RepoManager.neuRepo.items.items.size, sorted.size)
		val kinds = sorted.map(ItemOrder::kindOf)
		assertEquals(kinds.sorted(), kinds)
		assertEquals(Kind.MONSTER, kinds.last())
	}

	@Test
	fun `levels count as numbers`() {
		fun levels(start: String) = sorted.map { it.skyblockItemId }.filter { it.startsWith(start) }
			.map { it.substring(start.length).toInt() }
		assertEquals(levels("DIAMOND_GENERATOR_").sorted(), levels("DIAMOND_GENERATOR_"))
		assertEquals(levels("SHARPNESS;").sorted(), levels("SHARPNESS;"))
		assertTrue(levels("DIAMOND_GENERATOR_").size > 10)
	}

	@Test
	fun `pets go from common to legendary`() {
		val pets = sorted.map { it.skyblockItemId }.filter { it.startsWith("ENDERMAN;") }
		assertEquals(pets.sorted(), pets)
		assertTrue(pets.size > 2)
	}

	@Test
	fun `names are what players call it`() {
		assertEquals("Enderman", ItemOrder.nameOf(item("ENDERMAN;4")))
		assertEquals("Sharpness VII", ItemOrder.nameOf(item("SHARPNESS;7")))
		assertEquals("Diamond Minion X", ItemOrder.nameOf(item("DIAMOND_GENERATOR_10")))
		assertEquals("Fine Opal Gemstone", ItemOrder.nameOf(item("FINE_OPAL_GEM")))
	}

	@Test
	fun `books of new item data have a line above their name`() {
		val book = Gson().fromJson(
			"""{"itemid": "minecraft:enchanted_book", "internalname": "AIMING;5", "displayname": "§fEnchanted Book",
				"lore": ["§8Combinable in Anvil", "", "§9Dragon Tracer V", "§7Arrows home towards dragons."]}""",
			NEUItem::class.java
		)
		assertEquals("Dragon Tracer V", ItemOrder.nameOf(book))
	}

	@Test
	fun `what was typed comes first`() {
		fun found(typed: String) = ItemOrder.namesFirst(typed, sorted.map { it.skyblockItemId }, RepoManager.neuRepo.items::getItemBySkyblockId)
		assertEquals("SPIRIT_LEAP", found("spirit leap").first())
		assertEquals("DIAMOND", found("Diamond ").first())
		assertEquals("ENCHANTED_DIAMOND", found("diamond enchanted").first())
		assertEquals("ENDERMAN;", found("enderman").first().dropLast(1))
		assertEquals("SNOW_GENERATOR_1", found("snow minion").first())
		assertEquals(sorted.map { it.skyblockItemId }, found(""))
		assertEquals(sorted.map { it.skyblockItemId }, found("@minecraft"))
	}

	@Test
	fun `a level is split from the name`() {
		assertEquals("Diamond Minion" to 9, ItemOrder.splitLevel("Diamond Minion IX"))
		assertEquals("Sharpness" to 14, ItemOrder.splitLevel("Sharpness XIV"))
		assertEquals("Travel Scroll" to 3, ItemOrder.splitLevel("Travel Scroll 3"))
		assertEquals("Aspect of the End" to 0, ItemOrder.splitLevel("Aspect of the End"))
	}
}
