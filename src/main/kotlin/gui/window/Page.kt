package moe.nea.firmament.gui.window

/** One page of the window. Drawn anew every frame from the current state. */
interface Page {
	val id: String

	/** The text in the sidebar. */
	val title: String

	/** A picture of 9x9 in textures/gui/window/icons, without the .png. */
	val icon: String
	val needsSkyBlock: Boolean get() = false

	/** Draws into the area right of the sidebar. */
	fun draw(ui: Ui, x: Int, y: Int, width: Int, height: Int)

	/** The bottom line while nothing with an own hint is pointed at. */
	fun hint(): String = ""
	fun search(words: String): List<SearchHit> = emptyList()
	fun closed() {}
}

/**
 * Something the search found. It is drawn as a full row that can be used right there; [main] is what Enter does.
 * The lowest [rank] stands on top.
 */
class SearchHit(
	val group: String,
	val rank: Int,
	val height: Int,
	val draw: (ui: Ui, x: Int, y: Int, width: Int) -> Unit,
	val main: () -> Unit,
)
