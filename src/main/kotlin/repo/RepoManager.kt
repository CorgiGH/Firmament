package moe.nea.firmament.repo

import com.google.gson.JsonObject
import io.github.moulberry.repo.NEURepository
import io.github.moulberry.repo.NEURepositoryException
import io.github.moulberry.repo.data.NEUItem
import io.github.moulberry.repo.data.NEURecipe
import io.github.moulberry.repo.data.Rarity
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.minutes
import net.minecraft.network.chat.Component
import moe.nea.firmament.Firmament
import moe.nea.firmament.Firmament.logger
import moe.nea.firmament.events.ReloadRegistrationEvent
import moe.nea.firmament.gui.config.ManagedOption
import moe.nea.firmament.util.ErrorUtil
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.TestUtil
import moe.nea.firmament.util.TimeMark
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig

object RepoManager {
	@Config
	object TConfig : ManagedConfig("repo") {
		val itemList by choice("item-list") { ItemListChoice.AUTOMATIC }
		val itemGroups by toggle("item-groups") { true }
		val redownload by button("redownload") { launchUpdate() }

		var username by debugOnly(string("username") { "NotEnoughUpdates" })
		var reponame by debugOnly(string("reponame") { "NotEnoughUpdates-REPO" })
		var branch by debugOnly(string("branch") { "master" })
		val reset by debugOnly(button("reset") {
			username = "NotEnoughUpdates"
			reponame = "NotEnoughUpdates-REPO"
			branch = "master"
			markDirty()
		})
		val reload by debugOnly(button("reload") {
			Firmament.coroutineScope.launch(Dispatchers.IO) { reloadSync() }
		})

		override fun liveText(option: ManagedOption<*>, kind: String): Component? = when (option.propertyName to kind) {
			"item-list" to "description" -> Component.literal(ItemList.sentence)
			"redownload" to "description" -> Component.literal(itemData.sentence)
			"redownload" to "button" -> Component.literal(itemData.button)
			else -> null
		}
	}

	/** Where the item data stands. */
	@Volatile
	var itemData = ItemData()
		private set

	/** Goes up whenever other data has been read. */
	@Volatile
	var dataVersion = 0
		private set

	val essenceRecipeProvider = EssenceRecipeProvider()
	val recipeCache = BetterRepoRecipeCache(essenceRecipeProvider, ReforgeStore)
	val miningData = MiningRepoData()
	val overlayData = ModernOverlaysData()
	val enchantedBookCache = EnchantedBookCache()
	val enchantData = EnchantData()

	fun makeNEURepository(path: Path): NEURepository {
		return NEURepository.of(path).apply {
			registerReloadListener(overlayData)
			registerReloadListener(ItemCache)
			registerReloadListener(RepoItemTypeCache)
			registerReloadListener(ExpLadders)
			registerReloadListener(ItemNameLookup)
			registerReloadListener(ReforgeStore)
			registerReloadListener(essenceRecipeProvider)
			registerReloadListener(recipeCache)
			registerReloadListener(miningData)
			registerReloadListener(enchantedBookCache)
			registerReloadListener(enchantData)
			ReloadRegistrationEvent.publish(ReloadRegistrationEvent(this))
		}
	}

	lateinit var neuRepo: NEURepository
		private set

	fun getAllRecipes() = neuRepo.items.items.values.asSequence().flatMap { it.recipes }

	fun getRecipesFor(skyblockId: SkyblockId): Set<NEURecipe> = recipeCache.recipes[skyblockId] ?: setOf()
	fun getUsagesFor(skyblockId: SkyblockId): Set<NEURecipe> = recipeCache.usages[skyblockId] ?: setOf()

	fun getNEUItem(skyblockId: SkyblockId): NEUItem? = neuRepo.items.getItemBySkyblockId(skyblockId.neuItem)

	/** The file of an item as it is, for what a [NEUItem] leaves out. */
	fun getItemFile(skyblockId: SkyblockId): JsonObject? =
		runCatching { neuRepo.file("items/$skyblockId.json")?.json(JsonObject::class.java) }.getOrNull()

	/** Looks for newer data in the background, or fetches it again in any case with [force]. */
	fun launchUpdate(force: Boolean = false, branch: String = TConfig.branch) {
		if (itemData.work != null) return
		Firmament.coroutineScope.launch(Dispatchers.IO) { update(force, branch) }
	}

	private val updating = Mutex()

	private suspend fun update(force: Boolean = false, branch: String = TConfig.branch) = updating.withLock {
		itemData = itemData.copy(work = ItemData.Work.Asking, failed = false, offline = false)
		itemData = try {
			val repo = "${TConfig.username}/${TConfig.reponame}"
			val exchanged = RepoDownloadManager.downloadUpdate(force || !itemData.loaded, repo, branch) {
				itemData = itemData.copy(work = it)
			}
			if (exchanged) reloadSync()
			itemData.copy(work = null, checkedAt = TimeMark.now(), failed = !itemData.loaded)
		} catch (e: CancellationException) {
			throw e
		} catch (e: Exception) {
			logger.warn("Could not update the item data", e)
			itemData.copy(work = null, failed = true, offline = e.isSilence)
		}
	}

	/** What is on the disk comes first, then the look for something newer, until that has worked once. */
	private suspend fun start() {
		if (RepoDownloadManager.hasData()) reloadSync()
		update()
		var pause = 1.minutes
		while (itemData.failed) {
			delay(pause)
			// The player may have pressed the button in the meantime.
			if (itemData.failed) update()
			pause = if (pause < 5.minutes) 5.minutes else 15.minutes
		}
	}

	fun reloadForTest(from: Path) {
		neuRepo = makeNEURepository(from)
		reloadSync()
	}

	fun reloadSync() {
		try {
			logger.info("Repo reload started.")
			neuRepo.reload()
			logger.info("Repo reload completed.")
		} catch (exc: NEURepositoryException) {
			ErrorUtil.softError("Failed to reload repository", exc)
		}
		itemData = itemData.copy(loaded = !neuRepo.items.items.isNullOrEmpty(), from = RepoDownloadManager.fetchedOn())
		dataVersion++
	}

	private var wasInitialized = false
	fun initialize() {
		if (wasInitialized) return
		wasInitialized = true
		System.getProperty("firmament.testrepo")?.let { compTimeRepo ->
			reloadForTest(Path.of(compTimeRepo))
			return
		}
		neuRepo = makeNEURepository(RepoDownloadManager.repoSavedLocation)
		Firmament.coroutineScope.launch(Dispatchers.IO) { start() }
	}

	init {
		if (TestUtil.isInTest) {
			initialize()
		}
	}

	fun getPotentialStubPetData(skyblockId: SkyblockId): PetData? {
		val parts = skyblockId.neuItem.split(";")
		if (parts.size != 2) {
			return null
		}
		val (petId, rarityIndex) = parts
		if (!rarityIndex.all { it.isDigit() }) {
			return null
		}
		val intIndex = rarityIndex.toInt()
		if (intIndex !in Rarity.entries.indices) return null
		if (petId !in neuRepo.constants.petNumbers) return null
		return PetData(Rarity.entries[intIndex], petId, 0.0, true)
	}

	fun getRepoRef(): String {
		return "${TConfig.username}/${TConfig.reponame}#${TConfig.branch}"
	}
}
