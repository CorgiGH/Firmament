package moe.nea.firmament.features.chat

import com.mojang.blaze3d.platform.NativeImage
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.future.await
import kotlin.math.min
import kotlin.math.roundToInt
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.ActiveTextCollector.ClickableStyleFinder
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.ChatComponent
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.Style
import net.minecraft.resources.Identifier
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ModifyChatEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.net.HttpUtil
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.transformEachRecursively


object ChatLinks {
	val identifier: String
		get() = "chat-links"

	@Config
	object TConfig : ManagedConfig(identifier, Category.CHAT) {
		val enableLinks by toggle("links-enabled") { true }
		val imageEnabled by toggle("image-enabled") { OtherMods.free("chat-links.image-enabled") }
		val allowedHosts by string("allowed-hosts") { "cdn.discordapp.com,media.discordapp.com,media.discordapp.net,i.imgur.com" }
	}

	private val urlRegex = "https?://[^\\s§]+".toRegex()
	private val imageExtensions = setOf("jpg", "jpeg", "png", "gif")
	private const val MAX_BYTES = 16 * 1024 * 1024
	private const val MAX_PIXELS = 4096L * 4096

	/** Where the links in [text] are, without the full stop or bracket that ends a sentence around them. */
	fun findLinks(text: String): List<IntRange> = urlRegex.findAll(text).mapNotNull { match ->
		var url = match.value
		while (url.isNotEmpty() && (url.last() in ".,!?:;'\"" || url.last() == ')' && url.count { it == '(' } < url.count { it == ')' }))
			url = url.dropLast(1)
		if (url.substringAfter("://").isEmpty()) null
		else match.range.first until match.range.first + url.length
	}.toList()

	/** Discord puts "?ex=..." behind the file name. */
	fun isImageUrl(url: String): Boolean =
		url.substringBefore('?').substringBefore('#').substringAfterLast('.').lowercase() in imageExtensions

	fun isHostAllowed(url: String, allowed: String): Boolean {
		if (!url.startsWith("https://")) return false
		val host = runCatching { URI(url).host }.getOrNull() ?: return false
		return allowed.split(",").any { it.trim().equals(host, ignoreCase = true) }
	}

	private fun hasPicture(url: String) =
		TConfig.imageEnabled && isImageUrl(url) && isHostAllowed(url, TConfig.allowedHosts)

	/** A file of a few bytes can say that it is a picture too big for the memory of any computer. */
	private fun checkSize(bytes: ByteArray) = ImageIO.createImageInputStream(bytes.inputStream()).use { stream ->
		val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: error("Not a picture")
		reader.input = stream
		val pixels = reader.getWidth(0).toLong() * reader.getHeight(0)
		reader.dispose()
		check(pixels <= MAX_PIXELS) { "The picture is too big" }
	}

	/** The game only reads PNG, pictures on the internet are often something else. */
	fun toPng(bytes: ByteArray): ByteArray {
		checkSize(bytes)
		if (bytes.size > 4 && bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte()) return bytes
		val picture = ImageIO.read(bytes.inputStream()) ?: error("Not a picture")
		return ByteArrayOutputStream().also { ImageIO.write(picture, "png", it) }.toByteArray()
	}

	private data class Image(val texture: Identifier, val width: Int, val height: Int)

	private val nextTexId = AtomicInteger(0)
	private val imageCache = HashMap<String, Deferred<Image?>>()

	private fun load(url: String) = Firmament.coroutineScope.async {
		try {
			val bytes = HttpUtil.request(url).forInputStream().await().use { it.readNBytes(MAX_BYTES) }
			val image = NativeImage.read(toPng(bytes))
			val texId = Firmament.identifier("dynamic_image_preview${nextTexId.getAndIncrement()}")
			MC.instance.submit { MC.textureManager.register(texId, DynamicTexture({ texId.path }, image)) }.await()
			Image(texId, image.width, image.height)
		} catch (exc: Throwable) {
			// Whatever is not caught here comes up again while the chat is drawn
			Firmament.logger.warn("Could not load the picture $url", exc)
			null
		}
	}

