package moe.nea.firmament.features.inventory

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.LateItemTooltipEvent
import moe.nea.firmament.repo.HypixelStaticData
import moe.nea.firmament.util.FirmFormatters.formatPrice
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.asBazaarStock
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.getLogicalStackSize
import moe.nea.firmament.util.gold
import moe.nea.firmament.util.grey
import moe.nea.firmament.util.mc.DataComponentAccessor
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString
import moe.nea.firmament.util.white

object PriceData {
	val identifier: String
		get() = "price-data"

	@Config
	object TConfig : ManagedConfig(identifier) {
		val tooltipEnabled by toggle("enable-always") { OtherMods.free("price-data.enable-always") }
	}

	/** What an item costs, ready to be read. */
	data class Price(
		/** "Bazaar:" or "Auction house:" */
		val place: Component,
		/** For example "buy now 1,250, sell now 1,180". */
		val numbers: Component,
		/** For example "(12 min old)". Null as long as the numbers are fresh. */
		val age: Component? = null,
		/** What one brings right now. Only the Bazaar knows that. */
		val sellNow: Double? = null,
	)

	/**
	 * Null for everything that is neither on the Bazaar nor in the auction house.
	 * @param stack what the player points at or holds. Without it a pet has the price of the cheapest level.
	 */
	fun priceOf(item: SkyblockId, stack: DataComponentAccessor? = null): Price? {
		val bazaar = HypixelStaticData.bazaarData[item.asBazaarStock]
		if (bazaar != null) return bazaarPrice(bazaar.buyNow, bazaar.sellNow, HypixelStaticData.bazaarFrom.passedTime())
		val cheapest = HypixelStaticData.lowestBin
		val usual = HypixelStaticData.avg3dlowestBin
		val id = idsInAuctions(item, stack).firstOrNull { it in cheapest || it in usual } ?: return null
		return auctionPrice(cheapest[id], usual[id], HypixelStaticData.auctionsFrom.passedTime())
	}

	private val petLevel = "\\[Lvl (\\d+)]".toRegex()

	/** The auction prices know pets from level 100 and from level 200 on, and every year of a New Year Cake, on their own. */
	fun idsInAuctions(item: SkyblockId, stack: DataComponentAccessor?): List<SkyblockId> {
		if (stack == null) return listOf(item)
		val level = petLevel.find(stack.displayNameAccordingToNbt.unformattedString)?.groupValues?.get(1)?.toInt() ?: 0
		val number = if (level >= 100) level / 100 * 100 else stack.extraAttributes.getIntOr("new_years_cake", 0)
		return if (number > 0) listOf(SkyblockId("$item+$number"), item) else listOf(item)
	}

	fun bazaarPrice(buyNow: Double?, sellNow: Double?, age: Duration): Price {
		val buy = buyNow?.let(::formatPrice)
		val sell = sellNow?.let(::formatPrice)
		val numbers = when {
			buy != null && sell != null -> tr("firmament.price.bazaar.both", "buy now $buy, sell now $sell")
			buy != null -> tr("firmament.price.bazaar.buy", "buy now $buy")
			sell != null -> tr("firmament.price.bazaar.sell", "sell now $sell")
			else -> nothingNow()
		}
		return aged(Price(tr("firmament.price.bazaar", "Bazaar:"), numbers, sellNow = sellNow), age)
	}

	fun auctionPrice(cheapest: Double?, usual: Double?, age: Duration): Price? {
		val now = cheapest?.let(::formatPrice)
		val often = usual?.let(::formatPrice)
		val numbers = when {
			now != null && often != null -> tr("firmament.price.auction.both", "cheapest $now, usually $often")
			now != null -> tr("firmament.price.auction.cheapest", "cheapest $now")
			often != null -> tr("firmament.price.auction.usual", "none right now, usually $often")
			else -> return null
		}
		return aged(Price(tr("firmament.price.auction", "Auction house:"), numbers), age)
	}

	fun nothingNow() = tr("firmament.price.unknown", "No price right now")

	private fun aged(price: Price, age: Duration): Price = when {
		age < 10.minutes -> price
		age < 60.minutes -> price.copy(age = tr("firmament.price.age", "(${age.inWholeMinutes} min old)"))
		else -> price.copy(numbers = nothingNow(), sellNow = null)
	}

	/** The lines below an item. */
	fun linesFor(price: Price, amount: Long): List<Component> {
		val line = Component.empty().white()
			.append(price.place.copy().gold()).append(" ").append(price.numbers)
		if (price.age != null) line.append(" ").append(price.age.copy().grey())
		if (amount <= 1 || price.sellNow == null) return listOf(line)
		val all = formatPrice(price.sellNow * amount)
		return listOf(line, tr("firmament.price.stack", "All $amount: sell now $all").grey())
	}

	/** Every way in which a price may already stand on an item. */
	private val pricesOfOthers = "(?i)^(Buy|Sell) price:|Bazaar (Buy|Sell) Price:|Lowest BIN Price:|Avg\\. Price:".toRegex()

	fun hasPrice(lines: List<Component>): Boolean = lines.any {
		// Skyblocker draws its lines as a grid, whose words only show up in this long form.
		pricesOfOthers.containsMatchIn(it.string.trimStart()) || pricesOfOthers.containsMatchIn(it.toString())
	}

	@Subscribe
	fun onTooltip(event: LateItemTooltipEvent) {
		if (!TConfig.tooltipEnabled) return
		val item = event.stack.accessor()
		val price = item.skyBlockId?.let { priceOf(it, item) } ?: return
		if (!hasPrice(event.lines)) event.lines.addAll(linesFor(price, item.getLogicalStackSize()))
	}
}
