package moe.nea.firmament.test.repo

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import moe.nea.firmament.repo.RecipeText
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.SkyblockId

class RecipeTextTest {
	@Test
	fun `conditions lose the word in front`() {
		assertEquals("Blaze Rod VII", RecipeText.condition("Requires: Blaze Rod VII"))
		assertEquals("HotM 4", RecipeText.condition("Requires HotM 4"))
		assertEquals("Gold Ingot IX", RecipeText.condition("§cRequires: §aGold Ingot IX "))
		assertNull(RecipeText.condition(""))
		assertNull(RecipeText.condition(null))
		assertNull(RecipeText.condition("Requires: "))
	}

	@Test
	fun `a slayer that only the item data names`() {
		fun slayer(item: String) = RecipeText.slayer(RepoManager.getItemFile(SkyblockId(item)))
		assertEquals("Enderman Slayer 6", slayer("ASPECT_OF_THE_VOID"))
		assertEquals("Enderman Slayer 1", slayer("VOIDWALKER_KATANA"))
		assertNull(slayer("ENCHANTED_DIAMOND"))
		assertNull(slayer("NO_SUCH_ITEM"))
	}

	@Test
	fun `the text on an item knows better which slayer it takes`() {
		val file = """{"slayer_req":"SPIDER_6","lore":["§8Weapon","§4☠ §cRequires §5Spider Slayer 4§c."]}"""
		assertEquals("Spider Slayer 4", RecipeText.slayer(JsonParser.parseString(file).asJsonObject))
	}

	@Test
	fun `sellers go by their name`() {
		assertEquals("Rosetta", RecipeText.sellerName("§9Rosetta (NPC)"))
		assertEquals("Madame Eleanor Q. Goldsworth IX", RecipeText.sellerName("§5Madame Eleanor Q. Goldsworth IX (Rift NPC)"))
	}

	@Test
	fun `chances from one percent up stay percent`() {
		assertEquals("100%", RecipeText.shortChance("100%"))
		assertEquals("12.5%", RecipeText.shortChance("12.5%"))
		assertEquals("1.25%", RecipeText.shortChance("1.25%"))
		assertEquals("33.3%", RecipeText.shortChance("33.333%"))
		assertEquals("20%", RecipeText.shortChance("§aUncommon 20%"))
		assertEquals("5%", RecipeText.shortChance("5% per Hit"))
	}

	@Test
	fun `smaller chances say how many it takes`() {
		assertEquals("1 in 800", RecipeText.shortChance("0.125%"))
		assertEquals("1 in 1K", RecipeText.shortChance("0.1%"))
		assertEquals("1 in 200", RecipeText.shortChance(".5% per Summoning Eye"))
		assertEquals("1 in 1.3K", RecipeText.shortChance("0.075%"))
		assertEquals("1 in 83K", RecipeText.shortChance("0.0012%"))
		assertEquals("1 in 10M", RecipeText.shortChance("0.00001%"))
		assertEquals("1 in 500M", RecipeText.shortChance("0.0000002%"))
	}

	@Test
	fun `unknown chances are a question mark`() {
		assertEquals("?", RecipeText.shortChance(null))
		assertEquals("?", RecipeText.shortChance(""))
		assertEquals("x1-2", RecipeText.shortChance("x1-2"))
		assertEquals("0%", RecipeText.shortChance("0%"))
	}
}
