package moe.nea.firmament.gui.window

import kotlin.math.min
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.ScreenUtil
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.tr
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

class WindowScreen(page: String, private var words: String, parent: Screen?) :
	UiScreen(tr("firmament.window.title", "Firmament"), parent) {
	private var page: Page? = Window.pages().find { it.id == page } ?: Window.pages().firstOrNull()
	private var first: SearchHit? = null
	override val mainField get() = "search"

	fun show(id: String) {
		words = ""
		page?.closed()
		page = Window.pages().find { it.id == id }
	}

	override fun draw(ui: Ui) {
		val w = min(620, width - 24)
		val h = min(380, height - 24)
		val x = (width - w) / 2
		val y = (height - h) / 2
		val side = if (w < 420) 20 else 92
		ui.fill(x, y, w, h, Theme.PANEL)
		top(ui, x, y, w)
		sidebar(ui, x, y + TOP, side, h - TOP - BOTTOM)
		val left = x + side + 8
		val right = x + w - 6
		val body = h - TOP - BOTTOM - 12
		if (words.isBlank()) {
			first = null
			page?.let { content(ui, it, left, y + TOP + 6, right - left, body) }
		} else {
			results(ui, left, y + TOP + 6, right - left, body)
		}
		bottom(ui, x, y + h - BOTTOM, w)
		ui.outline(x, y, w, h, Theme.LINE)
	}

	private fun top(ui: Ui, x: Int, y: Int, w: Int) {
		ui.icon("star", x + 6, y + 7, Theme.GOLD)
		ui.field(
			"search", words, x + 20, y + 4, w - 40, 15,
			hint = tr("firmament.window.search", "Search, or type 129 187 50").string,
		) { words = it }
		ui.area(tr("firmament.window.close", "Close").string, x + w - 18, y + 3, 16, 16, click = ::onClose)
		ui.icon("close", x + w - 14, y + 7, Theme.SOFT)
	}

	private fun sidebar(ui: Ui, x: Int, y: Int, side: Int, h: Int) {
		ui.fill(x, y, side, h, Theme.SIDE)
		var line = y + 4
		for (it in Window.pages()) {
			val chosen = it === page && words.isBlank()
			val pointed = ui.area(it.title, x, line, side, 16, hint = it.title.takeIf { side < 40 }) { show(it.id) }
			if (chosen || pointed) ui.fill(x, line, side, 16, if (chosen) Theme.ROW_POINTED else Theme.ROW)
			if (chosen) ui.fill(x, line, 2, 16, Theme.GOLD)
			ui.icon(it.icon, x + 6, line + 4, if (chosen) Theme.GOLD else Theme.SOFT)
			if (side >= 40) ui.text(it.title, x + 20, line + 4, if (chosen) Theme.TEXT else Theme.SOFT, side - 24)
			line += 17
		}
	}

	private fun content(ui: Ui, page: Page, x: Int, y: Int, w: Int, h: Int) {
		if (page.needsSkyBlock && !SBData.isOnSkyblock) {
			ui.wrapped(tr("firmament.window.join-first", "Join SkyBlock first, then this page works.").string, x, y, w)
		} else {
			page.draw(ui, x, y, w, h)
		}
	}

	private fun results(ui: Ui, x: Int, y: Int, w: Int, h: Int) {
		val groups = Window.pages().flatMap { it.search(words.trim()) }.groupBy { it.group }
			.values.map { group -> group.sortedBy { it.rank } }.sortedBy { it.first().rank }
		first = groups.firstOrNull()?.first()
		if (groups.isEmpty()) {
			ui.text(tr("firmament.window.nothing", "Nothing found. Try another word.").string, x, y, Theme.SOFT, w)
			return
		}
		ui.scroll("results", x, y, w, h) { inner, top, width ->
			var line = top
			for (group in groups) {
				inner.text(group.first().group.uppercase(), x, line, Theme.GOLD, width)
				line += 12
				for (hit in group) {
					hit.draw(inner, x, line, width)
					line += hit.height
				}
				line += 6
			}
			line - top
		}
	}

	private fun bottom(ui: Ui, x: Int, y: Int, w: Int) {
		ui.fill(x, y, w, BOTTOM, Theme.SIDE)
		val message = Window.message
		if (message == null) {
			ui.text(pointedHint ?: page?.takeIf { words.isBlank() }?.hint() ?: "", x + 6, y + 4, Theme.SOFT, w - 12)
			return
		}
		val end = x + 6 + ui.text(message.text, x + 6, y + 4, Theme.TEXT, w - 60)
		if (message.undo != null) {
			ui.button(tr("firmament.window.undo", "Undo").string, end + 6, y + 1, height = BOTTOM - 2) {
				Window.message = null
				message.undo.invoke()
			}
		}
	}

	override fun enter() {
		first?.main?.invoke()
	}

	override fun escape() {
		if (words.isEmpty()) onClose() else words = ""
	}

	override fun removed() {
		page?.closed()
		super.removed()
	}

	private companion object {
		const val TOP = 23
		const val BOTTOM = 15
	}
}

/** For the tests: everything that could be clicked in the last frame. */
object Hits {
	@JvmStatic
	fun all(): List<Hit> = (MC.screen as? UiScreen)?.areas?.map { it.seen }?.filter { it.label.isNotEmpty() } ?: emptyList()
}
