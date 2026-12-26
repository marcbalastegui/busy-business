package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.world.Elbows;
import io.github.marcbalastegui.busybusiness.world.Firefighters;
import io.github.marcbalastegui.busybusiness.world.Ways;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Villagers do not plan their way over a fence, a wall, a hedge or the counter of a stall, and go round a work block if they can. From the plants of a balcony they
 * stepped onto its fence, which is only half a block higher from there, and fell to the street (Marc, 25 Dec).
 */
@Mixin(WalkNodeEvaluator.class)
public abstract class VillagerStepsMixin extends NodeEvaluator {
    @ModifyReturnValue(method = "findAcceptedNode", at = @At("RETURN"))
    private Node busybusiness$notOverFences(Node node, int x, int y, int z, int up, double floor, Direction way, PathType from) {
        if (node == null || node.costMalus < 0 || !(mob instanceof AbstractVillager) && !Firefighters.is(mob)) return node;
        if (Elbows.isNoWay(mob, node.x, node.y, node.z)) return null;
        switch (Ways.at(mob, node.x, node.y, node.z)) {
            case SHUT -> { return null; }
            case DEAR -> node.costMalus = Math.max(node.costMalus, 64);
            case OPEN -> { }
        }
        if (busybusiness$bumps(node, x, z, floor, way)) return null;
        // The flaps round a plant pot, open or as a lid: between them they get caught.
        var in = currentContext.getBlockState(new BlockPos(node.x, node.y, node.z));
        if (in.is(BlockTags.TRAPDOORS)) node.costMalus = Math.max(node.costMalus, 16);
        var under = currentContext.getBlockState(new BlockPos(node.x, node.y - 1, node.z));
        if (under.isAir()) return node;
        boolean no = under.is(BlockTags.FENCES) || under.is(BlockTags.WALLS) || under.is(BlockTags.FENCE_GATES)
                || under.getBlock() instanceof LeavesBlock
                || under.is(ModContent.STALL_TABLE.get()); // over a stall's counter they jumped and jumped, and never got up
        if (no) return null;
        if (under.is(BlockTags.TRAPDOORS)) node.costMalus = Math.max(node.costMalus, 16);
        if (under.is(ModContent.COUNTER.get())) node.costMalus = Math.max(node.costMalus, 64);
        // Over a work block only if there is no other way: it may be all that shuts them in behind their counter.
        if (PoiTypes.forState(under).filter(t -> t.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).isPresent()) {
            node.costMalus = Math.max(node.costMalus, 64);
        }
        return node;
    }

    /** No room to jump: with something two blocks up they do not get on a step, and stood before it for ever (Marc, 26 Dec). */
    @Unique
    private boolean busybusiness$bumps(Node node, int x, int z, double floor, Direction way) {
        if (WalkNodeEvaluator.getFloorLevel(currentContext.level(), new BlockPos(node.x, node.y, node.z)) - floor <= 0.6) return false; // the golems get on it without a jump, but not without room for their head
        BlockPos roof = new BlockPos(x - way.getStepX(), Mth.floor(floor + 0.5) + 2, z - way.getStepZ());
        var above = currentContext.getBlockState(roof);
        return !above.getCollisionShape(currentContext.level(), roof).isEmpty();
    }
}
