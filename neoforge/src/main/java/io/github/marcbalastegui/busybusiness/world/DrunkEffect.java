package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Drunk (DESIGN.md 6, paso 8). It is all felt on the player's side ({@code client.Drunkenness}): legs that do not go
 * where they are told, and eyes that see double and late. No pushes from the server, which felt like shoves (Marc, 21 Dec).
 */
public class DrunkEffect extends MobEffect {
    public DrunkEffect() { super(MobEffectCategory.HARMFUL, 0xB0702A); }
}
