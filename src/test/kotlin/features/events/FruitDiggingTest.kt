package moe.nea.firmament.test.features.events

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.events.carnival.MinesweeperHelper
import moe.nea.firmament.features.events.carnival.MinesweeperHelper.BoardPosition

class FruitDiggingTest {
	@Test
	fun everyBlockOfTheBoardCounts() {
		assertEquals(BoardPosition(0, 0), BoardPosition.fromBlockPos(MinesweeperHelper.sandBoxLow))
		assertEquals(BoardPosition(6, 6), BoardPosition.fromBlockPos(MinesweeperHelper.sandBoxHigh))
		assertNull(BoardPosition.fromBlockPos(MinesweeperHelper.sandBoxHigh.east()))
		assertNull(BoardPosition.fromBlockPos(MinesweeperHelper.sandBoxLow.north()))
	}
}
