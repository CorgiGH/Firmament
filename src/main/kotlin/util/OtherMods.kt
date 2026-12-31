package moe.nea.firmament.util

import net.fabricmc.loader.api.FabricLoader
import moe.nea.firmament.gui.window.Catalogue

/** What another installed mod already does starts switched off here, so that nothing shows twice. */
object OtherMods {
	internal val names = mapOf(
		"skyblocker" to "Skyblocker",
		"skyhanni" to "SkyHanni",
		"sbo" to "SBO",
		"aaron-mod" to "Aaron's Mod",
		"chatpatches" to "Chat Patches",
	)

	fun installed(id: String): Boolean = FabricLoader.getInstance().isModLoaded(id)

	/** The installed mod that does the same as this option ("group.option"), as the player knows it. */
	fun sameAs(option: String): String? =
		Catalogue.row(option)?.others?.firstOrNull(::installed)?.let(names::getValue)

	/** The start value for an option that is on unless another mod does the same. */
	fun free(option: String): Boolean = sameAs(option) == null
}
