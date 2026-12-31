package moe.nea.firmament.features.inventory

import org.joml.Vector2i
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.world.entity.player.Inventory
import net.minecraft.network.chat.Component
import net.minecraft.ChatFormatting
import net.minecraft.util.StringRepresentable
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.events.ProfileSwitchEvent
import moe.nea.firmament.events.SlotClickEvent
import moe.nea.firmament.events.SlotRenderEvents
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.util.FirmFormatters.formatPercent
import moe.nea.firmament.util.FirmFormatters.shortFormat
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.formattedString
import moe.nea.firmament.util.mc.LazyItemStack
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.lazy
import moe.nea.firmament.util.petData
import moe.nea.firmament.util.render.drawGuiTexture
import moe.nea.firmament.util.skyblock.Rarity
import moe.nea.firmament.util.skyblock.TabListAPI
import moe.nea.firmament.util.skyblockUUID
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString
import moe.nea.firmament.util.useMatch
import moe.nea.firmament.util.withColor

object PetFeatures {
	val identifier: String
		get() = "pets"

	@Config
	object TConfig : ManagedConfig(identifier) {
		val highlightEquippedPet by toggle("highlight-pet") { OtherMods.free("pets.highlight-pet") }
		val petOverlay by toggle("pet-overlay") { false }
		val petOverlayHud by position(
			"pet-overlay-hud", 200, 36,
			sample = { draw(it, this, lines(example), ItemStack(Items.ENDER_EYE)) }
		) {
			Vector2i(4, 14)
		}
		val petOverlayHudStyle by choice("pet-overlay-hud-style") { PetOverlayHudStyles.PLAIN_NO_BACKGROUND }
	}

	enum class PetOverlayHudStyles : StringRepresentable {
		PLAIN_NO_BACKGROUND,
		COLOUR_NO_BACKGROUND,
		PLAIN_BACKGROUND,
		COLOUR_BACKGROUND,
		ICON_ONLY;

		override fun getSerializedName() : String {
			return name
		}
	}

	private val petMenuTitle = "(?:\\([0-9]+/[0-9]+\\)\\s)?Pets".toPattern()
	private val autopetPattern =
		"§cAutopet §eequipped your §7\\[Lvl (\\d{1,3})\\] §([fa956d])([\\w\\s]+)§e! §aVIEW RULE".toPattern()
	private val petItemPattern = "§aYour pet is now holding (§[fa956d][\\w\\s]+)§a.".toPattern()
	private val petLevelUpPattern = "§aYour §([fa956d])([\\w\\s]+) §aleveled up to level §9(\\d+)§a!".toPattern()
	private val petMap = HashMap<String, ParsedPet>()
	private var currentPetUUID: String = ""
	private var tempTabPet: ParsedPet? = null
	private var tempChatPet: ParsedPet? = null

	@Subscribe
	fun onProfileSwitch(event: ProfileSwitchEvent) {
		petMap.clear()
		currentPetUUID = ""
		tempTabPet = null
		tempChatPet = null
	}

	@Subscribe
	fun onSlotRender(event: SlotRenderEvents.Before) {
		// Cache pets
		petMenuTitle.useMatch(MC.screenName ?: return) {
			val stack = event.slot.item
			if (!stack.isEmpty) cachePet(stack.lazy())
			if (stack.accessor().petData?.active == true) {
				if (currentPetUUID == "") currentPetUUID = stack.accessor().skyblockUUID.toString()
				// Highlight active pet feature
				if (!TConfig.highlightEquippedPet) return
				event.context.drawGuiTexture(
					Firmament.identifier("selected_pet_background"),
					event.slot.x, event.slot.y, 16, 16,
				)
			}
		}
	}

	private fun cachePet(stack: LazyItemStack) {
		// Cache information about a pet
		if (stack.skyblockUUID == null) return
		if (petMap.containsKey(stack.skyblockUUID.toString()) &&
			petMap[stack.skyblockUUID.toString()]?.isComplete == true) return

		val pet = PetParser.parsePetMenuSlot(stack) ?: return
		petMap[stack.skyblockUUID.toString()] = pet
	}

	@Subscribe
	fun onSlotClick(event: SlotClickEvent) {
		// Check for switching/removing pet manually
		petMenuTitle.useMatch(MC.screenName ?: return) {
			if (event.slot.container is Inventory) return
			if (event.button != 0 && event.button != 1) return
			val petData = event.stack.accessor().petData ?: return
			if (petData.active == true) {
				currentPetUUID = "None"
				return
			}
			if (event.button != 0) return
			if (!petMap.containsKey(event.stack.accessor().skyblockUUID.toString())) cachePet(event.stack.lazy())
			currentPetUUID = event.stack.accessor().skyblockUUID.toString()
		}
	}

