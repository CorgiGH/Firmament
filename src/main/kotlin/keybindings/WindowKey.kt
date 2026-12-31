package moe.nea.firmament.keybindings

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import com.mojang.blaze3d.platform.InputConstants
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ClientInitEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.features.world.NavigationHelper
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.util.MC

/** The key that opens the window. It is the only one of ours in Options > Controls, all others are found in the window. */
object WindowKey {
	const val ID = "key.firmament.window"
	val start = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_U)
	val mapping = KeyMapping(ID, InputConstants.KEY_U, KeyMapping.Category.register(Firmament.identifier("main")))

	/** The game keeps it without Shift, Ctrl and Alt. */
	var key: SavedKeyBinding
		get() = SavedKeyBinding.withoutMods(GenericInputButton.ofKeyName(mapping.saveString()))
		set(value) {
			mapping.setKey(value.button.toInputKey())
			KeyMapping.resetMapping()
			MC.options.save()
		}

	/** Later the game has already read its options. */
	@Subscribe
	fun onInit(event: ClientInitEvent) {
		KeyMappingHelper.registerKeyMapping(mapping, KeyMappingContext.IN_GAME)
	}

	@Subscribe
	fun onTick(event: TickEvent) {
		var isPressed = false
		while (mapping.consumeClick()) isPressed = true
		if (isPressed && MC.screen == null) Window.open(if (NavigationHelper.startsWithWarp) "places" else null)
	}
}
