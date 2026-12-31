package moe.nea.firmament.test.gui.config

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.Json
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.gui.config.HudPosition
import moe.nea.firmament.gui.config.HudSide
import moe.nea.firmament.gui.config.MovableHud
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.gui.window.Catalogue
import moe.nea.firmament.test.FirmTestBootstrap

class HudMetaTest {
	private fun box(scale: Float = 1F) = HudMeta(HudPosition(0, 0, scale), 80, 10)

	@Test
	fun testAThingInTheCornerStaysInTheCorner() {
		val inCorner = box().movedTo(876, 528, 960, 540).position
		Assertions.assertEquals(HudPosition(4, 2, 1F, HudSide.END, HudSide.END), inCorner)
		Assertions.assertEquals(640 - 80 - 4, inCorner.horizontal.toStart(inCorner.x, 80, 640))
		Assertions.assertEquals(360 - 10 - 2, inCorner.vertical.toStart(inCorner.y, 10, 360))
	}

	@Test
	fun testAThingInTheMiddleStaysInTheMiddle() {
		val centered = box().movedTo(440, 100, 960, 540).position
		Assertions.assertEquals(HudPosition(0, 100, 1F, HudSide.MIDDLE, HudSide.START), centered)
		Assertions.assertEquals(200, centered.horizontal.toStart(centered.x, 80, 480))
	}

	@Test
	fun testTheSizeCounts() {
		val big = box(scale = 2F).movedTo(796, 0, 960, 540)
		Assertions.assertEquals(160, big.effectiveWidth)
		Assertions.assertEquals(HudPosition(4, 0, 2F, HudSide.END, HudSide.START), big.position)
	}

	@Test
	fun testNothingLeavesTheWindow() {
		Assertions.assertEquals(400, HudSide.START.toStart(900, 80, 480))
		Assertions.assertEquals(0, HudSide.END.toStart(900, 80, 480))
		Assertions.assertEquals(0, HudSide.START.toStart(-20, 80, 480))
		Assertions.assertEquals(400, HudSide.MIDDLE.toStart(400, 80, 480))
		Assertions.assertEquals(0, HudSide.END.toStart(4, 600, 480))
	}

	@Test
	fun testThingsStayWhereTheyWereDropped() {
		for (window in 479..481) for (size in 79..81) for (start in 0..window - size) {
			val side = HudSide.nearest(start, size, window)
			Assertions.assertEquals(start, side.toStart(side.toDistance(start, size, window), size, window))
		}
	}

	@Test
	fun testTheSizeHasLimits() {
		Assertions.assertEquals(HudMeta.MAX_SCALE, box().scaledTo(100F).scale)
		Assertions.assertEquals(HudMeta.MIN_SCALE, box().scaledTo(0F).scale)
	}

	@Test
	fun testPositionsOfTheOriginalAreFromTheUpperLeftCorner() {
		Assertions.assertEquals(
			HudPosition(100, 200, 1F, HudSide.START, HudSide.START),
			Json.decodeFromString<HudPosition>("""{"x":100,"y":200,"scale":1.0}""")
		)
	}

	@Test
	fun testEverythingMovableIsListed() {
		FirmTestBootstrap.bootstrapMinecraft()
		FirmamentConfigLoader.loadConfig()
		val movable = MovableHud.all().associateBy { it.option.id }
		val expected = Catalogue.sections.flatMap { it.rows }.mapNotNull { it.move }
		Assertions.assertEquals(listOf<String>(), expected.filter { it !in movable })
		Assertions.assertTrue(movable.getValue("hud.coordinates-hud").isEnabled)
		Assertions.assertFalse(movable.getValue("hud.fps-count-hud").isEnabled)
		Assertions.assertFalse(movable.getValue("fixes.auto-sprint-hud").isEnabled, "It is only shown with a key")
	}
}
