package moe.nea.firmament.test.repo

import com.google.gson.Gson
import io.github.moulberry.repo.data.NEUItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import moe.nea.firmament.repo.ExpLadders
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.test.testutil.ItemResources
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.unformattedString

class PetNameTest {
	init {
		// As in the game, the item data comes before the first item.
		RepoManager.neuRepo
	}

	@OptIn(ExpensiveItemCacheApi::class)
	private fun nameOf(pet: SBItemStack) = pet.asImmutableItemStack().displayNameAccordingToNbt.unformattedString

	@Test
	fun `a pet in the list says how far it goes`() {
		assertEquals("[Lvl 1 → 100] Enderman", nameOf(SBItemStack(SkyblockId("ENDERMAN;4"))))
	}

	@Test
	fun `a pet of the player has its own level`() {
		assertEquals("[Lvl 100] Rabbit", nameOf(SBItemStack(ItemResources.loadItem("pets/rabbit-selected"))))
	}

	@Test
	fun `a dragon that has just reached level 200 is not one level short`() {
		val dragon = ExpLadders.ExpLadder(List(199) { 1_886_700L })
		assertEquals(200, dragon.getPetLevel(199 * 1_886_700.0).currentLevel)
	}

	@Test
	fun `pets without numbers have a name too`() {
		val eagle = Gson().fromJson(
			"""{"itemid":"minecraft:skull","displayname":"§7[Lvl {LVL}] §6Eagle","nbttag":"{}","damage":3,"lore":[],"internalname":"EAGLE;4"}""",
			NEUItem::class.java
		)
		assertEquals("[Lvl 1 → 100] Eagle", nameOf(SBItemStack(SkyblockId("EAGLE;4"), eagle, 1, null)))
	}
}
