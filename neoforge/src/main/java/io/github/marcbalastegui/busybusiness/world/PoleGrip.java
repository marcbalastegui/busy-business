package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.tribe.Climb;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Unseen: what whoever climbs the greasy pole holds on to ({@link Poles}). It goes up and down with them, so the way up is
 * the server's and nobody flies; and it tells their game how the climb goes. Not saved.
 */
public final class PoleGrip extends Entity {
    private static final EntityDataAccessor<Integer> NOW = SynchedEntityData.defineId(PoleGrip.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> WARNED = SynchedEntityData.defineId(PoleGrip.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> GRIP = SynchedEntityData.defineId(PoleGrip.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MOST = SynchedEntityData.defineId(PoleGrip.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(PoleGrip.class, EntityDataSerializers.FLOAT);
    /** Ticks a client takes to get where the server says. */
    private static final int STEPS = 3;

    private double toX, toY, toZ;
    private int steps;

    public PoleGrip(EntityType<? extends PoleGrip> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    PoleGrip(ServerLevel level, Vec3 at, float yaw) {
        this(ModContent.POLE_GRIP.get(), level);
        moveTo(at.x, at.y, at.z, yaw, 0);
    }

    /** How the climb goes; {@code now} is what they do, which on the way down is slipping. */
    void show(Climb c, Climb.Now now) {
        entityData.set(NOW, now.ordinal());
        entityData.set(WARNED, now != Climb.Now.TOP && c.isWarned());
        entityData.set(GRIP, (float) c.grip());
        entityData.set(MOST, (float) c.mostGrip());
        entityData.set(HEIGHT, (float) c.height());
    }

    public Climb.Now now() { return Climb.Now.values()[Mth.clamp(entityData.get(NOW), 0, Climb.Now.values().length - 1)]; }
    public boolean isWarned() { return entityData.get(WARNED); }
    /** From 0 to 1. */
    public float grip() { return entityData.get(GRIP); }
    public float mostGrip() { return entityData.get(MOST); }
    /** In blocks. */
    public float height() { return entityData.get(HEIGHT); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(NOW, Climb.Now.HOLDING.ordinal());
        builder.define(WARNED, false);
        builder.define(GRIP, 1f);
        builder.define(MOST, 1f);
        builder.define(HEIGHT, 0f);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean isPickable() { return false; }

    /** They hang on, they do not sit. */
    @Override
    public boolean shouldRiderSit() { return false; }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) { return Vec3.ZERO; }

    /** Their body to the pole, whatever they look at. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        // Not where their feet would be on a seat: here they are the feet.
        if (hasPassenger(passenger)) move.accept(passenger, getX(), getY(), getZ());
        passenger.setYBodyRot(getYRot());
        float off = Mth.wrapDegrees(passenger.getYRot() - getYRot()), most = Mth.clamp(off, -100, 100);
        passenger.yRotO += most - off;
        passenger.setYRot(passenger.getYRot() + most - off);
        passenger.setYHeadRot(passenger.getYRot());
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        toX = x;
        toY = y;
        toZ = z;
        this.steps = STEPS;
        setYRot(yRot);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            // Whoever held on is gone, whatever took them.
            if (tickCount > 5 && getPassengers().isEmpty()) discard();
        } else if (steps > 0) {
            setPos(getX() + (toX - getX()) / steps, getY() + (toY - getY()) / steps, getZ() + (toZ - getZ()) / steps);
            steps--;
        }
    }
}
