package moe.nea.firmament.gui.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.data.ManagedConfig

object KeyBindingHandler : ManagedConfig.OptionHandler<SavedKeyBinding> {
	override fun toJson(element: SavedKeyBinding): JsonElement? {
		return Json.encodeToJsonElement(element)
	}

	override fun fromJson(element: JsonElement): SavedKeyBinding {
		return Json.decodeFromJsonElement(element)
	}
}
