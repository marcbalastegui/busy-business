package io.github.marcbalastegui.busybusiness.mixin;

import io.github.marcbalastegui.busybusiness.client.PoleView;
import io.github.marcbalastegui.busybusiness.world.PoleGrip;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player up the greasy pole, and what they wear, holds on to it with arms and legs. */
@Mixin(HumanoidModel.class)
public abstract class PoleClimbMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void busybusiness$upThePole(LivingEntity who, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(who.getVehicle() instanceof PoleGrip)) return;
        float[] c = PoleView.limbs(who, age - who.tickCount);
        busybusiness$turn(rightArm, c[0], -0.12f);
        busybusiness$turn(leftArm, c[1], 0.12f);
        busybusiness$turn(rightLeg, c[2], 0);
        busybusiness$turn(leftLeg, c[3], 0);
    }

    private static void busybusiness$turn(ModelPart part, float x, float y) {
        part.xRot = x;
        part.yRot = y;
        part.zRot = 0;
    }
}
