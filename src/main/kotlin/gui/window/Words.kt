package moe.nea.firmament.gui.window

/** What was typed into the search. Capitals, signs, spaces, an s at the end and British spelling make no difference. */
class Words(typed: String) {
	val text = plain(typed)
	private val parts = text.split(' ').map { if (it.length > 3) it.removeSuffix("s") else it }

	/** Whether one of the words of [text] starts with all that was typed. */
	fun startWordIn(text: String): Boolean = " ${this.text}" in " " + plain(text)

	/** Whether every typed word starts one of [text], or all of them together do: "offhand" is "off-hand". */
	fun startWordsIn(text: String): Boolean {
		val plain = " " + plain(text)
		if (parts.all { " $it" in plain }) return true
		val together = this.text.replace(" ", "")
		return plain.indices.any { plain[it] == ' ' && plain.substring(it).replace(" ", "").startsWith(together) }
	}

	/** Whether every typed word stands in [text], also in the middle of another one. */
	fun areIn(text: String): Boolean = plain(text).let { plain -> parts.all { it in plain } }

	companion object {
		fun plain(text: String): String = text.lowercase()
			.replace("colour", "color")
			.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
			.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
	}
}
