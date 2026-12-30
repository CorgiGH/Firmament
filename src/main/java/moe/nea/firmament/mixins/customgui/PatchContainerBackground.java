package moe.nea.firmament.mixins.customgui;

import moe.nea.firmament.util.customgui.HasCustomGui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A custom gui replaces the picture of the chest, but not what {@code Screen} draws as the background: other mods (like
 * Skyblocker with its tabs) draw from inside there.
 */
@Mixin(ContainerScreen.class)
public class PatchContainerBackground {
	@Inject(method = "extractBackground", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
		target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
	private void noChestPicture(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		if (((HasCustomGui) this).getCustomGui_Firmament() != null)
			ci.cancel();
	}
}
