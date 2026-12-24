package dev.chromastudio.client.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.chromastudio.client.action.ShadeScroll;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(
            method = "onScroll",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"),
            cancellable = true)
    void chromastudio$takeForShades(CallbackInfo ci, @Local(index = 16) int steps) {
        if (ShadeScroll.scrolled(steps)) ci.cancel();
    }
}
