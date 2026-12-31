package moe.nea.firmament.test.features.chat

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import moe.nea.firmament.features.chat.ChatLinks

class ChatLinksTest {
	private fun links(text: String) = ChatLinks.findLinks(text).map { text.substring(it) }

	@Test
	fun linksEndBeforeTheRestOfTheSentence() {
		assertEquals(listOf("https://sky.coflnet.com/item/X"), links("look https://sky.coflnet.com/item/X and buy"))
		assertEquals(listOf("https://a.com/b", "https://c.de"), links("(https://a.com/b) or https://c.de."))
		assertEquals(listOf("https://en.wikipedia.org/wiki/A_(b)"), links("https://en.wikipedia.org/wiki/A_(b)!"))
		assertEquals(emptyList<String>(), links("no link: https:// here"))
	}

	@Test
	fun discordPicturesCount() {
		assertTrue(ChatLinks.isImageUrl("https://cdn.discordapp.com/attachments/1/2/shot.png?ex=66&is=77"))
		assertTrue(ChatLinks.isImageUrl("https://i.imgur.com/a.JPG"))
		assertFalse(ChatLinks.isImageUrl("https://i.imgur.com/a?name=b.png"))
	}

	@Test
	fun onlyTrustedWebsites() {
		val allowed = "i.imgur.com, cdn.discordapp.com"
		assertTrue(ChatLinks.isHostAllowed("https://cdn.discordapp.com/a.png", allowed))
		assertFalse(ChatLinks.isHostAllowed("https://i.imgur.com@evil.example/a.png", allowed))
		assertFalse(ChatLinks.isHostAllowed("http://i.imgur.com/a.png", allowed))
	}

	@Test
	fun jpgBecomesPng() {
		val jpg = ByteArrayOutputStream().also {
			ImageIO.write(BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), "jpg", it)
		}.toByteArray()
		val png = ImageIO.read(ChatLinks.toPng(jpg).inputStream())
		assertEquals(3, png.width)
		assertEquals("PNG", ChatLinks.toPng(jpg).copyOfRange(1, 4).decodeToString())
	}

	/** The size stands in the first bytes, and nobody checks that the rest of the file is there. */
	@Test
	fun hugePicturesAreRefusedBeforeTheyFillTheMemory() {
		fun picture(format: String) = ByteArrayOutputStream().also {
			ImageIO.write(BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), format, it)
		}.toByteArray()

		fun ByteArray.claim(at: Int, size: Int) = also {
			it[at] = (size shr 8).toByte()
			it[at + 1] = size.toByte()
		}

		val png = picture("png").claim(18, 30_000).claim(22, 30_000)
		assertEquals("The picture is too big", assertThrows<IllegalStateException> { ChatLinks.toPng(png) }.message)
		val jpg = picture("jpg")
		val header = jpg.indices.first { jpg[it] == 0xFF.toByte() && jpg[it + 1] == 0xC0.toByte() }
		jpg.claim(header + 5, 30_000).claim(header + 7, 30_000)
		assertEquals("The picture is too big", assertThrows<IllegalStateException> { ChatLinks.toPng(jpg) }.message)
		assertThrows<IllegalStateException> { ChatLinks.toPng("no picture".toByteArray()) }
	}
}
