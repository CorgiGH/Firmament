package moe.nea.firmament.features.chat

/** What the words behind /join mean. [name] is what the player reads. */
sealed interface JoinTarget {
	data class Instance(val id: String, val name: String) : JoinTarget
	data class NoFloor(val floor: String) : JoinTarget
	data class NoKuudra(val tier: String) : JoinTarget
	data object Unknown : JoinTarget

	companion object {
		private val floors = listOf("ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN")
		private val tiers = listOf("NORMAL", "HOT", "BURNING", "FIERY", "INFERNAL")
		private val tierNames = listOf("Basic", "Hot", "Burning", "Fiery", "Infernal")

		private val entrance = Regex("(?:floor|catacombs|cata|f)?(?:0|e|entrance)")

		// (?>) keeps to the longest word, or else "kuudra" would be a "k" with the tier "uudra"
		private val kuudra = Regex("(?>kuudratier|kuudra|k|tier|t)(.+)")
		private val master = Regex("(?>mastermode|master|mm|m)(.+)")
		private val floor = Regex("(?>floor|catacombs|cata|dungeons|dungeon|f|c|d)(.+)")

		/** "3", "three" and "thr" are the third one; anything else is none. */
		private fun level(text: String, words: List<String>): Int = text.toIntOrNull()?.let { it - 1 }
			?: if (text.length < 3) -1 else words.indexOfFirst { it.startsWith(text, ignoreCase = true) }

		fun parse(input: String): JoinTarget {
			val words = input.replace(" ", "").lowercase()
			if (words.matches(entrance)) return Instance("CATACOMBS_ENTRANCE", "the Entrance")
			kuudra.matchEntire(words)?.let { match ->
				val text = match.groupValues[1]
				val tier = if (text == "basic") 0 else level(text, tiers)
				return if (tier in tiers.indices) Instance("KUUDRA_${tiers[tier]}", "${tierNames[tier]} Kuudra")
				else if (text[0].isDigit()) NoKuudra(text) else Unknown
			}
			val isMaster = master.matchEntire(words)
			val text = (isMaster ?: floor.matchEntire(words))?.groupValues?.get(1) ?: return Unknown
			val level = level(text, floors)
			return when {
				level !in floors.indices -> if (text[0].isDigit()) NoFloor(text) else Unknown
				isMaster != null -> Instance("MASTER_CATACOMBS_FLOOR_${floors[level]}", "Master Mode ${level + 1}")
				else -> Instance("CATACOMBS_FLOOR_${floors[level]}", "Floor ${level + 1}")
			}
		}
	}
}
