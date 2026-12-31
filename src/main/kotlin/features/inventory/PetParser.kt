package moe.nea.firmament.features.inventory

import java.util.regex.Matcher
import net.minecraft.network.chat.Component
import moe.nea.firmament.repo.ExpLadders
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.ItemCache.asItemStack
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.formattedString
import moe.nea.firmament.util.mc.LazyItemStack
import moe.nea.firmament.util.mc.lazy
import moe.nea.firmament.util.parseShortNumber
import moe.nea.firmament.util.petData
import moe.nea.firmament.util.skyblock.Rarity
import moe.nea.firmament.util.titleCase

object PetParser {
	private val petNamePattern = " §7\\[Lvl (\\d{1,3})] §([fa956d])([\\w\\s]+)".toPattern()
	private val petItemPattern = " (§[fa956dbc4][\\s\\w]+)".toPattern()
	private val petExpPattern = " §e((?:\\d{1,3}[,.]?)+\\d*[kM]?)§6\\/§e((?:\\d{1,3}[,.]?)+\\d*[kM]?) XP §6\\(\\d+(?:.\\d+)?%\\)".toPattern()
	private val isMaxLevelPattern = " §bMAX LEVEL".toPattern()
	private val petOverflowExpPattern = " §6\\+§e((?:\\d{1,3}[,.])+\\d*[kM]?) XP".toPattern()
	private val katPattern = " Kat:.*".toPattern()

	val reversePetColourMap = mapOf(
		"f" to Rarity.COMMON,
		"a" to Rarity.UNCOMMON,
		"9" to Rarity.RARE,
		"5" to Rarity.EPIC,
		"6" to Rarity.LEGENDARY,
		"d" to Rarity.MYTHIC
	)

	val found = HashMap<String, Matcher>()

	@OptIn(ExpensiveItemCacheApi::class)
	fun parsePetChatMessage(name: String, rarityCode: String, level: Int) : ParsedPet? {
		val petId = name.uppercase().replace(" ", "_")
		val petRarity = reversePetColourMap[rarityCode] ?: Rarity.COMMON

		val neuRarity = petRarity.neuRepoRarity ?: return null
		val expLadder = ExpLadders.getExpLadder(petId, neuRarity)

		val currentExp = 0.0
		val expForNextLevel = expLadder.getPetExpForLevel(level + 1).toDouble() -
			expLadder.getPetExpForLevel(level).toDouble()

		val totalExpBeforeLevel = expLadder.getPetExpForLevel(level).toDouble()
		val totalExp = totalExpBeforeLevel + currentExp
		val maxLevel = RepoManager.neuRepo.constants.petLevelingData.petLevelingBehaviourOverrides[petId]?.maxLevel ?: 100
		val expForMax = expLadder.getPetExpForLevel(maxLevel).toDouble()
		val petItemStack = lazy { RepoManager.neuRepo.items.items[petId + ";" + petRarity.ordinal].asItemStack() }

		return ParsedPet(
			name,
			petRarity,
			level,
			maxLevel,
			expLadder,
			currentExp,
			expForNextLevel,
			totalExp,
			totalExpBeforeLevel,
			expForMax,
			0.0,
			"Unknown",
			petItemStack,
			false
		)
	}

