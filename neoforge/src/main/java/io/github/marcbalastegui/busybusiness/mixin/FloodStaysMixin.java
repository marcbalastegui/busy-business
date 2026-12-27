package io.github.marcbalastegui.busybusiness.mixin;

import io.github.marcbalastegui.busybusiness.world.Downpours;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While a village is flooded no water of the game's runs there ({@link Downpours#holds}): it would come out of the slabs
 * and the steps the flood is in, and stay when that has gone. It goes on afterwards.
 */
@Mixin(FlowingFluid.class)
public abstract class FloodStaysMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void busybusiness$waitForTheFlood(Level level, BlockPos pos, FluidState state, CallbackInfo ci) {
        if (!Downpours.holds(level, pos)) return;
        level.scheduleTick(pos, state.getType(), 100);
        ci.cancel();
    }
}
