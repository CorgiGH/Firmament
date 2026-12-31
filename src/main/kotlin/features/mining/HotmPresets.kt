package moe.nea.firmament.features.mining

import me.shedaniel.math.Rectangle
import kotlinx.serialization.Serializable
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.ChestInventoryUpdateEvent
import moe.nea.firmament.events.ClientInitEvent
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.HandledScreenPushREIEvent
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.gui.window.Lines
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.util.ClipboardUtils
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.TemplateUtil
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.accessors.castAccessor
import moe.nea.firmament.util.mc.SlotUtils.clickRightMouseButton
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString
import moe.nea.firmament.util.useMatch

/** Copies a Heart of the Mountain tree and lights up the one a friend copied. Two buttons left of the menu. */
object HotmPresets {
	val SHARE_PREFIX = "FIRMHOTM/"

	@Serializable
	data class HotmPreset(
		val perks: List<PerkPreset>,
	)

	@Serializable
	data class PerkPreset(val perkName: String)

	val hotmInventoryName = "Heart of the Mountain"
	val tierRegex = "Tier (?<tier>[0-9]+)".toPattern()
	private val allTiers = (1..10).toSet()

	var highlightedPerks: Set<String> = emptySet()

	/** A tree being read. The menu only shows part of it at once. */
	private class Reading {
		val started = TimeMark.now()
		var changed = TimeMark.now()
		val tiers = mutableSetOf<Int>()
		val perks = mutableSetOf<String>()
		val complete get() = tiers.containsAll(allTiers)

		fun read(screen: AbstractContainerScreen<*>) {
			changed = TimeMark.now()
			for (slot in screen.menu.slots) {
				if (slot.container is Inventory) continue
				val stack = slot.item
				val name = stack.accessor().displayNameAccordingToNbt.unformattedString
				tierRegex.useMatch(name) {
					tiers.add(group("tier").toInt())
				}
				if (stack.item == Items.DIAMOND
					|| stack.item == Items.EMERALD
					|| stack.item == Blocks.EMERALD_BLOCK.asItem()
				) {
					perks.add(name)
				}
			}
		}
	}

	private var reading: Reading? = null

	/** Set while the answer to the scroll click is on its way. */
	private var waiting: TimeMark? = null

	/** What stands under the two buttons. */
	private var status: Component? = null

	/** When /firm exporthotm was typed: the next tree that opens is copied right away. */
	private var copyOnOpen = TimeMark.farPast()

	private val openTree: AbstractContainerScreen<*>?
		get() = (MC.screen as? AbstractContainerScreen<*>)?.takeIf { it.title.unformattedString == hotmInventoryName }