	@OptIn(ExpensiveItemCacheApi::class)
	fun parseTabWidget(lines: List<Component>): ParsedPet? {
		found.clear()
		for (line in lines.reversed()) {
			if (!found.containsKey("kat")) {
				val matcher = katPattern.matcher(line.formattedString())
				if (matcher.matches()) {
					found["kat"] = matcher
					continue
				}
			}
			if (!found.containsKey("exp") && !found.containsKey("max-level")) {
				val expMatcher = petExpPattern.matcher(line.formattedString())
				if (expMatcher.matches()) {
					found["exp"] = expMatcher
					continue
				}
				val levelMatcher = isMaxLevelPattern.matcher(line.formattedString())
				if (levelMatcher.matches()) {
					found["max-level"] = levelMatcher
					continue
				}
			}
			if (!found.containsKey("exp")) {
				val matcher = petOverflowExpPattern.matcher(line.formattedString())
				if (matcher.matches()) {
					found["overflow"] = matcher
					continue
				}
			}
			if (!found.containsKey("item")) {
				val matcher = petItemPattern.matcher(line.formattedString())
				if (matcher.matches()) {
					found["item"] = matcher
					continue
				}
			}
			if (!found.containsKey("name")) {
				val matcher = petNamePattern.matcher(line.formattedString())
				if (matcher.matches()) {
					found["name"] = matcher
					continue
				}
			}
		}
		if (!found.containsKey("name")) return null

		val petName = titleCase(found.getValue("name").group(3))
		val petRarity = reversePetColourMap.getValue(found.getValue("name").group(2))
		val petId = petName.uppercase().replace(" ", "_")

		val petLevel = found.getValue("name").group(1).toInt()

		val neuRarity = petRarity.neuRepoRarity ?: return null
		val expLadder = ExpLadders.getExpLadder(petId, neuRarity)

		var currentExp = 0.0
		val expForNextLevel: Double
		if (found.containsKey("exp")) {
			currentExp = parseShortNumber(found.getValue("exp").group(1))
			expForNextLevel = parseShortNumber(found.getValue("exp").group(2))
		} else if (found.containsKey("max-level")) {
			currentExp = expLadder.getPetExpForLevel(petLevel).toDouble()
			expForNextLevel = 0.0
		} else {
			expForNextLevel = expLadder.getPetExpForLevel(petLevel + 1).toDouble() -
				expLadder.getPetExpForLevel(petLevel).toDouble()
		}

		val overflowExp: Double = if (found.containsKey("overflow"))
			parseShortNumber(found.getValue("overflow").group(1)) else 0.0

		val totalExpBeforeLevel = expLadder.getPetExpForLevel(petLevel).toDouble()
		val totalExp = totalExpBeforeLevel + currentExp
		val maxLevel = RepoManager.neuRepo.constants.petLevelingData.petLevelingBehaviourOverrides[petId]?.maxLevel ?: 100
		val expForMax = expLadder.getPetExpForLevel(maxLevel).toDouble()
		val petItemStack = lazy { RepoManager.neuRepo.items.items[petId + ";" + petRarity.ordinal].asItemStack() }


		var petItem = "Unknown"
		if (found.containsKey("item")) {
			petItem = found.getValue("item").group(1)
		}

		return ParsedPet(
			petName,
			petRarity,
			petLevel,
			maxLevel,
			expLadder,
			currentExp,
			expForNextLevel,
			totalExp,
			totalExpBeforeLevel,
			expForMax,
			overflowExp,
			petItem,
			petItemStack,
			false
		)
	}

	fun parsePetMenuSlot(stack: LazyItemStack) : ParsedPet? {
		val petData = stack.petData ?: return null
		val expData = petData.level
		val overflow = if (expData.expTotal - expData.expRequiredForMaxLevel > 0)
			(expData.expTotal - expData.expRequiredForMaxLevel).toDouble() else 0.0
		val petItem = if (stack.petData?.heldItem != null)
			RepoManager.neuRepo.items.items.getValue(stack.petData?.heldItem).displayName else "None"
		return ParsedPet(
			titleCase(petData.type),
			Rarity.fromNeuRepo(petData.tier) ?: Rarity.COMMON,
			expData.currentLevel,
			expData.maxLevel,
			ExpLadders.getExpLadder(petData.skyblockId.toString(), petData.tier),
			expData.expInCurrentLevel.toDouble(),
			expData.expRequiredForNextLevel.toDouble(),
			expData.expTotal.toDouble(),
			expData.expTotal.toDouble() - expData.expInCurrentLevel.toDouble(),
			expData.expRequiredForMaxLevel.toDouble(),
			overflow,
			petItem,
			lazy { stack },
			true
		)
	}
}

data class ParsedPet(
	val name: String,
	val rarity: Rarity,
	var level: Int,
	val maxLevel: Int,
	val expLadder: ExpLadders.ExpLadder?,
	var currentExp: Double,
	var expForNextLevel: Double,
	var totalExp: Double,
	var totalExpBeforeLevel: Double,
	val expForMax: Double,
	var overflowExp: Double,
	var petItem: String,
	var petItemStack: Lazy<LazyItemStack>,
	var isComplete: Boolean
) {
	fun update(other: ParsedPet) {
		// Update the pet data to reflect another instance (of itself)
		if (other.level > level) {
			level = other.level
			currentExp = other.currentExp
			expForNextLevel = other.expForNextLevel
			totalExp = other.totalExp
			totalExpBeforeLevel = other.totalExpBeforeLevel
			overflowExp = other.overflowExp
		} else {
			currentExp = other.currentExp
			expForNextLevel = other.expForNextLevel
			if (other.totalExp > totalExp) totalExp = other.totalExp
			if (other.totalExpBeforeLevel > totalExpBeforeLevel) totalExpBeforeLevel = other.totalExpBeforeLevel
			if (other.overflowExp > overflowExp) overflowExp = other.overflowExp
		}
		if (other.petItem != "Unknown") petItem = other.petItem
		isComplete = false
	}
}
