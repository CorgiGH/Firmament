package moe.nea.firmament.features.inventory.buttons

import com.mojang.blaze3d.platform.InputConstants
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HandledScreenClickEvent
import moe.nea.firmament.events.HandledScreenForegroundEvent
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.events.HandledScreenPushREIEvent
import moe.nea.firmament.features.inventory.storageoverlay.StorageOverlayCustom
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.gui.window.Window
import moe.nea.firmament.impl.v1.FirmamentAPIImpl
import moe.nea.firmament.keybindings.GenericInputAction
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.ScreenUtil
import moe.nea.firmament.util.accessors.getProperRectangle
import moe.nea.firmament.util.customgui.customGui
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.tr

object InventoryButtons {

	@Config
	object TConfig : ManagedConfig("inventory-buttons-config") {
		val _openEditor by button("open-editor") {
			openEditor()
		}
		val onlyInv by toggle("only-inv") { false }
	}

	@Config
	object DConfig : DataHolder<Data>(serializer(), "inventory-buttons", ::defaultData)

	@Serializable
	data class Data(
		var buttons: MutableList<InventoryButton> = mutableListOf()
	)

	/** Skyblocker already has its tabs around every menu, without it the basics show what buttons are for. */
	private fun defaultData() = Data(
		if (OtherMods.installed("skyblocker")) mutableListOf() else InventoryButtonTemplates.basics().toMutableList()
	)

	fun getValidButtons(screen: AbstractContainerScreen<*>): Sequence<InventoryButton> {
		if (TConfig.onlyInv && screen !is InventoryScreen) return emptySequence()
		// The storage window fills the space the buttons are placed around.
		if (screen.customGui is StorageOverlayCustom) return emptySequence()
		if (FirmamentAPIImpl.extensions.any { it.shouldHideInventoryButtons(screen) }) {
			return emptySequence()
		}
		return DConfig.data.buttons.asSequence().filter(InventoryButton::isValid)
	}


	@Subscribe
	fun onRectangles(it: HandledScreenPushREIEvent) {
		val bounds = it.screen.getProperRectangle()
		for (button in getValidButtons(it.screen)) {
			val buttonBounds = button.getBounds(bounds)
			it.block(buttonBounds)
		}
	}

	private var swallowRelease = false

	@Subscribe
	fun onPress(event: HandledScreenKeyPressedEvent) {
		val screen = event.screen as? AbstractContainerScreen<*> ?: return
		val left = event.isLeftClick()
		if (!left && event.input != GenericInputAction.mouse(InputConstants.MOUSE_BUTTON_RIGHT)) return
		swallowRelease = false
		val mouseX = MC.instance.mouseHandler.getScaledXPos(MC.window)
		val mouseY = MC.instance.mouseHandler.getScaledYPos(MC.window)
		val bounds = screen.getProperRectangle()
		val button = getValidButtons(screen).find { it.getBounds(bounds).contains(mouseX, mouseY) } ?: return
		// Neither press nor release reach the game, which would drop the carried item outside the menu.
		event.cancel()
		swallowRelease = true
		when {
			!screen.menu.carried.isEmpty ->
				Note.show(tr("firmament.inventory-buttons.carrying", "Put the item down first").string, bad = true)

			left -> MC.sendCommand(button.command!!.removePrefix("/") /* non null invariant covered by getValidButtons */)
			else -> {
				MC.player?.closeContainer()
				openEditor()
			}
		}
	}

	@Subscribe
	fun onRelease(event: HandledScreenClickEvent) {
		if (!swallowRelease) return
		swallowRelease = false
		event.cancel()
	}

	@Subscribe
	fun onRenderForeground(it: HandledScreenForegroundEvent) {
		val bounds = it.screen.getProperRectangle()
		for (button in getValidButtons(it.screen)) {
			val buttonBounds = button.getBounds(bounds)
			it.context.pose().pushMatrix()
			it.context.pose().translate(buttonBounds.minX.toFloat(), buttonBounds.minY.toFloat())
			button.render(it.context)
			it.context.pose().popMatrix()

			if (buttonBounds.contains(it.mouseX, it.mouseY)) {
				val name = InventoryButtonTemplates.choiceFor(button.command)?.name ?: "/${button.command}"
				it.context.setComponentTooltipForNextFrame(MC.font, listOf(Component.literal(name)), it.mouseX, it.mouseY)
			}
		}
	}

	fun openEditor() {
		// In the main menu the game cannot draw items yet and would close
		if (MC.world == null)
			return Window.say(tr("firmament.inventory-buttons.join-first", "Join SkyBlock first, then this works.").string)
		ScreenUtil.setScreenLater(InventoryButtonEditor(MC.screen.takeIf { it !is AbstractContainerScreen<*> }))
	}
}
