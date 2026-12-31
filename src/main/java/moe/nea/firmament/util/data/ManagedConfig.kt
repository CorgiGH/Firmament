package moe.nea.firmament.util.data

import io.github.notenoughupdates.moulconfig.ChromaColour
import org.joml.Vector2i
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.util.StringRepresentable
import moe.nea.firmament.Firmament
import moe.nea.firmament.gui.config.BooleanHandler
import moe.nea.firmament.gui.config.ChoiceHandler
import moe.nea.firmament.gui.config.ClickHandler
import moe.nea.firmament.gui.config.ColourHandler
import moe.nea.firmament.gui.config.DurationHandler
import moe.nea.firmament.gui.config.HudMeta
import moe.nea.firmament.gui.config.HudMetaHandler
import moe.nea.firmament.gui.config.HudPosition
import moe.nea.firmament.gui.config.HudSide
import moe.nea.firmament.gui.config.IntegerHandler
import moe.nea.firmament.gui.config.KeyBindingHandler
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.gui.config.StringHandler
import moe.nea.firmament.gui.config.storage.ConfigStorageClass
import moe.nea.firmament.keybindings.SavedKeyBinding
import moe.nea.firmament.util.collections.InstanceList

/**
 * @param isForDebugging makes all of these options [debugOnly]
 */
abstract class ManagedConfig(
	override val name: String,
	@Suppress("UNUSED_PARAMETER") category: Category? = null,
	private val isForDebugging: Boolean = false,
) : IDataHolder<Unit>() {
	enum class Category {
		// Böse Kategorie, nicht benutzten lol
		MISC,
		CHAT,
		INVENTORY,
		ITEMS,
		MINING,
		GARDEN,
		EVENTS,
		INTEGRATIONS,
		META,
		DEV,
	}

	companion object {
		val allManagedConfigs = InstanceList<ManagedConfig>("ManagedConfig")

		/** Every setting of the mod, also the ones that no page shows. */
		fun everyOption(): List<ManagedOption<*>> = allManagedConfigs.getAll().flatMap { it.allOptions.values }

		/** @param id "group.option", see [ManagedOption.id] */
		fun findOption(id: String): ManagedOption<*>? =
			allManagedConfigs.getAll().find { it.name == id.substringBefore('.') }
				?.allOptions?.get(id.substringAfter('.'))
	}

	interface OptionHandler<T : Any> {
		fun toJson(element: T): JsonElement?
		fun fromJson(element: JsonElement): T
	}

	init {
		allManagedConfigs.getAll().forEach {
			require(it.name != name) { "Duplicate name '$name' used for config" }
		}
		allManagedConfigs.add(this)
	}

	override fun keys(): Collection<Unit> {
		return listOf(Unit)
	}

	override val storageClass: ConfigStorageClass
		get() = ConfigStorageClass.CONFIG

	override fun saveTo(key: Unit): JsonObject? {
		return buildJsonObject {
			allOptions.values.forEach {
				put(it.propertyName, it.toJson() ?: return@forEach)
			}
		}.takeIf { it.isNotEmpty() }
	}

	override fun loadFrom(key: Unit, saved: JsonElement?) {
		val options = saved?.jsonObject
		allOptions.values.forEach {
			it.load(options?.get(it.propertyName))
		}
	}

	/** In the order in which they stand in the code. */
	val allOptions = mutableMapOf<String, ManagedOption<*>>()

	protected fun <T : Any> option(
		propertyName: String,
		default: () -> T,
		handler: OptionHandler<T>
	): ManagedOption<T> {
		if (propertyName in allOptions) error("Cannot register the same name twice")
		val option = ManagedOption(this, propertyName, default, handler)
		allOptions[propertyName] = option
		return if (isForDebugging) debugOnly(option) else option
	}

	/** Without `-Dfirmament.debug=true` this option always has its start value, and is neither shown nor saved. */
	protected fun <T : Any> debugOnly(option: ManagedOption<T>): ManagedOption<T> {
		if (!Firmament.DEBUG) allOptions.remove(option.propertyName)
		return option
	}

	protected fun toggle(propertyName: String, default: () -> Boolean): ManagedOption<Boolean> {
		return option(propertyName, default, BooleanHandler)
	}

	protected fun colour(propertyName: String, default: () -> ChromaColour): ManagedOption<ChromaColour> {
		return option(propertyName, default, ColourHandler)
	}

	protected fun <E> choice(
		propertyName: String,
		enumClass: Class<E>,
		default: () -> E
	): ManagedOption<E> where E : Enum<E>, E : StringRepresentable {
		return option(propertyName, default, ChoiceHandler(enumClass, enumClass.enumConstants.toList()))
	}

	protected inline fun <reified E> choice(
		propertyName: String,
		noinline default: () -> E
	): ManagedOption<E> where E : Enum<E>, E : StringRepresentable {
		return choice(propertyName, E::class.java, default)
	}

	/**
	 * A text that says how things stand at the moment and takes the place of the translation.
	 *
	 * @param kind "description" for the sentence below the name, "button" for what stands on the button
	 */
	open fun liveText(option: ManagedOption<*>, kind: String): Component? = null

	/** Called after an option was loaded or changed. */
	open fun onChange(option: ManagedOption<*>) {
	}

	protected fun duration(
		propertyName: String,
		min: Duration,
		max: Duration,
		default: () -> Duration,
	): ManagedOption<Duration> {
		return option(propertyName, default, DurationHandler(min, max))
	}

	/**
	 * Something on the screen that the player can move.
	 *
	 * @param horizontal from which edge the x of [default] is measured
	 * @param vertical from which edge the y of [default] is measured
	 * @param enabled whether it is shown at all. Otherwise, the switch it belongs to in the catalogue decides.
	 * @param sample draws an example at the place of the box, for moving it
	 */
	protected fun position(
		propertyName: String,
		width: Int,
		height: Int,
		horizontal: HudSide = HudSide.START,
		vertical: HudSide = HudSide.START,
		enabled: (() -> Boolean)? = null,
		sample: (HudMeta.(GuiGraphicsExtractor) -> Unit)? = null,
		default: () -> Vector2i,
	): ManagedOption<HudMeta> {
		return option(propertyName, {
			val place = default()
			HudMeta(HudPosition(place.x(), place.y(), 1F, horizontal, vertical), width, height)
		}, HudMetaHandler(width, height, enabled, sample))
	}

	protected fun keyBinding(
		propertyName: String,
		default: () -> Int,
	): ManagedOption<SavedKeyBinding> = keyBindingWithOutDefaultModifiers(propertyName) {
		SavedKeyBinding.Companion.keyWithoutMods(default())
	}

	protected fun keyBindingWithOutDefaultModifiers(
		propertyName: String,
		default: () -> SavedKeyBinding,
	): ManagedOption<SavedKeyBinding> {
		return option(propertyName, default, KeyBindingHandler)
	}

	protected fun keyBindingWithDefaultUnbound(
		propertyName: String,
	): ManagedOption<SavedKeyBinding> {
		return keyBindingWithOutDefaultModifiers(propertyName) { SavedKeyBinding.Companion.unbound() }
	}

	protected fun integer(
		propertyName: String,
		min: Int,
		max: Int,
		default: () -> Int,
	): ManagedOption<Int> {
		return option(propertyName, default, IntegerHandler(min, max))
	}

	protected fun button(propertyName: String, runnable: () -> Unit): ManagedOption<Unit> {
		return option(propertyName, { }, ClickHandler(runnable))
	}

	protected fun string(propertyName: String, default: () -> String): ManagedOption<String> {
		return option(propertyName, default, StringHandler)
	}
}
