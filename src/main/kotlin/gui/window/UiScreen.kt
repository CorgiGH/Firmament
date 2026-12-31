package moe.nea.firmament.gui.window

import kotlin.math.abs
import kotlin.math.roundToInt
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import com.mojang.blaze3d.platform.InputConstants
import moe.nea.firmament.util.MC

/** A screen that is drawn with [Ui]. Closing it goes back to [parent]. */
abstract class UiScreen(title: Component, val parent: Screen? = null) : Screen(title) {
	internal class Area(
		val seen: Hit,
		val hint: String? = null,
		val click: (() -> Unit)? = null,
		val right: (() -> Unit)? = null,
		val double: (() -> Unit)? = null,
		val drag: ((x: Int, y: Int, done: Boolean) -> Unit)? = null,
		val wheel: ((steps: Double) -> Unit)? = null,
		val field: Field? = null,
	)

	internal class Field(val box: EditBox) {
		var changed: (String) -> Unit = {}
		var done: ((String) -> Unit)? = null
		var drawn = true
	}

	class Scroll {
		private var target = 0
		private var shown = 0.0
		private var last = 0L
		internal var limit = 0
			set(value) {
				field = value
				target = target.coerceIn(0, value)
				shown = shown.coerceIn(0.0, value.toDouble())
			}

		internal fun offset(): Int {
			val now = System.nanoTime()
			val part = ((now - last) / 60_000_000.0).coerceIn(0.0, 1.0)
			last = now
			shown = if (abs(target - shown) < 1) target.toDouble() else shown + (target - shown) * part
			return shown.roundToInt()
		}

		fun by(pixels: Double) {
			target = (target + pixels).roundToInt().coerceIn(0, limit)
		}

		fun jump(to: Int) {
			target = to.coerceIn(0, limit)
			shown = target.toDouble()
		}
	}

	/** Takes the next keys and mouse buttons before anything else does. Each answers whether it has what it wanted. */
	interface Grab {
		fun pressed(event: KeyEvent): Boolean
		fun released(event: KeyEvent): Boolean
		fun clicked(event: MouseButtonEvent): Boolean
	}

	var grab: Grab? = null
	internal val areas = ArrayList<Area>()
	private val fields = LinkedHashMap<String, Field>()
	private val scrolls = HashMap<String, Scroll>()
	private var held: Area? = null
	private var swallowLetters = false
	private var mouseX = 0
	private var mouseY = 0

	/** The field that has the cursor while no other one is being edited, so that typing anywhere lands there. */
	protected open val mainField: String? = null

	/** What the thing under the mouse says about itself. */
	protected val pointedHint: String? get() = areas.lastOrNull { it.hint != null && it.seen.contains(mouseX.toDouble(), mouseY.toDouble()) }?.hint

	protected abstract fun draw(ui: Ui)
	protected open fun enter() {}
	protected open fun escape() = onClose()

	/** Runs again whenever the size changes. The fields come back with the next frame, as wide as they are then. */
	override fun init() {
		fields.clear()
	}

	fun scroll(key: String): Scroll = scrolls.getOrPut(key, ::Scroll)

	internal fun field(key: String, value: String, hint: String, max: Int, width: Int): Field {
		val field = fields.getOrPut(key) {
			val box = EditBox(font, 0, 0, width, 9, Component.literal(hint))
			box.setBordered(false)
			box.setMaxLength(max)
			box.setTextShadow(false)
			box.setTextColor(Theme.TEXT)
			box.value = value
			val new = Field(box)
			box.setResponder { if (box.isFocused) new.changed(it) }
			addWidget(box)
			if (key == mainField && focused == null) setFocused(box)
			new
		}
		field.drawn = true
		return field
	}

	/** Puts the cursor into a field that is on the screen, with its text marked. */
	fun edit(key: String) {
		val field = fields[key] ?: return
		leaveField()
		setFocused(field.box)
		field.box.moveCursorToEnd(false)
		field.box.setHighlightPos(0)
	}

