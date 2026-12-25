package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Villagers do not plan their way over a fence, a wall or a hedge, and go round a work block if they can. From the plants of a balcony they
 * stepped onto its fence, which is only half a block higher from there, and fell to the street (Marc, 25 Dec).
 */
@Mixin(WalkNodeEvaluator.class)
public abstract class VillagerStepsMixin extends NodeEvaluator {
    @ModifyReturnValue(method = "findAcceptedNode", at = @At("RETURN"))
    private Node busybusiness$notOverFences(Node node) {
        if (node == null || node.costMalus < 0 || !(mob instanceof AbstractVillager)) return node;
        var under = currentContext.getBlockState(new BlockPos(node.x, node.y - 1, node.z));
        if (under.isAir()) return node;
        boolean no = under.is(BlockTags.FENCES) || under.is(BlockTags.WALLS) || under.is(BlockTags.FENCE_GATES)
                || under.getBlock() instanceof LeavesBlock;
        if (no) return null;
        // Over a work block only if there is no other way: it may be all that shuts them in behind their counter.
        if (PoiTypes.forState(under).filter(t -> t.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).isPresent()) {
            node.costMalus = Math.max(node.costMalus, 16);
        }
        return node;
    }
}
