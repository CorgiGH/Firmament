package moe.nea.firmament.gui.config.storage

import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText
import kotlin.io.path.writeText
import moe.nea.firmament.Firmament
import moe.nea.firmament.util.ErrorUtil

/**
 * A folder with one json file for each topic. Beside every file lies the one before the last change, with the ending
 * `.old`.
 */
class FirstLevelSplitJsonFolder(
	val folder: Path
) {
	private fun file(name: String) = folder.resolve("$name.json")
	private fun oldFile(name: String) = folder.resolve("$name.json.old")

	/** @return null if there is no such file */
	fun load(name: String): JsonElement? =
		file(name).takeIf { it.exists() }?.let { Firmament.json.parseToJsonElement(it.readText()) }

	/**
	 * Loads all files. The ones that cannot be read are replaced by the ones before them.
	 */
	fun loadAll(): JsonObject {
		if (!folder.exists()) return JsonObject(mapOf())
		return JsonObject(folder.listDirectoryEntries("*.json").map { it.nameWithoutExtension }.mapNotNull { name ->
			loadOrGoBack(name) { load(name) }?.let { name to it }
		}.toMap())
	}

	/**
	 * Tries [read] with the file, and once more with the one before it. What cannot be read is put aside.
	 *
	 * @return null if there is nothing that can be read
	 */
	fun <T> loadOrGoBack(name: String, read: () -> T): T? {
		repeat(2) {
			try {
				return read()
			} catch (ex: Exception) {
				ErrorUtil.logError("Could not read ${file(name)}, going back to the file before it", ex)
				if (!file(name).exists()) return null
				file(name).moveTo(folder.resolve("$name.json.broken-${System.currentTimeMillis()}"), overwrite = true)
				if (oldFile(name).exists()) oldFile(name).moveTo(file(name))
			}
		}
		return null
	}

	/** Writes the file if it changed. It is either written completely or not at all. */
	fun save(name: String, element: JsonElement?) {
		val file = file(name)
		val text = element?.let { Firmament.json.encodeToString(JsonElement.serializer(), it) }
		if (text == file.takeIf { it.exists() }?.readText()) return
		if (file.exists()) file.copyTo(oldFile(name), overwrite = true)
		if (text == null) {
			file.deleteExisting()
		} else {
			folder.createDirectories()
			val newFile = folder.resolve("$name.json.new")
			newFile.writeText(text)
			newFile.moveTo(file, StandardCopyOption.ATOMIC_MOVE)
		}
	}
}
