package moe.nea.firmament.features.mining

import kotlin.math.PI
import kotlin.math.atan2
import net.minecraft.client.gui.GuiGraphicsExtractor
import java.util.regex.Pattern
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.util.StringRepresentable
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.events.ProfileSwitchEvent
import moe.nea.firmament.events.SlotClickEvent
import moe.nea.firmament.events.WorldReadyEvent
import moe.nea.firmament.util.DurabilityBarEvent
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SHORT_NUMBER_FORMAT
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.TIME_PATTERN
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.mc.loreAccordingToNbt
import moe.nea.firmament.util.parseShortNumber
import moe.nea.firmament.util.parseTimePattern
import moe.nea.firmament.util.render.lerp
import moe.nea.firmament.util.skyblock.AbilityUtils
import moe.nea.firmament.util.skyblock.DungeonUtil
import moe.nea.firmament.util.skyblock.ItemType
import moe.nea.firmament.util.toShedaniel
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString
import moe.nea.firmament.util.useMatch

object PickaxeAbility {
	val identifier: String
		get() = "pickaxe-info"

	enum class ShowOnTools(val label: String, val items: Set<ItemType>) : StringRepresentable {
		ALL("all", ItemType.DRILL, ItemType.PICKAXE, ItemType.SHOVEL, ItemType.AXE),
		PICKAXES_AND_DRILLS("pick-and-drill", ItemType.PICKAXE, ItemType.DRILL),
		DRILLS("drills", ItemType.DRILL),
		;

		override fun getSerializedName(): String {
			return label
		}

		constructor(label: String, vararg items: ItemType) : this(label, items.toSet())

		fun matches(type: ItemType) = items.contains(type)
	}

	@Config
	object TConfig : ManagedConfig(identifier, Category.MINING) {
		val cooldownEnabled by toggle("ability-cooldown") { false }
		val disableInDungeons by toggle("disable-in-dungeons") { true }
		val showOnTools by choice("show-on-tools") { ShowOnTools.PICKAXES_AND_DRILLS }
		val cooldownReadyToast by toggle("ability-cooldown-toast") { false }
		val drillFuelBar by toggle("fuel-bar") { OtherMods.free("pickaxe-info.fuel-bar") }
	}

	private const val RING_OUTER = 14
	private const val RING_INNER = 11
	private val RING_COLOUR = 0x80BB362C.toInt()

	var lobbyJoinTime = TimeMark.farPast()
	var lastUsage = mutableMapOf<String, TimeMark>()
	var abilityOverride: String? = null
	var defaultAbilityDurations = mutableMapOf<String, Duration>(
		"Mining Speed Boost" to 120.seconds,
		"Pickobulus" to 110.seconds,
		"Gemstone Infusion" to 140.seconds,
		"Hazardous Miner" to 140.seconds,
		"Maniac Miner" to 59.seconds,
		"Vein Seeker" to 60.seconds
	)
	val pickaxeTypes = setOf(ItemType.PICKAXE, ItemType.DRILL, ItemType.GAUNTLET)

	fun getCooldownPercentage(name: String, cooldown: Duration): Double {
		val sinceLastUsage = lastUsage[name]?.passedTime() ?: Duration.INFINITE
		val sinceLobbyJoin = lobbyJoinTime.passedTime()
		if (SBData.skyblockLocation == SkyBlockIsland.MINESHAFT) {
			if (sinceLobbyJoin < sinceLastUsage) {
				return 1.0
			}
		}
		if (sinceLastUsage < cooldown)
			return sinceLastUsage / cooldown
		return 1.0
	}

	@Subscribe
	fun onSlotClick(it: SlotClickEvent) {
		if (MC.screen?.title?.unformattedString == "Heart of the Mountain") {
			val name = it.stack.accessor().displayNameAccordingToNbt.unformattedString
			val cooldown = it.stack.accessor().loreAccordingToNbt.firstNotNullOfOrNull {
				cooldownPattern.useMatch(it.unformattedString) {
					parseTimePattern(group("cooldown"))
				}
			} ?: return
			defaultAbilityDurations[name] = cooldown
		}
	}

	@Subscribe
	fun onDurabilityBar(it: DurabilityBarEvent) {
		if (!TConfig.drillFuelBar) return
		val lore = it.item.accessor().loreAccordingToNbt
		if (lore.lastOrNull()?.unformattedString?.contains("DRILL") != true) return
		val maxFuel = lore.firstNotNullOfOrNull {
			fuelPattern.useMatch(it.unformattedString) {
				parseShortNumber(group("maxFuel"))
			}
		} ?: return
		val extra = it.item.accessor().extraAttributes
		val fuel = extra.getInt("drill_fuel").getOrNull() ?: return
		var percentage = fuel / maxFuel.toFloat()
		if (percentage > 1f) percentage = 1f
		it.barOverride = DurabilityBarEvent.DurabilityBar(
			lerp(
				DyeColor.RED.toShedaniel(),
				DyeColor.GREEN.toShedaniel(),
				percentage
			), percentage
		)
	}

