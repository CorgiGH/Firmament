package moe.nea.firmament.test.features.inventory

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.minutes
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import moe.nea.firmament.features.inventory.PriceData
import moe.nea.firmament.test.testutil.EnglishTexts

class PriceDataTest {
	@BeforeEach
	fun texts() = EnglishTexts.load()

	private fun textOf(price: PriceData.Price?, amount: Long = 1) =
		PriceData.linesFor(price!!, amount).map { it.string }

	@Test
	fun `the Bazaar has one line`() {
		assertEquals(listOf("Bazaar: buy now 1,250, sell now 1,180"), textOf(PriceData.bazaarPrice(1250.0, 1180.0, 1.minutes)))
		assertEquals(listOf("Bazaar: buy now 1,250"), textOf(PriceData.bazaarPrice(1250.0, null, 1.minutes)))
	}

	@Test
	fun `a stack has a second one`() {
		assertEquals(
			listOf("Bazaar: buy now 1,250, sell now 1,180", "All 64: sell now 75,520"),
			textOf(PriceData.bazaarPrice(1250.0, 1180.0, 1.minutes), 64)
		)
	}

	@Test
	fun `the auction house names the cheapest and the usual price`() {
		assertEquals(
			listOf("Auction house: cheapest 1.2M, usually 1.4M"),
			textOf(PriceData.auctionPrice(1_200_000.0, 1_400_000.0, 1.minutes), 3)
		)
		assertEquals(
			listOf("Auction house: none right now, usually 1.4M"),
			textOf(PriceData.auctionPrice(null, 1_400_000.0, 1.minutes))
		)
		assertNull(PriceData.auctionPrice(null, null, 1.minutes))
	}

	@Test
	fun `old prices say so`() {
		assertEquals(
			listOf("Bazaar: buy now 10, sell now 9 (12 min old)"),
			textOf(PriceData.bazaarPrice(10.0, 9.0, 12.minutes))
		)
		assertEquals(listOf("Bazaar: No price right now"), textOf(PriceData.bazaarPrice(10.0, 9.0, 61.minutes), 64))
	}

	@Test
	fun `only the first word is gold`() {
		val line = PriceData.linesFor(PriceData.bazaarPrice(10.0, 9.0, 1.minutes), 1).single()
		val gold = TextColor.fromLegacyFormat(ChatFormatting.GOLD)
		assertEquals(listOf("Bazaar:"), line.toFlatList().filter { it.style.color == gold }.map { it.string })
	}

	@Test
	fun `prices of other mods are recognized`() {
		fun assertKnown(line: String) = assertTrue(PriceData.hasPrice(listOf(Component.literal("Diamond"), Component.literal(line))), line)
		assertKnown("Bazaar Buy Price:")
		assertKnown("Bazaar Sell Price: 1,180 Coins")
		assertKnown("Lowest BIN Price:     1,200,000 Coins")
		assertKnown("3 Day Avg. Price: 1.4M")
		assertFalse(PriceData.hasPrice(listOf("Diamond", "Right-click to buy!", "Price: 5 coins").map(Component::literal)))
	}
}
