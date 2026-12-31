package moe.nea.firmament.test.gui.window

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.gui.window.Note

/** At menu size 4 on a screen of 1920x1080, where there is the least room. */
class NoteTest {
	private val screen = 480

	/** Where the game puts a text of this [width]: 12 to the right of the mouse, or to the left where it does not fit. */
	private fun itemText(mouse: Int, width: Int): IntRange {
		val start = if (mouse + 12 + width > screen) maxOf(mouse - 12 - width, 4) else mouse + 12
		return start - 4..start + width + 4
	}

	@Test
	fun `a note stands left of the mouse, or right of it when the item text is on the left`() {
		assertEquals(0..197, Note.room(150, 205, screen, null))
		// Longer than the room there: it gets a second line
		assertEquals(0..197, Note.room(339, 205, screen, itemText(205, 173)))
		assertEquals(324..480, Note.room(208, 312, screen, itemText(312, 200)))
		assertEquals(32..480, Note.room(150, 20, screen, null))
	}

	@Test
	fun `a note never lies on the item text and always has some room`() {
		for (mouse in 0..screen) for (width in 40..230 step 10) {
			val text = itemText(mouse, width)
			val room = Note.room(200, mouse, screen, text)
			assertTrue(room.last <= text.first || room.first >= text.last, "mouse $mouse, item text $text, note $room")
			assertTrue(room.last - room.first >= 100, "mouse $mouse, item text $text, note $room")
		}
	}
}
