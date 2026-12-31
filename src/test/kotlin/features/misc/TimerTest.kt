package moe.nea.firmament.test.features.misc

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.misc.TimerFeature

class TimerTest {
	@Test
	fun names() {
		assertEquals("5 minute timer", TimerFeature.defaultName(5.minutes))
		assertEquals("1 hour 30 minute timer", TimerFeature.defaultName(90.minutes))
		assertEquals("45 second timer", TimerFeature.defaultName(45.seconds))
	}

	@Test
	fun countdown() {
		assertEquals("4:32", TimerFeature.countdown(4.minutes + 32.seconds))
		assertEquals("0:01", TimerFeature.countdown(10.milliseconds))
		assertEquals("1:04:05", TimerFeature.countdown(1.hours + 4.minutes + 5.seconds))
	}
}
