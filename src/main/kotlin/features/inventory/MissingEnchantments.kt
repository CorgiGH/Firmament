// Current Issues: The repo is outdated and does not support maxLevel yet
// Check status at https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/issues/2311
package moe.nea.firmament.features.inventory

import kotlin.jvm.optionals.getOrNull
import net.minecraft.network.chat.Component
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ItemTooltipEvent
import moe.nea.firmament.repo.ItemOrder
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.data.Config
import moe.nea.firmament.util.data.ManagedConfig
import moe.nea.firmament.util.extraAttributes
import moe.nea.firmament.util.grey
import moe.nea.firmament.util.mc.accessor
import moe.nea.firmament.util.skyBlockUUIDString
import moe.nea.firmament.util.skyblock.ItemType
import moe.nea.firmament.util.tr
import moe.nea.firmament.util.unformattedString

object MissingEnchantments {
	fun itemTypeToEnchantKey(itemType: ItemType): String {
		return itemType.nonDungeonVariant.toString().replace(" ", "")
	}

	@Config
	object TConfig : ManagedConfig("missing-enchantments") {
		val enabled by toggle("enabled") { true }
	}

	private const val HIGHEST_LEVEL = 10

	/** The lists still have the old name of Looting. Items and books have the new one. */
	fun idOnItems(enchId: String): String = enchId.lowercase().let { if (it == "looting") "looting_new" else it }

	/** Some enchants start with level 3 or 5. The lists also name old ones that no book exists of any more. */
	fun enchantIdToText(enchId: String): String? = (1..HIGHEST_LEVEL)
		.firstNotNullOfOrNull { RepoManager.getNEUItem(SkyblockId("${enchId.uppercase()};$it")) }
		?.let { ItemOrder.splitLevel(ItemOrder.nameOf(it)).first }

	/**
	 * What could still go on an item.
	 *
	 * @param groups enchants that exclude each other. Once an item has one of them the others are not missing.
	 * @return one entry for each enchant that is missing, with all that are possible in its place
	 */
	fun findMissing(possible: Collection<String>, applied: Set<String>, groups: Collection<Set<String>>): List<List<String>> {
		val open = possible.filterTo(mutableListOf()) { enchant ->
			enchant !in applied && groups.none { enchant in it && it.any(applied::contains) }
		}
		val order = open.toList()
		val choices = groups.map { group -> open.filter { it in group }.also(open::removeAll) }
		return (choices.filter { it.isNotEmpty() } + open.map { listOf(it) }).sortedBy { order.indexOf(it.first()) }
	}

	private fun describe(choice: List<String>): String? {
		val names = choice.mapNotNull(::enchantIdToText)
		return when {
			names.size > 1 && choice.all { it.startsWith("ultimate_", ignoreCase = true) } ->
				tr("firmament.missing-enchants.ultimate", "an ultimate enchant").string
			names.size > 3 -> names.take(3).joinToString("/") + "/…"
			else -> names.joinToString("/").ifEmpty { null }
		}
	}

	private val rarityLine = "^(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY SPECIAL).*".toRegex()
	private const val MAX_WIDTH = 200

	@Subscribe
	fun onItemTooltip(event: ItemTooltipEvent) {
		if (!TConfig.enabled) return
		val item = event.stack.accessor()
		// Only real items have one of these. The others are pictures in menus and in the item list.
		if (item.skyBlockUUIDString == null) return
		val enchants = RepoManager.enchantData.allEnchants ?: return
		val type = ItemType.fromItemStack(item) ?: return
		val possible = enchants.availableEnchants[itemTypeToEnchantKey(type)] ?: return
		val applied = item.extraAttributes.getCompound("enchantments").getOrNull()?.keySet().orEmpty()
		val missing = findMissing(
			possible.map(::idOnItems),
			applied.mapTo(mutableSetOf(), ::idOnItems),
			enchants.enchantPools.map { pool -> pool.mapTo(mutableSetOf(), ::idOnItems) },
		).mapNotNull(::describe)
		if (missing.isEmpty()) return

		val lines = when {
			MC.instance.hasShiftDown() ->
				listOf(tr("firmament.missing-enchants.title", "Missing enchants:").grey()) + wrap(missing)
			missing.size == 1 -> listOf(tr("firmament.missing-enchants.one", "1 enchant missing (hold Shift)").grey())
			else -> listOf(tr("firmament.missing-enchants.many", "${missing.size} enchants missing (hold Shift)").grey())
		}
		val rarityIndex = event.lines.indexOfLast { it.unformattedString.matches(rarityLine) }
		event.lines.addAll(if (rarityIndex != -1) rarityIndex else event.lines.size, lines)
	}

	private fun wrap(names: List<String>): List<Component> {
		val lines = mutableListOf(names.first())
		for (name in names.drop(1)) {
			val longer = "${lines.last()}, $name"
			if (MC.font.width(longer) <= MAX_WIDTH) lines[lines.lastIndex] = longer
			else lines.add(name)
		}
		return lines.map { Component.literal(it).grey() }
	}
}
