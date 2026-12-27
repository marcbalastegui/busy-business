package io.github.marcbalastegui.busybusiness.block;

import io.github.marcbalastegui.busybusiness.world.Sandstorms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What the windkeepers put up against a sandstorm: a canvas between two poles, and the stake that undoes a whirlwind. It is
 * there only as long as the storm (Marc, 27 Dec).
 */
public final class ScreenBlock extends Block {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    private static final VoxelShape ALONG_X = box(0, 0, 7, 16, 16, 9), ALONG_Z = box(7, 0, 0, 9, 16, 16), STAKE = box(6, 0, 6, 10, 24, 10);
    private final boolean stake;

    public ScreenBlock(boolean stake, Properties properties) {
        super(properties);
        this.stake = stake;
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AXIS); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return stake ? STAKE : state.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) { Sandstorms.forget(level, pos); }
}
