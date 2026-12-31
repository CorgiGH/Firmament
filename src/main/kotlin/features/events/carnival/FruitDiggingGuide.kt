package moe.nea.firmament.features.events.carnival

import kotlin.math.min
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.gui.window.Ui
import moe.nea.firmament.gui.window.UiScreen
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.tr

/** The short guide to the carnival's Fruit Digging: what each shovel does and what is in the sand. */
class FruitDiggingGuide : UiScreen(tr("firmament.carnival.guide-title", "Fruit Digging")) {
	@OptIn(RequiresComponents::class)
	override fun draw(ui: Ui) {
		val width = min(320, width - 24)
		val height = min(300, height - 24)
		val x = (this.width - width) / 2
		val y = (this.height - height) / 2
		ui.fill(x, y, width, height, Theme.PANEL)
		ui.outline(x, y, width, height, Theme.LINE)
		ui.text(title.string, x + 8, y + 8, Theme.GOLD)
		val close = tr("firmament.carnival.guide-close", "Close").string
		ui.button(close, x + width - ui.width(close) - 18, y + 5) { onClose() }
		ui.scroll("guide", x + 8, y + 24, width - 16, height - 32) { inner, top, w ->
			var line = top
			inner.text(tr("firmament.carnival.guide-shovels", "YOUR SHOVELS").string, x + 8, line, Theme.GOLD)
			line += 12
			for (mode in MinesweeperHelper.DowsingMode.entries) {
				inner.graphics.item(mode.itemType.defaultInstance, x + 8, line)
				inner.text(mode.feature, x + 30, line, Theme.TEXT, w - 22)
				line += maxOf(18, 10 + inner.wrapped(mode.description, x + 30, line + 10, w - 22)) + 4
			}
			line += 4
			inner.text(tr("firmament.carnival.guide-sand", "IN THE SAND").string, x + 8, line, Theme.GOLD)
			line += 12
			for (piece in MinesweeperHelper.Piece.entries.reversed()) {
				inner.graphics.item(piece.itemStack.upgrade(), x + 8, line)
				val points = if (piece.points >= 0) ", ${piece.points} points" else ""
				inner.text("${piece.fruitName}: ${piece.totalPerBoard} on a board$points", x + 30, line, Theme.TEXT, w - 22)
				line += maxOf(18, 10 + inner.wrapped(piece.specialAbility, x + 30, line + 10, w - 22)) + 4
			}
			line - top
		}
	}
}
