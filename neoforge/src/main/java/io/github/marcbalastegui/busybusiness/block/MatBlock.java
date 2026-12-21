package io.github.marcbalastegui.busybusiness.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * A thin bed on the ground (DESIGN.md 6, paso 8): the vagrant's straw bed and the nomad's roll. One sleeps on it, but
 * it is nobody's home: villagers do not take it, it counts for no family, and whoever dies does not wake up on it.
 */
public final class MatBlock extends BedBlock {
    private final VoxelShape shape;
    private final double height;

    public MatBlock(int pixels, Properties properties) {
        super(DyeColor.BROWN, properties);
        this.shape = Block.box(0, 0, 0, 16, pixels, 16);
        this.height = pixels / 16.0;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return shape; }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return null; }

    /** No springs in it. */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
        entity.causeFallDamage(distance, 1, level.damageSources().fall());
    }

    @Override
    public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(1, 0, 1));
    }

    public static void onSetSpawn(PlayerSetSpawnEvent event) {
        if (event.getNewSpawn() != null && !event.isForced()
                && event.getEntity().level().getBlockState(event.getNewSpawn()).getBlock() instanceof MatBlock) {
            event.setCanceled(true);
        }
    }

    /** Minecraft lays sleepers as high as on a bed: here they lie lower. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (p.isSleeping()) p.getSleepingPos().ifPresent(at -> lower(p, at));
    }

    public static void lower(net.minecraft.world.entity.LivingEntity who, BlockPos at) {
        if (who.level().getBlockState(at).getBlock() instanceof MatBlock mat && who.getY() > at.getY() + mat.height + 0.05) {
            who.setPos(who.getX(), at.getY() + mat.height, who.getZ());
        }
    }
}
