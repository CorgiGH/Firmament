package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.gui.window.Catalogue
import moe.nea.firmament.test.FirmTestBootstrap
import moe.nea.firmament.util.data.ManagedConfig

class CatalogueTest {
	companion object {
		// TODO: every group, once each part has removed the options that nobody sees
		private val groups = setOf(
			"hud", "fixes", "etherwarp-overlay", "bonemerang-overlay", "block-zapper-overlay", "composter",
		)
		private val rows = Catalogue.sections.flatMap { it.rows }.filter { it.option.substringBefore('.') in groups }
		private val shown = rows.flatMap { listOf(it.option, *it.more) }
		private val texts = Json.parseToJsonElement(
			CatalogueTest::class.java.getResource("/assets/firmament/lang/en_us.json")!!.readText()
		).jsonObject.mapValues { it.value.jsonPrimitive.content }

		@JvmStatic
		@BeforeAll
		fun loadOptions() {
			FirmTestBootstrap.bootstrapMinecraft()
			FirmamentConfigLoader.loadConfig()
		}
	}

	@Test
	fun testEverySettingStandsOnThePageOnce() {
		val options = ManagedConfig.allManagedConfigs.getAll().filter { it.name in groups }
			.flatMap { it.allOptions.values }.map { it.id }
		Assertions.assertEquals(options.sorted(), (shown + rows.mapNotNull { it.move }).sorted())
	}

	@Test
	fun testStartValues() {
		val on = listOf(
			"hud.coordinates",
			"etherwarp-overlay.etherwarp-overlay",
			"etherwarp-overlay.cube",
			"fixes.auto-sprint-underwater",
			"fixes.auto-sprint-hud-toggle",
		)
		Assertions.assertEquals(on, shown.filter { ManagedConfig.findOption(it)!!.default() == true })
	}

	@Test
	fun testEverySettingHasTextsAndEveryTextASetting() {
		Assertions.assertEquals(listOf<String>(), shown.filter { "firmament.config.$it" !in texts })
		val kinds = listOf("", ".description", ".search", ".button", ".hint")
		val possible = shown.flatMap { option -> kinds.map { "firmament.config.$option$it" } }.toSet()
		Assertions.assertEquals(
			listOf<String>(),
			texts.keys.filter { it.startsWith("firmament.config.") && it.split('.')[2] in groups && it !in possible }
		)
	}

	@Test
	fun testWordsThatPlayersDoNotKnow() {
		val unknown = Regex(
			"\\b(overlay|uuid|regex|repo|rei|bin|cit|cache|render|key ?bind|toggle|hud|config)s?\\b",
			RegexOption.IGNORE_CASE
		)
		val said = shown.flatMap { listOfNotNull(texts["firmament.config.$it"], texts["firmament.config.$it.description"]) }
		Assertions.assertEquals(listOf<String>(), said.filter { unknown.containsMatchIn(it) })
	}
}
