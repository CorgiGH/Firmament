package moe.nea.firmament.apis

import kotlinx.serialization.Serializable
import moe.nea.firmament.util.SkyblockId

@Serializable
data class CollectionSkillData(
    val items: Map<CollectionType, CollectionInfo>
)

@Serializable
data class CollectionResponse(
    val success: Boolean,
    val collections: Map<String, CollectionSkillData>
)

@Serializable
data class CollectionInfo(
    val name: String,
    val maxTiers: Int,
    val tiers: List<CollectionTier>
)

@Serializable
data class CollectionTier(
    val tier: Int,
    val amountRequired: Long,
    val unlocks: List<String>,
)

@Serializable
@JvmInline
value class CollectionType(val string: String) {
    val skyblockId get() = SkyblockId(string.replace(":", "-").replace("MUSHROOM_COLLECTION", "HUGE_MUSHROOM_2"))
}
