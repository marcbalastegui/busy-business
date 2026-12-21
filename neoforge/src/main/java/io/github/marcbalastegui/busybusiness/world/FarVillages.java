package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.region.FarVillage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.List;
import java.util.Optional;

/**
 * The villages of the region the player has not been to (DESIGN.md 6, "Entre aldeas": "de oídas"). When a village
 * wakes, the places where Minecraft puts villages within reach are looked up (without loading anything) and each one
 * lives in summary, in the core. Getting there, the real village takes its name and what was on its way to it.
 */
public final class FarVillages {
    private FarVillages() {}

    /** A real village this near a heard-of one is that one. */
    private static final int SAME_PLACE = 160;
    /** Days a far village lives at most each time it is looked at: catching up after a long while goes in steps. */
    private static final int DAYS_A_LOOK = 3;
    private static final int EVERY = 100;

    /** The world's date, as the calendar counts it. */
    static int date(ServerLevel level) { return (int) (level.getDayTime() / 24000L); }

    /** The villages Minecraft would put within reach of this one, not known yet, are heard of. */
    static void lookAround(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        if (!Regions.enabled) return;
        v.lookedAround = true;
        Estates.lookAround(level, world, v);
        world.setDirty();
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        Optional<Holder.Reference<StructureSet>> villages = sets.getHolder(BuiltinStructureSets.VILLAGES);
        if (villages.isEmpty() || !(villages.get().value().placement() instanceof RandomSpreadStructurePlacement spread)) return;
        var state = level.getChunkSource().getGeneratorState();
        long seed = state.getLevelSeed();
        int reach = (int) world.region.tuning().neighbourBlocks();
        ChunkPos centre = new ChunkPos(v.bell);
        int spacing = spread.spacing(), chunks = reach / 16 + spacing;
        for (int rx = Math.floorDiv(centre.x - chunks, spacing); rx <= Math.floorDiv(centre.x + chunks, spacing); rx++) {
            for (int rz = Math.floorDiv(centre.z - chunks, spacing); rz <= Math.floorDiv(centre.z + chunks, spacing); rz++) {
                ChunkPos c = spread.getPotentialStructureChunk(seed, rx * spacing, rz * spacing);
                BlockPos at = c.getMiddleBlockPosition(level.getSeaLevel());
                if (at.distSqr(v.bell) > (double) reach * reach || known(world, at)) continue;
                if (!spread.isStructureChunk(state, c.x, c.z)) continue;
                culture(level, villages.get().value(), at).ifPresent(culture -> hear(level, world, at, culture, c.toLong()));
            }
        }
    }

    /** Whether a real or a heard-of village is already there. */
    private static boolean known(ShopWorld world, BlockPos at) {
        long near = (long) SAME_PLACE * SAME_PLACE;
        return world.villages.keySet().stream().anyMatch(b -> b.distSqr(at) < near)
                || world.far.values().stream().anyMatch(f -> new BlockPos(f.x(), at.getY(), f.z()).distSqr(at) < near);
    }

    /** The kind of village the biome there takes (plains, desert...), if any: no village grows in some biomes. */
    private static Optional<String> culture(ServerLevel level, StructureSet set, BlockPos at) {
        Holder<Biome> biome = level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(
                QuartPos.fromBlock(at.getX()), QuartPos.fromBlock(at.getY()), QuartPos.fromBlock(at.getZ()),
                level.getChunkSource().randomState().sampler());
        for (StructureSet.StructureSelectionEntry e : set.structures()) {
            if (!e.structure().value().biomes().contains(biome)) continue;
            String path = e.structure().unwrapKey().map(k -> k.location().getPath()).orElse("village_plains");
            return Optional.of(path.startsWith("village_") ? path.substring("village_".length()) : Names.PLAINS);
        }
        return Optional.empty();
    }

    private static void hear(ServerLevel level, ShopWorld world, BlockPos at, String culture, long key) {
        String id = "far:" + key;
        long seed = level.getSeed() ^ key * 6364136223846793005L;
        int adults = 6 + (int) Math.floorMod(seed, 13L); // 6 to 18 grown-ups
        FarVillage far = FarVillage.heardOf(id, Names.place(culture, key), at.getX(), at.getZ(), culture, adults, seed,
                date(level), BusyBusiness.CATALOG, BusyBusiness.TUNING, LifeTuning.defaults());
        world.far.put(id, far);
        world.region.join(id, far.name(), far.x(), far.z(), far.life());
        world.setDirty();
    }

    /**
     * A village wakes where one was heard of: it is that one. It keeps its name, and what was on its way to it now
     * goes to the real one.
     */
    static void arrived(ShopWorld world, ShopWorld.VillageEntry v) {
        long near = (long) SAME_PLACE * SAME_PLACE;
        world.far.values().stream().filter(f -> new BlockPos(f.x(), v.bell.getY(), f.z()).distSqr(v.bell) < near)
                .findFirst().ifPresent(f -> {
                    v.placeName = f.name();
                    world.far.remove(f.id());
                    if (v.life != null) world.region.adopt(f.id(), Regions.id(v));
                    else world.region.forget(f.id());
                    world.setDirty();
                });
    }

    /** Every few seconds: the far villages live up to today. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : List.copyOf(world.villages.values())) {
            if (v.life != null && !v.lookedAround) lookAround(level, world, v); // a world from before step 7
        }
        int date = date(level);
        for (FarVillage f : world.far.values()) {
            if (f.date() < date) {
                f.liveUntil(world.region, date, DAYS_A_LOOK);
                world.setDirty();
            }
        }
    }
}
