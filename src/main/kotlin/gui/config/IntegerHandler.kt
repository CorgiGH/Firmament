

package moe.nea.firmament.gui.config

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import moe.nea.firmament.util.data.ManagedConfig

class IntegerHandler(val min: Int, val max: Int) : ManagedConfig.OptionHandler<Int> {
    override fun toJson(element: Int): JsonElement? {
        return JsonPrimitive(element)
    }

    override fun fromJson(element: JsonElement): Int {
        return element.jsonPrimitive.int.coerceIn(min, max)
    }
}
