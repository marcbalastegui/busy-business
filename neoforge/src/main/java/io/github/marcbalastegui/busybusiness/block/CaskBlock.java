package io.github.marcbalastegui.busybusiness.block;

import com.mojang.serialization.MapCodec;
import io.github.marcbalastegui.busybusiness.world.Fisheries;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A barrel that is only there to be seen, in the shops and the tavern (Marc, 27 Dec: with Minecraft's, whoever came in without
 * a trade went out a fisherman). It is nobody's work block and nothing is kept in it; its lid opens, and who opens it is told
 * whose it is (Marc, 1 Jan).
 */
public final class CaskBlock extends DirectionalBlock {
    private static final MapCodec<CaskBlock> CODEC = simpleCodec(CaskBlock::new);

    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final int OPEN_FOR = 30;

    public CaskBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.UP).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<CaskBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, OPEN); }

    /** The lid, up for a moment. Nothing if there is no cask here. */
    public static void open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CaskBlock) || state.getValue(OPEN)) return;
        level.setBlock(pos, state.setValue(OPEN, true), 2);
        level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5f, level.random.nextFloat() * 0.1f + 0.9f);
        level.scheduleTick(pos, state.getBlock(), OPEN_FOR);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(OPEN)) return;
        level.setBlock(pos, state.setValue(OPEN, false), 2);
        level.playSound(null, pos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, random.nextFloat() * 0.1f + 0.9f);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            open(server, pos);
            player.displayClientMessage(Fisheries.inside(server, pos), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) { return state.setValue(FACING, mirror.mirror(state.getValue(FACING))); }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) { return new ItemStack(Blocks.BARREL); }
}
