package moe.nea.firmament.features.macros

import kotlinx.serialization.Serializable
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder

@Serializable
data class MacroData(
	var comboActions: List<ComboKeyAction> = listOf(),
	var wheels: List<MacroWheel> = listOf(),
) {
	@Config
	object DConfig : DataHolder<MacroData>(kotlinx.serialization.serializer(), "macros", ::MacroData) {
		override fun onLoad() {
			apply()
		}

		fun apply() {
			ComboProcessor.setActions(usable(data.comboActions))
			RadialMacros.setWheels(data.wheels)
		}
	}

	companion object {
		/**
		 * The rows that can work: with a key and a command, and not in the way of a row above (the same keys, or keys
		 * that start like them).
		 */
		fun usable(actions: List<ComboKeyAction>): List<ComboKeyAction> {
			val kept = mutableListOf<ComboKeyAction>()
			for (action in actions) {
				val keys = action.keySequence
				if ((action.action as CommandAction).sent.isBlank() || keys.isEmpty() || !keys.all { it.isBound }) continue
				if (kept.any { it.keySequence.zip(keys).all { (a, b) -> a == b } }) continue
				kept.add(action)
			}
			return kept
		}
	}
}
