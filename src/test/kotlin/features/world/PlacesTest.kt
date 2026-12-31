package moe.nea.firmament.test.features.world

import com.mojang.blaze3d.platform.InputConstants
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import net.minecraft.core.BlockPos
import moe.nea.firmament.features.world.NPCWaypoints
import moe.nea.firmament.features.world.NavigableWaypoint
import moe.nea.firmament.features.world.NavigationHelper
import moe.nea.firmament.features.world.Place
import moe.nea.firmament.features.world.Places
import moe.nea.firmament.features.world.Route
import moe.nea.firmament.features.world.RouteRunner
import moe.nea.firmament.features.world.Sharing
import moe.nea.firmament.features.world.TemporaryWaypoints
import moe.nea.firmament.features.world.TemporaryWaypoints.FriendSpot
import moe.nea.firmament.features.world.gui.PeoplePage
import moe.nea.firmament.features.world.gui.PlacesPage
import moe.nea.firmament.features.world.gui.RoutesPage
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.keybindings.WindowKey
import moe.nea.firmament.test.testutil.EnglishTexts
import moe.nea.firmament.util.Locraw
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.ScoreboardUtil
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.data.ManagedConfig

class PlacesTest {
	private val places get() = Places.data.places
	private val vein = FriendSpot(1, "Buddy", "Red vein", BlockPos(10, 101, 40), "mining_3", null)
	private val people = NPCWaypoints.allNpcWaypoints

	@Suppress("UNCHECKED_CAST")
	private fun key(id: String) = ManagedConfig.findOption(id) as ManagedOption<SavedKeyBinding>

	private fun standOn(island: String, lobby: String) {
		SBData.locraw = Locraw(lobby, "SKYBLOCK", island)
	}

	@BeforeEach
	fun start() {
		EnglishTexts.load()
		FirmamentConfigLoader.loadConfig()
		standOn("mining_3", "mini1A")
	}

	/** All of this is there once for all tests. */
	@AfterEach
	fun startOver() {
		NavigationHelper.targetWaypoint = null
		RouteRunner.finishRecording()
		TemporaryWaypoints.spots.clear()
		NPCWaypoints.allNpcWaypoints = people
		ScoreboardUtil.simplifiedScoreboardLines = listOf()
		PlacesPage.closed()
		RoutesPage.closed()
		places.clear()
		Places.data.routes.clear()
		key("places.save-key").reset()
		key("places.send-key").reset()
		WindowKey.mapping.setKey(WindowKey.start.button.toInputKey())
		FirmamentConfigLoader.saveAll()
		SBData.locraw = null
	}

	@Test
	fun `a friend's spot is saved once, and the way leads to the place`() {
		// "Go" puts it there again with a later time, and the friend may have sent it twice
		TemporaryWaypoints.spots.add(vein.copy(since = TimeMark.farPast()))
		TemporaryWaypoints.spots.add(vein.copy(id = 2, sender = "Cooper"))
		NavigationHelper.targetWaypoint = vein.waypoint()
		assertEquals("Saved 'Red vein'", TemporaryWaypoints.save(vein))
		assertEquals(listOf<FriendSpot>(), TemporaryWaypoints.spots)
		assertEquals(places.single().waypoint(), NavigationHelper.targetWaypoint)
		assertEquals("Red vein", NavigationHelper.targetWaypoint?.name)

		assertEquals("Already saved as 'Red vein'", TemporaryWaypoints.save(vein))
		assertEquals(1, places.size)
	}

	@Test
	fun `saving a spot changes nothing about a way to somewhere else`() {
		val other = vein.copy(id = 2, name = "Gold vein", pos = BlockPos(30, 101, 40))
		TemporaryWaypoints.spots.addAll(listOf(vein, other))
		NavigationHelper.targetWaypoint = other.waypoint()
		TemporaryWaypoints.save(vein)
		assertEquals(listOf(other), TemporaryWaypoints.spots)
		assertEquals(other.waypoint(), NavigationHelper.targetWaypoint)
	}

	@Test
	fun `a place on a friend's island stays and never leads to the own one`() {
		val now = System.currentTimeMillis()
		val twoDaysAgo = now - 48 * 60 * 60 * 1000
		fun add(name: String, island: String, lobby: String?) =
			places.add(Place(places.size + 1, name, Places.GREEN, island, 1, 2, 3, lobby, savedAt = twoDaysAgo))
		add("friend", "dynamic", "mini77B")
		add("own", "dynamic", null)
		add("old temple", "crystal_hollows", "mini77B")
		Places.forgetOldLobbies(now)
		assertEquals(listOf("friend", "own"), places.map { it.name })
		assertFalse(places[0].waypoint().canWarp)
		assertTrue(places[0].waypoint().needsVisit)
		assertTrue(places[1].waypoint().canWarp)
	}

	@Test
	fun `an open row is found by its new name, and by the old one until it is closed`() {
		val place = Place(1, "Royal corner", Places.GREEN, "mining_3", 1, 2, 3)
		places.add(place)
		PlacesPage.edit(place)
		place.name = "Corner shop"
		assertEquals(1, PlacesPage.search("shop").size)
		assertEquals(1, PlacesPage.search("royal").size)
		assertEquals(11, PlacesPage.search("corner").single().rank, "the row stays where it is")
		PlacesPage.closed()
		assertEquals(10, PlacesPage.search("corner").single().rank)
		assertEquals(0, PlacesPage.search("royal").size)

		val route = Route(1, "Route 1", "mining_3")
		Places.data.routes.add(route)
		RoutesPage.edit(route)
		route.name = "Gold loop"
		assertEquals(1, RoutesPage.search("gold").size)
		assertEquals(1, RoutesPage.search("route 1").size)
		RoutesPage.closed()
		assertEquals(0, RoutesPage.search("route 1").size)
	}