	@Subscribe
	fun onInit(event: ClientInitEvent) {
		ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
			if (screen is AbstractContainerScreen<*> && screen.title.unformattedString == hotmInventoryName)
				addButtons(screen)
		}
	}

	/**
	 * Beside the upper edge of the menu. In a small window that is the corner where the item list has a notice,
	 * which takes every click even while it is hidden, so there the buttons stand below it.
	 */
	fun buttonsTop(menuTop: Int): Int = if (menuTop > 66) menuTop else 86

	/** Above the menu and right beside it stand the player's own buttons, and above it the tabs of Skyblocker. */
	private fun buttonPlace(screen: AbstractContainerScreen<*>): Rectangle {
		val handled = screen.castAccessor()
		return Rectangle((handled.x_Firmament - 122).coerceAtLeast(2), buttonsTop(handled.y_Firmament), 100, 38)
	}

	private fun addButtons(screen: AbstractContainerScreen<*>) {
		val place = buttonPlace(screen)
		val copy = Button.builder(tr("firmament.hotm.copy", "Copy my tree")) { copyTree() }
			.bounds(place.x, place.y, place.width, 18).build()
		val friend = Button.builder(friendLabel()) { button ->
			toggleFriend()
			button.message = friendLabel()
		}.bounds(place.x, place.y + 20, place.width, 18).build()
		Screens.getWidgets(screen).add(copy)
		Screens.getWidgets(screen).add(friend)
	}

	/** Under the menu it would lie behind the search field of the item list and on the tabs of Skyblocker. */
	private fun statusPlace(screen: AbstractContainerScreen<*>, lines: Int): Rectangle {
		val buttons = buttonPlace(screen)
		return Rectangle(buttons.x, buttons.maxY + 2, buttons.width, lines * Theme.LINE_HEIGHT + 3)
	}

	private fun statusLines(text: Component) = Lines.of(text.string, 92)

	/** Keeps the favourite items of the item list away from the buttons and what stands under them. */
	@Subscribe
	fun onRectangles(event: HandledScreenPushREIEvent) {
		if (event.screen != openTree) return
		event.block(buttonPlace(event.screen))
		status?.let { event.block(statusPlace(event.screen, statusLines(it).size)) }
	}

	private fun friendLabel(): Component =
		if (highlightedPerks.isEmpty()) tr("firmament.hotm.show", "Show friend's tree")
		else tr("firmament.hotm.hide", "Hide friend's tree")

	/** One press: copies if the whole tree is on the screen, otherwise clicks the menu's scroll arrow once. */
	private fun copyTree() {
		val screen = openTree ?: return
		val read = reading?.takeIf { it.started.passedTime() < 30.seconds } ?: Reading()
		read.read(screen)
		reading = read
		if (read.complete) return finish(read)
		status = tr("firmament.hotm.reading", "Reading your tree...")
		screen.menu.getSlot(8).clickRightMouseButton(screen.menu)
		waiting = TimeMark.now()
	}

	private fun finish(read: Reading) {
		ClipboardUtils.setTextContent(
			TemplateUtil.encodeTemplate(SHARE_PREFIX, HotmPreset(read.perks.map { PerkPreset(it) }))
		)
		status = tr("firmament.hotm.copied", "Your tree is copied. Paste it to your friend in Discord.")
		reading = null
		waiting = null
	}

	private fun friendTree(): Boolean {
		val template = TemplateUtil.maybeDecodeTemplate<HotmPreset>(SHARE_PREFIX, ClipboardUtils.getTextContents())
		if (template == null) return false
		highlightedPerks = template.perks.mapTo(mutableSetOf()) { it.perkName }
		return true
	}

	private val nothingToShow
		get() = tr("firmament.hotm.nothing", "Copy the text your friend sent you, then press this again.")

	private fun toggleFriend() {
		status = null
		if (highlightedPerks.isNotEmpty()) highlightedPerks = emptySet()
		else if (!friendTree()) status = nothingToShow
		else status = tr("firmament.hotm.shown", "Lit up: what your friend has.")
	}

	@Subscribe
	fun onSlotUpdates(event: ChestInventoryUpdateEvent) {
		val read = reading ?: return
		openTree?.let(read::read)
	}

	@Subscribe
	fun onTick(event: TickEvent) {
		val screen = openTree ?: return
		if (copyOnOpen.passedTime() < 5.seconds
			&& screen.menu.slots.any { tierRegex.matcher(it.item.accessor().displayNameAccordingToNbt.unformattedString).matches() }
		) {
			copyOnOpen = TimeMark.farPast()
			val read = Reading()
			read.read(screen)
			// The rest of a longer tree takes a click on the scroll arrow, and clicks are up to the player
			if (read.complete) finish(read)
			else status = tr("firmament.hotm.press-copy", "Press \"Copy my tree\".")
			return
		}
		val since = waiting ?: return
		val read = reading ?: return
		// The rows arrive one by one, wait until they stop coming
		if (read.complete && read.changed.passedTime() > 500.milliseconds) {
			read.read(screen)
			finish(read)
		} else if (since.passedTime() > 3.seconds) {
			waiting = null
			status = tr("firmament.hotm.incomplete", "Not the whole tree yet. Press \"Copy my tree\" again.")
		}
	}

	@Subscribe
	fun onRender(event: ScreenRenderPostEvent) {
		val screen = event.screen as? AbstractContainerScreen<*> ?: return
		if (screen.title.unformattedString != hotmInventoryName) return
		val lines = statusLines(status ?: return)
		val place = statusPlace(screen, lines.size)
		event.drawContext.nextStratum()
		event.drawContext.fill(place.x, place.y, place.maxX, place.maxY, Theme.PANEL)
		lines.forEachIndexed { index, line ->
			event.drawContext.text(MC.font, line, place.x + 4, place.y + 3 + index * Theme.LINE_HEIGHT, Theme.TEXT, false)
		}
	}

	@Subscribe
	fun resetOnScreen(event: ScreenChangeEvent) {
		val title = event.new?.title?.unformattedString
		if (title == hotmInventoryName) return
		reading = null
		waiting = null
		status = null
		if (title != null) highlightedPerks = emptySet()
	}

	@Subscribe
	fun onSlotRender(event: SlotRenderEvents.Before) {
		if (hotmInventoryName == MC.screenName
			&& event.slot.item.accessor().displayNameAccordingToNbt.unformattedString in highlightedPerks
		) {
			event.highlight((Firmament.identifier("hotm_perk_preset")))
		}
	}

	@Subscribe
	fun onCommand(event: CommandEvent.SubCommand) {
		event.subcommand("exporthotm") {
			thenExecute {
				copyOnOpen = TimeMark.now()
				MC.sendCommand("hotm")
			}
		}
		event.subcommand("importhotm") {
			thenExecute {
				if (friendTree()) MC.sendCommand("hotm")
				else source.sendFeedback(nothingToShow)
			}
		}
	}
}
