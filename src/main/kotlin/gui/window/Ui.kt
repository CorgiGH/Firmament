package moe.nea.firmament.gui.window

import com.mojang.blaze3d.platform.cursor.CursorTypes
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.renderer.RenderPipelines
import moe.nea.firmament.Firmament
import moe.nea.firmament.util.MC

/** [DANGER] takes something away. */
enum class Kind { NORMAL, MAIN, DANGER }

/** Something that can be clicked, as it stood in the last frame. */
data class Hit(val label: String, val x: Int, val y: Int, val width: Int, val height: Int) {
	fun contains(px: Double, py: Double) = px >= x && py >= y && px < x + width && py < y + height

	fun within(other: Hit?): Hit? {
		if (other == null) return this
		val left = max(x, other.x)
		val top = max(y, other.y)
		val right = min(x + width, other.x + other.width)
		val bottom = min(y + height, other.y + other.height)
		return if (right > left && bottom > top) Hit(label, left, top, right - left, bottom - top) else null
	}
}

/** What the pages draw with. Everything that is drawn is also what can be clicked: there are no widgets to keep in step. */
class Ui internal constructor(
	internal val screen: UiScreen,
	val graphics: GuiGraphicsExtractor,
	val mouseX: Int,
	val mouseY: Int,
	private val partial: Float,
) {
	private val font get() = MC.font

	/** The part of the scroll area being drawn that can be seen. */
	private var clip: Hit? = null

	fun width(text: String): Int = font.width(text)

	/** [text], cut with "…" when it is wider than [maxWidth]. */
	fun cut(text: String, maxWidth: Int): String =
		if (width(text) <= maxWidth) text
		else font.plainSubstrByWidth(text, max(0, maxWidth - width("…"))).trimEnd() + "…"

	fun text(text: String, x: Int, y: Int, color: Int = Theme.TEXT, maxWidth: Int = Int.MAX_VALUE): Int {
		val shown = cut(text, maxWidth)
		graphics.text(font, shown, x, y, color, false)
		return width(shown)
	}

	fun wrapped(text: String, x: Int, y: Int, width: Int, color: Int = Theme.SOFT): Int {
		val lines = Lines.of(text, width)
		lines.forEachIndexed { index, line ->
			graphics.text(font, line, x, y + index * Theme.LINE_HEIGHT, color, false)
		}
		return lines.size * Theme.LINE_HEIGHT
	}

	/** The name of a group of rows. Returns how high it was. */
	fun heading(text: String, x: Int, y: Int, width: Int): Int {
		text(text.uppercase(), x, y + 3, Theme.GOLD, width)
		return HEADING
	}

	fun fill(x: Int, y: Int, width: Int, height: Int, color: Int) = graphics.fill(x, y, x + width, y + height, color)

	fun outline(x: Int, y: Int, width: Int, height: Int, color: Int) = graphics.outline(x, y, width, height, color)

	fun icon(name: String, x: Int, y: Int, color: Int = Theme.TEXT) {
		val picture = Firmament.identifier("textures/gui/window/icons/$name.png")
		graphics.blit(RenderPipelines.GUI_TEXTURED, picture, x, y, 0F, 0F, 9, 9, 9, 9, color)
	}

	/** Whether any of this lies in the part of a scroll area that can be seen. Long lists skip what does not. */
	fun isSeen(y: Int, height: Int): Boolean = clip?.let { y < it.y + it.height && y + height > it.y } ?: true

	/**
	 * Makes a place clickable. What is drawn later lies on top. [drag] gets the mouse position while the left button is
	 * held, and once more with `done`. Returns whether the mouse is on it.
	 */
	fun area(
		label: String, x: Int, y: Int, width: Int, height: Int,
		hint: String? = null,
		right: (() -> Unit)? = null,
		double: (() -> Unit)? = null,
		drag: ((x: Int, y: Int, done: Boolean) -> Unit)? = null,
		wheel: ((steps: Double) -> Unit)? = null,
		click: (() -> Unit)? = null,
	): Boolean {
		val seen = Hit(label, x, y, width, height).within(clip) ?: return false
		val area = UiScreen.Area(seen, hint, click, right, double, drag, wheel)
		screen.areas.add(area)
		return screen.isPointed(area)
	}

	/** Returns whether the mouse is on it. */
	fun button(
		label: String, x: Int, y: Int, width: Int = width(label) + 12, height: Int = 14,
		enabled: Boolean = true,
		kind: Kind = Kind.NORMAL,
		hint: String? = null,
		click: () -> Unit,
	): Boolean {
		val action = if (kind != Kind.DANGER) click else ({
			screen.deletePause.start()
			click()
		})
		val pointed = area(label, x, y, width, height, hint, click = action.takeIf { enabled }) && enabled
		val back = when {
			!enabled -> Theme.SIDE
			kind == Kind.MAIN -> if (pointed) 0xFFFFD97A.toInt() else Theme.GOLD
			else -> if (pointed) Theme.LINE else Theme.ROW_POINTED
		}
		val front = when {
			!enabled -> Theme.OFF
			kind == Kind.MAIN -> Theme.PANEL or 0xFF000000.toInt()
			kind == Kind.DANGER -> Theme.BAD
			else -> Theme.TEXT
		}
		fill(x, y, width, height, back)
		if (kind != Kind.MAIN) outline(x, y, width, height, if (pointed) Theme.SOFT else Theme.LINE)
		val shown = cut(label, width - 6)
		text(shown, x + (width - width(shown) + 1) / 2, y + (height - 7) / 2, front)
		return pointed
	}

	/** One of several things that stand side by side, of which one is chosen. */
	fun choice(label: String, chosen: Boolean, x: Int, y: Int, hint: String? = null, click: () -> Unit) {
		val width = choiceWidth(label)
		val pointed = area(label, x, y, width, CHOICE_HEIGHT, hint, click = click)
		fill(x, y, width, CHOICE_HEIGHT, if (chosen || pointed) Theme.LINE else Theme.SIDE or 0xFF000000.toInt())
		if (chosen) fill(x, y + CHOICE_HEIGHT - 1, width, 1, Theme.GOLD)
		text(label, x + 5, y + 3, if (chosen || pointed) Theme.TEXT else Theme.SOFT)
	}

	fun switch(on: Boolean, x: Int, y: Int, label: String, enabled: Boolean = true, click: () -> Unit) {
		val pointed = area(label, x, y, SWITCH_WIDTH, SWITCH_HEIGHT, click = click.takeIf { enabled }) && enabled
		fill(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, if (!enabled) Theme.SIDE else if (on) Theme.ON else Theme.OFF)
		if (pointed) outline(x, y, SWITCH_WIDTH, SWITCH_HEIGHT, Theme.TEXT)
		fill(if (on) x + SWITCH_WIDTH - 11 else x + 1, y + 1, 10, SWITCH_HEIGHT - 2, Theme.TEXT)
	}

	/** A knob on a line, 14 high. [part] and what [pulled] gets lie between 0 and 1. */
	fun slider(label: String, part: Double, x: Int, y: Int, width: Int, hint: String? = null, pulled: (part: Double, done: Boolean) -> Unit) {
		val way = width - KNOB
		val pointed = area(label, x, y, width, 14, hint, drag = { mouse, _, done ->
			pulled(((mouse - x - KNOB / 2.0) / way).coerceIn(0.0, 1.0), done)
		})
		val knob = x + (part.coerceIn(0.0, 1.0) * way).roundToInt()
		fill(x, y + 6, width, 2, Theme.LINE)
		fill(x, y + 6, knob - x, 2, Theme.SOFT)
		fill(knob, y + 2, KNOB, 10, if (pointed) Theme.TEXT else Theme.SOFT)
	}

	/**
	 * A text field. It is kept under [key] as long as it is drawn every frame. [changed] gets every new text, [done] the
	 * final one, when the player presses Enter or leaves the field.
	 */
	fun field(
		key: String, value: String, x: Int, y: Int, width: Int, height: Int = 14,
		hint: String = "",
		max: Int = 256,
		done: ((String) -> Unit)? = null,
		changed: (String) -> Unit = {},
	) {
		val seen = Hit(hint.ifEmpty { key }, x, y, width, height).within(clip) ?: return
		val field = screen.field(key, value, hint, max, width - 8)
		field.changed = changed
		field.done = done
		field.box.setRectangle(width - 8, 9, x + 4, y + (height - 8) / 2)
		if (!field.box.isFocused) {
			if (field.box.value != value) field.box.value = value
			// Of a text that is too long the beginning says more than the end.
			field.box.moveCursorToStart(false)
		}
		screen.areas.add(UiScreen.Area(seen, field = field))
		val isEmpty = field.box.value.isEmpty()
		// The main field nearly always has the cursor. It lights up once there is something in it.
		val isLit = field.box.isFocused && (field.key != screen.mainKey || !isEmpty)
		fill(x, y, width, height, Theme.PANEL or 0xFF000000.toInt())
		outline(x, y, width, height, if (isLit) Theme.GOLD else Theme.LINE)
		if (isEmpty) {
			val cursor = if (field.box.isFocused) 7 else 0
			text(hint, x + 4 + cursor, y + (height - 8) / 2, Theme.NOTE, width - 8 - cursor)
		}
		field.box.extractRenderState(graphics, mouseX, mouseY, partial)
	}

	/**
	 * A part of the screen that can be scrolled. [content] draws from the given y on, as wide as it is told, and returns
	 * its full height.
	 */
	fun scroll(
		key: String, x: Int, y: Int, width: Int, height: Int,
		content: (ui: Ui, y: Int, width: Int) -> Int,
	) {
		val state = screen.scroll(key)
		area("", x, y, width, height, wheel = { state.by(-it * 36) })
		val around = clip
		clip = Hit("", x, y, width, height).within(around) ?: return
		state.height = height
		screen.scrolled.add(state)
		val room = if (state.limit > 0) SCROLL_BAR + 3 else 0
		graphics.enableScissor(x, y, x + width, y + height)
		val full = try {
			content(this, y - state.offset, width - room)
		} finally {
			graphics.disableScissor()
			clip = around
		}
		state.limit = max(0, full - height)
		if (full <= height) return
		val bar = max(12, height * height / full)
		val top = y + (height - bar) * state.offset / state.limit
		val barX = x + width - SCROLL_BAR
		fill(barX, y, SCROLL_BAR, height, Theme.SIDE)
		val pointed = area("", barX, y, SCROLL_BAR, height, drag = { _, mouse, _ ->
			state.jump((mouse - y - bar / 2) * state.limit / max(1, height - bar))
		})
		fill(barX, top, SCROLL_BAR, bar, if (pointed) Theme.SOFT else Theme.OFF)
	}

	internal fun hand() = graphics.requestCursor(CursorTypes.POINTING_HAND)

	companion object {
		const val SWITCH_WIDTH = 24
		const val SWITCH_HEIGHT = 12
		const val SCROLL_BAR = 4
		const val HEADING = 13
		const val CHOICE_HEIGHT = 14
		private const val KNOB = 4

		fun choiceWidth(label: String) = MC.font.width(label) + 9

		fun clickSound() = AbstractWidget.playButtonClickSound(MC.soundManager)
	}
}
