package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.marcbalastegui.busybusiness.world.Caravans;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** On a camel of the caravan that the caravaneer leads, the player is only carried: on both sides, or each would move it its own way. */
@Mixin(AbstractHorse.class)
public abstract class LedCamelMixin {
    @ModifyReturnValue(method = "getControllingPassenger", at = @At("RETURN"))
    private LivingEntity busybusiness$carriedOnly(LivingEntity rider) {
        return rider instanceof Player && (Object) this instanceof Camel c && Caravans.isLed(c) ? null : rider;
    }
}
