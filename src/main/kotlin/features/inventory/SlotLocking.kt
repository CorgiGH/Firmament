@file:UseSerializers(DashlessUUIDSerializer::class)

package moe.nea.firmament.features.inventory

import java.util.UUID
import com.mojang.blaze3d.platform.InputConstants
import me.shedaniel.math.Rectangle
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.serializer
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.Slot
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ClientInitEvent
import moe.nea.firmament.events.HandledScreenClickEvent
import moe.nea.firmament.events.HandledScreenForegroundEvent
import moe.nea.firmament.events.HandledScreenKeyPressedEvent
import moe.nea.firmament.events.HandledScreenKeyReleasedEvent
import moe.nea.firmament.events.HandledScreenPushREIEvent
import moe.nea.firmament.events.IsSlotProtectedEvent
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.events.ScreenRenderPostEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.gui.window.Note
import moe.nea.firmament.repo.HypixelStaticData
import moe.nea.firmament.util.CommonSoundEffects
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.accessors.castAccessor
import moe.nea.firmament.util.asBazaarStock
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.data.ProfileSpecificDataHolder
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.json.DashlessUUIDSerializer
import moe.nea.firmament.util.mc.DataComponentAccessor
import moe.nea.firmament.util.mc.ScreenUtil.getSlotByIndex
import moe.nea.firmament.util.mc.SlotUtils.swapWithHotBar
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.mc.isEmpty
import moe.nea.firmament.util.mc.loreAccordingToNbt
import moe.nea.firmament.util.render.drawAlignedBox
import moe.nea.firmament.util.render.drawLine
import moe.nea.firmament.util.skyBlockId
import moe.nea.firmament.util.skyblock.DungeonUtil
import moe.nea.firmament.util.skyblock.SkyBlockItems
import moe.nea.firmament.util.skyblockUUID
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString

object SlotLocking {
	val identifier: String
		get() = "slot-locking"

	@Serializable
	data class DimensionData(
		val lockedSlots: MutableSet<Int> = mutableSetOf(),
		val boundSlots: BoundSlots = BoundSlots(),
	)

	@Serializable
	data class Data(
		val lockedUUIDs: MutableSet<UUID> = mutableSetOf(),
		val rift: DimensionData = DimensionData(),
		val overworld: DimensionData = DimensionData(),
		var lockedHuntingBoxes: Boolean = false,
	)


	val currentWorldData
		get() = if (SBData.skyblockLocation == SkyBlockIsland.RIFT)
			DConfig.data.rift
		else
			DConfig.data.overworld

	@Serializable
	data class BoundSlot(
		val hotbar: Int,
		val inventory: Int,
	)

	@Serializable(with = BoundSlots.Serializer::class)
	data class BoundSlots(
		val pairs: MutableSet<BoundSlot> = mutableSetOf()
	) {
		fun findMatchingSlots(index: Int): List<BoundSlot> {
			return pairs.filter { it.hotbar == index || it.inventory == index }
		}

		fun removeDuplicateForInventory(index: Int) {
			pairs.removeIf { it.inventory == index }
		}

		fun removeAllInvolving(index: Int): Boolean {
			return pairs.removeIf { it.inventory == index || it.hotbar == index }
		}

		fun insert(hotbar: Int, inventory: Int) {
			pairs.add(BoundSlot(hotbar, inventory))
		}

		object Serializer : KSerializer<BoundSlots> {
			override val descriptor: SerialDescriptor
				get() = serializer<JsonElement>().descriptor

			override fun serialize(
				encoder: Encoder,
				value: BoundSlots
			) {
				serializer<MutableSet<BoundSlot>>()
					.serialize(encoder, value.pairs)
			}

			override fun deserialize(decoder: Decoder): BoundSlots {
				decoder as JsonDecoder
				val json = decoder.decodeJsonElement()
				if (json is JsonObject) {
					return BoundSlots(json.entries.map {
						BoundSlot(it.key.toInt(), (it.value as JsonPrimitive).int)
					}.toMutableSet())
				}
				return BoundSlots(decoder.json.decodeFromJsonElement(serializer<MutableSet<BoundSlot>>(), json))

			}
		}
	}


