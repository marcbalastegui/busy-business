package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Drunk (DESIGN.md 6, paso 8): now and then the legs go their own way, a step aside. The swaying of the camera is
 * drawn on the player's side ({@code client.DrunkCamera}).
 */
public class DrunkEffect extends MobEffect {
    public DrunkEffect() { super(MobEffectCategory.HARMFUL, 0xB0702A); }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % Math.max(20, 60 - amplifier * 15) == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide() || !entity.onGround()) return true;
        double angle = entity.getRandom().nextDouble() * Math.PI * 2;
        double push = 0.18 + amplifier * 0.06;
        entity.push(Math.cos(angle) * push, 0, Math.sin(angle) * push);
        entity.hurtMarked = true;
        return true;
    }

    /** For the effect's look: a plain harmful effect otherwise. */
    public static Vec3 none() { return Vec3.ZERO; }
}
