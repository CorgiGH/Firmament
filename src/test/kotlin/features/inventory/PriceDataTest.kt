package moe.nea.firmament.test.features.inventory

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.minutes
import net.minecraft.ChatFormatting
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.world.item.Items
import moe.nea.firmament.features.inventory.PriceData
import moe.nea.firmament.test.testutil.EnglishTexts
import moe.nea.firmament.test.testutil.ItemResources
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.mc.LazyItemStack
import moe.nea.firmament.util.mc.setCustomName
import moe.nea.firmament.util.skyBlockId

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

	private fun idsOf(item: LazyItemStack) = PriceData.idsInAuctions(item.skyBlockId!!, item).map { it.neuItem }

	@Test
	fun `grown pets have prices of their own`() {
		assertEquals(listOf("RABBIT;5+100", "RABBIT;5"), idsOf(ItemResources.loadItem("pets/rabbit-selected")))
		assertEquals(listOf("MITHRIL_GOLEM;4"), idsOf(ItemResources.loadItem("pets/mithril-golem-not-selected")))

		fun pet(name: String) = PriceData.idsInAuctions(
			SkyblockId("GOLDEN_DRAGON;4"), LazyItemStack.build(Items.PLAYER_HEAD) { setCustomName(Component.literal(name)) }
		).first().neuItem
		assertEquals("GOLDEN_DRAGON;4+200", pet("[Lvl 200] Golden Dragon"))
		assertEquals("GOLDEN_DRAGON;4+100", pet("⭐ [Lvl 199] Golden Dragon ✦"))
		assertEquals("GOLDEN_DRAGON;4", pet("[Lvl 101 → 200] Golden Dragon"))
	}

	@Test
	fun `every year of a cake has a price of its own`() {
		val cake = LazyItemStack.build(Items.CAKE) {
			extraAttributes = CompoundTag().apply {
				putString("id", "NEW_YEAR_CAKE")
				putInt("new_years_cake", 316)
			}
		}
		assertEquals(listOf("NEW_YEAR_CAKE+316", "NEW_YEAR_CAKE"), idsOf(cake))
		assertEquals(listOf("HYPERION"), idsOf(ItemResources.loadItem("hyperion")))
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
