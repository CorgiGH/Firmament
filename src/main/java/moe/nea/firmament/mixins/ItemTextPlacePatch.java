package moe.nea.firmament.mixins;

import moe.nea.firmament.gui.window.Note;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Here the text at the mouse has its final place, also when another mod has moved it. */
@Mixin(TooltipRenderUtil.class)
public class ItemTextPlacePatch {
	@Inject(method = "extractTooltipBackground", at = @At("HEAD"))
	private static void onBackground(GuiGraphicsExtractor graphics, int x, int y, int width, int height, @Nullable Identifier style, CallbackInfo ci) {
		Note.INSTANCE.keepOff(x, width);
	}
}
