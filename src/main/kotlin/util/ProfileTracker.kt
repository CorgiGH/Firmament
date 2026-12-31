package moe.nea.firmament.util

import java.util.UUID

/**
 * Finds out which profile is being played. The server says its name in chat and in the player list, and its id only
 * sometimes. Everything is saved under an id, so each name gets one and keeps it.
 *
 * @param ids the ids of all profiles so far
 * @param hasFiles whether something is saved under an id
 * @param save called when there is something new in [ids]
 */
class ProfileTracker(
	private val ids: MutableMap<String, UUID>,
	private val hasFiles: (UUID) -> Boolean,
	private val save: () -> Unit,
) {
	private var name: String? = null
	private var realId: UUID? = null

	var id: UUID? = null
		private set
	val hasName get() = name != null

	/** On another server it may be another profile. [id] stays the same until a name is heard there. */
	fun changeServer() {
		name = null
		realId = null
	}

	fun leave() {
		changeServer()
		id = null
	}

	/** @param name as it stands in chat or in the player list, everything but letters is ignored */
	fun hearName(account: UUID, name: String) {
		val letters = name.substringBefore('(').filter { it in 'a'..'z' || it in 'A'..'Z' || it == ' ' }.trim()
		if (letters.isEmpty()) return
		this.name = "$account/${letters.lowercase()}"
		findId()
	}

	fun hearRealId(id: UUID) {
		realId = id
		findId()
	}

	/** The server had enough time to say the real id. If it did not, then the profile gets one of our own. */
	fun stopWaiting() {
		if (name == null) id = realId ?: id
		else findId(makeUp = true)
	}

	private fun findId(makeUp: Boolean = false) {
		val name = name ?: return
		val known = ids[name]
		val found = when {
			known != null && (realId == null || hasFiles(known)) -> known
			realId != null -> realId
			makeUp -> UUID.nameUUIDFromBytes(name.toByteArray())
			else -> null
		}
		id = found
		if (found != null && found != known) {
			ids[name] = found
			save()
		}
	}
}
