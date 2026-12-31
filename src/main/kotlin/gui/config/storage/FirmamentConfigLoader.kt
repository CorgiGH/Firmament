package moe.nea.firmament.gui.config.storage

import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.jsonObject
import kotlin.io.path.Path
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.data.IConfigProvider
import moe.nea.firmament.util.data.IDataHolder
import moe.nea.firmament.util.json.intoGson
import moe.nea.firmament.util.json.intoKotlinJson

object FirmamentConfigLoader {
	val currentConfigVersion = 1001
	val configFolder = Path("config/firmament")
		.toAbsolutePath()
	val storageFolder = configFolder.resolve("storage")
	val profilePath = configFolder.resolve("profiles")
	val tagLines = listOf(
		"<- your config version here",
		"I'm a teapot",
		"mail.example.com ESMTP",
		"Apples"
	)
	val configVersionFile = configFolder.resolve("config.version")

	val allConfigs: List<IDataHolder<*>> = IConfigProvider.providers.allValidInstances.flatMap { it.configs }

	fun loadConfig() {
		if (configFolder.exists()) {
			if (!configVersionFile.exists()) {
				LegacyImporter.importFromLegacy()
			}
			updateConfigs()
		} else {
			writeConfigVersion()
		}
		allConfigs.forEach { holder ->
			when (holder.storageClass) {
				ConfigStorageClass.PROFILE -> savedProfiles().forEach { load(holder, it) }
				else -> load(holder, Unit)
			}
		}
	}

	private fun savedProfiles(): List<UUID> =
		if (!profilePath.exists()) listOf()
		else profilePath.listDirectoryEntries().filter { it.isDirectory() }
			.mapNotNull { runCatching { UUID.fromString(it.name) }.getOrNull() }

	private fun folder(storageClass: ConfigStorageClass, key: Any?) = FirstLevelSplitJsonFolder(
		when (storageClass) {
			ConfigStorageClass.CONFIG -> configFolder
			ConfigStorageClass.STORAGE -> storageFolder
			ConfigStorageClass.PROFILE -> profilePath.resolve(key.toString())
		}
	)

	@Suppress("UNCHECKED_CAST")
	private fun <T> load(holder: IDataHolder<T>, key: Any) {
		ErrorUtil.catch("Could not load ${holder.name}") {
			val folder = folder(holder.storageClass, key)
			folder.loadOrGoBack(holder.name) { holder.loadFrom(key as T, folder.load(holder.name)) }
				?: holder.loadFrom(key as T, null)
		}
	}

	private class Unsaved(val future: CompletableFuture<Void?>?) {
		val since = TimeMark.now()
		fun isReady() = future == null || future.isDone && since.passedTime() > 1.seconds
	}

	private val unsaved = ConcurrentHashMap<IDataHolder<*>, Unsaved>()

	fun markDirty(holder: IDataHolder<*>, future: CompletableFuture<Void?>? = null) {
		unsaved[holder] = Unsaved(future)
	}

	@Subscribe
	fun onTick(event: TickEvent) {
		unsaved.filterValues { it.isReady() }.keys.forEach { save(it) }
	}

	/** Saves what still waits for its turn, before the game closes. */
	fun saveAll() {
		unsaved.keys.forEach { save(it) }
	}

	private fun <T> save(holder: IDataHolder<T>) {
		unsaved.remove(holder)
		for (key in holder.keys()) {
			try {
				folder(holder.storageClass, key).save(holder.name, holder.saveTo(key))
			} catch (ex: Exception) {
				ErrorUtil.logError("Could not save ${holder.name}", ex)
			}
		}
	}

	private fun updateConfigs() {
		val startVersion = configVersionFile.readText().substringBefore(' ').trim().toIntOrNull() ?: return
		if (startVersion >= currentConfigVersion) return
		updateFolder(startVersion, ConfigStorageClass.CONFIG, null)
		updateFolder(startVersion, ConfigStorageClass.STORAGE, null)
		savedProfiles().forEach { updateFolder(startVersion, ConfigStorageClass.PROFILE, it) }
		writeConfigVersion()
	}

	private fun updateFolder(startVersion: Int, storageClass: ConfigStorageClass, key: UUID?) {
		val folder = folder(storageClass, key)
		val before = folder.loadAll()
		var data = before
		try {
			for (version in (startVersion + 1)..currentConfigVersion) {
				if (version == OriginalSettings.LAST_VERSION + 1) data = OriginalSettings.clean(data, storageClass)
				data = ConfigFixEvent.publish(ConfigFixEvent(storageClass, version, data.intoGson().asJsonObject))
					.data.intoKotlinJson().jsonObject
			}
			(before.keys + data.keys).forEach { folder.save(it, data[it]) }
		} catch (ex: Exception) {
			ErrorUtil.logError("Could not update the files in ${folder.folder}", ex)
		}
	}

	private fun writeConfigVersion() {
		configVersionFile.createParentDirectories()
		configVersionFile.writeText("$currentConfigVersion ${tagLines.random()}")
	}
}
