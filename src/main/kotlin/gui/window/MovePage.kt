package moe.nea.firmament.gui.window

import net.minecraft.client.gui.screens.Screen
import moe.nea.firmament.util.tr

/** The entry for [MoveScreen]. */
object MovePage : Page {
	override val id = "move"
	override val title get() = tr("firmament.move.title", "Move").string
	override val icon = "move"

	override val ownScreen: (Screen?) -> Screen get() = ::MoveScreen
	override fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int) {}
}
