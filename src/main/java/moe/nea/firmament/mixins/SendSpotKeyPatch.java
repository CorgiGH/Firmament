package moe.nea.firmament.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import moe.nea.firmament.features.world.Waypoints;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game opens its friends list with O, before any other key binding gets to see it. On SkyBlock that key sends the
 * spot of the player.
 */
@Mixin(Minecraft.class)
public class SendSpotKeyPatch {
	@Shadow
	@Final
	public Options options;

	@WrapOperation(method = "handleGlobalKeyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;matches(Lcom/mojang/blaze3d/platform/InputConstants$Key;)Z"))
	private boolean keepSendKey(KeyMapping mapping, InputConstants.Key key, Operation<Boolean> original) {
		return original.call(mapping, key) && !(mapping == options.keyFriends && Waypoints.INSTANCE.sendsWith(key));
	}
}
