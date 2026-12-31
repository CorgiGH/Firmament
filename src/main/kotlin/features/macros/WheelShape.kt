package moe.nea.firmament.features.macros

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import moe.nea.firmament.gui.window.Hit

/** Where the parts of the wheel are, measured from its middle. The first entry is at the top. */
object WheelShape {
	const val OUTER = 64
	const val INNER = 16
	private const val NAMES = 74

	fun angle(index: Int, count: Int): Double = -PI / 2 + index * 2 * PI / count

	/** The entry in this direction, or none close to the middle. */
	fun chosen(dx: Double, dy: Double, count: Int): Int? {
		if (dx * dx + dy * dy <= INNER * INNER) return null
		val turned = (atan2(dy, dx) + PI / 2 + PI / count).mod(2 * PI)
		return (turned * count / (2 * PI)).toInt() % count
	}

	/** Where a name of this text width goes: outside the circle, growing away from it. */
	fun label(index: Int, count: Int, width: Int): Hit {
		val x = cos(angle(index, count))
		val y = sin(angle(index, count))
		val left = x * NAMES - when {
			x > 0.15 -> 0
			x < -0.15 -> width
			else -> width / 2
		}
		val top = y * NAMES - when {
			y < -0.9 -> 9
			y > 0.9 -> 0
			else -> 4
		}
		return Hit("", left.roundToInt() - 3, top.roundToInt() - 2, width + 6, 12)
	}
}
