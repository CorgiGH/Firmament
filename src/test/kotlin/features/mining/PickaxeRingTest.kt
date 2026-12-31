package moe.nea.firmament.test.features.mining

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import moe.nea.firmament.features.mining.PickaxeAbility

class PickaxeRingTest {
	@Test
	fun `the ring leaves the crosshair free`() {
		assertFalse(PickaxeAbility.inRing(0.0, 0.0, 1.0))
		assertTrue(PickaxeAbility.inRing(0.0, -12.0, 1.0))
		assertFalse(PickaxeAbility.inRing(0.0, -20.0, 1.0))
	}

	@Test
	fun `the line about the cooldown is understood`() {
		assertTrue(PickaxeAbility.pickaxeAbilityCooldownPattern.matcher("Your Pickaxe ability is on cooldown for 45s.").matches())
	}

	@Test
	fun `it fills clockwise from the top`() {
		assertTrue(PickaxeAbility.inRing(12.0, 0.0, 0.3))
		assertFalse(PickaxeAbility.inRing(0.0, 12.0, 0.3))
		assertFalse(PickaxeAbility.inRing(-12.0, 0.0, 0.7))
		assertTrue(PickaxeAbility.inRing(-12.0, 0.0, 0.8))
	}
}
