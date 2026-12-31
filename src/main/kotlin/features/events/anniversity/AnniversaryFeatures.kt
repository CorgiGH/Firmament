package moe.nea.firmament.features.events.anniversity

import io.github.notenoughupdates.moulconfig.observer.ObservableList
import org.joml.Vector2i
import kotlin.time.Duration.Companion.seconds
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.animal.pig.Pig
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.EntityInteractionEvent
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.ProcessChatEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.events.WorldReadyEvent
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.ItemNameLookup
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.FirmFormatters.formatCommas
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SHORT_NUMBER_FORMAT
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.mc.RequiresComponents
import moe.nea.firmament.util.parseShortNumber
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.renderingName
import moe.nea.firmament.util.useMatch

object AnniversaryFeatures {
	val identifier: String
		get() = "anniversary"

	@Config
	object TConfig : ManagedConfig(identifier, Category.EVENTS) {
		val enableShinyPigTracker by toggle("shiny-pigs") { true }
		val trackPigCooldown by position(
			"pig-hud", 160, 3 * Theme.LINE_HEIGHT,
			sample = { graphics -> draw(graphics, this, listOf(74L, 31L).map(::timeLeft) + line(Reward.Coins(25_000.0))) }
		) { Vector2i(100, 200) }
	}

	data class ClickedPig(
		val clickedAt: TimeMark,
		val startLocation: BlockPos,
		val pigEntity: Pig
	)

	val clickedPigs = mutableListOf<ClickedPig>()
	var lastClickedPig: Pig? = null

	val pigDuration = 90.seconds

	@Subscribe
	fun onTick(event: TickEvent) {
		clickedPigs.removeIf { it.clickedAt.passedTime() > pigDuration }
	}

	val pattern = "SHINY! You extracted Shiny Shard and (?<reward>.*) from the piglet's orb!".toPattern()

	@Subscribe
	fun onChat(event: ProcessChatEvent) {
		if (!TConfig.enableShinyPigTracker) return
		if (event.unformattedString == "Oink! Bring the pig back to the Shiny Orb!") {
			val pig = lastClickedPig ?: return
			// TODO: store proper location based on the orb location, maybe
			val startLocation = pig.blockPosition() ?: return
			clickedPigs.add(ClickedPig(TimeMark.now(), startLocation, pig))
			lastClickedPig = null
		}
		if (event.unformattedString == "SHINY! The orb is charged! Click on it for loot!") {
			val player = MC.player ?: return
			val lowest =
				clickedPigs.minByOrNull { it.startLocation.distToCenterSqr(player.position()) } ?: return
			clickedPigs.remove(lowest)
		}
		pattern.useMatch(event.unformattedString) {
			val reward = group("reward")
			val parsedReward = parseReward(reward)
			addReward(parsedReward)
		}
	}

	fun addReward(reward: Reward) {
		val it = rewards.listIterator()
		while (it.hasNext()) {
			val merged = reward.mergeWith(it.next()) ?: continue
			it.set(merged)
			return
		}
		rewards.add(reward)
	}

	val rewards = mutableListOf<Reward>()

	fun <T> ObservableList<T>.atOnce(block: () -> Unit) {
		val oldObserver = observer
		observer = null
		block()
		observer = oldObserver
		update()
	}

	sealed interface Reward {
		fun mergeWith(other: Reward): Reward?
		data class EXP(val amount: Double, val skill: String) : Reward {
			override fun mergeWith(other: Reward): Reward? {
				if (other is EXP && other.skill == skill)
					return EXP(amount + other.amount, skill)
				return null
			}
		}

		data class Coins(val amount: Double) : Reward {
			override fun mergeWith(other: Reward): Reward? {
				if (other is Coins)
					return Coins(other.amount + amount)
				return null
			}
		}

		data class Items(val amount: Int, val item: SkyblockId) : Reward {
			override fun mergeWith(other: Reward): Reward? {
				if (other is Items && other.item == item)
					return Items(amount + other.amount, item)
				return null
			}
		}

		data class Unknown(val text: String) : Reward {
			override fun mergeWith(other: Reward): Reward? {
				return null
			}
		}
	}

	val expReward = "\\+(?<exp>$SHORT_NUMBER_FORMAT) (?<kind>[^ ]+) XP".toPattern()
	val coinReward = "(?i)\\+(?<amount>$SHORT_NUMBER_FORMAT) Coins".toPattern()
	val itemReward = "(?:(?<amount>[0-9]+)x )?(?<name>.*)".toPattern()
	fun parseReward(string: String): Reward {
		expReward.useMatch<Unit>(string) {
			val exp = parseShortNumber(group("exp"))
			val kind = group("kind")
			return Reward.EXP(exp, kind)
		}
		coinReward.useMatch<Unit>(string) {
			val coins = parseShortNumber(group("amount"))
			return Reward.Coins(coins)
		}
		itemReward.useMatch(string) {
			val amount = group("amount")?.toIntOrNull() ?: 1
			val name = group("name")
			val item = ItemNameLookup.guessItemByName(name, false) ?: return@useMatch
			return Reward.Items(amount, item)
		}
		return Reward.Unknown(string)
	}

	@Subscribe
	fun onWorldClear(event: WorldReadyEvent) {
		lastClickedPig = null
		clickedPigs.clear()
	}

	@Subscribe
	fun onEntityClick(event: EntityInteractionEvent) {
		if (event.entity is Pig) {
			lastClickedPig = event.entity
		}
	}

	@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
	private fun line(reward: Reward): Component = when (reward) {
		is Reward.Coins -> Component.literal("${formatCommas(reward.amount.toLong())} Coins")
		is Reward.EXP -> Component.literal("${formatCommas(reward.amount.toLong())} ${reward.skill} XP")
		is Reward.Items -> Component.literal("${reward.amount}x ")
			.append(SBItemStack(reward.item, reward.amount).asImmutableItemStack().renderingName)

		is Reward.Unknown -> Component.literal(reward.text)
	}

	/** How long is left for each pig on its way, and what the pigs have given so far. */
	@Subscribe
	fun onHud(event: HudRenderEvent) {
		if (!TConfig.enableShinyPigTracker || clickedPigs.isEmpty()) return
		val lines = clickedPigs.map {
			timeLeft((pigDuration - it.clickedAt.passedTime()).inWholeSeconds.coerceAtLeast(0))
		} + rewards.map(::line)
		draw(event.context, TConfig.trackPigCooldown, lines)
	}

	private fun timeLeft(left: Long): Component = tr("firmament.anniversary.pig-time", "Shiny pig: $left s left")

	private fun draw(graphics: GuiGraphicsExtractor, place: HudMeta, lines: List<Component>) {
		graphics.pose().pushMatrix()
		place.applyTransformations(graphics.pose())
		lines.forEachIndexed { index, text ->
			graphics.text(MC.font, text, 0, index * Theme.LINE_HEIGHT, Theme.TEXT, true)
		}
		graphics.pose().popMatrix()
	}

}
