package moe.nea.firmament.gui.window

import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import moe.nea.firmament.Firmament
import moe.nea.firmament.features.misc.FirstStart
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.tr

class WindowScreen(page: String, private var words: String, parent: Screen?) :
	UiScreen(Component.literal(Firmament.NAME), parent) {

	/** What the search found. It is looked up again after a moment, since people walk and things change. */
	private class Found(val words: String, val groups: List<List<SearchHit>>) {
		val since = TimeMark.now()
		val hits = groups.flatten()
	}

	private var page: Page? =
		Window.pages().filter { it.ownScreen == null }.let { pages -> pages.find { it.id == page } ?: pages.firstOrNull() }
	private var found = Found("", listOf())
	private var chosen = 0
	private var isChosenHidden = false
	private val broken = HashSet<String>()
	override val mainField get() = "search"

	init {
		FirstStart.windowOpened()
	}

	private val isSearching get() = words.isNotBlank()

	fun show(id: String) {
		val next = Window.pages().find { it.id == id } ?: return
		next.ownScreen?.let {
			MC.screen = it(this)
			return
		}
		grab = null
		leaveField()
		clearSearch()
		page?.closed()
		page = next
	}

	internal fun clearSearch() {
		words = ""
		write(mainField, "")
	}

	override fun draw(ui: Ui) {
		val w = min(620, width - 24)
		val h = min(380, height - 24)
		val x = (width - w) / 2
		val y = (height - h) / 2
		val side = if (w < 420) 20 else 92
		// Without this the chat shines through and is hard to tell from the page.
		ui.fill(x, y, w, h, Theme.PANEL or 0xFF000000.toInt())
		top(ui, x, y, w)
		val left = x + side + 8
		val right = x + w - 6
		val body = h - TOP - BOTTOM - 12
		if (isSearching) results(ui, left, y + TOP + 6, right - left, body)
		else page?.let { content(ui, it, left, y + TOP + 6, right - left, body) }
		sidebar(ui, x, y + TOP, side, h - TOP - BOTTOM)
		bottom(ui, x, y + h - BOTTOM, w)
		ui.outline(x, y, w, h, Theme.LINE)
	}

	private fun top(ui: Ui, x: Int, y: Int, w: Int) {
		ui.icon("star", x + 6, y + 7, Theme.GOLD)
		ui.field(
			mainField, words, x + 20, y + 4, w - 40, 15,
			hint = if (SBData.isOnSkyblock) tr("firmament.window.search", "Search, or type 129 187 50").string
			else tr("firmament.window.search-only", "Search").string,
		) {
			words = it
			chosen = 0
			scroll("results").jump(0)
		}
		val pointed = ui.area(tr("firmament.window.close", "Close").string, x + w - 18, y + 3, 16, 16, click = ::onClose)
		ui.icon("close", x + w - 14, y + 7, if (pointed) Theme.TEXT else Theme.SOFT)
	}

	private fun sidebar(ui: Ui, x: Int, y: Int, side: Int, h: Int) {
		ui.fill(x, y, side, h, Theme.SIDE)
		var line = y + 4
		var pointed: (() -> Unit)? = null
		Window.order.forEachIndexed { index, ids ->
			val pages = Window.pages().filter { it.id in ids }.ifEmpty { return@forEachIndexed }
			if (index == Window.order.lastIndex) line = y + h - 4 - pages.size * 17
			else if (line > y + 4) {
				ui.fill(x + 6, line + 2, side - 12, 1, Theme.LINE)
				line += 6
			}
			for (page in pages) {
				val top = line
				if (entry(ui, page, x, top, side) && side < 40) pointed = { name(ui, page.title, x + side + 1, top) }
				line += 17
			}
		}
		pointed?.invoke()
	}

	private fun entry(ui: Ui, page: Page, x: Int, y: Int, side: Int): Boolean {
		val chosen = page === this.page && !isSearching
		val pointed = ui.area(page.title, x, y, side, 16) { show(page.id) }
		if (chosen || pointed) ui.fill(x, y, side, 16, if (chosen) Theme.ROW_POINTED else Theme.ROW)
		if (chosen) ui.fill(x, y, 2, 16, Theme.GOLD)
		val color = when {
			!isUsable(page) -> Theme.OFF
			chosen || pointed -> Theme.TEXT
			else -> Theme.SOFT
		}
		ui.icon(page.icon, x + 6, y + 4, if (chosen) Theme.GOLD else color)
		if (side >= 40) ui.text(page.title, x + 20, y + 4, color, side - 24)
		return pointed
	}

	/** The name beside a picture, where the sidebar has no room for names. */
	private fun name(ui: Ui, title: String, x: Int, y: Int) {
		ui.graphics.nextStratum()
		ui.fill(x, y, ui.width(title) + 9, 16, Theme.ROW_POINTED)
		ui.outline(x, y, ui.width(title) + 9, 16, Theme.LINE)
		ui.text(title, x + 5, y + 4)
	}

	private fun isUsable(page: Page) = !page.needsSkyBlock || SBData.isOnSkyblock

	private fun content(ui: Ui, page: Page, x: Int, y: Int, w: Int, h: Int) {
		if (!isUsable(page)) {
			ui.wrapped(tr("firmament.window.join-first", "Join SkyBlock first, then this page works.").string, x, y, w)
		} else if (tryOut(page) { page.draw(ui, x, y, w, h) } == null) {
			ui.wrapped(tr("firmament.window.broken", "This page does not work right now. The others still do.").string, x, y, w, Theme.BAD)
		}
	}

	/** A mistake in one page must not take the game down with it. */
	private fun <T : Any> tryOut(page: Page, block: () -> T): T? = try {
		block()
	} catch (ex: Exception) {
		val what = "${page.id}: ${ex.javaClass.name}"
		if (broken.add(what)) ErrorUtil.logError("The page $what", ex)
		null
	}

	private fun search(): Found {
		if (found.words == words && found.since.passedTime() < 500.milliseconds) return found
		val groups = Window.pages().filter(::isUsable).flatMap { page -> tryOut(page) { page.search(words.trim()) } ?: listOf() }
			.plus(pagesFound())
			.groupBy { it.group }
			.values.map { group -> group.sortedBy { it.rank } }.sortedBy { it.first().rank }
		return Found(words, groups).also { found = it }
	}

	/** The pages themselves, also under the words that other mods use for them. */
	private fun pagesFound(): List<SearchHit> {
		val group = tr("firmament.window.pages", "Pages").string
		val typed = Words(words)
		if (typed.text.isEmpty()) return listOf()
		return Window.pages().mapNotNull { page ->
			val rank = when {
				Words.plain(page.title).startsWith(typed.text) -> 11
				typed.startWordsIn("${page.title} ${otherWords(page.id)}") -> 14
				else -> return@mapNotNull null
			}
			SearchHit(group, rank, 19, { ui, x, y, width ->
				val open = tr("firmament.window.open", "Open").string
				val button = ui.width(open) + 12
				val pointed = ui.area(page.title, x, y, width, 18) { show(page.id) }
				ui.fill(x, y, width, 18, if (pointed) Theme.ROW_POINTED else Theme.ROW)
				ui.icon(page.icon, x + 6, y + 5, Theme.SOFT)
				ui.text(page.title, x + 20, y + 5, maxWidth = width - button - 26)
				ui.button(open, x + width - button - 2, y + 2, button) { show(page.id) }
			}) { show(page.id) }
		}
	}

	private fun otherWords(page: String): String = when (page) {
		"places" -> tr("firmament.window.words.places", "waypoints coordinates spots markers beam location").string
		"people" -> tr("firmament.window.words.people", "npcs shops find seller merchant trader").string
		"routes" -> tr("firmament.window.words.routes", "paths waypoints ordered stops order").string
		"commands" -> tr("firmament.window.words.commands", "macros shortcuts wheel radial keys hotkeys binds").string
		"settings" -> tr("firmament.window.words.settings", "options config features toggle menu").string
		"keys" -> tr("firmament.window.words.keys", "keybinds binds shortcuts hotkeys controls").string
		"move" -> tr("firmament.window.words.move", "hud gui overlay position location drag screen edit size resize scale").string
		"about" -> tr("firmament.window.words.about", "version license licence credits author source github").string
		else -> ""
	}

	private fun results(ui: Ui, x: Int, y: Int, w: Int, h: Int) {
		val found = search()
		if (found.hits.isEmpty()) {
			ui.wrapped(tr("firmament.window.nothing", "Nothing found. Try another word, for example price, sprint or lock.").string, x, y, w)
			return
		}
		chosen = chosen.coerceIn(found.hits.indices)
		ui.scroll("results", x, y, w, h) { inner, top, width ->
			var line = top
			var index = 0
			for (group in found.groups) {
				val heading = line
				line += inner.heading(group.first().group, x, line, width)
				for (hit in group) {
					val height = hit.height(width)
					if (inner.isSeen(line, height)) hit.draw(inner, x, line, width)
					if (index++ == chosen) {
						inner.fill(x, line, 2, height - 1, Theme.GOLD)
						// Of the first in a group its heading is shown as well.
						val from = if (hit === group.first()) heading else line
						if (isChosenHidden) scroll("results").reveal(from - top, line + height - from)
						isChosenHidden = false
					}
					line += height
				}
				line += 6
			}
			line - 6 - top
		}
	}

	private fun bottom(ui: Ui, x: Int, y: Int, w: Int) {
		ui.fill(x, y, w, BOTTOM, Theme.SIDE)
		if (grab is KeyCapture) {
			ui.text(KeyCapture.help, x + 6, y + 4, maxWidth = w - 12)
			return
		}
		val message = Window.message
		if (message == null) {
			ui.text(pointedHint ?: hint(), x + 6, y + 4, Theme.SOFT, w - 12)
			return
		}
		val undo = tr("firmament.window.undo", "Undo").string
		val room = if (message.undo == null) 0 else ui.width(undo) + 18
		val end = x + 6 + ui.text(message.text, x + 6, y + 4, Theme.TEXT, w - 12 - room)
		if (message.undo != null) {
			if (ui.button(undo, end + 6, y + 1, height = BOTTOM - 2) { Window.undo(message) }) message.keep()
		}
	}

	private fun hint(): String {
		if (isSearching) {
			if (search().hits.isEmpty()) return tr("firmament.window.nothing-hint", "Esc empties the search.").string
			return tr("firmament.window.search-hint", "Enter does the marked one. Up and Down pick another. Esc empties the search.").string
		}
		val page = page?.takeIf(::isUsable) ?: return ""
		return tryOut(page) { page.hint() } ?: ""
	}

	override fun move(steps: Int) {
		if (!isSearching) return super.move(steps)
		chosen += steps
		isChosenHidden = true
	}

	override fun enter() {
		if (isSearching) search().hits.getOrNull(chosen)?.main?.invoke()
		found = Found("", listOf())
	}

	override fun escape() {
		if (leaveField()) return
		if (words.isEmpty()) onClose() else clearSearch()
	}

	/** While something is being typed Ctrl+Z is not about the message below. */
	override fun keyPressed(event: KeyEvent): Boolean {
		if (grab == null && !isEditing && event.shortcutKey() == 'z'.code && event.hasControlDownWithQuirk() && Window.undo()) return true
		return super.keyPressed(event)
	}

	/** Whatever was clicked may have changed what there is to find. */
	override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
		val result = super.mouseClicked(event, doubled)
		found = Found("", listOf())
		return result
	}

	override fun removed() {
		super.removed()
		// All of them: the search also opens rows of pages that are not shown.
		Window.pages().forEach { it.closed() }
		Window.closed(this)
	}

	private companion object {
		const val TOP = 23
		const val BOTTOM = 15
	}
}
