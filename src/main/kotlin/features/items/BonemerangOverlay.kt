package moe.nea.firmament.features.items

import me.shedaniel.math.Color
import org.joml.Vector2i
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.util.CommonColors
import net.minecraft.world.phys.AABB
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.EntityRenderTintEvent
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.gui.config.HudSide
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.render.TintedOverlayTexture
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.skyblock.SkyBlockItems
import moe.nea.firmament.util.tr

object BonemerangOverlay {
	val identifier: String
		get() = "bonemerang-overlay"

	@Config
	object TConfig : ManagedConfig(identifier) {
		val bonemerangOverlay by toggle("bonemerang-overlay") { false }

		/** Starts right under the crosshair. */
		val bonemerangOverlayHud by position(
			"bonemerang-overlay-hud", 80, 10, HudSide.MIDDLE, HudSide.MIDDLE,
			sample = { drawText(it, targets(3)) }
		) { Vector2i(0, 15) }
		val highlightHitEntities by toggle("highlight-hit-entities") { false }
	}

	private fun targets(count: Int): Component = tr("firmament.bonemerang-overlay.targets", "Will hit: $count")

	fun getEntities(): MutableSet<LivingEntity> {
		val entities = mutableSetOf<LivingEntity>()
		val camera = MC.camera as? Player ?: return entities
		val player = MC.player ?: return entities
		val world = player.level()

		val cameraPos = camera.eyePosition
		val rayDirection = camera.lookAngle.normalize()
		val endPos = cameraPos.add(rayDirection.scale(15.0))
		val foundEntities = world.getEntities(camera, AABB(cameraPos, endPos).inflate(1.0))

		for (entity in foundEntities) {
			if (entity !is LivingEntity || entity is ArmorStand || entity.isInvisible) continue
			val hitResult = entity.boundingBox.inflate(0.35).clip(cameraPos, endPos).orElse(null)
			if (hitResult != null) entities.add(entity)
		}

		return entities
	}


	val throwableWeapons = listOf(
		SkyBlockItems.BONE_BOOMERANG, SkyBlockItems.STARRED_BONE_BOOMERANG,
		SkyBlockItems.TRIBAL_SPEAR,
	)


	private val tintOverlay by lazy { TintedOverlayTexture().setColor(CommonColors.BLUE) }

	@Subscribe
	fun onEntityRender(event: EntityRenderTintEvent) {
		if (!TConfig.bonemerangOverlay || !TConfig.highlightHitEntities) return
		if (MC.stackInHand.accessor().skyBlockId !in throwableWeapons) return

		val entities = getEntities()
		if (entities.isEmpty()) return
		if (event.entity !in entities) return

		event.renderState.overlayTexture_firmament = tintOverlay
	}


	@Subscribe
	fun onRenderHud(it: HudRenderEvent) {
		if (!TConfig.bonemerangOverlay) return
		if (MC.stackInHand.accessor().skyBlockId !in throwableWeapons) return
		TConfig.bonemerangOverlayHud.drawText(it.context, targets(getEntities().size))
	}
}
