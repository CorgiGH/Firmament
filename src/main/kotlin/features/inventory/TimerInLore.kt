package moe.nea.firmament.features.inventory

import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.LateItemTooltipEvent
import moe.nea.firmament.events.ScreenChangeEvent
import moe.nea.firmament.util.aqua
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.grey
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.mc.displayNameAccordingToNbt
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString

object TimerInLore {
	@Config
	object TConfig : ManagedConfig("lore-timers", Category.INVENTORY) {
		val showTimers by toggle("show") { true }
	}

	enum class CountdownTypes(
		val match: String,
		val label: String, // TODO: convert to a string
		/** Counts from the start that stands above it. */
		val isRelative: Boolean = false,
		/** Nothing is running yet, so this counts from now if no start stands above it. */
		val isUpcoming: Boolean = false,
	) {
		STARTING("Starting in:", "Starts"),
		STARTS("Starts in:", "Starts"),
		INTEREST("Interest in:", "Interest comes"),
		UNTILINTEREST("Until interest:", "Interest comes"),
		ENDS("Ends in:", "Ends"),
		REMAINING("Remaining:", "Ends"),
		DURATION("Duration:", "Finishes", isUpcoming = true),
		TIMELEFT("Time left:", "Ends"),
		EVENTTIMELEFT("Event lasts for", "Ends", isRelative = true),
		SHENSUCKS("Auction ends in:", "Auction ends"),
		ENDS_PET_LEVELING("Ends:", "Finishes"),
		CALENDARDETAILS(" (", "Starts"),
		COMMUNITYPROJECTS("Contribute again", "Come back"),
		CHOCOLATEFACTORY("Next Charge", "Available"),
		STONKSAUCTION("Auction ends in", "Ends"),
		LIZSTONKREDEMPTION("Resets in:", "Resets"),
		TIMEREMAININGS("Time Remaining:", "Ends"),
		COOLDOWN("Cooldown:", "Come back"),
		ONCOOLDOWN("On cooldown:", "Available"),
		EVENTENDING("Event ends in:", "Ends"),
		GREENHOUSE_GROWTH_STAGE("Next Stage:", "Come back"),
		GREENHOUSE_DECAY("Decay", "Decays"),
		GREENHOUSE_WATER_LEVEL("Lasts for:", "Water runs out"),
		CADUCOUS_FEEDER("Until ready:", "Ready"),
		SPECIAL_MAYOR("Time until:", "Happens"),
		;

		val isStart get() = label == "Starts" || this == SPECIAL_MAYOR
	}

	val regex =
		"(?i)(?:(?<years>[0-9]+) ?(y|years?) )?(?:(?<days>[0-9]+) ?(d|days?))? ?(?:(?<hours>[0-9]+) ?(h|hours?))? ?(?:(?<minutes>[0-9]+) ?(m|minutes?))? ?(?:(?<seconds>[0-9]+) ?(s|seconds?))?\\b".toRegex()

	/** @param precision the smallest unit in the text. The countdown may really take up to one of these longer. */
	data class Countdown(val years: Long, val duration: Duration, val precision: ChronoUnit) {
		fun endsAt(start: ZonedDateTime): ZonedDateTime = start.plusYears(years).plus(duration)
	}

	fun parse(line: String): Countdown? {
		val match = regex.findAll(line).lastOrNull { it.value.isNotBlank() } ?: return null
		fun number(name: String) = match.groups[name]?.value?.toLong()
		val (days, hours, minutes, seconds) = listOf("days", "hours", "minutes", "seconds").map(::number)
		val years = number("years") ?: 0
		val duration = Duration.ofDays(days ?: 0).plusHours(hours ?: 0).plusMinutes(minutes ?: 0).plusSeconds(seconds ?: 0)
		if (years == 0L && duration.isZero) return null
		val precision = when {
			seconds != null -> ChronoUnit.SECONDS
			minutes != null -> ChronoUnit.MINUTES
			hours != null -> ChronoUnit.HOURS
			else -> ChronoUnit.DAYS
		}
		return Countdown(years, duration, precision)
	}

	private val clock = DateTimeFormatter.ofPattern("HH:mm")
	private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
	private val day = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
	private val dayOfYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

