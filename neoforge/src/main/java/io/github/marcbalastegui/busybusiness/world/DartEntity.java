package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.IntConsumer;

/** A dart of the tavern's, for the eyes: it goes through people and nobody can pick it up. {@link TavernGames} throws it. */
public final class DartEntity extends AbstractArrow {
    private static final EntityDataAccessor<Boolean> BEERMANS =
            SynchedEntityData.defineId(DartEntity.class, EntityDataSerializers.BOOLEAN);

    private BlockPos board;
    private IntConsumer scored;

    public DartEntity(EntityType<? extends DartEntity> type, Level level) { super(type, level); }

    DartEntity(Level level, Vec3 at, boolean beermans, BlockPos board, IntConsumer scored) {
        super(ModContent.DART.get(), at.x, at.y, at.z, level, new ItemStack(Items.ARROW), null);
        this.board = board;
        this.scored = scored;
        entityData.set(BEERMANS, beermans);
        pickup = Pickup.DISALLOWED;
        setNoGravity(true);
    }

    /** Red, and not green. */
    public boolean isBeermans() { return entityData.get(BEERMANS); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BEERMANS, false);
    }

    @Override
    protected ItemStack getDefaultPickupItem() { return new ItemStack(Items.ARROW); }

    @Override
    protected boolean canHitEntity(Entity target) { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (scored == null) return;
        Vec3 off = hit.getLocation().subtract(Vec3.atCenterOf(board));
        Direction.Axis through = hit.getDirection().getAxis();
        double a = through == Direction.Axis.X ? off.z : off.x, b = through == Direction.Axis.Y ? off.z : off.y;
        scored.accept(hit.getBlockPos().equals(board) ? TavernGames.points(Math.hypot(a, b)) : 0);
        scored = null;
    }

    @Override
    public void tick() {
        super.tick();
        // Out of a door or a window: it scores nothing.
        if (scored != null && tickCount > 40) {
            scored.accept(0);
            scored = null;
            discard();
        }
    }
}
