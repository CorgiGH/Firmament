package moe.nea.firmament.compat.rei

import java.util.stream.Stream
import me.shedaniel.rei.api.client.entry.renderer.EntryRenderer
import me.shedaniel.rei.api.common.entry.EntrySerializer
import me.shedaniel.rei.api.common.entry.EntryStack
import me.shedaniel.rei.api.common.entry.comparison.ComparisonContext
import me.shedaniel.rei.api.common.entry.type.EntryDefinition
import me.shedaniel.rei.api.common.entry.type.EntryType
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes
import net.minecraft.world.item.ItemStack
import net.minecraft.tags.TagKey
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import moe.nea.firmament.repo.ExpensiveItemCacheApi
import moe.nea.firmament.repo.ItemList
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.repo.SBItemStack
import moe.nea.firmament.util.SkyblockId
import moe.nea.firmament.util.mc.RequiresComponents

object SBItemEntryDefinition : EntryDefinition<SBItemStack> {
	@RequiresComponents
	@ExpensiveItemCacheApi
	private fun EntryStack<SBItemStack>.asItemEntry(): EntryStack<ItemStack> =
		EntryStack.of(VanillaEntryTypes.ITEM, value.asImmutableItemStack().upgrade())

	override fun equals(o1: SBItemStack, o2: SBItemStack, context: ComparisonContext): Boolean {
		return o1.skyblockId == o2.skyblockId && o1.getStackSize() == o2.getStackSize()
	}

	@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
	override fun cheatsAs(entry: EntryStack<SBItemStack>?, value: SBItemStack): ItemStack {
		return value.asImmutableItemStack().copiedUpgrade()
	}

	override fun getValueType(): Class<SBItemStack> = SBItemStack::class.java
	override fun getType(): EntryType<SBItemStack> = EntryType.deferred(FirmamentReiPlugin.SKYBLOCK_ITEM_TYPE_ID)

	override fun getRenderer(): EntryRenderer<SBItemStack> = NEUItemEntryRenderer

	override fun getSerializer(): EntrySerializer<SBItemStack> {
		return NEUItemEntrySerializer
	}

	override fun getTagsFor(entry: EntryStack<SBItemStack>?, value: SBItemStack?): Stream<out TagKey<*>>? {
		return Stream.empty()
	}

	/** The search asks for the names of all items at once. The plain name is enough for it. */
	@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
	override fun asFormattedText(entry: EntryStack<SBItemStack>, value: SBItemStack): Component {
		val neuItem = value.neuItem
		if (neuItem != null && !value.isWarm()) return Component.literal(neuItem.displayName)
		return VanillaEntryTypes.ITEM.definition.asFormattedText(entry.asItemEntry(), value.asImmutableItemStack().upgrade())
	}

	override fun hash(entry: EntryStack<SBItemStack>, value: SBItemStack, context: ComparisonContext): Long {
		// Repo items are immutable, and get replaced entirely when loaded from disk
		return value.skyblockId.hashCode() * 31L
	}

	override fun wildcard(entry: EntryStack<SBItemStack>?, value: SBItemStack): SBItemStack {
		return value.copy(
			stackSize = 1, petData = RepoManager.getPotentialStubPetData(value.skyblockId),
			stars = 0, extraLore = listOf(), reforge = null
		)
	}

	override fun normalize(entry: EntryStack<SBItemStack>?, value: SBItemStack): SBItemStack {
		return wildcard(entry, value)
	}

	override fun copy(entry: EntryStack<SBItemStack>?, value: SBItemStack): SBItemStack {
		return value
	}

	override fun isEmpty(entry: EntryStack<SBItemStack>?, value: SBItemStack): Boolean {
		return value.getStackSize() == 0
	}

	override fun getIdentifier(entry: EntryStack<SBItemStack>?, value: SBItemStack): Identifier {
		return value.skyblockId.identifier
	}

	/** REI writes the name of the mod that an item is from below its description. These are from no mod. */
	override fun getContainingNamespace(entry: EntryStack<SBItemStack>, value: SBItemStack): String? = null

	fun getEntry(sbItemStack: SBItemStack): EntryStack<SBItemStack> =
		EntryStack.of(this, sbItemStack)

	fun getEntry(skyblockId: SkyblockId): EntryStack<SBItemStack> = getEntry(SBItemStack(skyblockId))

	fun getEntry(stack: ItemStack): EntryStack<SBItemStack> =
		getEntry(SBItemStack(stack))
}

/** An item in the way in which the list in use knows it. The pages of other mods only look at normal stacks. */
@OptIn(ExpensiveItemCacheApi::class, RequiresComponents::class)
fun entryOf(item: SBItemStack): EntryStack<*> =
	if (ItemList.content == ItemList.Content.OTHER_MOD)
		EntryStack.of(VanillaEntryTypes.ITEM, item.asImmutableItemStack().copiedUpgrade())
	else SBItemEntryDefinition.getEntry(item)

/** The item behind an entry of our list or of the one of another mod. Null for everything that is not from SkyBlock. */
fun EntryStack<*>.asSkyBlockItem(): SBItemStack? {
	val item = when (val value = value) {
		is SBItemStack -> value
		is ItemStack -> SBItemStack(value)
		else -> null
	}
	return item?.takeUnless { it.skyblockId == SkyblockId.NULL }
}
