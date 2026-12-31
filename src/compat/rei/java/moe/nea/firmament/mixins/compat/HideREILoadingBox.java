package moe.nea.firmament.mixins.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import moe.nea.firmament.repo.ItemList;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/// Our own box says that the list is not there yet. REI's red one would say it again, with the names of its classes.
@Mixin(targets = {
	"me.shedaniel.rei.plugin.client.runtime.PluginStageExecutionWatcher",
	"me.shedaniel.rei.plugin.client.runtime.SearchFilterPrepareWatcher",
})
@Pseudo
public class HideREILoadingBox {
	@ModifyReturnValue(method = "provide", at = @At("RETURN"), require = 0)
	private List<Component> sayItOnce(List<Component> lines) {
		return ItemList.INSTANCE.getWhyMissing() == null ? lines : List.of();
	}
}
