package io.github.marcbalastegui.busybusiness.mixin;

import io.github.marcbalastegui.busybusiness.world.Elbows;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A villager on the way to their work block goes to the floor beside it, not to the top of it ({@link Elbows#floorBeside}). */
@Mixin(GroundPathNavigation.class)
public abstract class VillagerPathMixin extends PathNavigation {
    private VillagerPathMixin(Mob mob, Level level) { super(mob, level); }

    @ModifyVariable(method = "createPath(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("HEAD"), argsOnly = true)
    private BlockPos busybusiness$besideTheBench(BlockPos to) {
        if (!(mob instanceof AbstractVillager) || !(level instanceof ServerLevel server) || !server.isLoaded(to)) return to;
        BlockPos floor = Elbows.floorBeside(server, to, mob.position());
        return floor == null ? to : floor;
    }
}
