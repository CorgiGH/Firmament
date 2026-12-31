package moe.nea.firmament.features.world

import io.github.moulberry.repo.constants.Islands
import me.shedaniel.math.Color
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.core.BlockPos
import net.minecraft.core.Position
import net.minecraft.core.Vec3i
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.AABB
import moe.nea.firmament.Firmament
import moe.nea.firmament.util.center
import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.HudRenderEvent
import moe.nea.firmament.events.SkyblockServerUpdateEvent
import moe.nea.firmament.events.TickEvent
import moe.nea.firmament.events.WorldRenderLastEvent
import moe.nea.firmament.gui.window.Theme
import moe.nea.firmament.keybindings.WindowKey
import moe.nea.firmament.repo.RepoManager
import moe.nea.firmament.util.CommonSoundEffects
import moe.nea.firmament.util.FirmFormatters
import moe.nea.firmament.util.MC
import moe.nea.firmament.util.SBData
import moe.nea.firmament.util.SkyBlockIsland
import moe.nea.firmament.util.WarpUtil
import moe.nea.firmament.util.render.RenderInWorldContext
import moe.nea.firmament.util.tr

object NavigationHelper {
    var targetWaypoint: NavigableWaypoint? = null
        set(value) {
            field = value
            if (value != null) RouteRunner.stop()
            recalculateRoute()
        }

    var nextTeleporter: Islands.Teleporter? = null
        private set

    val Islands.Teleporter.toIsland get() = SkyBlockIsland.forMode(this.getTo())
    val Islands.Teleporter.fromIsland get() = SkyBlockIsland.forMode(this.getFrom())
    val Islands.Teleporter.blockPos get() = BlockPos(x.toInt(), y.toInt(), z.toInt())

    @Subscribe
    fun onWorldSwitch(event: SkyblockServerUpdateEvent) {
        recalculateRoute()
    }

    fun recalculateRoute() {
        val tp = targetWaypoint
        val currentIsland = SBData.skyblockLocation
        if (tp == null || currentIsland == null) {
            nextTeleporter = null
            return
        }
        val route = findRoute(currentIsland, tp.island, mutableSetOf())
        nextTeleporter = route?.get(0)
    }

    private fun findRoute(
        fromIsland: SkyBlockIsland,
        targetIsland: SkyBlockIsland,
        visitedIslands: MutableSet<SkyBlockIsland>
    ): MutableList<Islands.Teleporter>? {
        var shortestChain: MutableList<Islands.Teleporter>? = null
        for (it in RepoManager.neuRepo.constants.islands?.teleporters ?: return null) {
            if (it.toIsland in visitedIslands) continue
            if (it.fromIsland != fromIsland) continue
            if (it.toIsland == targetIsland) return mutableListOf(it)
            visitedIslands.add(fromIsland)
            val nextRoute = findRoute(it.toIsland, targetIsland, visitedIslands) ?: continue
            nextRoute.add(0, it)
            if (shortestChain == null || shortestChain.size > nextRoute.size) {
                shortestChain = nextRoute
            }
            visitedIslands.remove(fromIsland)
        }
        return shortestChain
    }


    @Subscribe
    fun onMovement(event: TickEvent) { // TODO: add a movement tick event maybe?
        val tp = targetWaypoint ?: return
        if (!Places.isHere(tp.island.locrawMode, tp.lobby)) return
        if ((Places.distance(tp.position) ?: return) < 5) {
            targetWaypoint = null
            CommonSoundEffects.playDing()
        }
    }

    @Subscribe
    fun drawWaypoint(event: WorldRenderLastEvent) {
        val tp = targetWaypoint ?: return
        val here = Places.isHere(tp.island.locrawMode, tp.lobby)
        val nt = nextTeleporter
        RenderInWorldContext.renderInWorld(event) {
            if (here) {
                beam(tp.position, tp.color)
                // Places and spots of friends have their own name tags.
                if (tp is NavigableWaypoint.NPCWaypoint) waypoint(tp.position, Component.literal(tp.name))
            } else if (nt != null) {
                beam(nt.blockPos, tp.color)
                waypoint(nt.blockPos,
                         tr("firmament.places.portal", "Portal to ${PlaceText.islandName(nt.toIsland.locrawMode)}"))
            }
        }
    }

