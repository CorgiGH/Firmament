

package moe.nea.firmament.gui.config

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import moe.nea.firmament.util.data.ManagedConfig

class DurationHandler(val min: Duration, val max: Duration) :
    ManagedConfig.OptionHandler<Duration> {
    override fun toJson(element: Duration): JsonElement? {
        return JsonPrimitive(element.inWholeMilliseconds)
    }

    override fun fromJson(element: JsonElement): Duration {
        return element.jsonPrimitive.long.toDuration(DurationUnit.MILLISECONDS).coerceIn(min, max)
    }
}
