package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.marcbalastegui.busybusiness.client.StormSky;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The water of a flood is brown, whatever the biome ({@link StormSky#isMuddy}). */
@Mixin(BiomeColors.class)
public abstract class MuddyWaterMixin {
    @ModifyReturnValue(method = "getAverageWaterColor", at = @At("RETURN"))
    private static int busybusiness$mud(int colour, BlockAndTintGetter level, BlockPos pos) { return StormSky.isMuddy(level, pos) ? StormSky.mud() : colour; }
}
