package moe.nea.firmament.test.features.world

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import java.time.Duration
import moe.nea.firmament.features.world.PlaceText
import moe.nea.firmament.features.world.PlaceText.Channel
import moe.nea.firmament.features.world.PlaceText.Position

class PlaceTextTest {
	@Test
	fun typedCoordinatesInAnyForm() {
		for (text in listOf(
			"129 187 50", "129,187,50", "129, 187, 50", " x: 129, y: 187, z: 50 ", "X=129 Y=187 Z=50",
			"129.4 187 50.9", "129/187/50",
		)) assertEquals(Position(129, 187, 50), PlaceText.typedPosition(text), text)
		assertEquals(Position(-5, 70, -200), PlaceText.typedPosition("-5 70 -200"))
		for (text in listOf("129 187", "129 187 50 60", "maddox", "1 2 three", ""))
			assertNull(PlaceText.typedPosition(text), text)
	}

	@Test
	fun whoWroteAndWhere() {
		fun check(line: String, channel: Channel, name: String) {
			val chat = PlaceText.chatLine(line)!!
			assertEquals(channel, chat.channel, line)
			assertEquals(name, chat.name, line)
		}
		check("Party > [MVP+] Friend: hi", Channel.PARTY, "Friend")
		check("Party > [MVP++] Some_1 ⚔: hi", Channel.PARTY, "Some_1")
		check("Co-op > Friend: hi", Channel.COOP, "Friend")
		check("From [VIP] Friend: hi", Channel.PRIVATE, "Friend")
		check("To [MVP+] Friend: hi", Channel.SENT, "Friend")
		check("Guild > [MVP+] Friend [GM]: hi", Channel.GUILD, "Friend")
		check("[123] ✫ [MVP+] Friend: hi", Channel.PUBLIC, "Friend")
		check("Friend: hi", Channel.PUBLIC, "Friend")
		for (line in listOf(
			"[NPC] Jerry: hi", "[SBO] Mob: here", "no colon here", "Party Finder > x joined: no", "From stash: Ender Pearl",
		)) assertNull(PlaceText.chatLine(line), line)
	}

	@Test
	fun spotWithNameIslandAndLobby() {
		val spot = PlaceText.spotIn("x: 160, y: 162, z: 20 | Royal Mines (Dwarven Mines)")!!
		assertEquals(Position(160, 162, 20), spot.position)
		assertEquals("Royal Mines", spot.name)
		assertEquals("mining_3", spot.island)
		assertNull(spot.lobby)

		val hollows = PlaceText.spotIn("x: 1 y: 2 z: -3 | Corleone (Crystal Hollows mini12A)")!!
		assertEquals("crystal_hollows", hollows.island)
		assertEquals("mini12A", hollows.lobby)

		val bare = PlaceText.spotIn("come to x: 8, y: 101, z: 12 please")!!
		assertNull(bare.name)
		assertNull(bare.island)

		val unknown = PlaceText.spotIn("x: 8, y: 101, z: 12 | chest (the second one)")!!
		assertEquals("chest (the second one)", unknown.name)
		assertNull(unknown.island)
		assertNull(PlaceText.spotIn("meet at 8 101 12"))
	}

	@Test
	fun whatIsSentCanBeRead() {
		val message = PlaceText.message(160, 162, 20, "Royal | Mines", "mining_3", "mini1A")
		assertEquals("x: 160, y: 162, z: 20 | Royal  Mines (Dwarven Mines)", message)
		val lobby = PlaceText.message(1, 2, 3, "Spot", "mineshaft", "mini1A")
		assertEquals("x: 1, y: 2, z: 3 | Spot (Glacite Mineshafts mini1A)", lobby)
		assertEquals("mini1A", PlaceText.spotIn(lobby)!!.lobby)
		assertEquals("mineshaft", PlaceText.spotIn(lobby)!!.island)
		// Everybody has a private island, the lobby says whose it is
		val own = PlaceText.message(1, 2, 3, "Spot", "dynamic", "mini1A")
		assertEquals("x: 1, y: 2, z: 3 | Spot (Private Island mini1A)", own)
		assertEquals("mini1A", PlaceText.spotIn(own)!!.lobby)
	}

