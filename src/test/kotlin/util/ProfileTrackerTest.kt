package moe.nea.firmament.test.util

import java.util.UUID
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import moe.nea.firmament.util.ProfileTracker

class ProfileTrackerTest {
	private val account = UUID(1, 1)
	private val limeId = UUID(2, 1)
	private val kiwiId = UUID(2, 2)

	private val saved = mutableMapOf<String, UUID>()
	private val withFiles = mutableSetOf<UUID>()

	/** The game was started again. */
	private fun tracker() = ProfileTracker(saved, { it in withFiles }, {})

	@Test
	fun testTheRealIdIsKeptForItsName() {
		tracker().apply {
			hearName(account, "Apple (Co-op)")
			Assertions.assertNull(id)
			hearRealId(limeId)
			Assertions.assertEquals(limeId, id)
		}
		tracker().apply {
			hearName(account, "Apple")
			Assertions.assertEquals(limeId, id)
		}
	}

	@Test
	fun testTheRealIdMayComeFirst() {
		tracker().apply {
			hearRealId(limeId)
			hearName(account, "Apple")
			Assertions.assertEquals(limeId, id)
		}
	}

	@Test
	fun testWithoutTheRealIdItGetsOneOfItsOwn() {
		val own = tracker().run {
			hearName(account, "Apple")
			stopWaiting()
			id
		}
		Assertions.assertNotNull(own)
		tracker().apply {
			hearName(account, "Apple")
			Assertions.assertEquals(own, id)
			hearName(account, "Kiwi")
			stopWaiting()
			Assertions.assertNotEquals(own, id)
			hearName(UUID(1, 2), "Apple")
			stopWaiting()
			Assertions.assertNotEquals(own, id, "The profile of another account")
		}
	}

	@Test
	fun testTheRealIdReplacesAnIdWithoutFiles() {
		tracker().apply {
			hearName(account, "Apple")
			stopWaiting()
			hearRealId(limeId)
			Assertions.assertEquals(limeId, id)
		}
	}

	@Test
	fun testAnIdWithFilesNeverChanges() {
		tracker().apply {
			hearName(account, "Apple")
			stopWaiting()
			val own = id!!
			withFiles.add(own)
			hearRealId(limeId)
			stopWaiting()
			Assertions.assertEquals(own, id)
		}
	}

	@Test
	fun testAnotherServerMayBeAnotherProfile() {
		tracker().apply {
			hearName(account, "Apple")
			hearRealId(limeId)
			changeServer()
			Assertions.assertFalse(hasName)
			Assertions.assertEquals(limeId, id, "Until the server says something else")
			stopWaiting()
			Assertions.assertEquals(limeId, id)
			hearName(account, "Kiwi")
			hearRealId(kiwiId)
			Assertions.assertEquals(kiwiId, id)
			changeServer()
			hearName(account, "Apple")
			Assertions.assertEquals(limeId, id)
			leave()
			Assertions.assertNull(id)
		}
	}

	@Test
	fun testWithoutANameTheRealIdIsEnough() {
		tracker().apply {
			hearRealId(limeId)
			Assertions.assertNull(id)
			stopWaiting()
			Assertions.assertEquals(limeId, id)
		}
	}

	@Test
	fun testTheNameIsTheSameInChatAndPlayerList() {
		tracker().apply {
			hearName(account, "Not Allowed To Quit Skyblock Ever Again (Co-op)")
			hearRealId(limeId)
			changeServer()
			hearName(account, " Not Allowed To Quit Skyblock Ever Again ♲ Ⓑ")
			Assertions.assertEquals(limeId, id)
			hearName(account, "\uD83C\uDF1F")
			Assertions.assertEquals(limeId, id, "This is no name")
		}
	}
}
