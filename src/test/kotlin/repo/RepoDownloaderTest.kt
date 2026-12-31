package moe.nea.firmament.test.repo

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import org.apache.commons.compress.archivers.zip.UnixStat
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createDirectories
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds
import moe.nea.firmament.repo.ItemData.Work
import moe.nea.firmament.repo.RepoDownloader
import moe.nea.firmament.repo.isSilence

/** Against a small server on this computer that stands in for the real one. */
class RepoDownloaderTest {
	@TempDir
	lateinit var game: Path
	private val folder get() = game.resolve("data")
	private lateinit var server: HttpServer
	private lateinit var downloader: RepoDownloader

	private var version = "first"
	private var archive = zipOf(itemNames("OLD"))
	private var status = 200
	private var apiRefuses = false
	private var isSilent = false
	private var downloads = 0

	private fun itemNames(prefix: String) = List(12) { "${prefix}_$it" }

	private fun zipOf(items: List<String>, vararg more: String, link: String? = null) = ByteArrayOutputStream().also { bytes ->
		ZipArchiveOutputStream(bytes).use { zip ->
			fun add(name: String, text: String, mode: Int = UnixStat.FILE_FLAG or UnixStat.DEFAULT_FILE_PERM) {
				zip.putArchiveEntry(ZipArchiveEntry("items-first/$name").apply { unixMode = mode })
				zip.write(text.toByteArray())
				zip.closeArchiveEntry()
			}
			listOf("bonuses", "parents", "enchants", "essencecosts", "misc", "leveling", "pets", "petnums")
				.forEach { add("constants/$it.json", "{}") }
			add("constants/fairy_souls.json", """{"Max Souls":0}""")
			items.forEach {
				add(
					"items/$it.json",
					"""{"itemid":"minecraft:stone","displayname":"$it","nbttag":"{}","damage":0,"lore":[],"internalname":"$it"}"""
				)
			}
			more.forEach { add(it, "") }
			if (link != null) add(link, "../../mods", UnixStat.LINK_FLAG or UnixStat.DEFAULT_LINK_PERM)
		}
	}.toByteArray()

	private fun HttpExchange.answer(text: String) = answer(text.toByteArray())

	private fun HttpExchange.answer(body: ByteArray) = use {
		if (isSilent) {
			sendResponseHeaders(200, body.size.toLong())
			responseBody.write(body, 0, body.size / 2)
			responseBody.flush()
			Thread.sleep(3_000)
		} else {
			sendResponseHeaders(status, body.size.toLong())
			responseBody.write(body)
		}
	}

	@BeforeEach
	fun start() {
		server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
		server.executor = Executors.newCachedThreadPool()
		server.createContext("/repos/some/items/commits/main") {
			if (apiRefuses) it.use { it.sendResponseHeaders(403, -1) }
			else it.answer("""{"sha":"$version"}""")
		}
		server.createContext("/some/items.git/info/refs") {
			assertEquals("service=git-upload-pack", it.requestURI.query)
			it.answer(
				"001e# service=git-upload-pack\n00000070$version HEAD\u0000symref=HEAD:refs/heads/main agent=git\n" +
					"0041${"0".repeat(40)} refs/heads/main-2\n003d$version refs/heads/main\n0000"
			)
		}
		server.createContext("/some/items/archive/") {
			downloads++
			it.answer(archive)
		}
		server.start()
		downloader = open()
	}

	@AfterEach
	fun stop() = server.stop(0)

	private fun open() = "http://${server.address.address.hostAddress}:${server.address.port}".let {
		RepoDownloader(folder, api = it, site = it, fewestItems = 10, patience = 400.milliseconds)
	}

	private fun update(force: Boolean = false, progress: (Work) -> Unit = {}) =
		runBlocking { downloader.downloadUpdate(force, "some/items", "main", progress) }

	private fun itemsOnDisk() = folder.resolve("repo-extracted/items").listDirectoryEntries()
		.mapTo(sortedSetOf()) { it.fileName.toString().removeSuffix(".json") }

	private fun assertStillOld() {
		assertEquals(itemNames("OLD").toSortedSet(), itemsOnDisk())
		assertTrue(downloader.hasData())
		assertEquals("first", folder.resolve("loaded-repo-sha.txt").readText())
		assertEquals(setOf("repo-extracted", "loaded-repo-sha.txt"), folder.listDirectoryEntries().map { it.fileName.toString() }.toSet())
	}

