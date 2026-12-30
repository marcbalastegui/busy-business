package io.github.marcbalastegui.busybusiness.mixin;

import io.github.marcbalastegui.busybusiness.world.Doorways;
import io.github.marcbalastegui.busybusiness.world.Elbows;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A villager on the way to their work block goes to the floor beside it, not to the top of it
 * ({@link Elbows#floorBeside}); and into a house from outside, to its street door first ({@link Doorways}).
 */
@Mixin(GroundPathNavigation.class)
public abstract class VillagerPathMixin extends PathNavigation {
    private VillagerPathMixin(Mob mob, Level level) { super(mob, level); }

    @ModifyVariable(method = "createPath(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("HEAD"), argsOnly = true)
    private BlockPos busybusiness$besideTheBench(BlockPos to) {
        if (!(mob instanceof AbstractVillager villager) || !(level instanceof ServerLevel server) || !server.isLoaded(to)) return to;
        // From one end of the village to the other, or up to the third floor, there is more to look at.
        if (!(mob instanceof Villager)) return to; // the sellers from outside have their own
        if (to.closerThan(mob.blockPosition(), 8)) resetMaxVisitedNodesMultiplier();
        else setMaxVisitedNodesMultiplier(2);
        BlockPos door = Doorways.out(server, (Villager) villager, to);
        if (door == null) door = Doorways.first(server, villager, to);
        if (door != null) {
            // Near, but against the wall: the way to the door may be all round the house.
            if (to.closerThan(mob.blockPosition(), 8)) setMaxVisitedNodesMultiplier(4);
            return door;
        }
        BlockPos floor = Elbows.floorBeside(server, to, mob.position());
        return floor == null ? to : floor;
    }
}