	@Subscribe
	fun onChatEvent(event: ProcessChatEvent) {
		// Handle AutoPet
		var matcher = autopetPattern.matcher(event.text.formattedString())
		if (matcher.matches()) {
			val tempMap = petMap.filter { (uuid, pet) ->
				pet.name == matcher.group(3) &&
					pet.rarity == PetParser.reversePetColourMap[matcher.group(2)] &&
					pet.level <= matcher.group(1).toInt()
			}
			if (tempMap.isNotEmpty()) {
				currentPetUUID = tempMap.keys.first()
			} else {
				tempChatPet = PetParser.parsePetChatMessage(matcher.group(3), matcher.group(2), matcher.group(1).toInt())
				currentPetUUID = ""
			}
			tempTabPet = null
			return
		}
		// Handle changing pet item
		// This is needed for when pet item can't be found in tab list
		matcher = petItemPattern.matcher(event.text.formattedString())
		if (matcher.matches()) {
			petMap[currentPetUUID]?.petItem = matcher.group(1)
			tempTabPet?.petItem = matcher.group(1)
			tempChatPet?.petItem = matcher.group(1)
			// TODO: Handle tier boost pet items if required
			//  I'm not rich enough to be able to test tier boosts
		}
		// Handle pet levelling up
		// This is needed for when pet level can't be found in tab list
		matcher = petLevelUpPattern.matcher(event.text.formattedString())
		if (matcher.matches()) {
			val tempPet =
				PetParser.parsePetChatMessage(matcher.group(2), matcher.group(1), matcher.group(3).toInt()) ?: return
			val tempMap = petMap.filter { (uuid, pet) ->
				pet.name == tempPet.name &&
					pet.rarity == tempPet.rarity &&
					pet.level <= tempPet.level
			}
			if (tempMap.isNotEmpty()) petMap[tempMap.keys.first()]?.update(tempPet)
			if (tempTabPet?.name == tempPet.name && tempTabPet?.rarity == tempPet.rarity) {
				tempTabPet?.update(tempPet)
			}
			if (tempChatPet?.name == tempPet.name && tempChatPet?.rarity == tempPet.rarity) tempChatPet?.update(tempPet)
		}
	}

	/** The pet, its item and how far it is, with its picture on the left. */
	private fun draw(graphics: GuiGraphicsExtractor, place: HudMeta, lines: List<Component>, picture: ItemStack = ItemStack.EMPTY) {
		graphics.pose().pushMatrix()
		place.applyTransformations(graphics.pose())
		if (TConfig.petOverlayHudStyle == PetOverlayHudStyles.PLAIN_BACKGROUND ||
			TConfig.petOverlayHudStyle == PetOverlayHudStyles.COLOUR_BACKGROUND) {
			val width = lines.maxOfOrNull { MC.font.width(it) } ?: 0
			val height = (MC.font.lineHeight * lines.size).coerceAtLeast(32)
			graphics.fill(0, -3, 40 + width, height + 2, 0x80000000.toInt())
		}
		lines.forEachIndexed { index, line ->
			graphics.text(MC.font, line.copy().withColor(ChatFormatting.GRAY), 36, MC.font.lineHeight * index, -1, true)
		}
		graphics.pose().translate(-0.5F, -0.5F)
		graphics.pose().scale(2f, 2f)
		graphics.item(picture, 0, 0)
		graphics.pose().popMatrix()
	}

	/** Shown while the box is being moved. */
	private val example get() = ParsedPet(
		"Enderman", Rarity.LEGENDARY, 84, 100, null,
		310_000.0, 1_000_000.0, 12_400_000.0, 12_090_000.0, 25_353_230.0, 0.0,
		"None", lazyOf(LazyItemStack.empty()), true
	)

