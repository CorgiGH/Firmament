package moe.nea.firmament.test.repo

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds
import moe.nea.firmament.repo.ItemData.Work
import moe.nea.firmament.repo.RepoDownloader

/** Against a small server on this computer that stands in for the real one. */
class RepoDownloaderTest {
	@TempDir
	lateinit var folder: Path
	private lateinit var server: HttpServer
	private lateinit var downloader: RepoDownloader

	private var version = "first"
	private var archive = zipOf(itemNames("OLD"))
	private var status = 200
	private var isSilent = false
	private var downloads = 0

	private fun itemNames(prefix: String) = List(12) { "${prefix}_$it" }

	private fun zipOf(items: List<String>, vararg more: String) = ByteArrayOutputStream().also { bytes ->
		ZipOutputStream(bytes).use { zip ->
			fun add(name: String, text: String) {
				zip.putNextEntry(ZipEntry("items-first/$name"))
				zip.write(text.toByteArray())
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
		}
	}.toByteArray()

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
		server.createContext("/repos/some/items/commits/main") { it.answer("""{"sha":"$version"}""".toByteArray()) }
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
		assertFails("a file outside of the folder") { archive = zipOf(itemNames("NEW"), "../../../outside.txt") }
		assertFalse(folder.resolveSibling("outside.txt").exists())
		assertFails("silence") {
			archive = zipOf(itemNames("NEW"))
			isSilent = true
		}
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
