package moe.nea.firmament.mixins.input;

import com.mojang.blaze3d.platform.SDLEventHandler;
import moe.nea.firmament.keybindings.FirmamentKeyboardState;
import org.lwjgl.sdl.SDL_Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SDLEventHandler.class)
public class SDLEventHandlerRememberScancodePatch {
	@Inject(method = "handleKeyEvent", at = @At("HEAD"))
	private void onBeginKeyEvent(SDL_Event event, CallbackInfo ci) {
		FirmamentKeyboardState.INSTANCE.beginKeyEvent(event.key());
	}

	@Inject(method = "handleKeyEvent", at = @At("RETURN"))
	private void onEndKeyEvent(SDL_Event event, CallbackInfo ci) {
		FirmamentKeyboardState.INSTANCE.endKeyEvent();
	}
}