	@Config
	object TConfig : ManagedConfig(identifier) {
		val slotBind by keyBinding("bind") { InputConstants.KEY_L }
		val tapLocks by toggle("tap-locks") { OtherMods.free("slot-locking.tap-locks") }
		val allowDroppingInDungeons by toggle("drop-in-dungeons") { true }
	}

	@Config
	object DConfig : ProfileSpecificDataHolder<Data>(serializer(), "locked-slots", ::Data)

	@Serializable
	data class Hint(var closed: Boolean = false)

	@Config
	object HintConfig : DataHolder<Hint>(serializer(), "slot-lock-hint", ::Hint)

	val lockedUUIDs get() = DConfig.data?.lockedUUIDs

	val lockedSlots
		get() = currentWorldData?.lockedSlots

	private val keyName get() = TConfig.slotBind.format().string

	/** What a short press of the key does. */
	enum class Tap { UNLOCK_SLOT, UNLOCK_BOXES, UNLOCK_ITEM, LOCK_BOXES, LOCK_ITEM, LOCK_SLOT, LOCKING_OFF, NOT_LOCKABLE }

	fun decideTap(
		ownSlot: Boolean,
		slotLocked: Boolean,
		isHuntingBox: Boolean,
		boxesLocked: Boolean,
		hasId: Boolean,
		itemLocked: Boolean,
		tapLocks: Boolean,
	): Tap = when {
		// Old locks can always be taken off, also with tapping to lock switched off.
		slotLocked -> Tap.UNLOCK_SLOT
		isHuntingBox && boxesLocked -> Tap.UNLOCK_BOXES
		itemLocked -> Tap.UNLOCK_ITEM
		!tapLocks -> Tap.LOCKING_OFF
		// The hunting box changes its id with every tool, so all of them are locked together.
		isHuntingBox -> Tap.LOCK_BOXES
		hasId -> Tap.LOCK_ITEM
		ownSlot -> Tap.LOCK_SLOT
		else -> Tap.NOT_LOCKABLE
	}

	fun isSalvageScreen(screen: AbstractContainerScreen<*>?): Boolean {
		if (screen == null) return false
		return screen.title.unformattedString.contains("Salvage Item")
	}

	fun isTradeScreen(screen: AbstractContainerScreen<*>?): Boolean {
		if (screen == null) return false
		val handler = screen.menu as? ChestMenu ?: return false
		if (handler.container.containerSize < 9) return false
		val middlePane = handler.container.getItem(handler.container.containerSize - 5)
		if (middlePane.isEmpty) return false
		return middlePane.accessor().displayNameAccordingToNbt.unformattedString == "⇦ Your stuff"
	}

	fun isNpcShop(screen: AbstractContainerScreen<*>?): Boolean {
		if (screen == null) return false
		val handler = screen.menu as? ChestMenu ?: return false
		if (handler.container.containerSize < 9) return false
		val sellItem = handler.container.getItem(handler.container.containerSize - 5)
		if (sellItem.isEmpty) return false
		if (sellItem.accessor().displayNameAccordingToNbt.unformattedString == "Sell Item") return true
		val lore = sellItem.accessor().loreAccordingToNbt
		return (lore.lastOrNull() ?: return false).unformattedString == "Click to buyback!"
	}

	/** Says why nothing happened. */
	fun sayBlocked(event: IsSlotProtectedEvent) {
		// Salvaging asks for every item in the menu and says it itself.
		if (event.origin == IsSlotProtectedEvent.MoveOrigin.SALVAGE || lastBlocked.passedTime() < 1.seconds) return
		lastBlocked = TimeMark.now()
		val slot = event.slot
		val text = when {
			event.origin == IsSlotProtectedEvent.MoveOrigin.DROP_FROM_HOTBAR ->
				tr("firmament.slot-locking.not-dropped", "Locked, so nothing was dropped.")

			slot != null && slot.container is Inventory && slot.containerSlot in (lockedSlots ?: setOf()) ->
				tr("firmament.slot-locking.slot-is-locked", "Locked. Tap $keyName to unlock.")

			else -> tr("firmament.slot-locking.item-is-locked", "This item is locked. Tap $keyName on it to unlock.")
		}
		Note.show(text.string, bad = true)
		CommonSoundEffects.playFailure()
	}

	private var lastBlocked = TimeMark.farPast()

