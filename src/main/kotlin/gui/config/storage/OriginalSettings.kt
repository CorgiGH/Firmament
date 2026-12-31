package moe.nea.firmament.gui.config.storage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import moe.nea.firmament.keybindings.GenericInputButton

/**
 * The original Firmament saved every value, also the ones nobody touched, and up to Minecraft 26.2 it saved keys as
 * numbers. Our own start values only arrive once those are gone.
 */
object OriginalSettings {
	/** The last config version of the original. */
	const val LAST_VERSION = 1000

	fun clean(files: JsonObject, storageClass: ConfigStorageClass): JsonObject = when (storageClass) {
		ConfigStorageClass.CONFIG -> withoutStartValues(nameKeys(files).jsonObject)
		ConfigStorageClass.STORAGE -> nameKeys(files).jsonObject
		ConfigStorageClass.PROFILE -> files
	}

	private fun withoutStartValues(groups: JsonObject): JsonObject {
		val empty = JsonObject(mapOf())
		return JsonObject(groups.mapValues { (group, options) ->
			if (options !is JsonObject) return@mapValues options
			val original = startValues[group]?.jsonObject ?: empty
			JsonObject(options.filter { (option, value) -> value != original[option] })
		}.filterValues { it != empty })
	}

	private fun nameKeys(element: JsonElement): JsonElement = when (element) {
		is JsonObject ->
			if ("keyCode" in element || "mouse" in element)
				Json.encodeToJsonElement(
					GenericInputButton.Serializer,
					Json.decodeFromJsonElement(GenericInputButton.Serializer, element)
				)
			else JsonObject(element.mapValues { nameKeys(it.value) })

		is JsonArray -> JsonArray(element.map(::nameKeys))
		else -> element
	}

