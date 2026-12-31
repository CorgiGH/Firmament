package moe.nea.firmament.gui.config

import org.joml.Matrix3x2f
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlin.math.abs
import kotlin.math.roundToInt
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import moe.nea.firmament.gui.window.Catalogue
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.ManagedConfig

/**
 * From where the place of something is measured: from the left or upper edge of the window to the same edge of the thing,
 * from middle to middle, or from the right or lower edge to the same edge. That keeps it in place in every window size.
 */
@Serializable
enum class HudSide {
	@SerialName("start")
	START,

	@SerialName("middle")
	MIDDLE,

	@SerialName("end")
	END;

	/** Where something with this [size] begins. It never leaves the window. */
	fun toStart(distance: Int, size: Int, window: Int): Int = when (this) {
		START -> distance
		MIDDLE -> (window - size) / 2 + distance
		END -> window - size - distance
	}.coerceIn(0, (window - size).coerceAtLeast(0))

	fun toDistance(start: Int, size: Int, window: Int): Int = when (this) {
		START -> start
		MIDDLE -> start - (window - size) / 2
		END -> window - size - start
	}

	companion object {
		fun nearest(start: Int, size: Int, window: Int): HudSide =
			entries.minBy { abs(it.toDistance(start, size, window)) }
	}
}

@Serializable
data class HudPosition(
	val x: Int,
	val y: Int,
	val scale: Float = 1F,
	val horizontal: HudSide = HudSide.START,
	val vertical: HudSide = HudSide.START,
)

/**
 * A box on the screen that the player can move. [width] and [height] are its size at scale 1.
 */
data class HudMeta(
	val position: HudPosition,
	val width: Int,
	val height: Int,
) {
	val scale: Float get() = position.scale
	val effectiveWidth: Int get() = (width * scale).roundToInt()
	val effectiveHeight: Int get() = (height * scale).roundToInt()
	val left: Int get() = position.horizontal.toStart(position.x, effectiveWidth, MC.window.guiScaledWidth)
	val top: Int get() = position.vertical.toStart(position.y, effectiveHeight, MC.window.guiScaledHeight)

	/** This box with its upper left corner here, kept from the edges or the middle that are nearest to it now. */
	fun movedTo(
		left: Int, top: Int,
		windowWidth: Int = MC.window.guiScaledWidth,
		windowHeight: Int = MC.window.guiScaledHeight,
	): HudMeta {
		val horizontal = HudSide.nearest(left, effectiveWidth, windowWidth)
		val vertical = HudSide.nearest(top, effectiveHeight, windowHeight)
		return copy(
			position = position.copy(
				x = horizontal.toDistance(left, effectiveWidth, windowWidth),
				y = vertical.toDistance(top, effectiveHeight, windowHeight),
				horizontal = horizontal,
				vertical = vertical,
			)
		)
	}

	/** This box in another size. It grows away from the edge it is kept from. */
	fun scaledTo(scale: Float): HudMeta = copy(position = position.copy(scale = scale.coerceIn(MIN_SCALE, MAX_SCALE)))

	/** Moves the drawing into this box: its upper left corner is at 0, 0 afterwards. */
	fun applyTransformations(pose: Matrix3x2f) {
		pose.translate(left.toFloat(), top.toFloat())
		pose.scale(scale, scale)
	}

	/** Draws one line of text into this box. On the right half of the screen it ends at the right side of the box. */
	fun drawText(graphics: GuiGraphicsExtractor, text: Component) {
		val free = width - MC.font.width(text)
		val x = when (position.horizontal) {
			HudSide.START -> 0
			HudSide.MIDDLE -> free / 2
			HudSide.END -> free
		}
		graphics.pose().pushMatrix()
		applyTransformations(graphics.pose())
		graphics.text(MC.font, text, x, 1, -1, true)
		graphics.pose().popMatrix()
	}

	companion object {
		const val MIN_SCALE = 0.5F
		const val MAX_SCALE = 3F
	}
}

/** See [ManagedConfig.position]. */
class HudMetaHandler(
	val width: Int,
	val height: Int,
	val enabled: (() -> Boolean)?,
	val sample: (HudMeta.(GuiGraphicsExtractor) -> Unit)?,
) : ManagedConfig.OptionHandler<HudMeta> {
	override fun toJson(element: HudMeta): JsonElement? {
		return Json.encodeToJsonElement(element.position)
	}

	override fun fromJson(element: JsonElement): HudMeta {
		val position = Json.decodeFromJsonElement<HudPosition>(element)
		return HudMeta(position, width, height).scaledTo(position.scale)
	}
}

/** Something on the screen that the player can move. */
class MovableHud private constructor(val option: ManagedOption<HudMeta>) {
	private val handler = option.handler as HudMetaHandler
	private val switch = Catalogue.sections.flatMap { it.rows }
		.find { it.move == option.id }
		?.let { ManagedConfig.findOption(it.option) }

	val name: Component get() = (switch ?: option).labelText
	val isEnabled: Boolean get() = handler.enabled?.invoke() ?: (switch?.value != false)

	/** Every new place is saved at once. `option.reset()` puts it back. */
	var place: HudMeta by option

	/** An example of what stands there, or just its name. */
	fun drawSample(graphics: GuiGraphicsExtractor) {
		handler.sample?.invoke(place, graphics) ?: place.drawText(graphics, name)
	}

	companion object {
		/** Everything that can be moved, also what is switched off. */
		fun all(): List<MovableHud> = ManagedConfig.everyOption().mapNotNull(::of)

		/** @param id "group.option" */
		fun find(id: String): MovableHud? = ManagedConfig.findOption(id)?.let(::of)

		@Suppress("UNCHECKED_CAST")
		private fun of(option: ManagedOption<*>): MovableHud? =
			if (option.handler is HudMetaHandler) MovableHud(option as ManagedOption<HudMeta>) else null
	}
}