	private fun isLockedItem(stack: DataComponentAccessor): Boolean {
		if (stack.isEmpty()) return false
		if (DConfig.data?.lockedHuntingBoxes == true && stack.isHuntingBox()) return true
		val uuid = stack.skyblockUUID ?: return false
		return uuid in (lockedUUIDs ?: return false)
	}

	@Subscribe
	fun onSalvageProtect(event: IsSlotProtectedEvent) {
		if (event.slot == null) return
		if (!event.slot.hasItem()) return
		if (event.slot.item.accessor().displayNameAccordingToNbt.unformattedString != "Salvage Items") return
		val inv = event.slot.container
		var blocked: String? = null
		for (i in 0 until event.slot.containerSlot) {
			val stack = inv.getItem(i)
			if (IsSlotProtectedEvent.shouldBlockInteraction(
					null,
					ContainerInput.THROW,
					IsSlotProtectedEvent.MoveOrigin.SALVAGE,
					stack
				)
			)
				blocked = stack.hoverName.unformattedString
		}
		if (blocked != null) {
			event.protectSilent()
			Note.show(
				tr("firmament.slot-locking.not-salvaged", "Locked, so nothing was salvaged: $blocked").string,
				bad = true
			)
			CommonSoundEffects.playFailure()
		}
	}

	private var askedToSell = TimeMark.farPast()

	/** The Bazaar sells the whole inventory at once, locks or not, so the first click only asks. */
	@Subscribe
	fun onSellInventory(event: IsSlotProtectedEvent) {
		val slot = event.slot ?: return
		if (slot.container is Inventory || !slot.hasItem()) return
		if (slot.item.accessor().displayNameAccordingToNbt.unformattedString != "Sell Inventory Now") return
		val items = MC.player?.inventory?.nonEquipmentItems ?: return
		val locked = items.withIndex().filter { (index, stack) ->
			val accessor = stack.accessor()
			(index in (lockedSlots ?: setOf()) || isLockedItem(accessor))
				&& accessor.skyBlockId?.let {
					// Without prices nobody knows what the Bazaar takes. Rather ask once too often.
					HypixelStaticData.bazaarData.isEmpty() || HypixelStaticData.hasBazaarStock(it.asBazaarStock)
				} == true
		}
		if (locked.isEmpty()) return
		if (askedToSell.passedTime() < 5.seconds) {
			askedToSell = TimeMark.farPast()
			return
		}
		askedToSell = TimeMark.now()
		event.protectSilent()
		val names = locked.map { it.value.hoverName.unformattedString }.distinct()
		val name = if (names.size == 1) names.first() else "${names.first()} +${names.size - 1}"
		Note.show(
			tr("firmament.slot-locking.also-sells", "This also sells locked items: $name. Click again to sell.").string,
			bad = true
		)
		CommonSoundEffects.playFailure()
	}

	@Subscribe
	fun onProtectUuidItems(event: IsSlotProtectedEvent) {
		val doesNotDeleteItem = event.actionType == ContainerInput.SWAP
			|| event.actionType == ContainerInput.PICKUP
			|| event.actionType == ContainerInput.QUICK_MOVE
			|| event.actionType == ContainerInput.QUICK_CRAFT
			|| event.actionType == ContainerInput.CLONE
			|| event.actionType == ContainerInput.PICKUP_ALL
		val isSellOrTradeScreen =
			isNpcShop(MC.handledScreen) || isTradeScreen(MC.handledScreen) || isSalvageScreen(MC.handledScreen)
		if ((!isSellOrTradeScreen || event.slot?.container !is Inventory)
			&& doesNotDeleteItem
		) return
		if (isLockedItem(event.itemStack.accessor()))
			event.protect()
	}

	fun DataComponentAccessor.isHuntingBox(): Boolean {
		return skyBlockId == SkyBlockItems.HUNTING_TOOLKIT || extraAttributes.get("tool_kit") != null
	}

	@Subscribe
	fun onProtectSlot(it: IsSlotProtectedEvent) {
		if (it.slot != null
			&& it.slot.container is Inventory
			&& it.slot.containerSlot in (lockedSlots ?: setOf())
		) {
			it.protect()
		}
	}

	@Subscribe
	fun onEvent(event: ClientInitEvent) {
		IsSlotProtectedEvent.subscribe(receivesCancelled = true, "SlotLocking:unlockInDungeons") {
			if (it.isProtected
				&& it.origin == IsSlotProtectedEvent.MoveOrigin.DROP_FROM_HOTBAR
				&& DungeonUtil.isInActiveDungeon
				&& TConfig.allowDroppingInDungeons
			) {
				it.isProtected = false
			}
		}
	}

