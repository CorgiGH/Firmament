package moe.nea.firmament.features.fixes

import org.joml.Vector2i
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable
import net.minecraft.client.Minecraft
import net.minecraft.client.KeyMapping
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.WorldKeyboardEvent
import moe.nea.firmament.gui.config.HudSide
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

object Fixes {
	val identifier: String
		get() = "fixes"

	@Config
	object TConfig : ManagedConfig(identifier) { // TODO: split this config
		var autoSprint by toggle("auto-sprint") { false }
		val autoSprintKeyBinding by keyBindingWithDefaultUnbound("auto-sprint-keybinding")
		val autoSprintUnderWater by toggle("auto-sprint-underwater") { true }
		val autoSprintHudToggle by toggle("auto-sprint-hud-toggle") { true }
		val autoSprintHud by position(
			"auto-sprint-hud", 80, 10, HudSide.END, HudSide.END,
			enabled = { autoSprintHudToggle && autoSprintKeyBinding.isBound },
			sample = { drawText(it, sprintState(isOn = true)) }
		) { Vector2i(4, 50) }
		val peekChat by keyBindingWithDefaultUnbound("peek-chat")
		val peekChatScroll by toggle("peek-chat-scroll") { false }
		val hidePotionEffects by toggle("hide-mob-effects") { false }
		val hidePotionEffectsHud by toggle("hide-potion-effects-hud") { false }
		val noHurtCam by toggle("disable-hurt-cam") { false }
		val hideSlotHighlights by toggle("hide-slot-highlights") { false }
		val hideRecipeBook by toggle("hide-recipe-book") { false }
		val hideOffHand by toggle("hide-off-hand") { false }
	}

	fun handleIsPressed(
        keyBinding: KeyMapping,
        cir: CallbackInfoReturnable<Boolean>
	) {
		if (keyBinding !== Minecraft.getInstance().options.keySprint) return
		if (!TConfig.autoSprint) return
		// Having the sprint key pressed while in a GUI is normally harmless,
		// as "sprinting" while not actually moving is completely invisible to
		// the server. But there's a weird bug where it just causes the tooltips
		// of animated dyed armor pieces to completely disappear. Likely
		// something to do with the item being constantly updated.
		if (MC.screen != null) return
		val player = MC.player ?: return
		if (player.isSprinting) return
		if (!TConfig.autoSprintUnderWater && player.isInWater) return
		cir.returnValue = true
	}

	private fun sprintState(isOn: Boolean): Component = when {
		!isOn -> tr("firmament.fixes.auto-sprint.off", "Sprint: off")
		!TConfig.autoSprintUnderWater && MC.player?.isInWater == true ->
			tr("firmament.fixes.auto-sprint.under-water", "Sprint: not in water")
		else -> tr("firmament.fixes.auto-sprint.on", "Sprint: on")
	}

	@Subscribe
	fun onRenderHud(it: HudRenderEvent) {
		if (!TConfig.autoSprintKeyBinding.isBound || !TConfig.autoSprintHudToggle) return
		TConfig.autoSprintHud.drawText(it.context, sprintState(TConfig.autoSprint))
	}

	@Subscribe
	fun onWorldKeyboard(it: WorldKeyboardEvent) {
		if (it.matches(TConfig.autoSprintKeyBinding)) {
			TConfig.autoSprint = !TConfig.autoSprint
		}
	}

	fun shouldPeekChat(): Boolean {
		return TConfig.peekChat.isPressed(atLeast = true)
	}

	fun shouldScrollPeekedChat(): Boolean {
		return TConfig.peekChatScroll
	}
}
