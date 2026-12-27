package io.github.marcbalastegui.busybusiness.mixin;

import io.github.marcbalastegui.busybusiness.world.Firefighters;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A player a golem carries to the cells goes in front of it, held by its arm, and not on its head. And the firefighters
 * are as big as they look: they go through a door ({@link Firefighters#SIZE}).
 */
@Mixin(IronGolem.class)
public abstract class GolemArmsMixin extends AbstractGolem {
    private GolemArmsMixin(EntityType<? extends AbstractGolem> type, Level level) { super(type, level); }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) {
        // Whoever a firefighter gets out of the water goes in its arms, low enough for a door.
        if (Firefighters.isNamed(this)) return new Vec3(0, 0.3, 0.6).yRot(-this.yBodyRot * (float) (Math.PI / 180));
        if (!(passenger instanceof Player)) return super.getPassengerAttachmentPoint(passenger, dimensions, partialTick);
        return new Vec3(0, 1.1, 1.15).yRot(-this.yBodyRot * (float) (Math.PI / 180));
    }

    /** Whoever is in its arms does not tell it where to go, as a rider would. */
    @Override
    public net.minecraft.world.entity.LivingEntity getControllingPassenger() { return Firefighters.isNamed(this) ? null : super.getControllingPassenger(); }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return Firefighters.isNamed(this) || io.github.marcbalastegui.busybusiness.world.Refuge.isSlim((IronGolem) (Object) this) ? Firefighters.SIZE : super.getDefaultDimensions(pose);
    }

    /** The lava on the floor of a house does not stop them, nor burn them, nor carry them away. */
    @Override
    public boolean fireImmune() { return Firefighters.isNamed(this) || super.fireImmune(); }

    @Override
    protected boolean isAffectedByFluids() { return !Firefighters.isNamed(this) && super.isAffectedByFluids(); }

    @Override
    public boolean isPushedByFluid() { return !Firefighters.isNamed(this) && super.isPushedByFluid(); }

    /** What it is goes by its name, on both sides, and that is known after it is made. */
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (Firefighters.isNamed(this) && getBbWidth() > 1) refreshDimensions();
    }
}
