package moe.nea.firmament.test.features.mining

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.mining.PristineProfitTracker

class GemstoneMoneyTest {
	@Test
	fun namesOfTheItems() {
		for (kind in PristineProfitTracker.GemstoneKind.entries)
			assertEquals("FLAWED_${kind.label.uppercase()}_GEM", kind.flawedId.neuItem)
	}

	@Test
	fun coins() {
		assertEquals("99,999", PristineProfitTracker.money(99_999.0))
		assertEquals("124K", PristineProfitTracker.money(124_000.0))
		assertEquals("1M", PristineProfitTracker.money(999_900.0))
		assertEquals("1.2M", PristineProfitTracker.money(1_234_000.0))
		assertEquals("12.5M", PristineProfitTracker.money(12_480_000.0))
	}
}
