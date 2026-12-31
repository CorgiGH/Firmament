package moe.nea.firmament.test

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.Json
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.extension
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.walk
import moe.nea.firmament.test.testutil.ItemResources

class TextsTest {
	private val places = listOf("main/kotlin/commands", "main/kotlin/features", "main/kotlin/repo", "main/kotlin/util", "compat", "texturePacks")

	/** The texts of a file get lost if it holds several classes and no function or property beside them. */
	@OptIn(ExperimentalPathApi::class)
	@Test
	fun `all texts in the code reach the game`() {
		val known = Json.decodeFromString<Map<String, String>>(ItemResources.loadString("assets/firmament/lang/en_us.json")).keys
		val text = "\\btr\\(\\s*\"([^\"]+)\"".toRegex()
		val lost = places.flatMap { place -> Path.of("../../src", place).walk().filter { it.extension == "kt" } }
			.flatMap { file -> text.findAll(file.readText()).map { file.name to it.groupValues[1] } }
			.filter { (_, key) -> key !in known }
		assertEquals(listOf<Pair<String, String>>(), lost)
	}
}
