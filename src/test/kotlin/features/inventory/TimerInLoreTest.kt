package moe.nea.firmament.test.features.inventory

import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.features.inventory.TimerInLore
import moe.nea.firmament.test.testutil.EnglishTexts

class TimerInLoreTest {
	/** A Wednesday */
	private val now = ZonedDateTime.of(2026, 12, 30, 19, 20, 0, 0, ZoneOffset.UTC)

	@BeforeEach
	fun openMenu() {
		EnglishTexts.load()
		TimerInLore.forget(ScreenChangeEvent(null, null))
	}

	private fun read(vararg lines: String, item: String = "Menu"): List<String> {
		val lore = lines.mapTo(mutableListOf<Component>()) { Component.literal(it) }
		TimerInLore.addTimes(lore, item, now)
		return lore.map { it.string }
	}

	private fun timeFor(line: String) = read(line, item = "Menu with $line").drop(1).singleOrNull()

	@Test
	fun `a countdown says when it ends`() {
		assertEquals("Ends at 21:25", timeFor("Ends in: 2h 5m"))
		assertEquals("Ends at 21:25", timeFor("Ends in: 2h 5m 10s"))
		assertEquals("Ends at 21:25", timeFor("Ends in: 2h 4m 59s"))
		assertEquals("Ends at 07:00 tomorrow", timeFor("Ends in: 11h 40m"))
		assertEquals("Ends at 07:00 on Friday", timeFor("Ends in: 1d 11h 40m"))
		assertEquals("Ends at 07:00 on 12 January", timeFor("Ends in: 12d 11h 40m"))
	}

	@Test
	fun `what the text leaves open is not made up`() {
		assertEquals("Resets around 22:00", timeFor("Resets in: 2h"))
		assertEquals("Ends around Saturday", timeFor("Ends in: 2 days"))
	}

	@Test
	fun `only a cooldown that is running ends`() {
		assertEquals("Available at 19:25", timeFor("On cooldown: 5m"))
		assertNull(timeFor("Cooldown: 60s"))
		assertNull(timeFor("Shot Cooldown: 0.5s"))
	}

	@Test
	fun `an event ends after it has started`() {
		assertEquals(
			listOf("Starts in: 1h 40m", "Starts at 21:00", "Event lasts for 1h!", "Ends around 22:00"),
			read("Starts in: 1h 40m", "Event lasts for 1h!")
		)
		assertEquals(
			listOf("Starts in: 1h 40m", "Starts at 21:00", "Duration: 20m", "Finishes at 21:20"),
			read("Starts in: 1h 40m", "Duration: 20m")
		)
	}

	@Test
	fun `what has not begun yet could begin now`() {
		assertEquals("Finishes at 19:40", timeFor("Duration: 20m"))
		assertEquals(
			listOf("Ends in: 1h 40m", "Ends at 21:00", "Event lasts for 1h!"),
			read("Ends in: 1h 40m", "Event lasts for 1h!")
		)
	}

	@Test
	fun `lines without a time stay alone`() {
		assertEquals(listOf("Ends in: Soon"), read("Ends in: Soon"))
		assertEquals(listOf("Click to view!"), read("Click to view!"))
		assertEquals(listOf("Spooky Festival (2h 5m)"), read("Spooky Festival (2h 5m)"))
		assertEquals(listOf("Spooky Festival (2h 5m)", "Starts at 21:25"), read("Spooky Festival (2h 5m)", item = "Day 29"))
		assertNull(TimerInLore.parse("Ends in: Soon"))
	}

	@Test
	fun `a date of another mod is enough`() {
		val lore = mutableListOf<Component>(
			Component.literal("Starts in: 2h 5m"),
			Component.literal("30 Dec 21:25").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC),
		)
		TimerInLore.addTimes(lore, "Dark Auction", now)
		assertEquals(2, lore.size)
	}

	@Test
	fun `the time does not jump while the countdown runs`() {
		read("Ends in: 2h 5m", item = "Bank")
		val lore = mutableListOf<Component>(Component.literal("Ends in: 2h 5m"))
		TimerInLore.addTimes(lore, "Bank", now.plusSeconds(50))
		assertEquals("Ends at 21:25", lore.last().string)
	}
}
