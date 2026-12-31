package moe.nea.firmament.test.util

import java.io.File
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class TextsInCodeTest {
	/**
	 * The compiler keeps the texts of a file with its only class or with its top level functions. A file with several
	 * classes and no such function loses them, and the player reads "firmament.window.title". Split such a file.
	 */
	@Test
	fun testTextsInCodeReachTheGame() {
		val texts = Json.parseToJsonElement(javaClass.getResource("/assets/firmament/lang/en_us.json")!!.readText()).jsonObject
		val project = generateSequence(File("").absoluteFile) { it.parentFile }.first { it.resolve("translations").isDirectory }
		val written = Regex("\\btr\\(\\s*\"([^\"$]+)\"")
		val lost = listOf("main", "compat", "texturePacks").flatMap { project.resolve("src/$it").walk() }
			.filter { it.extension == "kt" }
			.flatMap { file -> written.findAll(file.readText()).map { "${file.name}: ${it.groupValues[1]}" } }
			.filter { it.substringAfter(": ") !in texts }
		Assertions.assertEquals(listOf<String>(), lost)
	}
}
