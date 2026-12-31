package moe.nea.firmament.features.mining

import org.joml.Vector2i
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.util.BazaarPriceStrategy
import moe.nea.firmament.util.FirmFormatters.formatCommas
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.StringUtil.parseIntWithComma
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.useMatch
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

object PristineProfitTracker {
	val identifier: String
		get() = "pristine-profit"

	enum class GemstoneKind(
		val label: String,
	) {
		SAPPHIRE("Sapphire"),
		RUBY("Ruby"),
		AMETHYST("Amethyst"),
		AMBER("Amber"),
		TOPAZ("Topaz"),
		JADE("Jade"),
		JASPER("Jasper"),
		OPAL("Opal"),
		PERIDOT("Peridot"),
		ONXY("Onyx"),
		AQUAMARINE("Aquamarine"),
		CITRINE("Citrine"),
		;

		val flawedId: SkyblockId = SkyblockId("FLAWED_${name}_GEM")
		val fineId: SkyblockId = SkyblockId("FINE_${name}_GEM")
	}

	@Config
	object TConfig : ManagedConfig(identifier, Category.MINING) {
		val enabled by toggle("enabled") { true }
		val timeout by duration("timeout", 5.seconds, 120.seconds) { 30.seconds }
		val position by position(
			"position", 160, 2 * Theme.LINE_HEIGHT,
			sample = { graphics -> draw(graphics, this, rates(1_250_000.0, 2_400_000.0)) }
		) { Vector2i(5, 240) }
		val useFineGemstones by toggle("fine-gemstones") { false }
	}

	val sellingStrategy = BazaarPriceStrategy.SELL_ORDER

	val pristineRegex =
		"PRISTINE! You found . Flawed (?<kind>${
			GemstoneKind.entries.joinToString("|") { it.label }
		}) Gemstone x(?<count>[0-9,]+)!".toPattern()

	val collectionHistogram = Histogram<Double>(10000, 180.seconds)

	/**
	 * Separate histogram for money, since money changes based on gemstone, therefore we cannot calculate money from collection.
	 */
	val moneyHistogram = Histogram<Double>(10000, 180.seconds)

	val ROUGHS_PER_FLAWED = 80
	val FLAWED_PER_FINE = 80

	/** Full numbers up to 100,000, then 124K, 1.2M, 12.5M. */
	fun money(amount: Double): String = when {
		amount < 100_000 -> formatCommas(amount.toLong())
		amount < 999_500 -> "${Math.round(amount / 1000)}K"
		else -> "${Math.round(amount / 100_000) / 10.0}M".replace(".0M", "M")
	}

	/** A rate from a few seconds of mining says nothing yet. */
	private val enoughToCount = 10.seconds

	@Subscribe
	fun onHud(event: HudRenderEvent) {
		if (!TConfig.enabled || collectionHistogram.latestUpdate().passedTime() >= TConfig.timeout) return
		val gemstones = collectionHistogram.averagePer({ it }, enoughToCount)
		val coins = moneyHistogram.averagePer({ it }, enoughToCount)
		val lines = if (gemstones == null || coins == null) {
			listOf(tr("firmament.pristine-profit.counting", "Gemstones: counting..."))
		} else {
			// The histogram gives the amount per ten seconds
			val perHour = 1.0 * 3600 / enoughToCount.inWholeSeconds
			rates(gemstones * perHour, coins * perHour)
		}
		draw(event.context, TConfig.position, lines)
	}

	private fun rates(gemstones: Double, coins: Double): List<Component> = listOf(
		tr("firmament.pristine-profit.collection", "Gemstones: ${formatCommas(gemstones.toLong())} an hour"),
		if (coins > 0) tr("firmament.pristine-profit.money", "Coins: ${money(coins)} an hour")
		else tr("firmament.pristine-profit.no-price", "Coins: no price right now"),
	)

	private fun draw(graphics: GuiGraphicsExtractor, place: HudMeta, lines: List<Component>) {
		graphics.pose().pushMatrix()
		place.applyTransformations(graphics.pose())
		lines.forEachIndexed { index, line ->
			graphics.text(MC.font, line, 0, index * Theme.LINE_HEIGHT, Theme.TEXT, true)
		}
		graphics.pose().popMatrix()
	}

	@Subscribe
	fun onMessage(it: ProcessChatEvent) {
		pristineRegex.useMatch(it.unformattedString) {
			val gemstoneKind = GemstoneKind.valueOf(group("kind").uppercase())
			val flawedCount = parseIntWithComma(group("count"))
			val moneyAmount =
				if (TConfig.useFineGemstones) sellingStrategy.getSellPrice(gemstoneKind.fineId) * flawedCount / FLAWED_PER_FINE
				else sellingStrategy.getSellPrice(gemstoneKind.flawedId) * flawedCount
			moneyHistogram.record(moneyAmount)
			collectionHistogram.record((flawedCount * ROUGHS_PER_FLAWED).toDouble())
		}
	}
}
