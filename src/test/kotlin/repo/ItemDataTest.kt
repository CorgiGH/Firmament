package moe.nea.firmament.test.repo

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.repo.ItemData
import moe.nea.firmament.repo.ItemData.Work
import moe.nea.firmament.test.testutil.EnglishTexts
import moe.nea.firmament.util.TimeMark

class ItemDataTest {
	@BeforeEach
	fun texts() = EnglishTexts.load()

	private fun ago(time: Duration) = TimeMark.ago(time)
	private val old = ItemData(loaded = true, from = LocalDate.of(2026, 12, 28))

	@Test
	fun `without data it says what is being done`() {
		assertEquals("Getting the item list…", ItemData(work = Work.Asking).firstTime)
		assertEquals("Getting the item list… 12 MB", ItemData(work = Work.Downloading(12_400_000)).firstTime)
		assertEquals("Almost done… 43%", ItemData(work = Work.Unpacking(43)).firstTime)
		assertEquals("Could not get the item list. Is the internet on?", ItemData(failed = true, offline = true).firstTime)
		assertEquals("Could not get the item list. The mod keeps trying.", ItemData(failed = true).firstTime)
		assertEquals("Try again", ItemData(failed = true).button)
		assertTrue(ItemData(failed = true).canUpdate)
	}

	@Test
	fun `up to date says when that was checked`() {
		val fresh = old.copy(checkedAt = ago(5.minutes))
		assertEquals("Up to date, checked 5 min ago.", fresh.sentence)
		assertEquals("Update now", fresh.button)
		assertEquals("Up to date, checked just now.", old.copy(checkedAt = ago(20.seconds)).sentence)
	}

	@Test
	fun `right after an update the button says that it worked`() {
		val done = old.copy(checkedAt = TimeMark.now())
		assertEquals("Up to date", done.button)
		assertFalse(done.canUpdate)
	}

	@Test
	fun `while it works the button shows the progress and does nothing`() {
		val working = old.copy(work = Work.Unpacking(43), checkedAt = ago(5.minutes))
		assertEquals("Getting the newest item list…", working.sentence)
		assertEquals("Updating… 43%", working.button)
		assertFalse(working.canUpdate)
	}

	@Test
	fun `after a failure the old data stays`() {
		assertEquals("Could not update. The list from 28 Dec stays in use.", old.copy(failed = true).sentence)
		assertEquals("Could not update. The list from last time stays in use.", old.copy(from = null, failed = true).sentence)
		assertEquals("Update now", old.copy(failed = true).button)
	}

	@Test
	fun `times are short`() {
		assertEquals("59 min ago", ItemData.ago(59.minutes))
		assertEquals("3 h ago", ItemData.ago(3.hours + 20.minutes))
		assertEquals("a day ago", ItemData.ago(30.hours))
		assertEquals("2 days ago", ItemData.ago(2.days))
	}
}
