package io.github.marcbalastegui.busybusiness.mixin;

import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.animal.IronGolem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A golem that carries somebody holds them with both arms (Marc, 18 Dec), not only the one of the poppy. */
@Mixin(IronGolemModel.class)
public abstract class GolemBothArmsMixin {
    @Shadow @Final private ModelPart rightArm;
    @Shadow @Final private ModelPart leftArm;

    @Inject(method = "prepareMobModel(Lnet/minecraft/world/entity/animal/IronGolem;FFF)V", at = @At("TAIL"))
    private void busybusiness$bothArms(IronGolem golem, float limbSwing, float limbSwingAmount, float partialTick,
                                       CallbackInfo ci) {
        if (!golem.isVehicle()) return;
        rightArm.xRot = -1.3f;
        leftArm.xRot = -1.3f;
    }
}
