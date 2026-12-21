package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.marcbalastegui.busybusiness.world.ProducerBuildings;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;

/** Remembers the ground's heights while a village is laid out, so doing it again is quick ({@link StructureMixin}). */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseHeightMixin {
    @WrapMethod(method = "getBaseHeight")
    private int busybusiness$rememberHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level,
            RandomState random, Operation<Integer> original) {
        return ProducerBuildings.height(x, z, type, () -> original.call(x, z, type, level, random));
    }
}
