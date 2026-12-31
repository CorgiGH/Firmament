package moe.nea.firmament.features.misc

import com.mojang.brigadier.arguments.IntegerArgumentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import moe.nea.firmament.Firmament
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.commands.DurationArgumentType
import moe.nea.firmament.commands.RestArgumentType
import moe.nea.firmament.commands.get
import moe.nea.firmament.commands.thenArgument
import moe.nea.firmament.commands.thenExecute
import moe.nea.firmament.events.CommandEvent
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.util.CommonSoundEffects
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.MinecraftDispatcher
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.clickCommand
import moe.nea.firmament.util.red
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.white
import moe.nea.firmament.util.yellow

object TimerFeature {
	data class Timer(
		val start: TimeMark,
		val duration: Duration,
		val name: String,
		val timerId: Int,
	) {
		fun timeLeft() = (duration - start.passedTime()).coerceAtLeast(0.seconds)
		fun isDone() = start.passedTime() >= duration
	}

	val timers = mutableListOf<Timer>()
	private var createTimerId = 0

	/** "5 minute timer", "1 hour 30 minute timer": what a timer without a name is called. */
	fun defaultName(duration: Duration): String =
		duration.toComponents { hours, minutes, seconds, _ ->
			listOf(hours to "hour", minutes to "minute", seconds to "second")
				.filter { it.first.toLong() > 0 }
				.joinToString(" ") { "${it.first} ${it.second}" }
		} + " timer"

	/** "4:32" or "1:04:32", rounded up so that it never shows 0:00 while running. */
	fun countdown(left: Duration): String {
		val total = ceil(left.toDouble(DurationUnit.SECONDS)).toLong()
		val seconds = (total % 60).toString().padStart(2, '0')
		val minutes = total / 60 % 60
		return if (total < 3600) "$minutes:$seconds"
		else "${total / 3600}:${minutes.toString().padStart(2, '0')}:$seconds"
	}

	@Subscribe
	fun tick(event: TickEvent) {
		timers.removeAll {
			if (!it.isDone()) return@removeAll false
			MC.sendChat(tr("firmament.timer.finished", "${it.name} is done!").yellow())
			Firmament.coroutineScope.launch {
				withContext(MinecraftDispatcher) {
					repeat(5) {
						CommonSoundEffects.playSuccess()
						delay(0.2.seconds)
					}
				}
			}
			true
		}
	}

	/** One line per running timer in the bottom right corner, above the lines that start out there up to "Sprint". */
	@Subscribe
	fun onHud(event: HudRenderEvent) {
		val graphics = event.context
		var y = graphics.guiHeight() - 72
		for (timer in timers.sortedBy { it.timeLeft() }) {
			val text = "${timer.name} ${countdown(timer.timeLeft())}"
			graphics.text(MC.font, text, graphics.guiWidth() - MC.font.width(text) - 4, y, Theme.TEXT, true)
			y -= Theme.LINE_HEIGHT
		}
	}

	fun startTimer(duration: Duration, name: String) {
		val timerId = createTimerId++
		timers.add(Timer(TimeMark.now(), duration, name, timerId))
		MC.sendChat(
			tr("firmament.timer.start", "$name started: ${countdown(duration)}.").white()
				.append(" ")
				.append(tr("firmament.timer.cancelbutton", "[Stop timer]").red().clickCommand("/firm cleartimer $timerId"))
		)
	}

	fun clearTimer(timerId: Int) {
		val timer = timers.find { it.timerId == timerId }
		if (timer == null) {
			MC.sendChat(tr("firmament.timer.cancel.fail", "That timer is already over.").red())
		} else {
			timers.remove(timer)
			MC.sendChat(tr("firmament.timer.cancel.done", "Stopped ${timer.name}.").white())
		}
	}

	@Subscribe
	fun onCommands(event: CommandEvent.SubCommand) {
		event.subcommand("cleartimer") {
			thenArgument("timerId", IntegerArgumentType.integer(0)) { timerId ->
				thenExecute {
					clearTimer(this[timerId])
				}
			}
			thenExecute {
				timers.map { it.timerId }.forEach {
					clearTimer(it)
				}
			}
		}
		event.subcommand("timer") {
			thenExecute {
				MC.sendChat(tr("firmament.timer.explain", "Type a time and a name, for example /firm timer 5m Pie"))
			}
			thenArgument("time", DurationArgumentType) { duration ->
				thenExecute {
					startTimer(this[duration], defaultName(this[duration]))
				}
				thenArgument("message", RestArgumentType) { message ->
					thenExecute {
						startTimer(this[duration], this[message])
					}
				}
			}
		}
	}
}
