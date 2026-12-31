package moe.nea.firmament.keybindings

import moe.nea.firmament.gui.config.KeyBindingHandler
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.gui.window.Catalogue
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

/** A key of this mod that the player can change, wherever it is saved. [isInWorld] or else it works in menus. */
class OwnKey(
	val id: String,
	val name: String,
	val about: String?,
	val isInWorld: Boolean,
	val start: SavedKeyBinding,
	private val get: () -> SavedKeyBinding,
	private val set: (SavedKeyBinding) -> Unit,
) {
	var value: SavedKeyBinding
		get() = get.invoke()
		set(value) = set.invoke(value)

	companion object {
		private val inMenus = setOf(
			"item-hotkeys.global-trade-interface",
			"junk-highlighter.highlight",
			"slot-locking.bind",
		)

		fun window() = OwnKey(
			WindowKey.ID,
			tr("firmament.key.window", "Open this window").string,
			tr("firmament.key.window.about", "It stands in the game's own list of keys as well.").string,
			true, WindowKey.start, { WindowKey.key }, { WindowKey.key = it },
		)

		@Suppress("UNCHECKED_CAST")
		fun of(option: ManagedOption<*>, name: String = option.labelText.string): OwnKey {
			val key = option as ManagedOption<SavedKeyBinding>
			return OwnKey(
				key.id, name, key.description?.string, key.id !in inMenus, key.default(), { key.value }, { key.value = it },
			)
		}

		/** In the order of the settings. A key that belongs to another setting has the name of that one in front. */
		fun all(): List<OwnKey> = listOf(window()) + Catalogue.sections.flatMap { it.rows }.flatMap { row ->
			listOf(row.option, *row.more).mapNotNull { id ->
				ManagedConfig.findOption(id)?.takeIf { it.handler == KeyBindingHandler }?.let { of(it, Catalogue.fullName(row, it)) }
			}
		}
	}
}
