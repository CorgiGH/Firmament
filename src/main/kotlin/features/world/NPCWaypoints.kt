package moe.nea.firmament.features.world

import moe.nea.firmament.annotations.Subscribe
import moe.nea.firmament.events.ReloadRegistrationEvent
import moe.nea.firmament.util.removeColorCodes

object NPCWaypoints {

    var allNpcWaypoints = listOf<NavigableWaypoint>()

    @Subscribe
    fun onRepoReloadRegistration(event: ReloadRegistrationEvent) {
        event.repo.registerReloadListener {
            // Monsters and bosses have no coordinates or no "NPC)" behind their name.
            allNpcWaypoints = it.items.items.values
                .asSequence()
                .filter { !it.island.isNullOrBlank() && (it.x != 0 || it.y != 0 || it.z != 0) }
                .filter { it.displayName.removeColorCodes().endsWith("NPC)") }
                .map {
                    NavigableWaypoint.NPCWaypoint(it)
                }
                .toList()
        }
    }
}
