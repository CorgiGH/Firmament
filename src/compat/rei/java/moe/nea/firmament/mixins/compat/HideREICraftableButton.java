package moe.nea.firmament.mixins.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import moe.nea.firmament.repo.ItemList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/// The red square next to the search leaves only what can be crafted. REI knows that for the recipes that are there
/// from the start. Those of SkyBlock are made when somebody asks for them, in Skyblocker's list too. So all it could do
/// is empty the list.
@Mixin(targets = "me.shedaniel.rei.impl.client.config.ConfigObjectImpl")
@Pseudo
public class HideREICraftableButton {
	@ModifyReturnValue(method = "isCraftableFilterEnabled", at = @At("RETURN"), require = 0)
	private boolean notOnSkyBlock(boolean isShown) {
		return isShown && ItemList.INSTANCE.getContent() == ItemList.Content.NONE;
	}
}
