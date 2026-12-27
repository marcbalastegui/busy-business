package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * The counter, the till and the price board. They keep nothing themselves: the shop lives in the world's saved
 * data ({@link io.github.marcbalastegui.busybusiness.world.ShopWorld}), found by the counter's position.
 */
public final class ShopPartBlock extends Block {
    public enum Part { COUNTER, TILL, BOARD }

    private final Part part;

    public ShopPartBlock(Part part, Properties properties) {
        super(properties);
        this.part = part;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BlockStateProperties.WATERLOGGED, false));
    }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BlockStateProperties.WATERLOGGED);
    }

    /** Only the flood's, round the price board: the water goes with it. */
    @Override
    protected net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return state.getValue(BlockStateProperties.WATERLOGGED) ? net.minecraft.world.level.material.Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    /** The front looks at whoever placed it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** The price board is a thin panel against the back of its block, with the board towards the front. */
    private static final VoxelShape BOARD_NORTH = box(0, 0, 14, 16, 16, 16);
    private static final VoxelShape BOARD_SOUTH = box(0, 0, 0, 16, 16, 2);
    private static final VoxelShape BOARD_EAST = box(0, 0, 0, 2, 16, 16);
    private static final VoxelShape BOARD_WEST = box(14, 0, 0, 16, 16, 16);

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (part != Part.BOARD) return super.getShape(state, level, pos, context);
        return switch (state.getValue(FACING)) {
            case SOUTH -> BOARD_SOUTH;
            case EAST -> BOARD_EAST;
            case WEST -> BOARD_WEST;
            default -> BOARD_NORTH;
        };
    }

    public Part part() { return part; }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new ShopPartBlock(part, p));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (part == Part.COUNTER && level instanceof ServerLevel server && placer instanceof ServerPlayer player) {
            ShopService.counterPlaced(server, pos, player, stack);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (part == Part.COUNTER && !state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            ShopService.counterRemoved(server, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer serverPlayer) {
            if (io.github.marcbalastegui.busybusiness.world.Premises.use(server, pos, serverPlayer)) return InteractionResult.SUCCESS;
            switch (part) {
                case COUNTER -> ShopService.openCounter(server, pos, serverPlayer);
                case TILL -> ShopService.openTill(server, pos, serverPlayer);
                case BOARD -> ShopService.openBoard(server, pos, serverPlayer);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