	@Subscribe
	fun onQuickMoveBoundSlot(it: IsSlotProtectedEvent) {
		if (it.actionType != ContainerInput.QUICK_MOVE) return
		val handler = MC.handledScreen?.menu ?: return
		val slot = it.slot ?: return
		if (slot.container !is Inventory) return
		val matchingSlots = currentWorldData?.boundSlots?.findMatchingSlots(slot.containerSlot) ?: return
		if (matchingSlots.isEmpty()) return
		it.protectSilent()
		val boundSlot = matchingSlots.singleOrNull()
		if (boundSlot == null) {
			Note.show(
				tr("firmament.slot-locking.several-links", "Shift-click one of the linked slots above to swap it.").string
			)
			return
		}
		val inventorySlot = MC.handledScreen?.getSlotByIndex(boundSlot.inventory, true)
		inventorySlot?.swapWithHotBar(handler, boundSlot.hotbar)
	}

	// region the key

	private var heldSlot: Slot? = null

	private fun focusedSlot(): Slot? = MC.handledScreen?.castAccessor()?.focusedSlot_Firmament

	@Subscribe
	fun onKeyDown(it: HandledScreenKeyPressedEvent) {
		if (!it.matches(TConfig.slotBind)) return
		val slot = focusedSlot() ?: return
		if (slot.container !is Inventory && !slot.hasItem()) return
		it.cancel()
		if (it.isRepeat) return
		// Only the own inventory can be linked, so anywhere else the press is all there is to it.
		if (slot.container is Inventory) heldSlot = slot
		else tap(slot)
	}

	@Subscribe
	fun onKeyUp(it: HandledScreenKeyReleasedEvent) {
		val start = heldSlot ?: return
		if (!it.matches(TConfig.slotBind, atLeast = true)) return
		heldSlot = null
		val end = focusedSlot() ?: return
		if (end === start) tap(start)
		else if (canLink(start, end)) link(start, end)
	}

	private fun canLink(first: Slot, second: Slot): Boolean {
		if (first.container !is Inventory || second.container !is Inventory) return false
		if (first.isHotbar() == second.isHotbar()) return false
		// Not the off hand
		return first.containerSlot < 40 && second.containerSlot < 40
	}

	private fun link(first: Slot, second: Slot) {
		val data = currentWorldData ?: return
		val hotbar = if (first.isHotbar()) first else second
		val other = if (first.isHotbar()) second else first
		data.lockedSlots.remove(hotbar.containerSlot)
		data.lockedSlots.remove(other.containerSlot)
		data.boundSlots.removeDuplicateForInventory(other.containerSlot)
		data.boundSlots.insert(hotbar.containerSlot, other.containerSlot)
		changed(tr("firmament.slot-locking.linked", "Linked. Shift + click swaps them.").string)
		closeHint()
	}

	private fun changed(note: String) {
		DConfig.markDirty()
		CommonSoundEffects.playSuccess()
		Note.show(note)
	}

	private fun tap(slot: Slot) {
		val data = DConfig.data ?: return
		val world = currentWorldData ?: return
		val own = slot.container is Inventory
		if (own && world.boundSlots.removeAllInvolving(slot.containerSlot)) {
			changed(tr("firmament.slot-locking.link-removed", "Link removed").string)
			return
		}
		val stack = slot.item.accessor()
		val uuid = if (stack.isEmpty()) null else stack.skyblockUUID
		val action = decideTap(
			ownSlot = own,
			slotLocked = own && slot.containerSlot in world.lockedSlots,
			isHuntingBox = !stack.isEmpty() && stack.isHuntingBox(),
			boxesLocked = data.lockedHuntingBoxes,
			hasId = uuid != null,
			itemLocked = uuid != null && uuid in data.lockedUUIDs,
			tapLocks = TConfig.tapLocks,
		)
		when (action) {
			Tap.UNLOCK_SLOT -> world.lockedSlots.remove(slot.containerSlot)
			Tap.UNLOCK_BOXES -> data.lockedHuntingBoxes = false
			Tap.UNLOCK_ITEM -> data.lockedUUIDs.remove(uuid)
			Tap.LOCK_BOXES -> data.lockedHuntingBoxes = true
			Tap.LOCK_ITEM -> data.lockedUUIDs.add(uuid!!)
			Tap.LOCK_SLOT -> world.lockedSlots.add(slot.containerSlot)
			Tap.LOCKING_OFF -> {
				Note.show(lockingOffNote())
				return
			}

			Tap.NOT_LOCKABLE -> {
				Note.show(tr("firmament.slot-locking.not-lockable", "This item can't be locked.").string, bad = true)
				CommonSoundEffects.playFailure()
				return
			}
		}
		if (action == Tap.LOCK_BOXES || action == Tap.LOCK_ITEM || action == Tap.LOCK_SLOT) {
			changed(tr("firmament.slot-locking.locked", "Locked. Tap $keyName again to unlock.").string)
			closeHint()
		} else {
			changed(tr("firmament.slot-locking.unlocked", "Unlocked").string)
		}
	}

