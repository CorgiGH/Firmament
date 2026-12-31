package moe.nea.firmament.gui.window

/** What was typed into the search. Capitals, signs, spaces and British spelling make no difference. */
class Words(typed: String) {
	val text = plain(typed)
	private val parts = text.split(' ')

	fun areIn(text: String): Boolean {
		val plain = plain(text)
		return parts.all { it in plain } || this.text.replace(" ", "") in plain.replace(" ", "")
	}

	/** Whether one of the words of [text] starts with what was typed. */
	fun startWordIn(text: String): Boolean = " ${this.text}" in " " + plain(text)

	companion object {
		fun plain(text: String): String = text.lowercase()
			.replace("colour", "color")
			.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
			.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
	}
}
