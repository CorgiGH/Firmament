package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.window.Library

class LibraryTest {
	@Test
	fun `everything built into the mod stands there with its author and licence`() {
		val names = Library.all.map { it.name }
		assertEquals(listOf("Firmament", "MoulConfig", "RepoParser", "LibNinePatch", "cloth-basic-math"), names.take(5))
		assertEquals(listOf<String>(), Library.all.filter { it.by.isEmpty() || it.licence.isEmpty() }.map { it.name })
	}
}
