package moe.nea.firmament.gui.window

import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.gui.config.MovableHud
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.tr

/**
 * Puts what the mod draws on the screen somewhere else. Everything that is switched on shows an example of itself. The
 * real things are not drawn meanwhile, see [moe.nea.firmament.events.HudRenderEvent].
 *
 * @param marked the option of the thing that stands out until another one is touched
 */
class MoveScreen(parent: Screen?, private var marked: String? = null) :
	UiScreen(tr("firmament.move.title", "Move"), parent) {

	/** What a change can be taken back to. Several of the same kind in a row are one. */
	private class Step(val kind: String?, val before: List<Pair<MovableHud, HudMeta>>) {
		var last = TimeMark.now()
	}

	private class Pull(val thing: MovableHud, val dx: Int, val dy: Int, val before: HudMeta)

	private val things = MovableHud.all().filter { it.isEnabled }
	private val steps = ArrayDeque<Step>()
	private var pull: Pull? = null
	private var guideX: Int? = null
	private var guideY: Int? = null
	private val broken = HashSet<String>()

	/** Where the box with the buttons stands. It only leaves when something lies there. */
	private var panelY: Int? = null

	override fun draw(ui: Ui) {
		// The smallest one lies on top, so that it can always be reached.
		var name: (() -> Unit)? = null
		for (thing in things.sortedByDescending { it.place.effectiveWidth * it.place.effectiveHeight }) {
			if (thing(ui, thing)) name = { name(ui, thing) }
		}
		// While something is held the middle of the screen is free.
		if (things.isEmpty()) nothing(ui) else if (pull == null) help(ui)
		if (pull != null) {
			guideX?.let { ui.fill(it, 0, 1, height, GUIDE) }
			guideY?.let { ui.fill(0, it, width, 1, GUIDE) }
		}
		name?.invoke()
	}

	private fun help(ui: Ui) {
		val undo = tr("firmament.window.undo", "Undo").string
		val back = tr("firmament.move.all-back", "Put all back").string
		val done = tr("firmament.move.done", "Done").string
		val buttons = ui.width(undo) + ui.width(back) + ui.width(done) + 3 * 12 + 2 * 4
		val lines = listOf(
			tr("firmament.move.drag", "Drag things where you want them.").string,
			tr("firmament.move.size", "Mouse wheel: bigger or smaller.").string,
			tr("firmament.move.back", "Right-click: back to its place.").string,
		)
		val y = panel(ui, lines, buttons)
		var x = (width - buttons) / 2
		fun button(label: String, isOn: Boolean, kind: Kind = Kind.NORMAL, click: () -> Unit) {
			ui.button(label, x, y, enabled = isOn, kind = kind, click = click)
			x += ui.width(label) + 16
		}
		button(undo, steps.isNotEmpty()) { undo() }
		button(back, things.any { it.option.isChosen }) {
			change(things) { it.option.reset() }
		}
		button(done, true, Kind.MAIN, ::onClose)
	}

	private fun nothing(ui: Ui) {
		val open = tr("firmament.move.settings", "Open settings").string
		val y = panel(ui, listOf(tr("firmament.move.nothing", "Nothing to move yet. Turn something on first.").string), ui.width(open) + 12)
		ui.button(open, (width - ui.width(open) - 12) / 2, y, kind = Kind.MAIN) {
			val window = parent as? WindowScreen ?: WindowScreen("settings", "", parent)
			window.show("settings")
			SettingsPage.goTo("screen")
			MC.screen = window
		}
	}

	/** A box in the middle of the screen, or as close to it as there is room. Returns where the buttons below its [lines] belong. */
	private fun panel(ui: Ui, lines: List<String>, buttons: Int): Int {
		val w = min(width - 8, maxOf(lines.maxOf(ui::width), buttons) + 20)
		val h = 32 + lines.size * 12
		val left = (width - w) / 2
		val inTheWay = things.map { it.place }.filter { it.left < left + w + 4 && it.left + it.effectiveWidth > left - 4 }
			// The name of a thing stands above it.
			.map { it.top - 20..it.top + it.effectiveHeight + 4 }
		val y = Guides.freePlace(panelY, h, height, inTheWay)
		panelY = y
		ui.fill((width - w) / 2, y, w, h, Theme.PANEL)
		ui.outline((width - w) / 2, y, w, h, Theme.LINE)
		lines.forEachIndexed { index, line ->
			ui.text(line, (width - ui.width(line)) / 2, y + 8 + index * 12, if (index == 0) Theme.TEXT else Theme.SOFT)
		}
		return y + h - 21
	}

	/** Returns whether the mouse is on it. */
	private fun thing(ui: Ui, thing: MovableHud): Boolean {
		val place = thing.place
		val x = place.left - 2
		val y = place.top - 2
		val w = place.effectiveWidth + 4
		val h = place.effectiveHeight + 4
		val isPulled = pull?.thing === thing
		val pointed = ui.area(
			thing.name.string, x, y, w, h,
			right = { change(listOf(thing)) { it.option.reset() } },
			drag = { mouseX, mouseY, done -> drag(thing, mouseX, mouseY, done) },
			wheel = { resize(thing, it) },
		) && (pull == null || isPulled)
		if (pointed) ui.fill(x, y, w, h, 0x30FFFFFF)
		try {
			thing.drawSample(ui.graphics)
		} catch (ex: Exception) {
			if (broken.add(thing.option.id)) ErrorUtil.logError("Could not draw an example of ${thing.option.id}", ex)
		}
		ui.outline(x, y, w, h, if (pointed || marked == thing.option.id) Theme.GOLD else Theme.SOFT)
		return pointed
	}

	private fun name(ui: Ui, thing: MovableHud) {
		val place = thing.place
		val text = "${thing.name.string}  ${(place.scale * 100).roundToInt()}%"
		val w = ui.width(text) + 8
		val x = place.left.coerceAtMost(width - w - 2).coerceAtLeast(2)
		val y = if (place.top >= 20) place.top - 17 else place.top + place.effectiveHeight + 4
		ui.graphics.nextStratum()
		ui.fill(x, y, w, 13, Theme.PANEL or 0xFF000000.toInt())
		ui.text(text, x + 4, y + 3)
	}

	private fun drag(thing: MovableHud, mouseX: Int, mouseY: Int, done: Boolean) {
		val place = thing.place
		val pull = pull ?: Pull(thing, mouseX - place.left, mouseY - place.top, place).also {
			pull = it
			marked = thing.option.id
		}
		val others = things.filter { it !== thing }.map { it.place }
		val restX = Guides.rest(mouseX - pull.dx, place.effectiveWidth, width, others.map { it.left to it.left + it.effectiveWidth })
		val restY = Guides.rest(mouseY - pull.dy, place.effectiveHeight, height, others.map { it.top to it.top + it.effectiveHeight })
		// A click alone moves nothing, not even to a line that is close.
		if (mouseX - pull.dx != pull.before.left || mouseY - pull.dy != pull.before.top || place != pull.before) {
			thing.place = place.movedTo(restX.start, restY.start)
		}
		guideX = restX.line
		guideY = restY.line
		if (!done) return
		if (thing.place != pull.before) steps.add(Step(null, listOf(thing to pull.before)))
		this.pull = null
	}

	private fun resize(thing: MovableHud, wheel: Double) {
		marked = thing.option.id
		change(listOf(thing), "size of $marked") {
			it.place = it.place.scaledTo(((it.place.scale * 10).roundToInt() + if (wheel > 0) 1 else -1) / 10F)
		}
	}

	private fun nudge(x: Int, y: Int) {
		val thing = things.find { it.option.id == marked } ?: return
		change(listOf(thing), "nudge of $marked") {
			val place = it.place
			it.place = place.movedTo(
				(place.left + x).coerceIn(0, (width - place.effectiveWidth).coerceAtLeast(0)),
				(place.top + y).coerceIn(0, (height - place.effectiveHeight).coerceAtLeast(0)),
			)
		}
	}

	/** Does something with each of [things] in a way that Undo can take back. */
	private fun change(things: List<MovableHud>, kind: String? = null, action: (MovableHud) -> Unit) {
		val before = things.map { it to it.place }
		things.forEach(action)
		if (before.all { (thing, place) -> thing.place == place }) return
		val last = steps.lastOrNull()
		if (kind != null && last?.kind == kind && last.last.passedTime() < 2.seconds) last.last = TimeMark.now()
		else steps.add(Step(kind, before))
	}

	private fun undo() {
		steps.removeLastOrNull()?.before?.forEach { (thing, before) -> thing.place = before }
	}

	override fun enter() = onClose()

	override fun keyPressed(event: KeyEvent): Boolean {
		when {
			event.isLeft -> nudge(-1, 0)
			event.isRight -> nudge(1, 0)
			event.isUp -> nudge(0, -1)
			event.isDown -> nudge(0, 1)
			event.shortcutKey() == 'z'.code && event.hasControlDownWithQuirk() -> undo()
			else -> return super.keyPressed(event)
		}
		return true
	}

	private companion object {
		const val GUIDE = 0xC0FFC83D.toInt()
	}
}
