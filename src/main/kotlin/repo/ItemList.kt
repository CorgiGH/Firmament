package moe.nea.firmament.repo

import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import net.fabricmc.loader.api.FabricLoader
import moe.nea.firmament.util.OtherMods
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.DataHolder
import moe.nea.firmament.util.tr

/** Which list of items stands next to the inventory. The REI part of the mod fills it. */
object ItemList {
	/** The settings and the data that a list was made from. */
	data class Source(val choice: ItemListChoice, val groups: Boolean, val dataVersion: Int)

	enum class Content {
		/** Nothing of ours. */
		NONE,

		/** The list of another mod. Only the pages that it does not have are ours. */
		OTHER_MOD,

		/** All items with all pages. */
		OURS,
	}

	@Serializable
	data class Data(
		/** How often the player has looked up an item. */
		var lookUps: Int = 0,
		/** Whether the player wants to hear no more about the mod that is missing for the list. */
		var knowsMissingMod: Boolean = false,
	)

	@Config
	object DConfig : DataHolder<Data>(serializer(), "item-list", ::Data)

	val hasViewer = FabricLoader.getInstance().isModLoaded("roughlyenoughitems")

	/** What the list in use was made from. Null for the list of the normal game. */
	@Volatile
	var source: Source? = null

	@Volatile
	var content = Content.NONE

	/** Whether the list is being filled. Until that is done there is none. */
	@Volatile
	var isBeingMade = false

	/** The player can hide the list with a key. */
	var isHidden = false

	enum class Side { LEFT, RIGHT }

	/** Where the list stands, next to the window in the middle. */
	var side = Side.RIGHT

	/** Null when there is none to be seen. */
	val shownAt: Side? get() = side.takeIf { hasViewer && !isHidden }

	/** Whether another mod fills the list, as seen the last time on SkyBlock. */
	@Volatile
	var filledByOtherMod: Boolean? = null

	/** What the list should be made from right now. Null for the list of the normal game. */
	fun wanted(): Source? {
		val choice = RepoManager.TConfig.itemList
		if (!SBData.isOnSkyblock || choice == ItemListChoice.OFF) return null
		return Source(choice, RepoManager.TConfig.itemGroups, RepoManager.dataVersion)
	}

	private val standsBack: Boolean
		get() = RepoManager.TConfig.itemList == ItemListChoice.AUTOMATIC
			&& (filledByOtherMod ?: OtherMods.installed("skyblocker"))

	/** What the player reads in the place of the list as long as there is none. */
	val whyMissing: String?
		get() = when {
			!hasViewer || isHidden || wanted() == null -> null
			// The other mod has data of its own. Whose list it will be is only known once it is made.
			standsBack && filledByOtherMod == true -> loading.takeIf { isBeingMade }
			!RepoManager.itemData.loaded -> RepoManager.itemData.firstTime
			isBeingMade || source != wanted() -> loading
			else -> null
		}

	private val loading: String get() = tr("firmament.item-list.loading", "Loading the item list…").string

	/** What the choice in the settings means at the moment. */
	val sentence: String
		get() = when {
			RepoManager.TConfig.itemList == ItemListChoice.OFF ->
				tr("firmament.item-list.off", "This mod leaves the list alone.").string
			standsBack -> tr(
				"firmament.item-list.other-mod",
				"Skyblocker's list stays. This mod adds essence upgrades, mob drops and reforges to it."
			).string
			else -> tr("firmament.item-list.ours", "All SkyBlock items with their recipes.").string
		}
}
