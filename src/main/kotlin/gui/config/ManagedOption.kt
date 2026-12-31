package moe.nea.firmament.gui.config

import kotlinx.serialization.json.JsonElement
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.data.ManagedConfig

class ManagedOption<T : Any>(
	val element: ManagedConfig,
	val propertyName: String,
	val default: () -> T,
	val handler: ManagedConfig.OptionHandler<T>
) : ReadWriteProperty<Any?, T> {
	/** "group.option", the way it is written in the [moe.nea.firmament.gui.window.Catalogue]. */
	val id = "${element.name}.$propertyName"
	val rawLabelText = "firmament.config.$id"
	val labelText: Component = Component.translatable(rawLabelText)

	/** One short sentence, for the options whose name does not say it all. */
	val description: Component? get() = extraText("description")

	/** More words under which the search finds this. */
	val searchWords: String get() = extraText("search")?.string.orEmpty()

	/** What stands on the button of a [ClickHandler]. */
	val buttonText: Component get() = extraText("button") ?: labelText

	/** What stands in the text field of a [StringHandler] while it is empty. */
	val hint: Component? get() = extraText("hint")

	/** A text is only taken apart once, however often it is drawn. */
	private val extraTexts = HashMap<String, Component>()

	private fun extraText(kind: String): Component? {
		element.liveText(this, kind)?.let { return it }
		val key = "$rawLabelText.$kind"
		return if (Language.getInstance().has(key)) extraTexts.getOrPut(key) { Component.translatable(key) } else null
	}

	private var currentValue: T? = null

	/** Whether the player picked this value. Only those are saved, everything else follows [default]. */
	var isChosen = false
		private set

	var value: T
		get() = currentValue ?: default()
		set(value) {
			currentValue = value
			isChosen = value != default()
			element.markDirty()
			element.onChange(this)
		}

	/** Back to the start value. */
	fun reset() {
		value = default()
	}

	override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
		this.value = value
	}

	override fun getValue(thisRef: Any?, property: KProperty<*>): T {
		return value
	}

	/** @param saved null if nothing is saved for this option */
	fun load(saved: JsonElement?) {
		val chosen = try {
			saved?.let(handler::fromJson)
		} catch (e: Exception) {
			ErrorUtil.logError("Could not read the saved value of $id. It goes back to its start value.", e)
			null
		}
		isChosen = chosen != null
		currentValue = chosen ?: default()
		element.onChange(this)
	}

	fun toJson(): JsonElement? {
		return if (isChosen) handler.toJson(value) else null
	}
}
