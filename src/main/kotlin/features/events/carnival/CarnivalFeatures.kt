package moe.nea.firmament.features.events.carnival

import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.data.ManagedConfig

object CarnivalFeatures {
	@Config
	object TConfig : ManagedConfig(identifier, Category.EVENTS) {
		val enableBombSolver by toggle("bombs-solver") { OtherMods.free("carnival.bombs-solver") }
	}

	@Serializable
	data class Seen(var fruitDiggingGuide: Boolean = false)

	/** The guide is offered once, not before every game. */
	@Config
	object DSeen : DataHolder<Seen>(serializer(), "carnival-seen", ::Seen)

	val identifier: String
		get() = "carnival"
}
