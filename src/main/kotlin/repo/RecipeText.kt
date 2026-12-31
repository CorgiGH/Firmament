package moe.nea.firmament.repo

import com.google.gson.JsonObject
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

	private val slayers = mapOf(
		"ZOMBIE" to "Zombie", "SPIDER" to "Spider", "WOLF" to "Wolf", "EMAN" to "Enderman", "BLAZE" to "Blaze",
	)
	private val slayerOnItem = "Requires (\\w+ Slayer \\d+)".toRegex()

	/** "Enderman Slayer 6", for the items that only say so in a field of their own. Null if it takes no slayer. */
	fun slayer(itemFile: JsonObject?): String? {
		val (boss, level) = itemFile?.get("slayer_req")?.asString?.split("_")?.takeIf { it.size == 2 } ?: return null
		// The field is not always right, the text on the item is.
		return itemFile.getAsJsonArray("lore")
			?.firstNotNullOfOrNull { slayerOnItem.find(it.asString.removeColorCodes())?.groupValues?.get(1) }
			?: slayers[boss]?.let { "$it Slayer $level" }
	}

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
