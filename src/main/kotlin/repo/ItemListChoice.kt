package moe.nea.firmament.repo

import net.minecraft.util.StringRepresentable

enum class ItemListChoice : StringRepresentable {
	/** Our list, or the one of another mod with the pages it does not have. */
	AUTOMATIC,
	OWN,
	OFF,
	;

	override fun getSerializedName(): String = name.lowercase()
}
