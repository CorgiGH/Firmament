package moe.nea.firmament.test.gui.config

import com.mojang.blaze3d.platform.InputConstants
import java.util.UUID
import java.util.concurrent.CompletableFuture
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.gui.config.HudPosition
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.gui.config.storage.FirmamentConfigLoader
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.test.FirmTestBootstrap
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.skyblock.SackUtil

class SettingsFilesTest {
	init {
		FirmTestBootstrap.bootstrapMinecraft()
	}

	private val folder = FirmamentConfigLoader.configFolder

	private val autoSprint get() = option<Boolean>("fixes.auto-sprint")
	private val sprintKey get() = option<SavedKeyBinding>("fixes.auto-sprint-keybinding")
	private val coordinates get() = option<Boolean>("hud.coordinates")

	@Suppress("UNCHECKED_CAST")
	private fun <T : Any> option(id: String) = ManagedConfig.findOption(id) as ManagedOption<T>

	private fun write(file: String, text: String) =
		folder.resolve(file).also { it.createParentDirectories() }.writeText(text)

	private fun read(file: String): String? = folder.resolve(file).takeIf { it.exists() }?.readText()

	private fun files() = folder.listDirectoryEntries("*.json").map { it.name }.sorted()

	private fun startGame() = FirmamentConfigLoader.loadConfig()

	private fun nextTick() = FirmamentConfigLoader.onTick(TickEvent(0))

	@BeforeEach
	fun removeFiles() {
		folder.toFile().deleteRecursively()
	}

	/** The options are the same objects in all tests. */
	@AfterEach
	fun startOver() {
		nextTick()
		removeFiles()
		startGame()
	}

	@Test
	fun testNothingIsWrittenAtTheFirstStart() {
		startGame()
		nextTick()
		Assertions.assertEquals(listOf<String>(), files())
		Assertions.assertTrue(read("config.version")!!.startsWith("1001 "))
		ManagedConfig.allManagedConfigs.getAll().flatMap { it.allOptions.values }.forEach {
			Assertions.assertFalse(it.isChosen, it.id)
		}
	}

	@Test
	fun testOnlyWhatThePlayerChoseIsWritten() {
		startGame()
		autoSprint.value = true
		nextTick()
		Assertions.assertEquals(listOf("fixes.json"), files())
		Assertions.assertEquals("""{"auto-sprint":true}""", read("fixes.json"))

		sprintKey.value = SavedKeyBinding.keyWithoutMods(InputConstants.KEY_I)
		nextTick()
		val key = """{"button":{"key":"key.keyboard.i"},"modifiers":{"modifiers":0}}"""
		Assertions.assertEquals("""{"auto-sprint":true,"auto-sprint-keybinding":$key}""", read("fixes.json"))
		Assertions.assertEquals("""{"auto-sprint":true}""", read("fixes.json.old"))

		startGame()
		Assertions.assertTrue(autoSprint.value)
		Assertions.assertTrue(autoSprint.isChosen)
		Assertions.assertEquals(SavedKeyBinding.keyWithoutMods(InputConstants.KEY_I), sprintKey.value)
	}

	@Test
	fun testResetForgetsTheChoice() {
		write("config.version", "1001 x")
		write("fixes.json", """{"auto-sprint":true,"hide-off-hand":true}""")
		startGame()
		autoSprint.reset()
		nextTick()
		Assertions.assertFalse(autoSprint.value)
		Assertions.assertFalse(autoSprint.isChosen)
		Assertions.assertEquals("""{"hide-off-hand":true}""", read("fixes.json"))
		option<Boolean>("fixes.hide-off-hand").value = false
		nextTick()
		Assertions.assertEquals(listOf<String>(), files())
		Assertions.assertEquals("""{"hide-off-hand":true}""", read("fixes.json.old"))
	}

	/** Everything in here is what the original wrote by itself. */
	@Test
	fun testOldStartValuesAreForgotten() {
		val noKey = """{"button":null,"modifiers":{"modifiers":0}}"""
		write("config.version", "1000 I'm a teapot")
		write(
			"hud.json",
			"""{"day-count":false,"day-count-hud":{"x":0,"y":0,"scale":1.0},"fps-count":false,"fps-count-hud":{"x":0,"y":0,"scale":1.0},"ping-count":false,"ping-count-hud":{"x":0,"y":0,"scale":1.0}}"""
		)
		write(
			"fixes.json",
			"""{"player-skins":true,"auto-sprint":false,"auto-sprint-keybinding":$noKey,"auto-sprint-underwater":true,"auto-sprint-hud-toggle":true,"auto-sprint-hud":{"x":0,"y":0,"scale":1.0},"peek-chat":$noKey,"peek-chat-scroll":false,"hide-mob-effects":false}"""
		)
		write(
			"etherwarp-overlay.json",
			"""{"etherwarp-overlay":false,"only-show-while-sneaking":true,"cube":true,"cube-colour":{"h":0.779085,"s":1.0,"b":1.0,"a":60,"c":0},"wireframe":false,"failure-text":false}"""
		)
		write("slot-locking.json", """{"lock":{"button":{"keyCode":76},"modifiers":{"modifiers":0}},"multi-bind":true}""")
		startGame()
		Assertions.assertEquals(listOf<String>(), files())
		Assertions.assertTrue(read("config.version")!!.startsWith("1001 "))
		Assertions.assertTrue(read("fixes.json.old")!!.contains("player-skins"))
		Assertions.assertTrue(coordinates.value)
		Assertions.assertTrue(option<Boolean>("etherwarp-overlay.etherwarp-overlay").value)
		Assertions.assertFalse(option<Boolean>("etherwarp-overlay.etherwarp-overlay").isChosen)
	}

