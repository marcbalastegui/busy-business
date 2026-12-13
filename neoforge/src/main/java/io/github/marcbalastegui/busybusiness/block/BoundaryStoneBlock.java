package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import io.github.marcbalastegui.busybusiness.world.TownHallService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A boundary stone (DESIGN.md 4.7): put one at each corner of the land you want and ask the mayor. Only a marker:
 * breaking it does not lose land already bought.
 */
public final class BoundaryStoneBlock extends Block {
    public static final MapCodec<BoundaryStoneBlock> CODEC = simpleCodec(BoundaryStoneBlock::new);
    private static final VoxelShape SHAPE = box(4, 0, 4, 12, 12, 12);

    public BoundaryStoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server && placer instanceof ServerPlayer player) {
            TownHallService.stonePlaced(server, pos, player.getUUID());
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            TownHallService.stoneRemoved(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
