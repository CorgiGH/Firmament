package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.Json
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.gui.window.Catalogue
import moe.nea.firmament.test.testutil.ItemResources
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.data.ManagedConfig

class CatalogueTest {
	companion object {
		/** How the keys of all texts begin that the other parts still replace. Empty once they are merged. */
		private val notMergedYet = listOf(
			"firmament.config.anniversary",
			"firmament.config.auto-completions",
			"firmament.config.carnival",
			"firmament.config.centuryraffle",
			"firmament.config.chat-links",
			"firmament.config.commissions",
			"firmament.config.copy-chat",
			"firmament.config.custom-skyblock-textures",
			"firmament.config.diana",
			"firmament.config.fairy-souls",
			"firmament.config.inventory-buttons-config",
			"firmament.config.item-hotkeys",
			"firmament.config.item-rarity-cosmetics",
			"firmament.config.junk-highlighter",
			"firmament.config.lore-timers",
			"firmament.config.missing-enchantments",
			"firmament.config.party-commands",
			"firmament.config.pets",
			"firmament.config.pickaxe-info",
			"firmament.config.places",
			"firmament.config.price-data",
			"firmament.config.pristine-profit",
			"firmament.config.quick-commands",
			"firmament.config.repo",
			"firmament.config.save-cursor-position",
			"firmament.config.slot-locking",
			"firmament.config.storage-overlay",
			"firmament.config.wardrobe-keybinds",
			"firmament.config.waypoints",
			"firmament.price.",
			"firmament.protectitem.",
			"firmament.reiwarning.",
			"firmament.repo.",
			"firmament.slot-locking.",
			"firmament.tooltip.",
		)
		private val rows = Catalogue.sections.flatMap { it.rows }.filter { isMerged("firmament.config.${it.option}") }
		private val shown = rows.flatMap { listOf(it.option, *it.more) }
		private val texts: Map<String, String> =
			Json.decodeFromString(ItemResources.loadString("assets/firmament/lang/en_us.json"))

		/** Only with -Dfirmament.debug=true. */
		private val forDevelopers = listOf(
			"firmament.config.developer.",
			"firmament.config.power-user.",
			"firmament.config.repo.branch",
			"firmament.config.repo.reload",
			"firmament.config.repo.reponame",
			"firmament.config.repo.reset",
			"firmament.config.repo.username",
			"firmament.repo.info.",
			"firmament.repo.reload.",
		)

		private fun isMerged(key: String) = notMergedYet.none(key::startsWith)

		@JvmStatic
		@BeforeAll
		fun loadOptions() {
			FirmamentConfigLoader.loadConfig()
		}
	}

	@Test
	fun testEverySettingStandsOnThePageOnce() {
		val options = ManagedConfig.everyOption().map { it.id }.filter { isMerged("firmament.config.$it") }
		Assertions.assertEquals(options.sorted(), (shown + rows.mapNotNull { it.move }).sorted())
	}

	@Test
	fun testStartValues() {
		val on = listOf(
			"price-data.enable-always",
			"missing-enchantments.enabled",
			"lore-timers.show",
			"repo.item-groups",
			"custom-skyblock-textures.enabled",
			"storage-overlay.always-replace",
			"slot-locking.tap-locks",
			"slot-locking.drop-in-dungeons",
			"wardrobe-keybinds.wardrobe-keybinds",
			"save-cursor-position.enable",
			"pets.highlight-pet",
			"hud.coordinates",
			"etherwarp-overlay.etherwarp-overlay",
			"etherwarp-overlay.cube",
			"commissions.highlight-completed",
			"pickaxe-info.disable-in-dungeons",
			"pickaxe-info.fuel-bar",
			"pristine-profit.enabled",
			"chat-links.links-enabled",
			"chat-links.image-enabled",
			"auto-completions.warp-complete",
			"auto-completions.warp-is",
			"quick-commands.join",
			"quick-commands.dh",
			"diana.ancestral-spade",
			"diana.nearby-waypoints",
			"anniversary.shiny-pigs",
			"centuryraffle.highlight-cake-players",
			"carnival.bombs-solver",
			"fixes.auto-sprint-underwater",
			"fixes.auto-sprint-hud-toggle",
			"places.friend-spots",
		)
		Assertions.assertEquals(
			on.filter { isMerged("firmament.config.$it") },
			shown.filter { ManagedConfig.findOption(it)?.default() == true },
		)
	}

	@Test
	fun testEverySettingHasTextsAndEveryTextASetting() {
		Assertions.assertEquals(listOf<String>(), shown.filter { "firmament.config.$it" !in texts })
		val parts = Catalogue.sections.flatMap { listOf("firmament.settings.${it.id}", "firmament.settings.${it.id}.short") }
		Assertions.assertEquals(listOf<String>(), parts.filter { it !in texts })
		val possible = ManagedConfig.everyOption().map { "firmament.config.${it.id}" }
		Assertions.assertEquals(
			listOf<String>(),
			texts.keys.filter { key ->
				key.startsWith("firmament.config.") && key.count { it == '.' } > 2 && isMerged(key) &&
					forDevelopers.none(key::startsWith) && possible.none { key == it || key.startsWith("$it.") }
			}
		)
	}

	/** Without a name for the grey line the game would stop as soon as that mod is installed. */
	@Test
	fun testEveryOtherModHasAName() {
		val others = Catalogue.sections.flatMap { it.rows }.flatMap { it.others }.toSet()
		Assertions.assertEquals(setOf<String>(), others - OtherMods.names.keys)
	}

	@Test
	fun testWordsThatPlayersDoNotKnow() {
		val unknown = Regex(
			"\\b(overlay|uuid|regex|repo|rei|bin|cit|cache|render|key ?bind(ing)?|toggle|hud|config)s?\\b",
			RegexOption.IGNORE_CASE,
		)
		val said = texts.filterKeys { key ->
			// What the search takes is never shown.
			val isTyped = key.endsWith(".search") || key.startsWith("firmament.window.words.")
			!isTyped && isMerged(key) && forDevelopers.none(key::startsWith)
		}
		Assertions.assertEquals(mapOf<String, String>(), said.filterValues(unknown::containsMatchIn))
	}
}
