package moe.nea.firmament.keybindings

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Options
import net.minecraft.network.chat.Component
import moe.nea.firmament.features.macros.CommandAction
import moe.nea.firmament.features.macros.CommandsPage
import moe.nea.firmament.features.macros.MacroData
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.tr

/** Finds out what else happens when a key is pressed, so that one press does not do two things. */
object KeyUses {
	/** The names of everything else that listens to the key [self] in the same place. */
	fun others(self: OwnKey, key: SavedKeyBinding = self.value): List<String> {
		if (!key.isBound) return listOf()
		return ours(self, key, OwnKey.all()) +
			(if (self.isInWorld) commands(key) else listOf()) +
			games(self, key, MC.options).map { "${Component.translatable(it.name).string} (${owner(it)})" }
	}

	internal fun ours(self: OwnKey, key: SavedKeyBinding, all: List<OwnKey>): List<String> =
		all.filter { it.id != self.id && it.isInWorld == self.isInWorld && it.value == key }.map { it.name }

	/** The game does not ask for Shift, Ctrl and Alt: its keys go off with them as well. */
	private fun games(self: OwnKey, key: SavedKeyBinding, options: Options): List<KeyMapping> {
		val pressed = key.button.toInputKey()
		return options.keyMappings.filter {
			it.matches(pressed) && it !== WindowKey.mapping && it.category != KeyMapping.Category.DEBUG &&
				isInSamePlace(self, it, options) && !isKeptFrom(self, key, it)
		}
	}

	/** Most mods do not tell where their keys work. Then it is the world. */
	private fun isInSamePlace(self: OwnKey, mapping: KeyMapping, options: Options): Boolean {
		// Fabric counts these as working everywhere, but in a menu nothing happens.
		if (!self.isInWorld && mapping in setOf(options.keyChat, options.keySocialInteractions, options.keyAdvancements)) return false
		val place = if (self.isInWorld) KeyMappingContext.IN_GAME else KeyMappingContext.IN_SCREEN
		return KeyMappingContext.conflicts(place, KeyMappingContext.of(mapping))
	}

	/** A press that saves or sends a spot does not reach the game: Shift+U is not U, and O does not show the friends. */
	private fun isKeptFrom(self: OwnKey, key: SavedKeyBinding, mapping: KeyMapping) = when {
		self.id.startsWith("places.") -> !key.modifiers.isEmpty() || mapping.name == "key.friends"
		self.id == CommandsPage.id -> !key.modifiers.isEmpty()
		else -> false
	}

	private fun commands(key: SavedKeyBinding): List<String> {
		val macros = MacroData.DConfig.data
		return macros.comboActions.filter { it.keySequence.firstOrNull() == key && (it.action as CommandAction).sent.isNotBlank() }
			.map { it.action.label.string } +
			macros.wheels.filter { it.keyBinding == key }.map { tr("firmament.key.wheel", "The wheel with commands").string }
	}

	/** Who a key belongs to: some mods put theirs into the groups of the game. */
	private fun owner(mapping: KeyMapping): String {
		val group = mapping.category.id().namespace
		val mods = FabricLoader.getInstance()
		val mod = listOf(group).plus(mapping.name.split('.')).filter { it != "minecraft" }
			.firstNotNullOfOrNull { mods.getModContainer(it).orElse(null) }
		return mod?.metadata?.name ?: if (group == "minecraft") "Minecraft" else mapping.category.label().string
	}
}
