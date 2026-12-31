package moe.nea.firmament.test.features.chat

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.chat.JoinTarget

class JoinTargetTest {
	private fun id(input: String) = (JoinTarget.parse(input) as JoinTarget.Instance).id
	private fun name(input: String) = (JoinTarget.parse(input) as JoinTarget.Instance).name

	@Test
	fun floors() {
		assertEquals("CATACOMBS_FLOOR_SEVEN", id("f7"))
		assertEquals("Floor 7", name("F 7"))
		assertEquals("CATACOMBS_FLOOR_THREE", id("floor three"))
		assertEquals("MASTER_CATACOMBS_FLOOR_THREE", id("m3"))
		assertEquals("Master Mode 3", name("master 3"))
		for (entrance in listOf("fe", "e", "entrance", "f0")) assertEquals("CATACOMBS_ENTRANCE", id(entrance))
	}

	@Test
	fun kuudra() {
		assertEquals("KUUDRA_INFERNAL", id("k5"))
		assertEquals("Infernal Kuudra", name("k inf"))
		assertEquals("KUUDRA_HOT", id("khot"))
		assertEquals("KUUDRA_NORMAL", id("t1"))
		assertEquals("Basic Kuudra", name("kbasic"))
	}

	@Test
	fun mistakes() {
		assertEquals(JoinTarget.NoFloor("9"), JoinTarget.parse("f9"))
		assertEquals(JoinTarget.NoFloor("8"), JoinTarget.parse("m8"))
		assertEquals(JoinTarget.NoKuudra("6"), JoinTarget.parse("k6"))
		assertEquals(JoinTarget.Unknown, JoinTarget.parse("m"))
		assertEquals(JoinTarget.Unknown, JoinTarget.parse("f"))
		assertEquals(JoinTarget.Unknown, JoinTarget.parse("skyblock"))
		for (word in listOf("kuudra", "tier", "master", "master mode", "floor", "dungeon", "dungeons", "catacombs", "tank", "ms", "fo"))
			assertEquals(JoinTarget.Unknown, JoinTarget.parse(word), word)
	}
}
