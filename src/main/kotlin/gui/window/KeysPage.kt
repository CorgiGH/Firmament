package moe.nea.firmament.gui.window

import moe.nea.firmament.keybindings.OwnKey
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

/** Every key of the mod, also the ones that cannot be changed. The search finds them among the settings. */
object KeysPage : Page {
	override val id = "keys"
	override val title get() = tr("firmament.keys.title", "Keys").string
	override val icon = "keys"

	override fun hint() = tr("firmament.keys.hint", "Click a key, then press the new one. Esc instead: no key.").string

	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {
		ui.scroll(id, x, y, width, height) { inner, start, w ->
			// The ones that already do something stand on top.
			val (world, menus) = OwnKey.all().sortedByDescending { it.start.isBound }.partition { it.isInWorld }
			var line = start
			fun put(row: SettingRow) {
				row.draw(inner, x, line)
				line += row.height + 1
			}
			line += inner.heading(tr("firmament.keys.world", "In the world").string, x, line, w)
			world.forEach { put(SettingRows.of(it, w)) }
			if (Window.pages().any { it.id == "commands" }) put(commands(w))
			line += 6
			line += inner.heading(tr("firmament.keys.menus", "In menus").string, x, line, w)
			menus.forEach { put(SettingRows.of(it, w)) }
			fixed().forEach { (name, about, key) -> put(fixed(name, about, key, w)) }
			line - start
		}
	}

	private fun commands(width: Int): SettingRow {
		val open = tr("firmament.window.open", "Open").string
		val button = Control(MC.font.width(open) + 12) { ui, x, y, w ->
			ui.button(open, x, y, w) { (ui.screen as? WindowScreen)?.show("commands") }
		}
		return SettingRow(
			tr("firmament.keys.commands", "Keys that type a command").string,
			tr("firmament.keys.commands.about", "You make them on their own page.").string,
			listOf(), button, listOf(), width,
		)
	}

	private fun isOn(option: String) = ManagedConfig.findOption(option)?.value == true

	/** Keys that belong to something that is switched on, and always stay the same. */
	private fun fixed(): List<Triple<String, String, String>> = listOfNotNull(
		Triple(
			tr("firmament.keys.search-storage", "Search all storage").string,
			tr("firmament.keys.search-storage.about", "While the storage is open.").string,
			tr("firmament.keys.search-storage.key", "Ctrl + F").string,
		).takeIf { isOn("storage-overlay.always-replace") },
		Triple(
			tr("firmament.keys.wardrobe", "Put on a set").string,
			tr("firmament.keys.wardrobe.about", "In the wardrobe.").string,
			tr("firmament.keys.wardrobe.key", "1 to 9").string,
		).takeIf { isOn("wardrobe-keybinds.wardrobe-keybinds") },
		Triple(
			tr("firmament.keys.enchants", "Read the missing enchants").string,
			tr("firmament.keys.enchants.about", "Point at an item and hold it.").string,
			tr("firmament.keys.enchants.key", "Shift").string,
		).takeIf { isOn("missing-enchantments.enabled") },
	)

	private fun fixed(name: String, about: String, key: String, width: Int): SettingRow {
		val label = Control(MC.font.width(key) + 6) { ui, x, y, _ -> ui.text(key, x, y + 3, Theme.SOFT) }
		return SettingRow(name, about, listOf(), label, listOf(), width)
	}
}