	private fun lockingOffNote(): String {
		val protect = MC.options.keyMappings.find { it.name == "key.skyblocker.itemProtection" }
		return if (protect != null)
			tr("firmament.slot-locking.use-skyblocker", "To protect this item press ${protect.translatedKeyMessage.string}").string
		else
			tr("firmament.slot-locking.link-only", "Hold $keyName and drag to your hotbar to link two slots.").string
	}

	// endregion

	// region drawing

	@Subscribe
	fun onRenderLinkLines(event: HandledScreenForegroundEvent) {
		val boundSlots = currentWorldData?.boundSlots ?: return
		val accScreen = event.screen.castAccessor()
		val hovered = accScreen.focusedSlot_Firmament ?: return
		if (hovered.container !is Inventory) return
		for (pair in boundSlots.findMatchingSlots(hovered.containerSlot)) {
			val hotbar = event.screen.getSlotByIndex(pair.hotbar, true) ?: continue
			val other = event.screen.getSlotByIndex(pair.inventory, true) ?: continue
			val (hotX, hotY) = hotbar.lineCenter()
			val (invX, invY) = other.lineCenter()
			event.context.drawLine(
				invX + accScreen.x_Firmament, invY + accScreen.y_Firmament,
				hotX + accScreen.x_Firmament, hotY + accScreen.y_Firmament,
				me.shedaniel.math.Color.ofOpaque(0x00FF00)
			)
		}
	}

	@Subscribe
	fun onRenderDragging(event: ScreenRenderPostEvent) {
		val start = heldSlot ?: return
		val screen = event.screen as? AbstractContainerScreen<*> ?: return
		val accScreen = screen.castAccessor()
		val hovered = accScreen.focusedSlot_Firmament
		if (hovered === start) return
		val target = hovered?.takeIf { canLink(start, it) }
		val (startX, startY) = start.lineCenter()
		val x = accScreen.x_Firmament
		val y = accScreen.y_Firmament
		event.drawContext.drawAlignedBox(start.x + x, start.y + y, 16, 16, 0xFF00FF00u.toInt())
		var endX = event.mouseX
		var endY = event.mouseY
		if (target != null) {
			val (targetX, targetY) = target.lineCenter()
			endX = targetX + x
			endY = targetY + y
			event.drawContext.drawAlignedBox(target.x + x, target.y + y, 16, 16, 0xFF00FF00u.toInt())
		}
		event.drawContext.drawLine(
			startX + x, startY + y, endX, endY,
			me.shedaniel.math.Color.ofOpaque(0x00FF00)
		)
		Note.show(
			when {
				target != null -> tr("firmament.slot-locking.will-swap", "Shift-click will swap these two")
				start.isHotbar() -> tr("firmament.slot-locking.to-inventory", "Let go over an inventory slot to link the two")
				else -> tr("firmament.slot-locking.to-hotbar", "Let go over a hotbar slot to link the two")
			}.string
		)
	}

	fun Slot.lineCenter(): Pair<Int, Int> {
		return if (isHotbar()) {
			x + 9 to y
		} else {
			x + 9 to y + 16
		}
	}

	fun Slot.isHotbar(): Boolean {
		return containerSlot < 9
	}

	@Subscribe
	fun onScreenChange(event: ScreenChangeEvent) {
		heldSlot = null
	}

