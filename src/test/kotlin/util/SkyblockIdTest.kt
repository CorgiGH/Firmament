package moe.nea.firmament.test.util

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.asBazaarStock
import moe.nea.firmament.util.guessRecipeId

class SkyblockIdTest {
	@Test
	fun `the Bazaar writes some ids in its own way`() {
		fun onBazaar(id: String) = SkyblockId(id).asBazaarStock.bazaarId
		assertEquals("INK_SACK:4", onBazaar("INK_SACK-4"))
		assertEquals("LOG_2:1", onBazaar("LOG_2-1"))
		assertEquals("ENCHANTED_DIAMOND", onBazaar("ENCHANTED_DIAMOND"))
	}

	@OptIn(ExpensiveItemCacheApi::class)
	private fun pageOf(id: String) = RepoManager.getNEUItem(SkyblockId(id))!!.guessRecipeId()

	@Test
	fun `Hypixel has a page for the recipes of books and pets too`() {
		assertEquals("ASPECT_OF_THE_VOID", pageOf("ASPECT_OF_THE_VOID"))
		assertEquals("ENDERMITE", pageOf("ENDERMITE;0"))
		assertEquals("ENCHANTED_BOOK_POWER_4", pageOf("POWER;4"))
		assertNull(pageOf("POTION_SPEED;1"))
	}

	@OptIn(ExpensiveItemCacheApi::class)
	@Test
	fun `the item data knows the pages with other names`() {
		val file = JsonParser.parseString("""{"recipes":[{"type":"crafting","overrideRecipeId":"MUSHROOM_COW"}]}""")
		assertEquals("MUSHROOM_COW", RepoManager.getNEUItem(SkyblockId("MOOSHROOM_COW;0"))!!.guessRecipeId(file.asJsonObject))
	}
}
