package moe.nea.firmament.repo

import java.math.BigDecimal
import java.math.RoundingMode
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.removeColorCodes

/** Turns what the item data says about recipes into words that fit on a page. */
object RecipeText {
	private val conditionStart = "^Requires:?\\s*".toRegex()

	/** What the player must have unlocked, "Blaze Rod VII" for example. Null if nothing. */
	fun condition(text: String?): String? =
		text?.removeColorCodes()?.trim()?.replace(conditionStart, "")?.ifEmpty { null }

	/** A seller or a monster without what the item data writes behind the name. */
	fun sellerName(displayName: String): String =
		displayName.removeColorCodes().removeSuffix(" (NPC)").removeSuffix(" (Rift NPC)").trim()

	private val percentRegex = "([0-9]*\\.?[0-9]+)\\s*%".toRegex()

	/** How many of a hundred monsters drop it. Null if nobody knows. */
	fun percent(chance: String?): Double? =
		chance?.removeColorCodes()?.let(percentRegex::find)?.groupValues?.get(1)?.toDoubleOrNull()

	/** "12.5%", for rare things "1 in 800", "?" if nobody knows. */
	fun shortChance(chance: String?): String {
		val text = chance?.removeColorCodes()?.trim()
		if (text.isNullOrEmpty()) return "?"
		val percent = percent(text) ?: return text
		if (percent <= 0) return text
		if (percent < 1) return "1 in " + FirmFormatters.formatShortest(100 / percent)
		val digits = if (percent < 10) 2 else 1
		return BigDecimal(percent).setScale(digits, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "%"
	}
}
