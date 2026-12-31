package moe.nea.firmament.util.data

import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import moe.nea.firmament.Firmament
import moe.nea.firmament.gui.config.storage.ConfigStorageClass
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.util.SBData

sealed class IDataHolder<T> {
	/**
	 * Saves this at once. Data that is slow to write and changes often comes with a [future] which is done as soon as it
	 * is ready to be written. That is saved after a quiet second.
	 */
	fun markDirty(future: CompletableFuture<Void?>? = null) {
		FirmamentConfigLoader.markDirty(this, future)
	}

	init {
		require(this.javaClass.getAnnotation(Config::class.java) != null)
	}

	/** The name of the file, without its ending. */
	abstract val name: String
	abstract val storageClass: ConfigStorageClass
	abstract fun keys(): Collection<T>

	/** @return null if everything is as it was at the start. Then there is no file. */
	abstract fun saveTo(key: T): JsonElement?

	/** @param saved null if there is no file */
	abstract fun loadFrom(key: T, saved: JsonElement?)
}

/** @return null if [value] is what everybody starts with */
private fun <T> encodeChanged(serializer: KSerializer<T>, value: T, default: T): JsonElement? =
	Firmament.json.encodeToJsonElement(serializer, value)
		.takeIf { it != Firmament.json.encodeToJsonElement(serializer, default) }

open class ProfileKeyedConfig<T>(
	override val name: String,
	val serializer: KSerializer<T>,
	val default: () -> T & Any,
) : IDataHolder<UUID>() {

	override val storageClass: ConfigStorageClass
		get() = ConfigStorageClass.PROFILE
	private val profiles = mutableMapOf<UUID, T & Any>()

	val data: T & Any
		get() = profiles.getOrPut(SBData.profileIdOrNil, default)

	override fun keys(): Collection<UUID> {
		return profiles.keys
	}

	override fun saveTo(key: UUID): JsonElement? {
		return encodeChanged(serializer, profiles[key] ?: return null, default())
	}

	override fun loadFrom(key: UUID, saved: JsonElement?) {
		profiles[key] = saved?.let { Firmament.json.decodeFromJsonElement(serializer, it) } ?: default()
	}
}

abstract class GenericConfig<T>(
	override val name: String,
	val serializer: KSerializer<T>,
	val default: () -> T,
) : IDataHolder<Unit>() {

	private var _data: T? = null

	val data get() = _data ?: error("Config $this not loaded — forgot to register?")

	override fun keys(): Collection<Unit> {
		return listOf(Unit)
	}

	open fun onLoad() {
	}

	override fun saveTo(key: Unit): JsonElement? {
		return encodeChanged(serializer, data, default())
	}

	override fun loadFrom(key: Unit, saved: JsonElement?) {
		_data = saved?.let { Firmament.json.decodeFromJsonElement(serializer, it) } ?: default()
		onLoad()
	}
}
