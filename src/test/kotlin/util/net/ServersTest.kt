package moe.nea.firmament.test.util.net

import java.io.File
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test

class ServersTest {
	/** The About page promises the player that this list is complete. Whoever adds a server adds it there too. */
	private val servers = setOf(
		"api.github.com", "github.com",
		"api.hypixel.net",
		"api.eliteskyblock.com",
	)

	/** Skins that Minecraft loads itself, pages that open in the browser after a click, names of file formats, debug text. */
	private val otherAddresses = setOf(
		"textures.minecraft.net",
		"modrinth.com",
		"www.w3.org", "notenoughupdates.org", "firmament.nea.moe",
		"time.is",
	)

	private val project = generateSequence(File("").absoluteFile) { it.parentFile }.first { it.resolve("translations").isDirectory }
	private val code = listOf("main", "compat", "texturePacks").flatMap { project.resolve("src/$it").walk() }
		.filter { it.extension == "kt" || it.extension == "java" }

	@Test
	fun testCodeNamesNoOtherServer() {
		val inQuotes = Regex("\"[^\"\n]*?https?://([^/\"$?]+)")
		val others = code.flatMap { file -> inQuotes.findAll(file.readText()).map { it.groupValues[1] to file.name } }
			.filter { (server) -> server !in servers && server !in otherAddresses }
		Assertions.assertEquals(listOf<Pair<String, String>>(), others)
	}

	@Test
	fun testRequestsGoThroughOnePlace() {
		val connecting = Regex("java\\.net\\.(http|Socket|HttpURLConnection)|openConnection\\(|\\.openStream\\(")
		val files = code.filter { connecting.containsMatchIn(it.readText()) }.map { it.name }.toSet()
		Assertions.assertEquals(setOf("HttpUtil.kt", "RepoDownloadManager.kt"), files)
	}

	@Test
	fun testNothingTouchesTheLogin() {
		val login = Regex("accessToken|getAccessToken|\\.sessionId|joinServer|launcher_accounts|SessionService")
		val files = code.filter { login.containsMatchIn(it.readText()) }.map { it.name }.toSet()
		// These two only make the game accept the pictures on heads that SkyBlock sends
		Assertions.assertEquals(setOf("PropertySignatureIgnorePatchForSession.java", "TextureUnpackBase64PadPatch.java"), files)
	}
}
