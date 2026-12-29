package io.github.marcbalastegui.busybusiness.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.marcbalastegui.busybusiness.client.SteadyHand;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With a steady hand, neither walking nor a blow moves the picture. */
@Mixin(GameRenderer.class)
public abstract class FirmViewMixin {
    @Inject(method = {"bobView", "bobHurt"}, at = @At("HEAD"), cancellable = true)
    private void busybusiness$firm(PoseStack pose, float partialTicks, CallbackInfo ci) {
        if (SteadyHand.isFirm()) ci.cancel();
    }
}
