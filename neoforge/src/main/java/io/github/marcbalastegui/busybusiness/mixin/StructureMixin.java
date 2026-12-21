package io.github.marcbalastegui.busybusiness.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.marcbalastegui.busybusiness.world.ProducerBuildings;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;

import java.util.function.Predicate;

/**
 * Big villages are laid out again with plots for their producers (DESIGN.md 5). It can be done twice because a
 * structure depends only on the world's seed and its chunk, and nothing is built yet.
 */
@Mixin(Structure.class)
public abstract class StructureMixin {
    @WrapMethod(method = "generate")
    private StructureStart busybusiness$withProducers(RegistryAccess registries, ChunkGenerator generator,
            BiomeSource biomes, RandomState state, StructureTemplateManager templates, long seed, ChunkPos chunk,
            int references, LevelHeightAccessor heights, Predicate<Holder<Biome>> validBiome,
            Operation<StructureStart> original) {
        return ProducerBuildings.layOut(() -> original.call(registries, generator, biomes, state, templates, seed,
                chunk, references, heights, validBiome));
    }
}