	fun ChatComponent.findComponentAtMousePos(x: Int, y: Int): Style? {
		val clickableStyleFinder = ClickableStyleFinder(MC.font, x, y)
			.includeInsertions(false)
		captureClickableText(clickableStyleFinder, MC.window.guiScaledHeight, MC.inGameHud.guiTicks, ChatComponent.DisplayMode.FOREGROUND)
		return clickableStyleFinder.result()
	}

	/** The pictures are only fetched once the mouse is on their link. */
	@Subscribe
	@OptIn(ExperimentalCoroutinesApi::class)
	fun onRender(event: ScreenRenderPostEvent) {
		if (!TConfig.imageEnabled || event.screen !is ChatScreen) return
		val style = MC.inGameHud.chat.findComponentAtMousePos(event.mouseX, event.mouseY) ?: return
		val url = (style.clickEvent as? ClickEvent.OpenUrl)?.uri?.toString() ?: return
		if (!hasPicture(url)) return
		val future = imageCache.getOrPut(url) { load(url) }
		val image = if (future.isCompleted) future.getCompleted() else null
		val graphics = event.drawContext
		graphics.nextStratum()
		if (image == null) {
			val text = if (future.isCompleted) tr("firmament.chat.picture.failed", "Could not load the picture.")
			else tr("firmament.chat.picture.loading", "Loading the picture...")
			box(graphics, event, MC.font.width(text), 9) { x, y -> graphics.text(MC.font, text, x, y, Theme.TEXT, false) }
			return
		}
		val scale = minOf(
			1F,
			min(320, event.screen.width - 8) / image.width.toFloat(),
			min(180, event.screen.height - 8) / image.height.toFloat(),
		)
		val width = (image.width * scale).roundToInt()
		val height = (image.height * scale).roundToInt()
		box(graphics, event, width, height) { x, y ->
			graphics.blit(RenderPipelines.GUI_TEXTURED, image.texture, x, y, 0F, 0F, width, height, width, height)
		}
	}

	/** A framed box of this size right of the mouse, or left of it, and never off the screen. */
	private fun box(
		graphics: GuiGraphicsExtractor, event: ScreenRenderPostEvent,
		width: Int, height: Int, content: (x: Int, y: Int) -> Unit,
	) {
		var x = event.mouseX + 12
		if (x + width + 4 > event.screen.width) x = (event.mouseX - 12 - width).coerceAtLeast(4)
		val y = (event.mouseY - height / 2).coerceIn(4, (event.screen.height - height - 4).coerceAtLeast(4))
		graphics.fill(x - 3, y - 3, x + width + 3, y + height + 3, Theme.PANEL)
		graphics.outline(x - 3, y - 3, width + 6, height + 6, Theme.LINE)
		content(x, y)
	}

	@Subscribe
	fun onModifyChat(event: ModifyChatEvent) {
		if (!TConfig.enableLinks) return
		event.replaceWith = event.replaceWith.transformEachRecursively { child ->
			val text = child.string
			if ("://" !in text || child.style.clickEvent != null) return@transformEachRecursively child
			val result = Component.empty().setStyle(child.style)
			var index = 0
			for (range in findLinks(text)) {
				val url = text.substring(range)
				val uri = runCatching { URI(url) }.getOrNull() ?: continue
				var style = Style.EMPTY.withUnderlined(true).withColor(ChatFormatting.AQUA)
					.withClickEvent(ClickEvent.OpenUrl(uri))
				// The picture stands where the text about the link would be
				if (!hasPicture(url)) style = style.withHoverEvent(HoverEvent.ShowText(Component.literal(url)))
				result.append(text.substring(index, range.first))
				result.append(Component.literal(url).setStyle(style))
				index = range.last + 1
			}
			result.append(text.substring(index))
			result
		}
	}
}
