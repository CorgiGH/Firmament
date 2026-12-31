package moe.nea.firmament.gui.window

import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.gui.screens.Screen
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.ScreenUtil
import moe.nea.firmament.util.TimeMark

/** The one window everything of this mod is found in. */
object Window {
	/** The groups of the sidebar from top to bottom. The last one stands at its lower end. */
	internal val order = listOf(
		listOf("places", "people", "routes"),
		listOf("commands"),
		listOf("settings", "keys", "move"),
		listOf("about"),
	)
	private val pages = mutableListOf<Page>(SettingsPage, KeysPage, MovePage, AboutPage)

	internal class Message(val text: String, var undo: (() -> Unit)?) {
		private var since = TimeMark.now()
		val isOver get() = since.passedTime() > (if (undo == null) 5.seconds else 10.seconds)

		/** While the mouse is on Undo it does not go away. */
		fun keep() {
			since = TimeMark.now()
		}
	}

	internal var message: Message? = null
		get() = field?.takeIf { !it.isOver }

	fun pages(): List<Page> = pages

	fun add(page: Page) {
		pages.add(page)
		val ids = order.flatten()
		pages.sortBy { page -> ids.indexOf(page.id).let { if (it < 0) ids.size else it } }
	}

	private var last: WindowScreen? = null
	private var closed = TimeMark.farPast()

	internal fun closed(screen: WindowScreen) {
		last = screen
		closed = TimeMark.now()
	}

	/**
	 * Without a [page] it opens as the player left it a moment ago, for everybody who changes something, looks at it in
	 * the world and comes back. Otherwise it starts with the places, or with the settings where there are no places.
	 */
	fun open(page: String? = null, search: String = "", parent: Screen? = null) {
		val before = last?.takeIf { page == null && search.isEmpty() && closed.passedTime() < 60.seconds && it.parent == parent }
		before?.clearSearch()
		val window = before ?: WindowScreen(page ?: if (SBData.isOnSkyblock) "places" else "settings", search, parent)
		ScreenUtil.setScreenLater(pages.find { it.id == page }?.ownScreen?.invoke(window) ?: window)
	}

	/** Says something in the bottom line of the window for a while. */
	fun say(text: String, undo: (() -> Unit)? = null) {
		message = Message(text, undo)
	}

	/** Takes back what [message] tells, which need not be the last one any more. Returns whether there was something to undo. */
	internal fun undo(message: Message? = this.message): Boolean {
		val undo = message?.undo ?: return false
		// Only once: a second click may still meet the button of the old picture.
		message.undo = null
		if (message === this.message) this.message = null
		undo()
		return true
	}
}

/** For the tests: everything that could be clicked in the last frame. */
object Hits {
	@JvmStatic
	fun all(): List<Hit> = (MC.screen as? UiScreen)?.areas?.map { it.seen }?.filter { it.label.isNotEmpty() } ?: emptyList()
}