	@Test
	fun `the area gives its name only to the spot the player stands on`() {
		ScoreboardUtil.simplifiedScoreboardLines = listOf(" 7:50am", " ⏣ Royal Mines")
		assertEquals("Spot 1", Places.suggestName(BlockPos(129, 187, 50)))
	}

	@Test
	fun `Go says why there is no beam yet`() {
		fun hint(island: String, lobby: String? = null, visit: Boolean = false) =
			PlacesPage.goButton(NavigableWaypoint.Spot("Topaz", BlockPos.ZERO, Places.skyBlockIsland(island), Places.YELLOW, lobby, visit)).hint
		standOn("crystal_hollows", "mini1A")
		assertEquals("Shows the way with a beam.", hint("crystal_hollows", "mini1A"))
		assertEquals("It is in another lobby of this island. Ask for a party warp.", hint("crystal_hollows", "mini99Z"))
		assertEquals("Warps you there, then shows the way.", hint("combat_1"))
		val noWarp = "No warp goes there. The beam shows up once you are on that island."
		assertEquals(noWarp, hint("mineshaft"))
		assertEquals(noWarp, hint("dynamic", "mini9Z", visit = true))
		standOn("dynamic", "mini1A")
		assertEquals(noWarp, hint("dynamic", "mini9Z", visit = true))
	}

	@Test
	fun `a spot of the own island says whose island it is`() {
		val chest = Place(1, "Chest", Places.GREEN, "dynamic", 1, 2, 3)
		assertEquals("x: 1, y: 2, z: 3 | Chest (Private Island)", Sharing.of(chest).message)
		standOn("dynamic", "mini12A")
		assertEquals("x: 1, y: 2, z: 3 | Chest (Private Island mini12A)", Sharing.of(chest).message)
		assertEquals("x: 1, y: 2, z: 3 | Chest (Hub)", Sharing.of(chest.copy(island = "hub")).message)
	}

	@Test
	fun `of two people with the same name the one in the Rift comes last`() {
		fun maddox(island: SkyBlockIsland) = NavigableWaypoint.Spot("Maddox the Slayer", BlockPos.ZERO, island, Places.BLUE)
		NPCWaypoints.allNpcWaypoints = listOf(maddox(SkyBlockIsland.RIFT), maddox(SkyBlockIsland.HUB))
		assertEquals(listOf(SkyBlockIsland.HUB, SkyBlockIsland.RIFT), PeoplePage.find("maddox").map { it.island })
		standOn("rift", "mini1A")
		assertEquals(listOf(SkyBlockIsland.RIFT, SkyBlockIsland.HUB), PeoplePage.find("maddox").map { it.island })
	}

	@Test
	fun `texts name the keys as they are set`() {
		val save = Places.TConfig.saveKey
		val send = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_J)
		val window = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_K)
		key("places.send-key").value = send
		WindowKey.mapping.setKey(window.button.toInputKey())
		assertEquals("$save saves the spot you stand on. $send sends it.", PlacesPage.hint())
		RouteRunner.record()
		assertEquals("New route: 0 stops. $save adds a stop here. $window finishes.", RouteRunner.topLine()?.text)
		assertEquals("1 stop", RouteRunner.stops(1))
		NavigationHelper.targetWaypoint = NavigableWaypoint.Spot("Barn", BlockPos.ZERO, SkyBlockIsland.GARDEN, Places.BLUE)
		assertEquals("Barn is in the Garden. Press $window, then Warp.", NavigationHelper.topLine()?.text)
	}

	@Test
	fun `without a key the texts have other words`() {
		val none = SavedKeyBinding.unbound()
		key("places.save-key").value = none
		assertEquals("${Places.TConfig.sendKey} sends the spot you stand on.", PlacesPage.hint())
		key("places.send-key").value = none
		assertEquals("Under Keys you can pick keys for saving and sending your spot.", PlacesPage.hint())
		key("places.save-key").reset()
		assertEquals("${Places.TConfig.saveKey} saves the spot you stand on.", PlacesPage.hint())
		WindowKey.mapping.setKey(InputConstants.UNKNOWN)
		RouteRunner.record()
		assertEquals("New route: 0 stops. ${Places.TConfig.saveKey} adds a stop here. Open the window to finish.", RouteRunner.topLine()?.text)
		NavigationHelper.targetWaypoint = NavigableWaypoint.Spot("Barn", BlockPos.ZERO, SkyBlockIsland.GARDEN, Places.BLUE)
		assertEquals("Barn is in the Garden. Open Places to warp.", NavigationHelper.topLine()?.text)
	}

	@Test
	fun `outside of SkyBlock no line says to warp`() {
		NavigationHelper.targetWaypoint = NavigableWaypoint.Spot("Barn", BlockPos.ZERO, SkyBlockIsland.GARDEN, Places.BLUE)
		assertTrue(NavigationHelper.startsWithWarp)
		SBData.locraw = Locraw("lobby1", "MAIN")
		assertFalse(NavigationHelper.startsWithWarp)
		assertEquals(null, NavigationHelper.topLine())
	}
}
