package moe.nea.firmament.repo

import java.io.IOException
import org.apache.logging.log4j.LogManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.Firmament
import moe.nea.firmament.apis.CollectionResponse
import moe.nea.firmament.apis.CollectionSkillData
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.net.HttpUtil

object HypixelStaticData {
	private val logger = LogManager.getLogger("Firmament.HypixelStaticData")
	private const val HYPIXEL = "https://api.hypixel.net"
	private const val AUCTIONS = "https://api.eliteskyblock.com/resources/auctions/neu"

	/** The cheapest offer in the auction house. */
	var lowestBin: Map<SkyblockId, Double> = mapOf()
		private set

	/** What the cheapest offer was on average during the last three days. */
	var avg3dlowestBin: Map<SkyblockId, Double> = mapOf()
		private set

	/** When the last good answer about the auction house came. */
	var auctionsFrom = TimeMark.farPast()
		private set
	var bazaarData: Map<SkyblockId.BazaarStock, BazaarData> = mapOf()
		private set

	/** When the last good answer about the Bazaar came. */
	var bazaarFrom = TimeMark.farPast()
		private set
	/** Whether an item without a price is really not for sale. */
	val hasPrices get() = bazaarData.isNotEmpty() && lowestBin.isNotEmpty()

	var collectionData: Map<String, CollectionSkillData> = mapOf()
		private set

	@Serializable
	data class BazaarData(
		@SerialName("product_id")
		val productId: SkyblockId.BazaarStock,
		@SerialName("quick_status")
		val quickStatus: BazaarStatus,
		@SerialName("buy_summary")
		private val sellOffers: List<Offer> = listOf(),
		@SerialName("sell_summary")
		private val buyOrders: List<Offer> = listOf(),
	) {
		/** What one costs right now. The menu of the Bazaar shows the best offer, the [quickStatus] an average. */
		val buyNow: Double? get() = sellOffers.firstOrNull()?.pricePerUnit ?: quickStatus.buyPrice.takeIf { it > 0 }

		/** What somebody pays for one right now. */
		val sellNow: Double? get() = buyOrders.firstOrNull()?.pricePerUnit ?: quickStatus.sellPrice.takeIf { it > 0 }
	}

	@Serializable
	data class Offer(val pricePerUnit: Double)

	@Serializable
	data class BazaarStatus(
		val sellPrice: Double,
		val sellVolume: Long,
		val sellMovingWeek: Long,
		val sellOrders: Long,
		val buyPrice: Double,
		val buyVolume: Long,
		val buyMovingWeek: Long,
		val buyOrders: Long
	)

	@Serializable
	private data class BazaarResponse(
		val success: Boolean,
		val products: Map<SkyblockId.BazaarStock, BazaarData> = mapOf(),
	)


	fun getPriceOfItem(item: SkyblockId): Double? =
		bazaarData[SkyblockId.BazaarStock.fromSkyBlockId(item)]?.quickStatus?.buyPrice ?: lowestBin[item]

	fun hasBazaarStock(item: SkyblockId.BazaarStock): Boolean {
		return item in bazaarData
	}

	fun hasAuctionHouseOffers(item: SkyblockId): Boolean {
		return (item in lowestBin) // TODO: || (item in biddableAuctionPrices)
	}

	fun spawnDataCollectionLoop() {
		untilItWorks("collections", ::updateCollectionData)
		untilItWorks("auction house prices") {
			while (true) {
				fetchAuctionHousePrices()
				delay(2.minutes)
			}
		}
		untilItWorks("Bazaar prices") {
			while (true) {
				fetchBazaarPrices()
				delay(2.minutes)
			}
		}
	}

	/** One bad answer or a minute without internet must not end this for the whole evening. */
	private fun untilItWorks(what: String, work: suspend () -> Unit) {
		Firmament.coroutineScope.launch {
			while (true) {
				try {
					return@launch work()
				} catch (e: CancellationException) {
					throw e
				} catch (e: Exception) {
					logger.warn("Could not update the $what", e)
				}
				delay(30.seconds)
			}
		}
	}

	private suspend inline fun <reified T : Any> ask(url: String): T =
		withTimeoutOrNull(30.seconds) { HttpUtil.request(url).forJson<T>().await() }
			?: throw IOException("No answer from $url")

	private suspend fun fetchAuctionHousePrices() {
		val cheapest = ask<Map<SkyblockId, Double>>(AUCTIONS)
		val usual = ask<Map<SkyblockId, Double>>("$AUCTIONS/average-lbin/3day")
		if (cheapest.isEmpty()) throw IOException("No auction house prices in the answer")
		lowestBin = cheapest
		avg3dlowestBin = usual
		auctionsFrom = TimeMark.now()
	}

	private suspend fun fetchBazaarPrices() {
		val response = ask<BazaarResponse>("$HYPIXEL/skyblock/bazaar")
		if (!response.success || response.products.isEmpty()) throw IOException("No Bazaar prices in the answer")
		bazaarData = response.products
		bazaarFrom = TimeMark.now()
	}

	private suspend fun updateCollectionData() {
		val response = ask<CollectionResponse>("$HYPIXEL/resources/skyblock/collections")
		if (!response.success) throw IOException("No collections in the answer")
		collectionData = response.collections
	}
}
