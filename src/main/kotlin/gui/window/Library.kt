package moe.nea.firmament.gui.window

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromStream
import moe.nea.firmament.Firmament
import moe.nea.firmament.util.ErrorUtil

/** Something this mod is made with, and the licence it comes under. */
class Library(val name: String, val by: String, val licence: String, val website: String?) {

	/** An entry of the file that is written when the mod is built. */
	@Serializable
	private class Software(
		val projectName: String,
		val developers: List<Developer> = listOf(),
		val licenses: List<Licence> = listOf(),
		val webPresence: String? = null,
	)

	@Serializable
	private class Developer(val name: String)

	@Serializable
	private class Licence(val licenseName: String)

	companion object {
		/** What was built into the mod itself, then the other mods its file brings along. */
		val all: List<Library> by lazy { (builtIn() + broughtAlong()).distinctBy { it.name } }

		@OptIn(ExperimentalSerializationApi::class)
		private fun builtIn(): List<Library> = ErrorUtil.catch("Could not read the licences") {
			val file = Library::class.java.getResourceAsStream("/LICENSES-FIRMAMENT.json") ?: error("There is no such file")
			file.use { Firmament.json.decodeFromStream<List<Software>>(it) }.map { software ->
				Library(
					software.projectName, software.developers.joinToString { it.name },
					software.licenses.joinToString { it.licenseName }, software.webPresence,
				)
			}
		}.or { listOf() }

		private fun broughtAlong(): List<Library> = Firmament.modContainer.containedMods.map { it.metadata }
			.map { mod ->
				Library(
					mod.name, mod.authors.joinToString { it.name },
					mod.license.joinToString(), mod.contact.get("homepage").orElse(null),
				)
			}
			.sortedBy { it.name.lowercase() }
	}
}
