package io.github.marcbalastegui.busybusiness.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.IronGolemFlowerLayer;
import net.minecraft.world.entity.animal.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A golem that carries somebody holds out its arm as with a poppy, but without the poppy. */
@Mixin(IronGolemFlowerLayer.class)
public abstract class GolemFlowerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/animal/IronGolem;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void busybusiness$noPoppy(PoseStack pose, MultiBufferSource buffer, int light, IronGolem golem, float a,
                                      float b, float c, float d, float e, float f, CallbackInfo ci) {
        if (golem.isVehicle()) ci.cancel();
    }
}
