package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * The evidence chest in the town hall (DESIGN.md 6, "Delitos"; drawn by Daemon Designer): what the village takes from
 * a player for a grave crime waits here until they have paid. It holds nothing itself: the world keeps the things
 * (world.Crimes). To break it is a grave crime.
 */
public final class EvidenceChestBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<EvidenceChestBlock> CODEC = simpleCodec(EvidenceChestBlock::new);

    public EvidenceChestBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }
}
