package moe.nea.firmament.gui.window

import java.net.URI
import org.lwjgl.sdl.SDLScancode
import kotlin.math.abs
import kotlin.math.roundToInt
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.util.Util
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

	internal class Field(val key: String, val box: EditBox) {
		var changed: (String) -> Unit = {}
		var done: ((String) -> Unit)? = null
		var isDrawn = true
	}

	/** How far a list is scrolled. Every move takes a tenth of a second. */
	class Scroll {
		private var from = 0.0
		private var to = 0.0
		private var since = 0L
		internal var limit = 0
		internal var height = 0

		/** Where it stands once it has stopped moving. */
		val goal: Int get() = to.roundToInt().coerceIn(0, limit)

		val offset: Int
			get() {
				val part = ((System.nanoTime() - since) / 100_000_000.0).coerceIn(0.0, 1.0)
				return (from + (goal - from) * part * (2 - part)).roundToInt().coerceIn(0, limit)
			}

		fun by(pixels: Double) = glide((goal + pixels).coerceIn(0.0, limit.toDouble()).roundToInt())

		fun glide(goal: Int) {
			from = offset.toDouble()
			to = goal.toDouble()
			since = System.nanoTime()
		}

		fun jump(goal: Int) {
			glide(goal)
			from = to
		}

		/** Moves just as far as it takes to see something of this [size] that lies at [top]. */
		fun reveal(top: Int, size: Int) {
			if (top < goal) glide(top) else if (top + size > goal + height) glide(top + size - height)
		}
	}

	/**
	 * Where something was deleted, the next row comes up under the mouse. The second click of a double click is not meant
	 * for that one, and a click that comes before the new picture still meets the rows of the old one. So no click counts
	 * until the new picture has been there for as long as a double click takes. Times are in milliseconds.
	 */
	internal class DeletePause {
		private var end = Long.MIN_VALUE

		fun start() {
			end = Long.MAX_VALUE
		}

		fun drawn(now: Long) {
			if (end == Long.MAX_VALUE) end = now + 250
		}

		fun isOn(now: Long): Boolean = now < end
	}

	/** Takes the next keys and mouse buttons before anything else does. Each answers whether it has what it wanted. */
	interface Grab {
		fun pressed(event: KeyEvent): Boolean
		fun released(event: KeyEvent): Boolean
		fun clicked(event: MouseButtonEvent): Boolean
	}

	var grab: Grab? = null
		set(value) {
			field = value
			if (value != null) ignoreHeldKeys()
		}
	internal val areas = ArrayList<Area>()
	internal val scrolled = ArrayList<Scroll>()
	private val fields = LinkedHashMap<String, Field>()
	private val scrolls = HashMap<String, Scroll>()
	internal val deletePause = DeletePause()

	/** The field being edited, if it is not the main one. The game takes its cursor away before it tells us that we close. */
	private var edited: Field? = null
	protected val isEditing get() = edited != null
	private var held: Area? = null
	private var clicked: Hit? = null

	/** Keys that went down for something else. What they repeat until they are let go does nothing here. */
	private val oldKeys = HashSet<Int>()
	private var isOldLetter = false
	private var mouseX = 0
	private var mouseY = 0

	/** The field that has the cursor while no other one is being edited, so that typing anywhere lands there. */
	protected open val mainField: String? = null
	internal val mainKey get() = mainField

	/** What the thing under the mouse says about itself. */
	protected val pointedHint: String? get() = areas.lastOrNull { it.hint != null && isPointed(it) }?.hint

	protected abstract fun draw(ui: Ui)
	protected open fun enter() {}
	protected open fun escape() = onClose()

	/** What the arrows up and down do. */
	protected open fun move(steps: Int) {
		longList()?.by(steps * 36.0)
	}

	private fun longList() = scrolled.maxByOrNull { it.height }

	override fun added() = ignoreHeldKeys()

	private fun ignoreHeldKeys() {
		(1..<SDLScancode.SDL_SCANCODE_COUNT).filterTo(oldKeys, InputConstants::isKeyDown)
	}

	/** Nothing to do for a new size: everything is drawn anew anyway, and what is being typed stays. */
	override fun repositionElements() {}

	fun scroll(key: String): Scroll = scrolls.getOrPut(key, ::Scroll)

	internal fun field(key: String, value: String, hint: String, max: Int, width: Int): Field {
		val field = fields.getOrPut(key) {
			val box = EditBox(font, 0, 0, width, 9, Component.literal(hint))
			box.setBordered(false)
			box.setMaxLength(max)
			box.setTextShadow(false)
			box.setTextColor(Theme.TEXT)
			box.value = value
			val new = Field(key, box)
			box.setResponder { if (box.isFocused) new.changed(it) }
			addWidget(box)
			new
		}
		field.isDrawn = true
		return field
	}

	/** Puts the cursor into a field that is on the screen, with its text marked. */
	fun edit(key: String) {
		val field = fields[key] ?: return
		leaveField()
		edited = field.takeIf { key != mainField }
		setFocused(field.box)
		field.box.moveCursorToEnd(false)
		field.box.setHighlightPos(0)
	}

	/** Puts [text] into a field, also while the cursor is in it. */
	fun write(key: String, text: String) {
		fields[key]?.box?.value = text
	}

	private fun finishField(): Boolean {
		val field = edited ?: return false
		edited = null
		field.done?.invoke(field.box.value)
		return true
	}

	/** Takes the cursor back to the main field. Returns whether another one was being edited. */
	protected fun leaveField(): Boolean {
		val wasEditing = finishField()
		if (wasEditing) goOnTyping(fields[mainField]?.box)
		return wasEditing
	}

	private fun goOnTyping(box: EditBox?) {
		setFocused(box)
		box?.moveCursorToEnd(false)
	}

	private fun editNext(steps: Int) {
		val drawn = areas.mapNotNull { it.field }.filter { it.key != mainField }.ifEmpty { return }
		val now = drawn.indexOf(edited)
		edit(drawn[if (now < 0 && steps < 0) drawn.lastIndex else (now + steps).mod(drawn.size)].key)
	}

	private fun at(x: Double, y: Double, wanted: (Area) -> Boolean): Area? = areas.lastOrNull { it.seen.contains(x, y) && wanted(it) }

	/** While something is being pulled, nothing else lights up. */
	internal fun isPointed(area: Area): Boolean {
		val pulled = held?.takeIf { it.drag != null } ?: return area.seen.contains(mouseX.toDouble(), mouseY.toDouble())
		return area.drag != null && area.seen.label == pulled.seen.label
	}

	override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partial: Float) {
		super.extractRenderState(graphics, mouseX, mouseY, partial)
		this.mouseX = mouseX
		this.mouseY = mouseY
		oldKeys.removeIf { !InputConstants.isKeyDown(it) }
		areas.clear()
		scrolled.clear()
		fields.values.forEach { it.isDrawn = false }
		val ui = Ui(this, graphics, mouseX, mouseY, partial)
		draw(ui)
		deletePause.drawn(Util.getMillis())
		if (edited?.isDrawn == false) leaveField()
		val gone = fields.values.filter { !it.isDrawn }
		gone.forEach { removeWidget(it.box) }
		fields.values.removeAll(gone.toSet())
		val cursor = (edited ?: fields[mainField])?.box
		if (focused !== cursor) goOnTyping(cursor)
		if (areas.lastOrNull { (it.click != null || it.field != null) && isPointed(it) }?.click != null) ui.hand()
	}

	override fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partial: Float) {
		if (MC.world == null) return super.extractBackground(graphics, mouseX, mouseY, partial)
		graphics.fill(0, 0, width, height, 0x80000000.toInt())
		MC.inGameHud.extractDeferredSubtitles()
	}

	/** The game calls every second click in a quarter of a second a double one, also if it hits something else. */
	private fun isSecond(area: Area, event: MouseButtonEvent): Boolean {
		val before = clicked
		clicked = Hit(area.seen.label, event.x().toInt(), event.y().toInt(), 0, 0)
		return before != null && before.label == area.seen.label && abs(before.x - event.x()) < 5 && abs(before.y - event.y()) < 5
	}

	override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
		if (deletePause.isOn(Util.getMillis())) return true
		grab?.let {
			if (it.clicked(event)) grab = null
			return true
		}
		val area = at(event.x(), event.y()) { it.wheel == null || it.click != null || it.drag != null }
		val field = area?.field
		if (field == null || field !== edited) leaveField()
		if (area == null) return false
		if (field != null) {
			edited = field.takeIf { it.key != mainField }
			setFocused(field.box)
			field.box.mouseClicked(event, doubled)
			held = area
			return true
		}
		val isSecond = isSecond(area, event) && doubled
		val action = when (event.button()) {
			InputConstants.MOUSE_BUTTON_LEFT -> if (isSecond) area.double ?: area.click else area.click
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
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false
		val area = held ?: return false
		held = null
		if (area.field != null) return area.field.box.mouseReleased(event)
		area.drag?.invoke(event.x().toInt(), event.y().toInt(), true)
		return true
	}

	/** Beside the list the wheel moves it too: whoever clicked on a page at the side still has the mouse there. */
	override fun mouseScrolled(x: Double, y: Double, dx: Double, dy: Double): Boolean {
		val wheel = at(x, y) { it.wheel != null }?.wheel
		if (wheel != null) wheel(dy) else (longList() ?: return false).by(-dy * 36)
		return true
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		isOldLetter = event.input() in oldKeys
		if (isOldLetter) return true
		grab?.let {
			// The letter of a key that is picked for something must not land in the search.
			isOldLetter = true
			oldKeys.add(event.input())
			if (it.pressed(event)) grab = null
			return true
		}
		when {
			event.isEscape -> escape()
			event.isConfirmation -> if (!leaveField()) enter()
			event.isCycleFocus -> editNext(if (event.hasShiftDown()) -1 else 1)
			focused?.keyPressed(event) == true -> {}
			event.isUp -> move(-1)
			event.isDown -> move(1)
			event.input() == InputConstants.KEY_PAGEUP -> longList()?.let { it.by(-0.9 * it.height) }
			event.input() == InputConstants.KEY_PAGEDOWN -> longList()?.let { it.by(0.9 * it.height) }
			else -> return false
		}
		return true
	}

	override fun keyReleased(event: KeyEvent): Boolean {
		val it = grab ?: return super.keyReleased(event)
		if (it.released(event)) grab = null
		return true
	}

	override fun charTyped(event: CharacterEvent): Boolean = isOldLetter || super.charTyped(event)

	/** Opens a website the way the game does it, which asks first. */
	fun openWebsite(address: String) {
		clickUrlAction(MC.instance, this, URI.create(address))
	}

	override fun isPauseScreen(): Boolean = false

	override fun onClose() {
		MC.screen = parent
	}

	override fun removed() {
		grab = null
		held = null
		finishField()
		super.removed()
	}
}
