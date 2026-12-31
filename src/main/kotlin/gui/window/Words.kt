package moe.nea.firmament.gui.window

/** What was typed into the search. Capitals, signs, spaces, an s at the end and British spelling make no difference. */
class Words(typed: String) {
	val text = plain(typed)
	private val parts = text.split(' ').map { if (it.length > 3) it.removeSuffix("s") else it }
	private val together = text.replace(" ", "")

	/** Whether one of the words of [text] starts with all that was typed. */
	fun startWordIn(text: String): Boolean = " ${this.text}" in " " + plain(text)

	/** Whether every typed word starts one of [text], or all of them together do: "offhand" is "off-hand". */
	fun startWordsIn(text: String): Boolean {
		val plain = " " + plain(text)
		return parts.all { " $it" in plain } || plain.indices.any { plain[it] == ' ' && isTogetherAt(it, plain) }
	}

	private fun isTogetherAt(start: Int, plain: String): Boolean {
		var next = start
		for (letter in together) {
			while (next < plain.length && plain[next] == ' ') next++
			if (next == plain.length || plain[next++] != letter) return false
		}
		return true
	}

	/** Whether every typed word stands in [text], also in the middle of another one. */
	fun areIn(text: String): Boolean = plain(text).let { plain -> parts.all { it in plain } }

	companion object {
		fun plain(text: String): String = buildString(text.length) {
			for (letter in text.lowercase()) {
				if (letter.isLetterOrDigit()) append(letter)
				else if (isNotEmpty() && last() != ' ') append(' ')
			}
		}.trimEnd().replace("colour", "color")
	}
}