	@Test
	fun testOldChoicesStay() {
		write("config.version", "1000 I'm a teapot")
		write("hud.json", """{"day-count":false,"fps-count":true,"fps-count-hud":{"x":10,"y":20,"scale":2.0}}""")
		write(
			"fixes.json",
			"""{"auto-sprint":true,"auto-sprint-keybinding":{"button":{"keyCode":73},"modifiers":{"modifiers":0}},"hide-mob-effects":false}"""
		)
		write("storage/macros.json", """{"keys":[{"button":{"keyCode":76},"modifiers":{"modifiers":1}}],"scroll":false}""")
		startGame()
		Assertions.assertTrue(autoSprint.isChosen)
		Assertions.assertEquals(SavedKeyBinding.keyWithoutMods(InputConstants.KEY_I), sprintKey.value)
		Assertions.assertEquals(
			HudPosition(10, 20, 2F),
			option<HudMeta>("hud.fps-count-hud").value.position
		)
		Assertions.assertEquals(
			"""{"fps-count":true,"fps-count-hud":{"x":10,"y":20,"scale":2.0}}""",
			read("hud.json")
		)
		Assertions.assertEquals(
			"""{"auto-sprint":true,"auto-sprint-keybinding":{"button":{"key":"key.keyboard.i"},"modifiers":{"modifiers":0}}}""",
			read("fixes.json")
		)
		Assertions.assertEquals(
			"""{"keys":[{"button":{"key":"key.keyboard.l"},"modifiers":{"modifiers":1}}],"scroll":false}""",
			read("storage/macros.json")
		)
	}

	@Test
	fun testABrokenFileGoesBackToTheOneBefore() {
		for (broken in listOf("""{"auto-sprint":true,"hide-off""", """["auto-sprint"]""", "")) {
			removeFiles()
			write("config.version", "1001 x")
			write("fixes.json", broken)
			write("fixes.json.old", """{"auto-sprint":true}""")
			write("hud.json", """{"coordinates":false}""")
			startGame()
			Assertions.assertTrue(autoSprint.value, broken)
			Assertions.assertFalse(coordinates.value, broken)
			Assertions.assertEquals("""{"auto-sprint":true}""", read("fixes.json"))
			val aside = folder.listDirectoryEntries("fixes.json.broken-*").single()
			Assertions.assertEquals(broken, aside.readText())
		}
	}

	@Test
	fun testABrokenOldFileDoesNotStopTheOthers() {
		write("config.version", "1000 x")
		write("fixes.json", """{"auto-sprint":true,""")
		write("hud.json", """{"day-count":true,"fps-count":false}""")
		startGame()
		Assertions.assertFalse(autoSprint.value)
		Assertions.assertEquals("""{"day-count":true}""", read("hud.json"))
	}

	@Test
	fun testAValueWithoutSenseIsForgottenAlone() {
		write("config.version", "1001 x")
		write("fixes.json", """{"auto-sprint":"perhaps","hide-off-hand":true}""")
		startGame()
		Assertions.assertFalse(autoSprint.isChosen)
		Assertions.assertTrue(option<Boolean>("fixes.hide-off-hand").value)
	}

	@Test
	fun testOwnDataIsWrittenOnceThereIsSome() {
		startGame()
		val store = SackUtil.Store
		store.markDirty()
		nextTick()
		Assertions.assertFalse(folder.resolve("profiles").exists())

		val profile = UUID(1, 2)
		write("profiles/$profile/sacks.json", """{"contents":{"ROTTEN_FLESH":12}}""")
		startGame()
		Assertions.assertTrue(profile in store.keys())
		store.data.contents[SkyblockId("BONE")] = 3
		store.markDirty()
		nextTick()
		Assertions.assertEquals("""{"contents":{"BONE":3}}""", read("profiles/${SBData.NULL_UUID}/sacks.json"))
		Assertions.assertEquals("""{"contents":{"ROTTEN_FLESH":12}}""", read("profiles/$profile/sacks.json"))
		store.data.contents.clear()
	}

	@Test
	fun testWhatIsStillInTheMakingIsSavedLater() {
		startGame()
		val future = CompletableFuture<Void?>()
		autoSprint.value = true
		autoSprint.element.markDirty(future)
		nextTick()
		Assertions.assertEquals(listOf<String>(), files())
		future.complete(null)
		FirmamentConfigLoader.saveAll()
		Assertions.assertEquals(listOf("fixes.json"), files())
	}
}
