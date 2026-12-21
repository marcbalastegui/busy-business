package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Euphoria (DESIGN.md 6, paso 8): runs and jumps more, and gets hungry about twice as fast. */
public class EuphoriaEffect extends MobEffect {
    /** Tiredness a second: about what running costs by itself. */
    private static final float HUNGER = 0.5f;

    public EuphoriaEffect() {
        super(MobEffectCategory.NEUTRAL, 0xE8C040);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "euphoria_speed"),
                0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.JUMP_STRENGTH, ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "euphoria_jump"),
                0.12, AttributeModifier.Operation.ADD_VALUE);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) { return duration % 20 == 0; }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity instanceof Player player && !player.level().isClientSide()) player.causeFoodExhaustion(HUNGER);
        return true;
    }
}