	@Test
	fun islandsHaveTheirNamesOfToday() {
		for ((mode, name) in listOf(
			"mining_1" to "Golemforge", "foraging_2" to "Moonglade Marsh", "foraging_3" to "Torrhus Canyon",
			"lotus_atoll" to "Lotus Atoll", "safari" to "Safari",
		)) {
			assertEquals(name, PlaceText.islandName(mode))
			assertEquals(mode, PlaceText.islandMode(name))
		}
		assertEquals("mining_1", PlaceText.islandMode("Gold Mine"))
		assertEquals("foraging_2", PlaceText.islandMode("Galatea"))
	}

	@Test
	fun nothingInANameGetsThePlayerThrownOut() {
		val message = PlaceText.message(1, 2, 3, "a\tb\nc\u007Fd§ce", "hub", null)
		assertEquals("x: 1, y: 2, z: 3 | a b c de (Hub)", message)
	}

	@Test
	fun ownCodeRoundTrips() {
		val shared = PlaceText.Shared(listOf(PlaceText.PastedStop(1, 2, 3, "a", "hub", 0xFF5555)), "Gems")
		val pasted = PlaceText.paste(PlaceText.share(shared))!!
		assertEquals(PlaceText.Kind.OWN, pasted.kind)
		assertEquals(shared.stops, pasted.stops)
		assertEquals("Gems", pasted.route)
	}

	/** Such a spot is worth something in that one lobby only. */
	@Test
	fun whatIsCopiedKeepsItsLobby() {
		val stop = PlaceText.PastedStop(1, 2, 3, "Temple", "crystal_hollows", lobby = "mini1A")
		assertEquals(listOf(stop), PlaceText.paste(PlaceText.share(PlaceText.Shared(listOf(stop))))!!.stops)
		assertEquals(listOf(stop), PlaceText.paste(PlaceText.message(1, 2, 3, "Temple", "crystal_hollows", "mini1A"))!!.stops)
	}

	@Test
	fun ownCodeOfAStranger() {
		val stops = listOf(
			PlaceText.PastedStop(1, 2, 3, "a|b\n" + "c".repeat(100), "come to my discord", lobby = "or to my lobby"),
			PlaceText.PastedStop(4, 5, 6, " ", "an_island_of_2027"),
		)
		val pasted = PlaceText.paste(PlaceText.share(PlaceText.Shared(stops, "\tGems")))!!
		assertEquals("ab " + "c".repeat(37), pasted.stops[0].name)
		assertNull(pasted.stops[0].island)
		assertNull(pasted.stops[0].lobby)
		assertNull(pasted.stops[1].name)
		assertEquals("an_island_of_2027", pasted.stops[1].island)
		assertEquals("Gems", pasted.route)
	}

	@Test
	fun oldFirmamentCode() {
		val json = """FIRM_WAYPOINTS/{"label":"Gems","id":"a","isRelativeTo":"the door","waypoints":[{"x":1,"y":2,"z":3}],"isOrdered":true}"""
		val pasted = PlaceText.paste(java.util.Base64.getEncoder().encodeToString(json.toByteArray()))!!
		assertEquals(PlaceText.Kind.OLD, pasted.kind)
		assertEquals(listOf(PlaceText.PastedStop(1, 2, 3)), pasted.stops)
		assertEquals("Gems", pasted.route)
		assertEquals(true, pasted.relative)
	}

	@Test
	fun codeWithThousandsOfListsInEachOther() {
		val json = """FIRM_WAYPOINTS/{"waypoints":${"[".repeat(100_000)}"""
		assertNull(PlaceText.paste(java.util.Base64.getEncoder().encodeToString(json.toByteArray())))
	}

	@Test
	fun coleWeightList() {
		val pasted = PlaceText.paste("""[{"x":1,"y":2,"z":3,"r":0,"g":1,"b":0,"options":{"name":1}},{"x":"4","y":5.0,"z":6},{"x":1}]""")!!
		assertEquals(true, pasted.isRoute)
		assertEquals(listOf(PlaceText.PastedStop(1, 2, 3), PlaceText.PastedStop(4, 5, 6)), pasted.stops)
		val written = PlaceText.coleWeight(listOf(Position(7, 8, 9)))
		assertEquals(listOf(PlaceText.PastedStop(7, 8, 9)), PlaceText.paste(written)!!.stops)
	}

