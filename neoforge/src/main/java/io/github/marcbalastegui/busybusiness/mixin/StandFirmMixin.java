package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.marcbalastegui.busybusiness.world.CustomerVisits;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Who queues at a stall and who keeps it is not shoved by those who pass: between the crowd and the counter they were
 * thrown to and fro without end ({@link CustomerVisits#standsFirm}).
 */
@Mixin(LivingEntity.class)
public abstract class StandFirmMixin {
    @ModifyReturnValue(method = "isPushable", at = @At("RETURN"))
    private boolean busybusiness$standFirm(boolean pushable) {
        return pushable && !((Object) this instanceof Villager v && !v.level().isClientSide() && CustomerVisits.standsFirm(v.getUUID()));
    }
}