	/** Nearly everything on Hypixel happens at a full minute or hour. There is one between [end] and what the text leaves open. */
	private fun likelyEnd(end: ZonedDateTime, precision: ChronoUnit): ZonedDateTime = when (precision) {
		ChronoUnit.SECONDS -> end.plusSeconds(5).truncatedTo(ChronoUnit.MINUTES)
		ChronoUnit.MINUTES -> end.minusSeconds(1).truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
		ChronoUnit.HOURS -> end.minusMinutes(1).truncatedTo(ChronoUnit.HOURS).plusHours(1)
		else -> end.plusHours(12)
	}

	/** For example "Ends at 07:00 tomorrow". */
	fun describe(label: String, precision: ChronoUnit, end: ZonedDateTime, now: ZonedDateTime): Component {
		val moment = likelyEnd(end, precision)
		val days = ChronoUnit.DAYS.between(now.toLocalDate(), moment.toLocalDate())
		val date = (if (days < 7) weekday else if (days < 300) day else dayOfYear).format(moment)
		if (precision == ChronoUnit.DAYS) {
			val word = if (days <= 1) tr("firmament.countdown.tomorrow", "tomorrow") else Component.literal(date)
			return tr("firmament.countdown.around", "$label around ${word.aqua()}").grey()
		}
		val time = clock.format(moment)
		val words = when {
			days <= 0 -> Component.literal(time)
			days == 1L -> tr("firmament.countdown.time-tomorrow", "$time tomorrow")
			else -> tr("firmament.countdown.time-date", "$time on $date")
		}.aqua()
		return if (precision == ChronoUnit.HOURS) tr("firmament.countdown.around", "$label around $words").grey()
		else tr("firmament.countdown.at", "$label at $words").grey()
	}

	private data class Seen(val text: String, val end: ZonedDateTime)

	/** What has been read in the open menu, by item and line. */
	private val seen = mutableMapOf<Pair<String, Int>, Seen>()

	/** The first result stays as long as the text says the same or runs on as expected, so that nothing flickers. */
	private fun steady(place: Pair<String, Int>, text: String, countdown: Countdown, now: ZonedDateTime): ZonedDateTime {
		val end = countdown.endsAt(now)
		val before = seen[place]
		val isSame = before != null && (before.text == text
			|| Duration.between(before.end, end).abs() <= countdown.precision.duration.plusSeconds(5))
		val steady = if (isSame) before.end else end
		seen[place] = Seen(text, steady)
		return steady
	}

	@Subscribe
	fun forget(event: ScreenChangeEvent) {
		seen.clear()
	}

	@Subscribe
	fun modifyLore(event: LateItemTooltipEvent) {
		if (!TConfig.showTimers) return
		addTimes(event.lines, event.stack.accessor().displayNameAccordingToNbt.unformattedString, ZonedDateTime.now())
	}

	fun addTimes(lines: MutableList<Component>, itemName: String, now: ZonedDateTime) {
		var startAbove: Pair<ZonedDateTime, ChronoUnit>? = null
		// From a copy, because the lines move down while this adds some.
		for ((index, original) in lines.toList().withIndex()) {
			val line = original.unformattedString
			val type = CountdownTypes.entries.find { it.match in line } ?: continue
			if (type == CountdownTypes.CALENDARDETAILS && !itemName.startsWith("Day ")) continue
			val countdown = parse(line) ?: continue
			var precision = countdown.precision
			val end = if (type.isRelative || type.isUpcoming && startAbove != null) {
				val (start, startPrecision) = startAbove ?: continue
				precision = maxOf(precision, startPrecision)
				countdown.endsAt(start)
			} else if (type.isUpcoming) {
				precision = ChronoUnit.MINUTES
				countdown.endsAt(now)
			} else steady(itemName to index, line, countdown, now)
			startAbove = if (type.isStart) end to precision else null
			val position = lines.indexOfFirst { it === original } + 1
			if (lines.getOrNull(position)?.let(::isDateOfOtherMod) == true) continue
			lines.add(position, describe(type.label, precision, end, now))
		}
	}

	/** Skyblocker writes a date below the events in the calendar. */
	private fun isDateOfOtherMod(line: Component): Boolean =
		line.style.isItalic && line.style.color == TextColor.fromLegacyFormat(ChatFormatting.DARK_GRAY)
}