	@Test
	fun plainLines() {
		val pasted = PlaceText.paste(
			"""
			129 187 50
			Gold vein: 1, 2, 3
			4 5 6 titanium corner
			x: 7, y: 8, z: 9 | Forge (Dwarven Mines)
			just talk
			""".trimIndent()
		)!!
		assertEquals(PlaceText.Kind.PLAIN, pasted.kind)
		assertEquals(false, pasted.isRoute)
		assertEquals(
			listOf(
				PlaceText.PastedStop(129, 187, 50),
				PlaceText.PastedStop(1, 2, 3, "Gold vein"),
				PlaceText.PastedStop(4, 5, 6, "titanium corner"),
				PlaceText.PastedStop(7, 8, 9, "Forge", "mining_3"),
			),
			pasted.stops,
		)
		assertNull(PlaceText.paste("nothing to see"))
		assertNull(PlaceText.paste(""))
	}

	@Test
	fun manySpacesTakeNoTime() {
		val spaces = " ".repeat(3000)
		assertTimeoutPreemptively(Duration.ofSeconds(5)) {
			assertNull(PlaceText.paste("a${spaces}b"))
			assertEquals(
				listOf(PlaceText.PastedStop(1, 2, 3, "Gold vein")),
				PlaceText.paste("Gold${spaces}vein:${spaces}1,${spaces}2${spaces}3$spaces")!!.stops,
			)
			assertEquals(
				listOf(PlaceText.PastedStop(1, 2, 3, "a b")),
				PlaceText.paste("x: 1, y: 2, z: 3 | a${" ".repeat(100_000)}b")!!.stops,
			)
		}
	}

	private val route = listOf(Position(0, 0, 0), Position(10, 0, 0), Position(20, 0, 0), Position(30, 0, 0))

	private fun next(index: Int, x: Double) = PlaceText.nextStop(route, index, x, 0.0, 0.5)

	@Test
	fun nextStopOfARoute() {
		assertEquals(1, next(1, 5.0))
		assertEquals(2, next(1, 10.5))
		// A later stop first: on from there.
		assertEquals(3, next(0, 20.5))
		assertEquals(0, next(3, 30.5))
		// Still standing on the one just done.
		assertEquals(2, next(2, 10.5))
		assertEquals(2, PlaceText.closestStop(route, 19.0, 0.0, 0.0))
	}

	@Test
	fun arrowPointsTheWay() {
		// Looking south (+z)
		assertEquals(0, PlaceText.arrow(0.0, 10.0, 0F))
		assertEquals(2, PlaceText.arrow(-10.0, 0.0, 0F))
		assertEquals(6, PlaceText.arrow(10.0, 0.0, 0F))
		assertEquals(4, PlaceText.arrow(0.0, -10.0, 0F))
		assertEquals(0, PlaceText.arrow(0.0, -10.0, -180F))
		assertEquals(1, PlaceText.arrow(-10.0, 10.0, 360F))
		assertEquals(7, PlaceText.arrow(10.0, 10.0, 0F))
	}

	@Test
	fun names() {
		assertEquals("Royal Mines", PlaceText.areaName(listOf("12/30", " §ignored", " ⏣ Royal Mines\uD83C\uDF81")))
		assertNull(PlaceText.areaName(listOf("Purse: 5")))
		// Since December 2026 the sign is a picture of Hypixel's own, and goals further down have it too
		val goal = "\uE067 Talk to the King"
		assertEquals("The Forge", PlaceText.areaName(listOf("12/31/26 m77AB", "Winter 13th", " 7:50am ☀", " \uE067 The Forge", goal)))
		assertEquals("Village", PlaceText.areaName(listOf("12/31/26 m77AB", "Winter 13th", "10:50pm ☽", "Village", goal)))
		assertEquals("Wizard Tower", PlaceText.areaName(listOf("12/31/26 m77AB", "", " ф Wizard Tower", "Motes: 5")))
		assertEquals("Royal Mines", PlaceText.freeName("Royal Mines", emptyList()))
		assertEquals("Royal Mines 2", PlaceText.freeName("Royal Mines", listOf("Royal Mines")))
		assertEquals("Spot 1", PlaceText.freeName("Spot", emptyList(), numberFirst = true))
		assertEquals("Spot 2", PlaceText.freeName("Spot", listOf("Spot 1"), numberFirst = true))
	}
}
