package gg.larp.minecraft.lunar.mixin.larp;

import gg.larp.minecraft.lunar.util.LarpRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures Lunar's staff-mod Apollo message handler as soon as it registers itself, so {@link LarpRuntime} can
 * enable the staff mods (xray, bhop, nametags) locally instead of waiting for Lunar's backend to send an
 * {@code EnableStaffModsMessage} to a staff account.
 * <p>
 * The target is obfuscated, so if a Lunar update renames it the mixin does not apply (the config is not required)
 * and the feature simply stays off.
 */
@Mixin(targets = "com.moonsworth.lunar.client.knhbakrabtjpmx.aedvujxjqwfcdl.cozxcfjlhatwtv.sxytydccnmimjf", remap = false)
public class MixinStaffModHandler {
    @Inject(method = "kefpofpqmjreip(Lcom/moonsworth/lunar/client/knhbakrabtjpmx/qcnnugebhfwhks;)V", at = @At("TAIL"))
    private void larp$captureStaffModHandler(Object context, CallbackInfo ci) {
        LarpRuntime.onStaffModHandler(this);
    }
}