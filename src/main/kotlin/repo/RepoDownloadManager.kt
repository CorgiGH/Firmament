package moe.nea.firmament.repo

import io.github.moulberry.repo.NEURepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import org.apache.commons.compress.archivers.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlin.io.path.createParentDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isDirectory
import kotlin.io.path.moveTo
import kotlin.io.path.outputStream
import kotlin.io.path.readText
import kotlin.io.path.useDirectoryEntries
import kotlin.io.path.writeText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import moe.nea.firmament.Firmament
import moe.nea.firmament.Firmament.logger
import moe.nea.firmament.util.net.HttpUtil

object RepoDownloadManager : RepoDownloader(Firmament.DATA_DIR)

/** Whether nobody answered at all, as it is without internet. */
val Exception.isSilence: Boolean get() = this is ConnectException || this is HttpTimeoutException

/** Keeps the item data in [folder] and exchanges it for newer data once that is complete. */
open class RepoDownloader(
	private val folder: Path,
	private val api: String = "https://api.github.com",
	private val site: String = "https://github.com",
	/** With fewer items than this something is wrong with the data. */
	private val fewestItems: Int = 5_000,
	/** For how long a connection may be silent. */
	private val patience: Duration = 30.seconds,
) {
	val repoSavedLocation: Path = folder.resolve("repo-extracted")
	private val versionFile = folder.resolve("loaded-repo-sha.txt")
	private val incoming = folder.resolve("repo-new")
	private val outgoing = folder.resolve("repo-old")

	/** The version of the data on the disk. */
	var latestSavedVersionHash: String? = runCatching { versionFile.readText().trim() }.getOrNull()
		private set

	/** The day on which the data on the disk was fetched. */
	fun fetchedOn(): LocalDate? = runCatching {
		LocalDate.ofInstant(versionFile.getLastModifiedTime().toInstant(), ZoneId.systemDefault())
	}.getOrNull()

	/** Whether the data on the disk can be used. */
	fun hasData(): Boolean {
		// The game was closed while the old data made room for the new one.
		if (!repoSavedLocation.exists() && outgoing.exists()) outgoing.moveTo(repoSavedLocation)
		return isComplete(repoSavedLocation)
	}

	private fun isComplete(data: Path): Boolean {
		val items = data.resolve("items")
		return items.isDirectory() && items.useDirectoryEntries { it.count() } >= fewestItems
	}

	@Serializable
	private class Commit(val sha: String)

	/** The api refuses after sixty questions an hour from one address. What git asks for has no such limit, but is longer. */
	private suspend fun newestVersion(repo: String, branch: String): String {
		val answer = ByteArrayOutputStream()
		try {
			fetch("$api/repos/$repo/commits/$branch", answer)
			return Firmament.json.decodeFromString<Commit>(answer.toString(Charsets.UTF_8)).sha
		} catch (e: IOException) {
			logger.info("Asking for the newest item data in another way, because of $e")
		}
		answer.reset()
		fetch("$site/$repo.git/info/refs?service=git-upload-pack", answer)
		return Regex("([0-9a-f]{40}) refs/heads/${Regex.escape(branch)}[\u0000\n]")
			.find(answer.toString(Charsets.UTF_8))?.groupValues?.get(1)
			?: throw IOException("$repo has no branch $branch")
	}

	/**
	 * Exchanges the data on the disk if there is something newer, or in any case with [force]. When anything goes wrong
	 * this is an exception, and the old data stays.
	 * @return whether there is other data on the disk now
	 */
	suspend fun downloadUpdate(
		force: Boolean, repo: String, branch: String, progress: (ItemData.Work) -> Unit = {},
	): Boolean = withContext(Dispatchers.IO) {
		val newest = newestVersion(repo, branch)
		if (newest == latestSavedVersionHash && !force) return@withContext false
		logger.info("Exchanging item data $latestSavedVersionHash for $newest")
		val zip = Files.createTempFile("firmament-items", ".zip")
		try {
			progress(ItemData.Work.Downloading(0))
			zip.outputStream().use { file ->
				fetch("$site/$repo/archive/$newest.zip", file) { progress(ItemData.Work.Downloading(it)) }
			}
			unpack(zip) { progress(ItemData.Work.Unpacking(it)) }
			if (!isComplete(incoming)) throw IOException("The new item data is not complete")
			// Reading it once shows whether this version of the mod understands it.
			NEURepository.of(incoming).reload()
			exchange()
		} finally {
			zip.deleteIfExists()
			incoming.toFile().deleteRecursively()
		}
		latestSavedVersionHash = newest
		versionFile.writeText(newest)
		true
	}

	/** Anything but a plain yes is an exception, and so is a connection that goes silent. */
	private suspend fun fetch(url: String, target: OutputStream, progress: (Long) -> Unit = {}) {
		val request = HttpUtil.request(url)
		request.request.timeout(patience.toJavaDuration())
		val response = request.execute(HttpResponse.BodyHandlers.ofInputStream()).await()
		response.body().use { body ->
			if (response.statusCode() != 200) throw IOException("$url answered with ${response.statusCode()}")
			val buffer = ByteArray(1 shl 16)
			var total = 0L
			while (true) {
				val count = withTimeoutOrNull(patience) { runInterruptible { readFrom(body, buffer) } }
					?: throw HttpTimeoutException("$url went silent after $total bytes")
				if (count < 0) break
				target.write(buffer, 0, count)
				total += count
				progress(total)
			}
		}
	}

	/** An answer from the internet does not say that it was interrupted, but calls it an error of its own. */
	private fun readFrom(body: InputStream, buffer: ByteArray): Int = try {
		body.read(buffer)
	} catch (e: IOException) {
		throw e.cause as? InterruptedException ?: e
	}

	private fun unpack(zip: Path, progress: (Int) -> Unit) {
		incoming.toFile().deleteRecursively()
		val root = incoming.toAbsolutePath().normalize()
		ZipFile.builder().setPath(zip).get().use { archive ->
			val files = archive.entries.toList().filter { !it.isDirectory }
			for ((index, file) in files.withIndex()) {
				if (file.isUnixSymlink) throw IOException("${file.name} is a link and not a file")
				// Everything lies in one folder that is named after the version. What counts is where a file ends up.
				val target = root.resolve(file.name.substringAfter('/')).normalize()
				if (!target.startsWith(root)) throw IOException("${file.name} does not belong to the item data")
				target.createParentDirectories()
				archive.getInputStream(file).use { Files.copy(it, target) }
				progress(100 * index / files.size)
			}
		}
	}

	private fun exchange() {
		outgoing.toFile().deleteRecursively()
		if (repoSavedLocation.exists()) repoSavedLocation.moveTo(outgoing)
		try {
			incoming.moveTo(repoSavedLocation)
		} catch (e: IOException) {
			if (outgoing.exists()) outgoing.moveTo(repoSavedLocation)
			throw e
		}
		outgoing.toFile().deleteRecursively()
	}
}
