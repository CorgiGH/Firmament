package moe.nea.firmament.features.macros

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.minecraft.network.chat.Component
import moe.nea.firmament.util.MC

@Serializable
sealed interface HotkeyAction {
	val label: Component
	fun execute()
}

/** [name] is what the wheel shows; without one it shows the start of the command. */
@Serializable
@SerialName("command")
data class CommandAction(val command: String, val name: String = "") : HotkeyAction {
	/** As it is sent: players like to type the slash along. */
	val sent: String get() = command.trim().removePrefix("/")

	val shortName: String get() = name.trim().ifEmpty { sent.take(12).trimEnd() }

	override val label: Component
		get() = Component.literal("/$sent")

	override fun execute() {
		MC.sendCommand(sent)
	}
}
