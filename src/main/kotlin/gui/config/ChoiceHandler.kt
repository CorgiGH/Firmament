package moe.nea.firmament.gui.config

import kotlinx.serialization.json.JsonElement
import kotlin.jvm.optionals.getOrNull
import net.minecraft.network.chat.Component
import net.minecraft.util.StringRepresentable
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.json.KJsonOps

class ChoiceHandler<E>(
	val enumClass: Class<E>,
	val universe: List<E>,
) : ManagedConfig.OptionHandler<E> where E : Enum<E>, E : StringRepresentable {
	val codec = StringRepresentable.fromEnum {
		@Suppress("UNCHECKED_CAST", "PLATFORM_CLASS_MAPPED_TO_KOTLIN")
		(universe as java.util.List<*>).toArray(arrayOfNulls<Enum<E>>(0)) as Array<E>
	}

	/** Every value, with the name the player reads. */
	fun named(option: ManagedOption<*>): List<Pair<E, String>> = universe.map {
		it to Component.translatable(option.rawLabelText + ".choice." + it.name.lowercase()).string
	}

	override fun toJson(element: E): JsonElement? {
		return codec.encodeStart(KJsonOps.INSTANCE, element)
			.promotePartial { ErrorUtil.softError("Failed to encode json element '$element': $it") }.result()
			.getOrNull()
	}

	override fun fromJson(element: JsonElement): E {
		return codec.decode(KJsonOps.INSTANCE, element)
			.promotePartial { ErrorUtil.softError("Failed to decode json element '$element': $it") }
			.result()
			.get()
			.first
	}
}
