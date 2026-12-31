package moe.nea.firmament.test.features.chat

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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
}