    fun RenderInWorldContext.beam(pos: BlockPos, color: Int) {
        box(
            AABB(pos.x + .4, pos.y.toDouble(), pos.z + .4, pos.x + .6, pos.y + 120.0, pos.z + .6),
            Color.ofOpaque(color).color and 0x00FFFFFF or (0xA0 shl 24),
        )
    }

    /** Whether the way begins with a warp. The button for that stands on the Places page, which the window key opens then. */
    val startsWithWarp: Boolean
        get() = targetWaypoint?.let { SBData.isOnSkyblock && !Places.onIsland(it.island.locrawMode) && it.canWarp } == true

    /** [arrow] is one of [PlaceText.arrow], where the way can be shown. */
    data class TopLine(val text: String, val color: Int, val arrow: Int? = null)

    /** The one line at the top that says where to. Null while nothing is shown. */
    fun topLine(): TopLine? {
        if (!SBData.isOnSkyblock) return null
        val tp = targetWaypoint ?: return RouteRunner.topLine()
        val island = tp.island.locrawMode
        if (Places.isHere(island, tp.lobby)) {
            val player = MC.player ?: return null
            val to = tp.position.center()
            val arrow = PlaceText.arrow(to.x - player.x, to.z - player.z, player.yRot)
            val distance = FirmFormatters.formatDistance(player.position().distanceTo(to))
            return TopLine("${tp.name}  $distance", tp.color, arrow)
        }
        val where = PlaceText.islandName(island)
        val text = if (tp.needsVisit) {
            tr("firmament.places.visit", "${tp.name} is on their own island. Visit them to get there.")
        } else if (Places.onIsland(island)) {
            tr("firmament.places.other-lobby", "${tp.name} is in another $where lobby. Ask for a party warp.")
        } else if (startsWithWarp) {
            WindowKey.key.named { tr("firmament.places.other-island", "${tp.name} is in the $where. Press $it, then Warp.") }
                ?: tr("firmament.places.other-island.no-key", "${tp.name} is in the $where. Open Places to warp.")
        } else {
            val portal = nextTeleporter
            if (portal != null) {
                val next = PlaceText.islandName(portal.toIsland.locrawMode)
                tr("firmament.places.take-portal", "Take the portal to the $next")
            } else {
                if (RepoManager.itemData.loaded) tr("firmament.places.no-warp", "${tp.name} is in the $where. No warp goes there.")
                else tr("firmament.places.no-warps-yet", "${tp.name} is in the $where. The list of warps is still missing.")
            }
        }
        return TopLine(text.string.replace("the The ", "the "), tp.color)
    }

    /** All eight arrows side by side. The font of the game has the diagonal ones at half the size, hardly to be seen. */
    private val arrows = Firmament.identifier("textures/gui/window/arrows.png")

    @Subscribe
    fun drawTopLine(event: HudRenderEvent) {
        val (text, color, arrow) = topLine() ?: return
        val arrowWidth = if (arrow == null) 0 else 13
        val width = arrowWidth + MC.font.width(text) + 10
        val x = (event.context.guiWidth() - width) / 2
        // Under the boss bar, which most of SkyBlock shows.
        val y = 24
        event.context.fill(x, y, x + width, y + 13, 0xC0141228.toInt())
        event.context.fill(x, y + 12, x + width, y + 13, color or (0xFF shl 24))
        if (arrow != null) event.context.blit(RenderPipelines.GUI_TEXTURED, arrows, x + 5, y + 1, arrow * 9F, 0F, 9, 9, 72, 9)
        event.context.text(MC.font, text, x + 5 + arrowWidth, y + 2, Theme.TEXT, true)
    }

    /** Warps as close as possible to the target and keeps showing the way. */
    fun tryWarpNear() {
        val tp = targetWaypoint ?: return
        WarpUtil.teleportToNearestWarp(tp.island, tp.position.asPositionView())
    }

}

fun Vec3i.asPositionView(): Position {
    return object : Position {
        override fun x(): Double {
            return this@asPositionView.x.toDouble()
        }

        override fun y(): Double {
            return this@asPositionView.y.toDouble()
        }

        override fun z(): Double {
            return this@asPositionView.z.toDouble()
        }
    }
}