	private val startValues by lazy {
		Json.parseToJsonElement(
			"""{
				"anniversary":{"shiny-pigs":true,"pig-hud":{"x":100,"y":200,"scale":1.0}},
				"auto-completions":{"warp-complete":true,"warp-is":true},
				"block-zapper-overlay":{"block-zapper-overlay":false,"color":{"h":0.0,"s":1.0,"b":0.627451,"a":60,"c":0},"undo-key":{"button":null,"modifiers":{"modifiers":0}}},
				"bonemerang-overlay":{"bonemerang-overlay":false,"bonemerang-overlay-hud":{"x":0,"y":0,"scale":1.0},"highlight-hit-entities":false},
				"carnival":{"bombs-solver":true,"tutorials":true},
				"centuryraffle":{"highlight-cake-players":true},
				"chat-links":{"links-enabled":true,"image-enabled":true,"allow-all-hosts":false,"allowed-hosts":"cdn.discordapp.com,media.discordapp.com,media.discordapp.net,i.imgur.com","position":{"x":0,"y":0,"scale":1.0}},
				"commissions":{"highlight-completed":true},
				"composter":{"no-more-noises":false},
				"configconfig":{"enable-yacl":false,"enable-moulconfig":true,"wide-moulconfig":false},
				"copy-chat":{"copy-chat":false},
				"custom-skyblock-textures":{"enabled":true,"skulls-enabled":true,"cache-forever":true,"cache-duration":1,"model-overrides":true,"armor-overrides":true,"block-overrides":true,"legacy-minecraft-path-support":true,"legacy-cit":true,"recolor-text":true,"screen-layouts":true},
				"developer-capes":{"show-cape":true},
				"developer":{"auto-rebuild":false},
				"diana":{"ancestral-spade":true,"ancestral-teleport":{"button":null,"modifiers":{"modifiers":0}},"nearby-waypoints":true},
				"etherwarp-overlay":{"etherwarp-overlay":false,"only-show-while-sneaking":true,"cube":true,"cube-colour":{"h":0.779085,"s":1.0,"b":1.0,"a":60,"c":0},"cube-colour-fail":{"h":0.8875817,"s":1.0,"b":1.0,"a":60,"c":0},"cube-colour-tooclose":{"h":0.33333334,"s":1.0,"b":1.0,"a":60,"c":0},"cube-colour-toofar":{"h":0.16666667,"s":1.0,"b":1.0,"a":60,"c":0},"wireframe":false,"failure-text":false},
				"fairy-souls":{"show":false},
				"fixes":{"player-skins":true,"auto-sprint":false,"auto-sprint-keybinding":{"button":null,"modifiers":{"modifiers":0}},"auto-sprint-underwater":true,"auto-sprint-hud-toggle":true,"auto-sprint-hud":{"x":0,"y":0,"scale":1.0},"peek-chat":{"button":null,"modifiers":{"modifiers":0}},"peek-chat-scroll":false,"hide-mob-effects":false,"hide-potion-effects-hud":false,"disable-hurt-cam":false,"hide-slot-highlights":false,"hide-recipe-book":false,"hide-off-hand":false},
				"hud":{"day-count":false,"day-count-hud":{"x":0,"y":0,"scale":1.0},"fps-count":false,"fps-count-hud":{"x":0,"y":0,"scale":1.0},"ping-count":false,"ping-count-hud":{"x":0,"y":0,"scale":1.0}},
				"inventory-buttons-config":{"hover-text":true,"only-inv":false},
				"item-hotkeys":{"global-trade-interface":{"button":null,"modifiers":{"modifiers":0}}},
				"item-rarity-cosmetics":{"background":false,"background-hotbar":false},
				"jade-integration":{"progress":true,"blocks":true},
				"junk-highlighter":{"regex":"","highlight":{"button":{"key":"key.keyboard.left.control"},"modifiers":{"modifiers":0}}},
				"lore-timers":{"show":true,"show-creation":true,"format":"SOCIALIST"},
				"missing-enchantments":{"enabled":true,"show-missing-enchantments":{"button":{"key":"key.keyboard.left.shift"},"modifiers":{"modifiers":0}},"show-upgradable-enchantments":false,"show-conflicting-enchantments":false},
				"party-commands":{"enable":false,"cooldown":2000,"ignore-own":false},
				"pets":{"highlight-pet":true,"pet-overlay":false,"pet-overlay-hud":{"x":0,"y":0,"scale":1.0},"pet-overlay-hud-style":"PLAIN_NO_BACKGROUND"},
				"pickaxe-info":{"ability-cooldown":false,"disable-in-dungeons":true,"show-on-tools":"pick-and-drill","ability-scale":16,"ability-colour":{"h":0.011655013,"s":0.7647059,"b":0.73333335,"a":128,"c":0},"ability-cooldown-toast":false,"fuel-bar":true},
				"power-user":{"show-item-id":false,"copy-item-id":{"button":null,"modifiers":{"modifiers":0}},"copy-texture-pack-id":{"button":null,"modifiers":{"modifiers":0}},"copy-nbt-data":{"button":null,"modifiers":{"modifiers":0}},"copy-lore":{"button":null,"modifiers":{"modifiers":0}},"copy-skull-texture":{"button":null,"modifiers":{"modifiers":0}},"entity-data":{"button":null,"modifiers":{"modifiers":0}},"copy-item-stack":{"button":null,"modifiers":{"modifiers":0}},"copy-title":{"button":null,"modifiers":{"modifiers":0}},"export-item-stack":{"button":null,"modifiers":{"modifiers":0}},"export-recipe":{"button":null,"modifiers":{"modifiers":0}},"export-npc-location":{"button":null,"modifiers":{"modifiers":0}},"highlight-non-overlay":false,"dont-highlight-semicolon-items":false,"slot-numbers":{"button":null,"modifiers":{"modifiers":0}},"copy-animated-skins":false},
				"price-data":{"enable-always":true,"enable-keybind":{"button":null,"modifiers":{"modifiers":0}},"stack-size-keybind":{"button":{"key":"key.keyboard.left.shift"},"modifiers":{"modifiers":0}},"avg-lowest-bin-days":"THREEDAYAVGLOWESTBIN","bz-price-type":"ORDERPRICES"},
				"pristine-profit":{"timeout":30000,"position":{"x":0,"y":0,"scale":1.0},"fine-gemstones":false},
				"quick-commands":{"join":true,"dh":true},
				"repo":{"username":"NotEnoughUpdates","reponame":"NotEnoughUpdates-REPO","branch":"master","autoUpdate":true,"enable-rei":true,"disable-item-groups":true,"enable-super-craft":true,"warn-for-missing-item-list-mod":true,"perfect-renders":"render"},
				"save-cursor-position":{"enable":true,"tolerance":500},
				"slot-locking":{"lock":{"button":{"key":"key.keyboard.l"},"modifiers":{"modifiers":0}},"lock-uuid":{"button":{"key":"key.keyboard.l"},"modifiers":{"modifiers":1}},"bind":{"button":{"key":"key.keyboard.l"},"modifiers":{"modifiers":0}},"lock-bind":false,"require-quick-move":true,"bind-render":"ONLY_BOXES","bind-only-in-inv":false,"multi-bind":true,"hunting-box":false,"drop-in-dungeons":true,"drop-message":true,"drop-sound":true},
				"storage-overlay":{"always-replace":true,"outline-active-page":false,"outline-active-page-colour":{"h":0.16666667,"s":1.0,"b":1.0,"a":255,"c":0},"inactive-page-tooltips":false,"rows":3,"height":324,"retain-scroll":true,"scroll-speed":10,"inverse-scroll":false,"padding":5,"margin":20,"block-item-scrolling":true,"highlight-search-results":true,"highlight-search-results-colour":{"h":0.33333334,"s":1.0,"b":0.6901961,"a":255,"c":0}},
				"wardrobe-keybinds":{"wardrobe-keybinds":false,"change-page":{"button":{"key":"key.keyboard.enter"},"modifiers":{"modifiers":0}},"next-page":{"button":{"key":"key.keyboard.d"},"modifiers":{"modifiers":0}},"previous-page":{"button":{"key":"key.keyboard.a"},"modifiers":{"modifiers":0}},"slot-1":{"button":{"key":"key.keyboard.1"},"modifiers":{"modifiers":0}},"slot-2":{"button":{"key":"key.keyboard.2"},"modifiers":{"modifiers":0}},"slot-3":{"button":{"key":"key.keyboard.3"},"modifiers":{"modifiers":0}},"slot-4":{"button":{"key":"key.keyboard.4"},"modifiers":{"modifiers":0}},"slot-5":{"button":{"key":"key.keyboard.5"},"modifiers":{"modifiers":0}},"slot-6":{"button":{"key":"key.keyboard.6"},"modifiers":{"modifiers":0}},"slot-7":{"button":{"key":"key.keyboard.7"},"modifiers":{"modifiers":0}},"slot-8":{"button":{"key":"key.keyboard.8"},"modifiers":{"modifiers":0}},"slot-9":{"button":{"key":"key.keyboard.9"},"modifiers":{"modifiers":0}},"allow-unequipping":true},
				"waypoints":{"temp-waypoint-duration":30000,"show-index":true,"skip-to-nearest":false,"reset-order-on-swap":true}
			}"""
		).jsonObject
	}
}