	@OptIn(RequiresComponents::class)
	@Subscribe
	fun onRenderHud(it: HudRenderEvent) {
		if (!TConfig.petOverlay || !SBData.isOnSkyblock) return

		// Possibly handle Montezuma as a future feature? Could track how many pieces have been found etc
		// Would likely need to be a separate config toggle though since that has
		// very different usefulness/purpose to the pet hud outside of rift
		if (SBData.skyblockLocation == SkyBlockIsland.RIFT) return

		// Initial data
		var pet: ParsedPet? = null
		// Do not render the HUD if there is no pet active
		if (currentPetUUID == "None") return
		// Get active pet from cache
		if (currentPetUUID != "") pet = petMap[currentPetUUID]
		// Parse tab widget for pet data
		val tabPet = PetParser.parseTabWidget(TabListAPI.getWidgetLines(TabListAPI.WidgetName.PET))
		if (pet == null && tabPet == null && tempTabPet == null && tempChatPet == null) {
			// No data on current pet
			draw(
				it.context, TConfig.petOverlayHud, listOf(
					tr("firmament.pets.unknown", "Which pet is out?"),
					tr("firmament.pets.open-menu", "Open your pets menu once"),
				)
			)
			return
		}
		if (pet == null) {
			// Pet is only known through tab widget or chat message, potentially saved from tab widget elsewhere
			// (e.g. another server or before removing the widget from the tab list)
			if (tempTabPet == null) tempTabPet = tabPet
			else if (tabPet != null) tempTabPet!!.update(tabPet)
			pet = tempTabPet ?: tabPet ?: tempChatPet ?: return
		}

		// Update pet based on tab widget if needed
		if (tabPet != null && pet.name == tabPet.name && pet.rarity == tabPet.rarity) {
			if (tabPet.level > pet.level) {
				// Level has increased since caching
				pet.level = tabPet.level
				pet.currentExp = tabPet.currentExp
				pet.expForNextLevel = tabPet.expForNextLevel
				pet.totalExp = tabPet.totalExp
			} else if (tabPet.currentExp > pet.currentExp) {
				// Exp has increased since caching, level has not
				pet.currentExp = tabPet.currentExp
				pet.totalExp = tabPet.totalExp
			} else if (tabPet.overflowExp > pet.overflowExp) {
				// Overflow Exp has increased since caching, level has not
				pet.overflowExp = tabPet.overflowExp
			}
			if (tabPet.petItem != pet.petItem && tabPet.petItem != "Unknown") {
				// Pet item has changed since caching
				pet.petItem = tabPet.petItem
				pet.petItemStack = tabPet.petItemStack
			}
		}

		draw(it.context, TConfig.petOverlayHud, lines(pet), pet.petItemStack.value.upgrade())
	}

	private fun lines(pet: ParsedPet): List<Component> {
		val lines = mutableListOf<Component>()

		if (TConfig.petOverlayHudStyle == PetOverlayHudStyles.COLOUR_NO_BACKGROUND ||
			TConfig.petOverlayHudStyle == PetOverlayHudStyles.COLOUR_BACKGROUND) {
			// Colour Style
			lines.add(Component.literal("[Lvl ${pet.level}] ").append(Component.literal(pet.name)
				.withColor((Rarity.colourMap[pet.rarity]) ?: ChatFormatting.WHITE)))

			lines.add(Component.literal(pet.petItem))
			if (pet.level != pet.maxLevel) {
				// Exp data
				lines.add(
					Component.literal(
						"" + ChatFormatting.YELLOW + "Required L${pet.level + 1}: ${shortFormat(pet.currentExp)}" +
							ChatFormatting.GOLD + "/" + ChatFormatting.YELLOW +
							"${shortFormat(pet.expForNextLevel)} " + ChatFormatting.GOLD +
							"(${formatPercent(pet.currentExp / pet.expForNextLevel)})"
					)
				)
				lines.add(
					Component.literal(
						"" + ChatFormatting.YELLOW + "Required L${pet.maxLevel}: ${shortFormat(pet.totalExp)}" +
							ChatFormatting.GOLD + "/" + ChatFormatting.YELLOW +
							"${shortFormat(pet.expForMax)} " + ChatFormatting.GOLD +
							"(${formatPercent(pet.totalExp / pet.expForMax)})"
					)
				)
			} else {
				// Overflow Exp data
				lines.add(Component.literal(
					"" + ChatFormatting.AQUA + ChatFormatting.BOLD + "MAX LEVEL"
				))
				if (pet.overflowExp > 0) lines.add(Component.literal(
					"" + ChatFormatting.GOLD + "+" + ChatFormatting.YELLOW + "${shortFormat(pet.overflowExp)} XP"
				))
			}
		} else if (TConfig.petOverlayHudStyle == PetOverlayHudStyles.PLAIN_NO_BACKGROUND ||
			TConfig.petOverlayHudStyle == PetOverlayHudStyles.PLAIN_BACKGROUND) {
			// Plain Style
			lines.add(Component.literal("[Lvl ${pet.level}] ").append(Component.literal(pet.name)
				.withColor((Rarity.colourMap[pet.rarity]) ?: ChatFormatting.WHITE)))

			lines.add(Component.literal(if (pet.petItem != "None" && pet.petItem != "Unknown")
				pet.petItem.substring(2) else pet.petItem))
			if (pet.level != pet.maxLevel) {
				// Exp data
				lines.add(
					Component.literal(
						"Required L${pet.level + 1}: ${shortFormat(pet.currentExp)}/" +
							"${shortFormat(pet.expForNextLevel)} " +
							"(${formatPercent(pet.currentExp / pet.expForNextLevel)})"
					)
				)
				lines.add(
					Component.literal(
						"Required L${pet.maxLevel}: ${shortFormat(pet.totalExp)}/${shortFormat(pet.expForMax)} " +
							"(${formatPercent(pet.totalExp / pet.expForMax)})"
					)
				)
			} else {
				// Overflow Exp data
				lines.add(Component.literal(
					"MAX LEVEL"
				))
				if (pet.overflowExp > 0) lines.add(Component.literal(
					"+${shortFormat(pet.overflowExp)} XP"
				))
			}
		}
		return lines
	}
}
