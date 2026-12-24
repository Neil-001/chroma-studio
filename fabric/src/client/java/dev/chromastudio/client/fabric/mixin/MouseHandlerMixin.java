package dev.chromastudio.client.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.chromastudio.client.action.ShadeScroll;
import net.minecraft.client.MouseHandler;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @ModifyExpressionValue(
            method = "onScroll",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
    Vector2i chromastudio$takeForShades(Vector2i wheel) {
        return ShadeScroll.scrolled(wheel.y == 0 ? -wheel.x : wheel.y) ? new Vector2i() : wheel;
    }
}
