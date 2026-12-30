package moe.nea.firmament.test.testutil

import kotlinx.serialization.json.Json
import net.minecraft.locale.Language
import net.minecraft.network.chat.FormattedText
import net.minecraft.util.FormattedCharSequence

/** Makes the texts of the mod read as they do in the game. */
object EnglishTexts {
	private val texts: Map<String, String> =
		Json.decodeFromString(ItemResources.loadString("assets/firmament/lang/en_us.json"))

	init {
		val minecraft = Language.getInstance()
		Language.inject(object : Language() {
			override fun getOrDefault(key: String, default: String) = texts[key] ?: minecraft.getOrDefault(key, default)
			override fun has(key: String) = key in texts || minecraft.has(key)
			override fun isDefaultRightToLeft() = false
			override fun getVisualOrder(text: FormattedText): FormattedCharSequence = minecraft.getVisualOrder(text)
		})
	}

	fun load() {
	}
}
