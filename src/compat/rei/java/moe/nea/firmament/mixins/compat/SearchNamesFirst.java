package moe.nea.firmament.mixins.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.shedaniel.rei.impl.client.search.AsyncSearchManager;
import me.shedaniel.rei.impl.common.util.HashedEntryStackWrapper;
import moe.nea.firmament.compat.rei.SearchResults;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/// Who types "spirit leap" wants to see the Spirit Leap first, and not all items that have to do with it.
@Mixin(targets = "me.shedaniel.rei.impl.client.gui.widget.entrylist.EntryListSearchManager")
@Pseudo
public class SearchNamesFirst {
	@Shadow
	@Final
	private AsyncSearchManager searchManager;

	@ModifyReturnValue(method = "copyAndOrder", at = @At("RETURN"), require = 0)
	private List<HashedEntryStackWrapper> putNamesFirst(List<HashedEntryStackWrapper> found) {
		return SearchResults.namesFirst(searchManager.filter.getFilter(), found, HashedEntryStackWrapper::unwrap);
	}
}
