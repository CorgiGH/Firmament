

package moe.nea.firmament.gui.config

import kotlinx.serialization.json.JsonElement
import moe.nea.firmament.util.data.ManagedConfig

class ClickHandler(val runnable: () -> Unit) : ManagedConfig.OptionHandler<Unit> {
    override fun toJson(element: Unit): JsonElement? {
        return null
    }

    override fun fromJson(element: JsonElement) {}
}
