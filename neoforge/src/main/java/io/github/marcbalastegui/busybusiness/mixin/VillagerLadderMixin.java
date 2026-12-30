package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Whoever brushes against a ladder is taken up it by the game. The villagers never mean to: they ended on the roof
 * gardens, came down and were taken up again. They still go down one slowly.
 */
@Mixin(LivingEntity.class)
public abstract class VillagerLadderMixin {
    @ModifyExpressionValue(method = "handleRelativeFrictionAndCalculateMovement",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;onClimbable()Z"))
    private boolean busybusiness$notUpTheLadder(boolean climbs) {
        LivingEntity self = (LivingEntity) (Object) this;
        return climbs && !(self instanceof AbstractVillager && self.getInBlockState().is(Blocks.LADDER));
    }
}
