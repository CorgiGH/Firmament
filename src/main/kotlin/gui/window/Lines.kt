package moe.nea.firmament.gui.window

import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import moe.nea.firmament.util.MC

/** Breaks texts into lines. That is slow and every frame needs the same ones, so the last few hundred are kept. */
internal object Lines {
	private const val KEPT = 500
	private val known = object : LinkedHashMap<Pair<String, Int>, List<FormattedCharSequence>>(16, 0.75F, true) {
		override fun removeEldestEntry(eldest: Map.Entry<Pair<String, Int>, List<FormattedCharSequence>>) = size > KEPT
	}

	fun of(text: String, width: Int): List<FormattedCharSequence> =
		known.getOrPut(text to width) { MC.font.split(Component.literal(text), width) }
}
