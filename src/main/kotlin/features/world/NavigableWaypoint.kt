package moe.nea.firmament.features.world

import io.github.moulberry.repo.data.NEUItem
import net.minecraft.core.BlockPos
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.WarpUtil
import moe.nea.firmament.util.removeColorCodes

abstract class NavigableWaypoint {
    abstract val name: String
    abstract val position: BlockPos
    abstract val island: SkyBlockIsland
    open val color: Int get() = Places.BLUE
    /** Only set where every lobby has another map. */
    open val lobby: String? get() = null
    /** On the own island of a friend. A warp would lead to the player's own. */
    open val needsVisit: Boolean get() = false
    val canWarp: Boolean get() = !needsVisit && WarpUtil.canWarp(island, position.asPositionView())

    data class NPCWaypoint(
        val item: NEUItem,
    ) : NavigableWaypoint() {
        override val name: String
            get() = item.displayName.removeColorCodes().removeSuffix(" (NPC)").removeSuffix(" (Rift NPC)")
        override val position: BlockPos
            get() = BlockPos(item.x, item.y, item.z)
        override val island: SkyBlockIsland
            get() = SkyBlockIsland.forMode(item.island)
    }

    /** A saved place or a spot of a friend. */
    data class Spot(
        override val name: String,
        override val position: BlockPos,
        override val island: SkyBlockIsland,
        override val color: Int,
        override val lobby: String? = null,
        override val needsVisit: Boolean = false,
    ) : NavigableWaypoint()
}
