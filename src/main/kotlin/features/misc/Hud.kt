package moe.nea.firmament.features.misc

import org.joml.Vector2i
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket
import net.minecraft.util.Util
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.gui.config.HudSide
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

object Hud {
	val identifier: String
		get() = "hud"

	@Config
	object TConfig : ManagedConfig(identifier) {
		val coordinates by toggle("coordinates") { true }
		val coordinatesHud by line("coordinates-hud", 2) { coordinates(BlockPos(160, 162, 20)) }
		val fpsCount by toggle("fps-count") { false }
		val fpsCountHud by line("fps-count-hud", 14) { fps(144) }
		val pingCount by toggle("ping-count") { false }
		val pingCountHud by line("ping-count-hud", 26) { ping(95) }
		val dayCount by toggle("day-count") { false }
		val dayCountHud by line("day-count-hud", 38) { day(12) }

		/** The lines start as one block in the lower right corner, since the other mods fill the upper left one. */
		private fun line(propertyName: String, bottom: Int, example: () -> Component) =
			position(propertyName, 80, 10, HudSide.END, HudSide.END, sample = { drawText(it, example()) }) {
				Vector2i(4, bottom)
			}
	}

	private fun coordinates(pos: BlockPos): Component = Component.literal("${pos.x} ${pos.y} ${pos.z}")
	private fun fps(fps: Int): Component = tr("firmament.hud.fps", "FPS: $fps")
	private fun ping(milliseconds: Long): Component = tr("firmament.hud.ping", "Ping: $milliseconds ms")
	private fun day(day: Long): Component = tr("firmament.hud.day", "Day $day")

	/** Measured like in the game's own chart (F3 + 3). What a server writes into its player list is not always true. */
	@Subscribe
	fun measurePing(event: TickEvent) {
		if (TConfig.pingCount && event.tickCount % 40 == 0)
			MC.networkHandler?.send(ServerboundPingRequestPacket(Util.getMillis()))
	}

	@Subscribe
	fun onRenderHud(it: HudRenderEvent) {
		val player = MC.player ?: return
		if (MC.inGameHud.debugOverlay.showDebugScreen()) return // F3 has all of this
		if (TConfig.coordinates)
			TConfig.coordinatesHud.drawText(it.context, coordinates(player.blockPosition()))
		if (TConfig.fpsCount)
			TConfig.fpsCountHud.drawText(it.context, fps(MC.instance.fps))
		val pings = MC.inGameHud.debugOverlay.pingLogger
		if (TConfig.pingCount && pings.size() > 0)
			TConfig.pingCountHud.drawText(it.context, ping(pings.get(pings.size() - 1)))
		if (TConfig.dayCount)
			TConfig.dayCountHud.drawText(it.context, day(player.level().gameTime / 24000))
	}
}
