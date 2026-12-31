package moe.nea.firmament.features.world.gui

import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import com.mojang.blaze3d.platform.InputConstants
import moe.nea.firmament.features.world.Places
import moe.nea.firmament.features.world.Sharing
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.util.tr

/** Without a party: who gets the spot. The last person written with is chosen, Enter sends. */
class SendScreen(private val spot: Sharing.Outgoing, parent: Screen?) :
	UiScreen(tr("firmament.send.title", "Send your spot to"), parent) {
	private var chosen = 0
	private var typed = ""
	override val mainField get() = "name"

	private val people get() = Places.data.people.toList()

	override fun draw(ui: Ui) {
		val people = people
		val w = 220
		val h = 66 + maxOf(people.size, 1) * 15 + 2
		val x = (width - w) / 2
		val y = (height - h) / 2
		ui.fill(x, y, w, h, Theme.PANEL)
		ui.outline(x, y, w, h, Theme.LINE)
		ui.text(title.string, x + 6, y + 6, Theme.GOLD, w - 24)
		ui.area(tr("firmament.window.close", "Close").string, x + w - 16, y + 2, 14, 14, click = ::onClose)
		ui.icon("close", x + w - 13, y + 5, Theme.SOFT)
		ui.text("${spot.name}   ${spot.pos.x} ${spot.pos.y} ${spot.pos.z}", x + 6, y + 18, Theme.SOFT, w - 12)
		var line = y + 31
		if (people.isEmpty()) {
			ui.text(tr("firmament.send.nobody", "You have not written to anybody yet.").string, x + 6, line + 3, Theme.SOFT, w - 12)
			line += 15
		}
		people.forEachIndexed { index, name ->
			val pointed = ui.area(name, x + 4, line, w - 8, 14) { send(name) }
			val selected = typed.isEmpty() && index == chosen
			ui.fill(x + 4, line, w - 8, 14, if (selected || pointed) Theme.ROW_POINTED else Theme.ROW)
			if (selected) ui.outline(x + 4, line, w - 8, 14, Theme.GOLD)
			ui.text(name, x + 10, line + 3, Theme.TEXT, w - 20)
			line += 15
		}
		ui.text(tr("firmament.send.other", "Or type a name:").string, x + 6, line + 3, Theme.SOFT, w - 12)
		line += 14
		val send = tr("firmament.places.send", "Send").string
		val sendWidth = ui.width(send) + 12
		ui.field("name", typed, x + 4, line, w - sendWidth - 12, max = 16) { typed = it.trim() }
		ui.button(send, x + w - sendWidth - 4, line, sendWidth, enabled = target() != null) { enter() }
	}

	private fun target(): String? =
		if (typed.isEmpty()) people.getOrNull(chosen) else typed.takeIf { it.matches(Regex("\\w{1,16}")) }

	private fun send(name: String) {
		if (!Sharing.sendTo(name, spot)) return
		// First back to the window, if this came from there: then its bottom line says it.
		onClose()
		Note.show(tr("firmament.places.sent-to", "Sent to $name").string)
	}

	override fun enter() {
		target()?.let(::send)
	}

	override fun keyPressed(event: KeyEvent): Boolean {
		val step = when (event.input()) {
			InputConstants.KEY_UP -> -1
			InputConstants.KEY_DOWN -> 1
			else -> return super.keyPressed(event)
		}
		if (people.isNotEmpty()) chosen = (chosen + step).mod(people.size)
		return true
	}
}