	@Test
	fun `the first download leaves complete data`() {
		assertFalse(downloader.hasData())
		assertNull(downloader.latestSavedVersionHash)
		val seen = mutableListOf<Work>()
		assertTrue(update(progress = seen::add))
		assertStillOld()
		assertEquals("first", open().latestSavedVersionHash)
		assertTrue(seen.first() is Work.Downloading && seen.last() is Work.Unpacking) { seen.toString() }
		assertEquals(Work.Downloading(archive.size.toLong()), seen.last { it is Work.Downloading })
	}

	@Test
	fun `nothing is downloaded twice`() {
		update()
		assertFalse(update())
		assertEquals(1, downloads)
		assertTrue(update(force = true))
		assertEquals(2, downloads)
	}

	@Test
	fun `an api that has had enough is no reason to go without`() {
		apiRefuses = true
		version = "ac01500ee3e51691b5de136768edfd2aa11437b4"
		assertTrue(update())
		assertEquals(version, downloader.latestSavedVersionHash)
		assertFalse(update())
		assertEquals(1, downloads)
	}

	@Test
	fun `no answer is something else than a no`() {
		status = 403
		assertFalse(assertThrows(IOException::class.java) { update() }.isSilence)
		status = 200
		isSilent = true
		assertTrue(assertThrows(IOException::class.java) { update() }.isSilence)
		server.stop(0)
		assertTrue(assertThrows(IOException::class.java) { update() }.isSilence)
	}

	@Test
	fun `newer data takes the place of the old`() {
		update()
		version = "second"
		archive = zipOf(itemNames("NEW"))
		assertTrue(update())
		assertEquals(itemNames("NEW").toSortedSet(), itemsOnDisk())
		assertEquals("second", downloader.latestSavedVersionHash)
	}

	@Test
	fun `the old data survives everything that can go wrong`() {
		update()
		version = "second"
		fun assertFails(why: String, prepare: () -> Unit) {
			prepare()
			assertThrows(Exception::class.java, { update() }, why)
			assertStillOld()
		}
		assertFails("refused") { status = 403 }
		status = 200
		assertFails("not an archive") { archive = "<html>Sorry</html>".toByteArray() }
		assertFails("half an archive") { archive = zipOf(itemNames("NEW")).let { it.copyOf(it.size / 2) } }
		assertFails("hardly any items") { archive = zipOf(listOf("NEW")) }
		assertFails("silence") {
			archive = zipOf(itemNames("NEW"))
			isSilent = true
		}
	}

	@Test
	fun `nothing is written outside of the folder for the new data`() {
		update()
		version = "second"
		val names = listOf(
			"../../mods/evil.jar",
			"items/../../../mods/evil.jar",
			"../repo-extracted/items/evil.json",
			folder.resolve("evil.jar").toString(),
		)
		for (name in names) {
			archive = zipOf(itemNames("NEW"), name)
			assertThrows(IOException::class.java, { update() }, name)
			assertStillOld()
			assertEquals(listOf(folder), game.listDirectoryEntries(), name)
		}
	}

	@Test
	fun `an archive with a link in it is refused`() {
		update()
		version = "second"
		archive = zipOf(itemNames("NEW"), link = "mods")
		assertThrows(IOException::class.java) { update() }
		assertStillOld()
	}

	@Test
	fun `data that this version cannot read is not taken`() {
		update()
		version = "second"
		archive = zipOf(itemNames("NEW"), "items/BROKEN.json")
		assertThrows(Exception::class.java) { update() }
		assertStillOld()
	}

	@Test
	fun `closing the game in the middle of the exchange loses nothing`() {
		update()
		folder.resolve("repo-extracted").moveTo(folder.resolve("repo-old"))
		folder.resolve("repo-new/items").createDirectories().resolve("HALF.json").writeText("{")
		assertTrue(open().hasData())
		assertEquals(itemNames("OLD").toSortedSet(), itemsOnDisk())
	}

	@Test
	fun `a folder with only some items does not count as data`() {
		Files.createDirectories(folder.resolve("repo-extracted/items")).resolve("ONE.json").writeText("{}")
		assertFalse(downloader.hasData())
	}
}
