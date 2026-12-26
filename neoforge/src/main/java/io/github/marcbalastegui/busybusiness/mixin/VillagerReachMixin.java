package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.marcbalastegui.busybusiness.world.Firefighters;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.npc.AbstractVillager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.Set;

/**
 * A villager, or a firefighter, going to the other end of the village looks 96 blocks round, and not 48; and how long the walk is does not
 * matter. Cut short, it ended wherever was nearest in a straight line, a hedge or the back of a house. How many blocks
 * are looked at in all has its own limit, which stays.
 */
@Mixin(PathNavigation.class)
public abstract class VillagerReachMixin {
    @Shadow @Final protected Mob mob;

    @ModifyExpressionValue(method = "createPath(Ljava/util/Set;IZI)Lnet/minecraft/world/level/pathfinder/Path;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double busybusiness$theWholeVillage(double range, @Local(argsOnly = true) Set<BlockPos> targets) {
        if (!(mob instanceof AbstractVillager) && !Firefighters.is(mob)) return range;
        for (BlockPos to : targets) if (!to.closerThan(mob.blockPosition(), 16)) return Math.max(range, 96);
        return range;
    }

    /** The game adds up the steps of a walk again each time it comes to the same place by another way, and so counts too many. */
    @ModifyArg(method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;", index = 3,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/pathfinder/PathFinder;findPath(Lnet/minecraft/world/level/PathNavigationRegion;Lnet/minecraft/world/entity/Mob;Ljava/util/Set;FIF)Lnet/minecraft/world/level/pathfinder/Path;"))
    private float busybusiness$howeverLong(float range) { return mob instanceof AbstractVillager || Firefighters.is(mob) ? range * 4 : range; }
}