	@Subscribe
	fun onRenderSlotOverlay(it: SlotRenderEvents.After) {
		val own = it.slot.container is Inventory
		if (own) {
			val pairs = currentWorldData?.boundSlots?.findMatchingSlots(it.slot.containerSlot).orEmpty()
			if (pairs.isNotEmpty()) {
				val hovered = focusedSlot()?.takeIf { slot -> slot.container is Inventory }?.containerSlot
				val pointed = pairs.any { pair -> pair.hotbar == hovered || pair.inventory == hovered }
				it.context.drawAlignedBox(
					it.slot.x, it.slot.y, 16, 16,
					if (pointed) 0xFF00FF00.toInt() else 0xC0A0F000.toInt()
				)
			}
		}
		if ((own && it.slot.containerSlot in (lockedSlots ?: setOf())) || isLockedItem(it.slot.item.accessor())) {
			it.context.blitSprite(
				RenderPipelines.GUI_TEXTURED,
				Identifier.parse("firmament:slot_locked"),
				it.slot.x, it.slot.y,
				16, 16,
				-1
			)
		}
	}

	// endregion

	// region the one line that tells about the key

	private fun closeHint() {
		if (HintConfig.data.closed) return
		HintConfig.data.closed = true
		HintConfig.markDirty()
	}

	private fun hintText(): String? {
		if (HintConfig.data.closed || !SBData.isOnSkyblock || !TConfig.slotBind.isBound) return null
		val world = currentWorldData ?: return null
		if (world.lockedSlots.isNotEmpty() || world.boundSlots.pairs.isNotEmpty()) return null
		return if (TConfig.tapLocks)
			tr("firmament.slot-locking.hint", "$keyName: lock a slot. Hold $keyName and drag: link two slots.").string
		else
			tr("firmament.slot-locking.hint-links", "Hold $keyName and drag to your hotbar: link two slots.").string
	}

	/**
	 * Under the inventory and whatever other mods put around it. In a small window the search field of the item list
	 * is there, so the hint goes above all of it.
	 */
	fun hintHeight(top: Int, bottom: Int, screenHeight: Int): Int {
		val below = bottom + 32
		return if (below + 11 <= screenHeight - 23) below else (top - 43).coerceAtLeast(4)
	}

	/** Where the hint starts, but not under an item list on the right. */
	private fun hintPlace(screen: InventoryScreen, text: String): Pair<Int, Int> {
		val accessor = screen.castAccessor()
		val width = MC.font.width(text)
		val right = accessor.x_Firmament + accessor.backgroundWidth_Firmament
		val y = hintHeight(accessor.y_Firmament, accessor.y_Firmament + accessor.backgroundHeight_Firmament, screen.height)
		return minOf((screen.width - width - 14) / 2, right - width - 18).coerceAtLeast(6) to y
	}

	/** Keeps the favourite items of the item list away from the hint. */
	@Subscribe
	fun onHintRectangle(event: HandledScreenPushREIEvent) {
		val screen = event.screen as? InventoryScreen ?: return
		val text = hintText() ?: return
		val (x, y) = hintPlace(screen, text)
		event.block(Rectangle(x - 4, y - 3, MC.font.width(text) + 22, 14))
	}

	/** Drawn with the slots, so that the text of an item lies on top of it. */
	@Subscribe
	fun onRenderHint(event: HandledScreenForegroundEvent) {
		val screen = event.screen as? InventoryScreen ?: return
		val text = hintText() ?: return
		val (x, y) = hintPlace(screen, text)
		val width = MC.font.width(text)
		event.context.fill(x - 4, y - 3, x + width + 18, y + 11, 0xD0000000.toInt())
		event.context.text(MC.font, text, x, y, 0xFFCCCCCC.toInt(), true)
		event.context.text(MC.font, "x", x + width + 8, y, -1, true)
	}

	@Subscribe
	fun onCloseHint(event: HandledScreenClickEvent) {
		val screen = event.screen as? InventoryScreen ?: return
		if (!screen.menu.carried.isEmpty) return
		val text = hintText() ?: return
		val (start, y) = hintPlace(screen, text)
		val x = start + MC.font.width(text) + 5
		if (event.mouseX >= x && event.mouseX < x + 12 && event.mouseY >= y - 3 && event.mouseY < y + 11) closeHint()
	}

	// endregion
}