	/** Puts [text] into a field, also while the cursor is in it. */
	fun write(key: String, text: String) {
		fields[key]?.box?.value = text
	}

	private fun edited(): Field? = fields.values.find { it.box === focused }

	private fun leaveField() {
		val field = edited()
		val main = fields[mainField]
		if (field != null && field !== main) field.done?.invoke(field.box.value)
		setFocused(main?.box)
	}

	private fun at(x: Double, y: Double, wanted: (Area) -> Boolean): Area? = areas.lastOrNull { it.seen.contains(x, y) && wanted(it) }

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partial: Float) {
		super.extractRenderState(graphics, mouseX, mouseY, partial)
		this.mouseX = mouseX
		this.mouseY = mouseY
		areas.clear()
		fields.values.forEach { it.drawn = false }
		val ui = Ui(this, graphics, mouseX, mouseY, partial)
		draw(ui)
		if (fields.values.any { !it.drawn }) {
			if (edited()?.drawn == false) leaveField()
			fields.values.filter { !it.drawn }.forEach { removeWidget(it.box) }
			fields.values.removeIf { !it.drawn }
		}
		val top = at(mouseX.toDouble(), mouseY.toDouble()) { it.click != null || it.field != null }
		if (top?.click != null) ui.hand()
	}

	override fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partial: Float) {
		if (MC.world == null) super.extractBackground(graphics, mouseX, mouseY, partial)
		else graphics.fill(0, 0, width, height, 0x80000000.toInt())
	}

	override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
		grab?.let {
			if (it.clicked(event)) grab = null
			return true
		}
		val area = at(event.x(), event.y()) { it.wheel == null || it.click != null || it.drag != null }
		if (area?.field == null || area.field.box !== focused) leaveField()
		if (area == null) return false
		if (area.field != null) {
			setFocused(area.field.box)
			area.field.box.mouseClicked(event, doubled)
			held = area
			return true
		}
		val action = when (event.button()) {
			InputConstants.MOUSE_BUTTON_LEFT -> if (doubled) area.double ?: area.click else area.click
			InputConstants.MOUSE_BUTTON_RIGHT -> area.right
			else -> null
		}
		if (action != null) {
			Ui.clickSound()
			action()
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			held = area
			area.drag?.invoke(event.x().toInt(), event.y().toInt(), false)
		}
		return true
	}

	override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
		val area = held ?: return false
		if (area.field != null) return area.field.box.mouseDragged(event, dx, dy)
		area.drag?.invoke(event.x().toInt(), event.y().toInt(), false)
		return true
	}

	override fun mouseReleased(event: MouseButtonEvent): Boolean {
		val area = held ?: return false
		held = null
		if (area.field != null) return area.field.box.mouseReleased(event)
		area.drag?.invoke(event.x().toInt(), event.y().toInt(), true)
		return true
	}

	override fun mouseScrolled(x: Double, y: Double, dx: Double, dy: Double): Boolean {
		at(x, y) { it.wheel != null }?.wheel?.invoke(dy) ?: return false
		return true
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		grab?.let {
			swallowLetters = true
			if (it.pressed(event)) grab = null
			return true
		}
		swallowLetters = false
		if (event.isEscape) {
			escape()
			return true
		}
		if (event.isConfirmation) {
			if (edited() != null && edited() !== fields[mainField]) leaveField() else enter()
			return true
		}
		return super.keyPressed(event)
	}

	override fun keyReleased(event: KeyEvent): Boolean {
		val it = grab ?: return super.keyReleased(event)
		if (it.released(event)) grab = null
		return true
	}

	/** The letter of a key that was just picked for something must not land in the search. */
	override fun charTyped(event: CharacterEvent): Boolean = swallowLetters || super.charTyped(event)

	override fun isPauseScreen(): Boolean = false

	override fun onClose() {
		MC.screen = parent
	}

	override fun removed() {
		edited()?.takeIf { it !== fields[mainField] }?.let { it.done?.invoke(it.box.value) }
		super.removed()
	}
}
