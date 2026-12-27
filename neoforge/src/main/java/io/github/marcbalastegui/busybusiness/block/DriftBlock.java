package io.github.marcbalastegui.busybusiness.block;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.world.Sandstorms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The sand a storm of the desert leaves in the streets ({@link Sandstorms}), in layers as the snow. One wades through it,
 * slower the more there is; it takes only the place of air, and is cleared away afterwards (Marc, 27 Dec).
 */
public final class DriftBlock extends Block {
    public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, 7);

    public DriftBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LAYERS); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return Block.box(0, 0, 0, 16, 2 * state.getValue(LAYERS), 16); }

    @Override
    protected boolean skipRendering(BlockState state, BlockState beside, Direction side) {
        return side.getAxis().isHorizontal() && beside.is(this) && beside.getValue(LAYERS) >= state.getValue(LAYERS);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1; }

    /** The scarf is for this: whoever has it on goes on as ever, and so does a windkeeper. */
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(entity instanceof LivingEntity who) || state.getValue(LAYERS) < 2 || !pos.equals(entity.blockPosition())
                || who.getItemBySlot(EquipmentSlot.CHEST).is(ModContent.SCARF.get()) || io.github.marcbalastegui.busybusiness.world.Windkeepers.isNamed(who)) return;
        double slow = 1 - 0.045 * state.getValue(LAYERS);
        entity.makeStuckInBlock(state, new Vec3(slow, 1, slow));
    }

    /** Left behind in a chunk that was not there when they cleared the rest. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) { Sandstorms.forget(level, pos); }
}
