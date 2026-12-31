package moe.nea.firmament.test.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.util.FirmFormatters

class FirmFormattersTest {
	@Test
	fun `prices are full numbers up to a hundred thousand`() {
		val expected = mapOf(
			0.8 to "0.8", 4.0 to "4", 99.94 to "99.9", 99.96 to "100", 1250.4 to "1,250", 75_520.0 to "75,520",
			99_999.4 to "99,999", 99_999.6 to "100K", 124_400.0 to "124K", 999_499.0 to "999K",
			999_500.0 to "1M", 1_234_567.0 to "1.2M", 12_500_000.0 to "12.5M", 999_949_999.0 to "999.9M",
			999_950_000.0 to "1B", 3_440_000_000.0 to "3.4B",
		)
		assertEquals(expected.values.toList(), expected.keys.map(FirmFormatters::formatPrice))
	}

	@Test
	fun `a time does not end in zero seconds`() {
		assertEquals("2h", FirmFormatters.formatTimespan(2.hours))
		assertEquals("1d6h", FirmFormatters.formatTimespan(30.hours))
		assertEquals("5m", FirmFormatters.formatTimespan(5.minutes))
		assertEquals("5m30s", FirmFormatters.formatTimespan(5.minutes + 30.seconds))
		assertEquals("0s", FirmFormatters.formatTimespan(0.seconds))
		assertEquals("2.5s", FirmFormatters.formatTimespan(2500.milliseconds))
	}
}
