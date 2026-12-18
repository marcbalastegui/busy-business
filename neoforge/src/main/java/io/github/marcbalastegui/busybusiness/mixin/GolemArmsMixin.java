package io.github.marcbalastegui.busybusiness.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** A player a golem carries to the cells goes in front of it, held by its arm, and not on its head. */
@Mixin(IronGolem.class)
public abstract class GolemArmsMixin extends AbstractGolem {
    private GolemArmsMixin(EntityType<? extends AbstractGolem> type, Level level) { super(type, level); }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) {
        if (!(passenger instanceof Player)) return super.getPassengerAttachmentPoint(passenger, dimensions, partialTick);
        return new Vec3(0, 1.1, 1.15).yRot(-this.yBodyRot * (float) (Math.PI / 180));
    }
}
