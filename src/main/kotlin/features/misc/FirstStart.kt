package moe.nea.firmament.features.misc

import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ClientStartedEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.keybindings.KeyUses
import moe.nea.firmament.keybindings.OwnKey
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.keybindings.WindowKey
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.tr

/** Says once how to open the window, and takes no key away from the game or another mod. */
object FirstStart {
	private const val GREETINGS = 3
	private const val TICKS_BEFORE_GREETING = 60

	@Serializable
	data class Data(
		var areKeysChecked: Boolean = false,
		var isWindowKnown: Boolean = false,
		var greetings: Int = 0,
	) {
		/** Whether to say it at this start, which then counts as said. */
		internal fun greets(): Boolean {
			if (isWindowKnown || greetings >= GREETINGS) return false
			greetings++
			return true
		}
	}

	@Config
	object DConfig : DataHolder<Data>(serializer(), "first-start", ::Data)

	private var ticksOnSkyBlock = 0

	/** Only now all other mods have added their keys. */
	@Subscribe
	fun onStarted(event: ClientStartedEvent) {
		if (DConfig.data.areKeysChecked) return
		OwnKey.all().filter { it.value == it.start && isTaken(it) }.forEach { it.value = SavedKeyBinding.unbound() }
		DConfig.data.areKeysChecked = true
		DConfig.markDirty()
	}

	/** Shift+U is still free when something else uses U. */
	private fun isTaken(key: OwnKey) = key.start.modifiers.isEmpty() && KeyUses.others(key).isNotEmpty()

	@Subscribe
	fun onTick(event: TickEvent) {
		if (!SBData.isOnSkyblock || MC.player == null) return
		if (++ticksOnSkyBlock != TICKS_BEFORE_GREETING) return
		if (!DConfig.data.greets()) return
		DConfig.markDirty()
		MC.sendChat(greeting())
	}

	private fun greeting(): Component {
		val name = Component.literal("[${Firmament.NAME}]").withStyle(ChatFormatting.GOLD)
		val key = Component.literal(WindowKey.key.toString()).withStyle(ChatFormatting.YELLOW)
		val click = tr("firmament.start.click", "click here").withStyle(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
		val text =
			if (WindowKey.key.isBound) tr("firmament.start.ready", "Ready. Press $key or $click.")
			else tr("firmament.start.ready-no-key", "Ready. To open the window $click.")
		return Component.empty().append(name).append(" ")
			.append(text.withStyle { it.withClickEvent(ClickEvent.RunCommand("/firm")) })
	}

	fun windowOpened() {
		if (DConfig.data.isWindowKnown) return
		DConfig.data.isWindowKnown = true
		DConfig.markDirty()
	}
}
