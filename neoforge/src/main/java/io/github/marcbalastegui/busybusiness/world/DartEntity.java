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

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.EntityHitResult;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * A dart of the tavern's: nobody can pick it up, and whoever gets in its way is pricked (Marc, 28 Dec), but for who threw
 * it. {@link TavernGames} throws it.
 */
public final class DartEntity extends AbstractArrow {
    private static final EntityDataAccessor<Boolean> BEERMANS =
            SynchedEntityData.defineId(DartEntity.class, EntityDataSerializers.BOOLEAN);

    /** What it hurts: a heart. No neighbour dies of it. */
    public static final float HURTS = 2;

    private BlockPos board;
    private UUID thrower;
    private IntConsumer scored;

    public DartEntity(EntityType<? extends DartEntity> type, Level level) { super(type, level); }

    DartEntity(Level level, Vec3 at, Entity thrower, BlockPos board, IntConsumer scored) {
        super(ModContent.DART.get(), at.x, at.y, at.z, level, new ItemStack(Items.ARROW), null);
        this.board = board;
        this.scored = scored;
        this.thrower = thrower.getUUID();
        entityData.set(BEERMANS, thrower instanceof Villager);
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
    protected boolean canHitEntity(Entity target) {
        // Only the server knows who threw it.
        return !level().isClientSide() && thrower != null && !target.getUUID().equals(thrower) && target instanceof LivingEntity
                && target.isAlive() && !target.isSpectator();
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide() || !(hit.getEntity() instanceof LivingEntity target)) return;
        if (!(target instanceof Villager) || target.getHealth() > HURTS) target.hurt(damageSources().arrow(this, null), HURTS);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ARROW_HIT, SoundSource.NEUTRAL, 0.5f, 1.5f);
        IntConsumer told = scored;
        scored = null;
        discard();
        if (told != null) told.accept(0);
    }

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
