package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * The table of a stall in the market (DESIGN.md 6): spruce, with a striped skirt to match the awning. Three in a row
 * make a counter; the front, with the skirt, looks at the aisle. It is no workstation, so nobody takes a trade from it.
 */
public final class StallTableBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<StallTableBlock> CODEC = simpleCodec(StallTableBlock::new);

    public StallTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** The front looks at whoever placed it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
}