	@Subscribe
	fun onChatMessage(it: ProcessChatEvent) {
		abilityUsePattern.useMatch(it.unformattedString) {
			lastUsage[group("name")] = TimeMark.now()
			abilityOverride = group("name")
		}
		abilitySwitchPattern.useMatch(it.unformattedString) {
			abilityOverride = group("ability")
		}
		pickaxeAbilityCooldownPattern.useMatch(it.unformattedString) {
			val ability = abilityOverride ?: return@useMatch
			val remainingCooldown = parseTimePattern(group("remainingCooldown"))
			val length = defaultAbilityDurations[ability] ?: return@useMatch
			lastUsage[ability] = TimeMark.ago(length - remainingCooldown)
		}
		nowAvailable.useMatch(it.unformattedString) {
			val ability = group("name")
			lastUsage[ability] = TimeMark.farPast()
			// Other things become available too, only pickaxe abilities count
			if (!TConfig.cooldownReadyToast || ability !in defaultAbilityDurations) return@useMatch
			SystemToast.add(
				MC.gui.toastManager(),
				SystemToast.SystemToastId.NARRATOR_TOGGLE,
				tr("firmament.pickaxe.ability-ready", "Pickaxe ability"),
				tr("firmament.pickaxe.ability-ready.desc", "$ability is ready!")
			)
		}
	}

	@Subscribe
	fun onWorldReady(event: WorldReadyEvent) {
		lobbyJoinTime = TimeMark.now()
		abilityOverride = null
	}

	@Subscribe
	fun onProfileSwitch(event: ProfileSwitchEvent) {
		lastUsage.entries.removeIf {
			it.value < lobbyJoinTime
		}
	}

	val abilityUsePattern = Pattern.compile("You used your (?<name>.*) Pickaxe Ability!")
	val fuelPattern = Pattern.compile("Fuel: .*/(?<maxFuel>$SHORT_NUMBER_FORMAT)")
	val pickaxeAbilityCooldownPattern =
		Pattern.compile("Your Pickaxe ability is on cooldown for (?<remainingCooldown>$TIME_PATTERN)\\.")
	val nowAvailable = Pattern.compile("(?<name>[a-zA-Z0-9 ]+) is now available!")

	data class PickaxeAbilityData(
		val name: String,
		val cooldown: Duration,
	)

	fun getCooldownFromLore(itemStack: ItemStack): PickaxeAbilityData? {
		val lore = itemStack.accessor().loreAccordingToNbt
		if (!lore.any { it.unformattedString.contains("Breaking Power") })
			return null
		val ability = AbilityUtils.getAbilities(itemStack.accessor()).firstOrNull() ?: return null
		return PickaxeAbilityData(ability.name, ability.cooldown ?: return null)
	}

	val cooldownPattern = Pattern.compile("Cooldown: (?<cooldown>$TIME_PATTERN)")
	val abilitySwitchPattern =
		Pattern.compile("You selected (?<ability>.*) as your Pickaxe Ability\\. This ability will apply to all of your pickaxes!")

	/** Whether this spot, measured from the crosshair, belongs to the ring. It fills clockwise, from the top. */
	fun inRing(dx: Double, dy: Double, progress: Double): Boolean {
		val distance = dx * dx + dy * dy
		if (distance < RING_INNER * RING_INNER || distance > RING_OUTER * RING_OUTER) return false
		return (atan2(dy, dx) + PI / 2).mod(2 * PI) <= progress * 2 * PI
	}

	/** Around the crosshair, line by line: spots next to each other are filled in one go. */
	private fun drawRing(graphics: GuiGraphicsExtractor, progress: Double) {
		val x = graphics.guiWidth() / 2
		val y = graphics.guiHeight() / 2
		for (row in -RING_OUTER until RING_OUTER) {
			var start: Int? = null
			for (column in -RING_OUTER..RING_OUTER) {
				val inside = column < RING_OUTER && inRing(column + 0.5, row + 0.5, progress)
				if (inside && start == null) start = column
				if (!inside && start != null) {
					graphics.fill(x + start, y + row, x + column, y + row + 1, RING_COLOUR)
					start = null
				}
			}
		}
	}

	@Subscribe
	fun renderHud(event: HudRenderEvent) {
		if (!TConfig.cooldownEnabled) return
		if (TConfig.disableInDungeons && DungeonUtil.isInDungeonIsland) return
		if (!event.isRenderingCursor) return
		val stack = MC.player?.getItemInHand(InteractionHand.MAIN_HAND) ?: return
		if (!TConfig.showOnTools.matches(ItemType.fromItemStack(stack.accessor()) ?: ItemType.NIL))
			return
		var ability = getCooldownFromLore(stack)?.also { ability ->
			defaultAbilityDurations[ability.name] = ability.cooldown
		}
		val ao = abilityOverride
		if (ability == null || (ao != ability.name && ao != null)) {
			ability = PickaxeAbilityData(ao ?: return, defaultAbilityDurations[ao] ?: 120.seconds)
		}
		drawRing(event.context, getCooldownPercentage(ability.name, ability.cooldown))
	}
}
