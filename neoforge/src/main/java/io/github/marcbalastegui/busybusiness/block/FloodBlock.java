package io.github.marcbalastegui.busybusiness.block;

import io.github.marcbalastegui.busybusiness.world.Downpours;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The water of a flood ({@link Downpours}): it is not Minecraft's, so that it runs nowhere, washes nothing away and is
 * walked through, slowly. It only ever takes the place of air, and goes away by itself.
 */
public final class FloodBlock extends Block {
    public static final IntegerProperty DEPTH = IntegerProperty.create("depth", 1, 4);
    /** The whole block: there is more over it. */
    public static final int FULL = 4;

    public FloodBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DEPTH, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(DEPTH); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return Shapes.empty(); }

    @Override
    protected boolean skipRendering(BlockState state, BlockState beside, Direction side) {
        return beside.is(this) && beside.getValue(DEPTH) >= state.getValue(DEPTH);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1; }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(entity instanceof LivingEntity)) return;
        double slow = 1 - 0.1 * Math.min(3, state.getValue(DEPTH));
        io.github.marcbalastegui.busybusiness.world.Surge.push(level, pos, entity);
        entity.makeStuckInBlock(state, new Vec3(slow, 1, slow));
        if (level.isClientSide) return;
        entity.clearFire();
        if (entity.walkDist - entity.walkDistO > 0.02f && (entity.tickCount + entity.getId()) % 14 == 0) {
            level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL, 0.12f, 1.2f + level.random.nextFloat() * 0.4f);
        }
    }

    /** Left behind in a chunk that was not there when the water went down. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!Downpours.isFlooding(level, pos)) Downpours.dry(level, io.github.marcbalastegui.busybusiness.world.ShopService.villageNear(level, pos).orElse(null), pos);
    }
}
