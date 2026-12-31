package moe.nea.firmament.repo

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.tr

/** Where the item data stands. The row in the settings and the box next to the inventory show this and nothing else. */
data class ItemData(
	/** Whether there is data to work with. */
	val loaded: Boolean = false,
	/** The day on which that data was fetched. */
	val from: LocalDate? = null,
	val work: Work? = null,
	/** Whether the last look for something newer went wrong. */
	val failed: Boolean = false,
	/** Whether that was because nobody answered. */
	val offline: Boolean = false,
	/** When the data was last known to be the newest. */
	val checkedAt: TimeMark = TimeMark.farPast(),
) {
	/** What is being done right now. */
	sealed interface Work {
		data object Asking : Work
		data class Downloading(val bytes: Long) : Work
		data class Unpacking(val percent: Int) : Work
	}

	/** How far it is, for example "12 MB" or "43%". The size of the download is not known beforehand. */
	private val progress: String
		get() = when (work) {
			is Work.Downloading -> " ${work.bytes / 1_000_000} MB"
			is Work.Unpacking -> " ${work.percent}%"
			else -> ""
		}

	/** What the player reads about it in the settings. */
	val sentence: String
		get() = when {
			!loaded -> firstTime
			work != null || checkedAt == TimeMark.farPast() && !failed ->
				tr("firmament.item-data.updating", "Getting the newest item list…").string
			failed -> tr("firmament.item-data.kept", "Could not update. The list from ${day(from)} stays in use.").string
			else -> tr("firmament.item-data.up-to-date", "Up to date, checked ${ago(checkedAt.passedTime())}.").string
		}

	/** What the player reads as long as there has never been any data. */
	val firstTime: String
		get() = when {
			work is Work.Unpacking -> tr("firmament.item-data.almost", "Almost done…$progress").string
			failed && work == null ->
				if (offline) tr("firmament.item-data.failed", "Could not get the item list. Is the internet on?").string
				else tr("firmament.item-data.refused", "Could not get the item list. The mod keeps trying.").string
			else -> tr("firmament.item-data.getting", "Getting the item list…$progress").string
		}

	/** The button that belongs to [sentence]. */
	val button: String
		get() = when {
			work != null -> tr("firmament.item-data.button.updating", "Updating…$progress").string
			!canUpdate -> tr("firmament.item-data.button.done", "Up to date").string
			!loaded -> tryAgain
			else -> tr("firmament.item-data.button.update", "Update now").string
		}

	/** Whether pressing the button does something. */
	val canUpdate: Boolean get() = work == null && (failed || checkedAt.passedTime() > 3.seconds)

	companion object {
		val tryAgain: String get() = tr("firmament.item-data.button.again", "Try again").string

		private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

		private fun day(date: LocalDate?): String =
			date?.format(dayFormat) ?: tr("firmament.item-data.last-time", "last time").string

		fun ago(time: Duration): String = when {
			time < 1.minutes -> tr("firmament.item-data.just-now", "just now").string
			time.inWholeHours < 1 -> tr("firmament.item-data.minutes-ago", "${time.inWholeMinutes} min ago").string
			time.inWholeDays < 1 -> tr("firmament.item-data.hours-ago", "${time.inWholeHours} h ago").string
			time.inWholeDays < 2 -> tr("firmament.item-data.day-ago", "a day ago").string
			else -> tr("firmament.item-data.days-ago", "${time.inWholeDays} days ago").string
		}
	}
}
