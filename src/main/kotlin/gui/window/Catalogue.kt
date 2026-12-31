package moe.nea.firmament.gui.window

import net.minecraft.network.chat.Component
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.util.data.ManagedConfig

/** Every setting a player sees, in the order and under the heading where it stands. What is missing here is shown nowhere. */
object Catalogue {
	class Section(val id: String, val rows: List<Row>) {
		val title: String get() = Component.translatable("firmament.settings.$id").string

		/** One word, for the place where all of them stand side by side. */
		val shortTitle: String get() = Component.translatable("firmament.settings.$id.short").string
	}

	/**
	 * Options are written "group.option". [more] opens under the row. [others] are the mods that do the same.
	 * [move] is the thing on the screen that belongs to it.
	 */
	class Row(
		val option: String,
		vararg val more: String,
		val others: List<String> = emptyList(),
		val move: String? = null,
	)

	val sections = listOf(
		Section(
			"items", listOf(
				Row("price-data.enable-always", others = listOf("skyblocker")),
				Row("missing-enchantments.enabled"),
				Row("lore-timers.show"),
				Row("item-rarity-cosmetics.background", others = listOf("skyblocker")),
				Row("item-hotkeys.global-trade-interface", others = listOf("skyblocker")),
				Row("junk-highlighter.highlight", "junk-highlighter.words"),
			),
		),
		Section(
			"item-list", listOf(
				Row("repo.item-list"),
				Row("repo.item-groups"),
				Row("repo.redownload"),
				Row("custom-skyblock-textures.enabled"),
			),
		),
		Section(
			"inventory", listOf(
				Row("storage-overlay.always-replace"),
				Row("slot-locking.bind"),
				Row("slot-locking.tap-locks", "slot-locking.drop-in-dungeons", others = listOf("skyblocker")),
				Row("inventory-buttons-config.open-editor", "inventory-buttons-config.only-inv"),
				Row("wardrobe-keybinds.wardrobe-keybinds", others = listOf("skyblocker", "skyhanni")),
				Row("save-cursor-position.enable"),
				Row("pets.highlight-pet", others = listOf("skyhanni")),
			),
		),
		Section(
			"screen", listOf(
				Row("hud.coordinates", move = "hud.coordinates-hud"),
				Row("hud.fps-count", others = listOf("aaron-mod"), move = "hud.fps-count-hud"),
				Row("hud.ping-count", move = "hud.ping-count-hud"),
				Row("hud.day-count", move = "hud.day-count-hud"),
				Row("pets.pet-overlay", "pets.pet-overlay-hud-style", move = "pets.pet-overlay-hud"),
			),
		),
		Section(
			"tools", listOf(
				Row(
					"etherwarp-overlay.etherwarp-overlay",
					"etherwarp-overlay.cube",
					"etherwarp-overlay.wireframe",
					others = listOf("skyblocker"),
				),
				Row(
					"bonemerang-overlay.bonemerang-overlay",
					"bonemerang-overlay.highlight-hit-entities",
					move = "bonemerang-overlay.bonemerang-overlay-hud",
				),
				Row("block-zapper-overlay.block-zapper-overlay", "block-zapper-overlay.undo-key"),
			),
		),
		Section(
			"mining", listOf(
				Row("commissions.highlight-completed", others = listOf("skyblocker")),
				Row("pickaxe-info.ability-cooldown", "pickaxe-info.show-on-tools", "pickaxe-info.disable-in-dungeons"),
				Row("pickaxe-info.ability-cooldown-toast"),
				Row("pickaxe-info.fuel-bar", others = listOf("skyblocker")),
				Row(
					"pristine-profit.enabled",
					"pristine-profit.timeout",
					"pristine-profit.fine-gemstones",
					move = "pristine-profit.position",
				),
			),
		),
		Section(
			"chat", listOf(
				Row("chat-links.links-enabled"),
				// Aaron's Mod has this too, but in its version for 26.3 no picture ever shows up.
				Row("chat-links.image-enabled", "chat-links.allowed-hosts"),
				Row("copy-chat.copy-chat", others = listOf("aaron-mod", "skyhanni", "chatpatches")),
				Row("fixes.peek-chat", "fixes.peek-chat-scroll"),
				Row("auto-completions.warp-complete", others = listOf("skyblocker", "skyhanni")),
				Row("auto-completions.warp-is"),
				Row("quick-commands.join"),
				Row("quick-commands.dh"),
			),
		),
		Section(
			"events", listOf(
				Row("diana.ancestral-spade", "diana.ancestral-teleport", others = listOf("skyblocker", "sbo")),
				Row("diana.nearby-waypoints", others = listOf("skyblocker", "sbo")),
				Row("anniversary.shiny-pigs", move = "anniversary.pig-hud"),
				Row(
					"centuryraffle.highlight-cake-players",
					"centuryraffle.highlight-all-cake-players",
					others = listOf("skyhanni"),
				),
				Row("carnival.bombs-solver", others = listOf("skyhanni")),
			),
		),
		Section(
			"comfort", listOf(
				Row(
					"fixes.auto-sprint",
					"fixes.auto-sprint-keybinding",
					"fixes.auto-sprint-underwater",
					"fixes.auto-sprint-hud-toggle",
					move = "fixes.auto-sprint-hud",
				),
				Row("fixes.disable-hurt-cam"),
				Row("fixes.hide-potion-effects-hud"),
				Row("fixes.hide-mob-effects"),
				Row("fixes.hide-off-hand"),
				Row("fixes.hide-recipe-book"),
				Row("fixes.hide-slot-highlights"),
				Row("composter.no-more-noises"),
				Row("fairy-souls.show", "fairy-souls.found-here", "fairy-souls.reset", others = listOf("skyblocker", "skyhanni")),
			),
		),
		Section(
			"places", listOf(
				Row("places.friend-spots"),
				Row("places.save-key"),
				Row("places.send-key"),
			),
		),
	)

	private val byOption = sections.flatMap { it.rows }.associateBy { it.option }

	fun row(option: String): Row? = byOption[option]

	/** The name of an [option] of this [row] when the row itself is not in sight: "Always sprint: In water too". */
	fun fullName(row: Row, option: ManagedOption<*>): String {
		val name = option.labelText.string
		val parent = ManagedConfig.findOption(row.option)?.takeIf { it !== option } ?: return name
		return "${parent.labelText.string}: $name"
	}
}
