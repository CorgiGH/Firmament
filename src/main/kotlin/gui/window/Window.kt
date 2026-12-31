package moe.nea.firmament.gui.window

import net.minecraft.client.gui.screens.Screen
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.ScreenUtil
import moe.nea.firmament.util.TimeMark
import kotlin.time.Duration.Companion.seconds

/** The one window everything of this mod is found in. */
object Window {
	private val pages = mutableListOf<Page>()

	internal class Message(val text: String, val undo: (() -> Unit)?, val since: TimeMark = TimeMark.now())

	internal var message: Message? = null
		get() = field?.takeIf { it.since.passedTime() < 10.seconds }

	fun pages(): List<Page> = pages

	/** Pages stand in the sidebar in the order in which they are added. */
	fun add(page: Page) {
		pages.add(page)
	}

	fun open(page: String = "places", search: String = "", parent: Screen? = null) {
		ScreenUtil.setScreenLater(WindowScreen(page, search, parent))
	}

	/** Says something in the bottom line of the window for a while. */
	fun say(text: String, undo: (() -> Unit)? = null) {
		message = Message(text, undo)
	}
}

/** For the tests: everything that could be clicked in the last frame. */
object Hits {
	@JvmStatic
	fun all(): List<Hit> = (MC.screen as? UiScreen)?.areas?.map { it.seen }?.filter { it.label.isNotEmpty() } ?: emptyList()
}
