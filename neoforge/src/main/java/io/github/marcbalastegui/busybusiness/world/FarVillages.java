package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.region.FarVillage;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The villages of the region the player has not been to (DESIGN.md 6, "Entre aldeas": "de oídas"). When a village
 * wakes, the places where Minecraft puts villages within reach are looked up (without loading anything) and each one
 * lives in summary, in the core. Getting there, the real village takes its name and what was on its way to it.
 *
 * <p>The mod's own villages ({@link TownStructure}) are heard of too. Whether one of them is really there depends on the
 * ground, which is slow to work out: that is done on another thread, and they are heard of a few seconds later.
 */
public final class FarVillages {
    private FarVillages() {}

    /** A real village this near a heard-of one is that one. */
    private static final int SAME_PLACE = 160;
    /** Days a far village lives at most each time it is looked at: catching up after a long while goes in steps. */
    private static final int DAYS_A_LOOK = 3;
    private static final int EVERY = 100;

    /** The world's date, as the calendar counts it. */
    static int date(ServerLevel level) { return ShopWorld.get(level).dateOf(level.getDayTime() / 24000L); }

    /** The villages Minecraft would put within reach of this one, not known yet, are heard of. */
    static void lookAround(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        if (!Regions.enabled) return;
        v.lookedAround = true;
        Estates.lookAround(level, world, v);
        world.setDirty();
        if (!v.lookedForTowns) lookForTowns(level, v.bell);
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
                culture(level, villages.get().value(), at).ifPresent(culture -> hear(level, world, at, culture, "far:", c.toLong(), 6, 13)); // 6 to 18 grown-ups
            }
        }
    }

    // ---------------------------------------------------------------- the mod's own villages

    /** What the ids of our own villages begin with, while they are only heard of. */
    static final String TOWN = "far:town:";

    /**
     * How far they are heard of. They are few and far between, and big: they are talked of further than two villages
     * have dealings ({@code neighbourBlocks}), so most of these are not neighbours, only a place to go.
     */
    private static final int TALKED_OF = 3000;

    /** What has already been worked out of the overworld, so that the next village to wake does not do it again. */
    private static final Map<ChunkPos, Optional<TownStructure.Expected>> WORKED_OUT = new ConcurrentHashMap<>();

    /** The towns found round a village, on their way to the game's thread. */
    private record Found(ServerLevel level, BlockPos bell, Map<ChunkPos, TownStructure.Expected> towns) {}

    private static final Queue<Found> FOUND = new ConcurrentLinkedQueue<>();
    /** The bells round which they are being looked for. */
    private static final Set<BlockPos> LOOKING = ConcurrentHashMap.newKeySet();

    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        FOUND.clear();
        LOOKING.clear();
        WORKED_OUT.clear();
    }

    private static void lookForTowns(ServerLevel level, BlockPos bell) {
        if (!LOOKING.add(bell)) return;
        Util.backgroundExecutor().execute(() -> {
            try {
                Map<ChunkPos, TownStructure.Expected> towns = towns(level, maybeTowns(level, bell, TALKED_OF));
                if (level.getServer().isRunning()) FOUND.add(new Found(level, bell, towns));
            } catch (RuntimeException e) {
                BusyBusiness.LOGGER.error("The towns round {} could not be looked for", bell, e);
            }
        });
    }

    private static Optional<StructureSet> townSet(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)
                .getOptional(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town"));
    }

    private static Optional<TownStructure> town(ServerLevel level) {
        return townSet(level).flatMap(s -> s.structures().stream().map(e -> e.structure().value())
                .filter(TownStructure.class::isInstance).map(TownStructure.class::cast).findFirst());
    }

    /** Where our own villages may begin within reach, by their place and biome: the ground is still to be looked at. */
    static List<ChunkPos> maybeTowns(ServerLevel level, BlockPos bell, int reach) {
        Optional<TownStructure> town = town(level);
        if (town.isEmpty() || !(townSet(level).orElseThrow().placement() instanceof RandomSpreadStructurePlacement spread)) return List.of();
        var state = level.getChunkSource().getGeneratorState();
        ChunkPos centre = new ChunkPos(bell);
        int spacing = spread.spacing(), chunks = reach / 16 + spacing;
        List<ChunkPos> out = new ArrayList<>();
        for (int rx = Math.floorDiv(centre.x - chunks, spacing); rx <= Math.floorDiv(centre.x + chunks, spacing); rx++) {
            for (int rz = Math.floorDiv(centre.z - chunks, spacing); rz <= Math.floorDiv(centre.z + chunks, spacing); rz++) {
                ChunkPos c = spread.getPotentialStructureChunk(state.getLevelSeed(), rx * spacing, rz * spacing);
                if (c.getMiddleBlockPosition(bell.getY()).distSqr(bell) > (double) reach * reach) continue;
                if (town.get().cultureAt(level, c).isPresent() && spread.isStructureChunk(state, c.x, c.z)) out.add(c);
            }
        }
        return out;
    }

    /** Those of them where there is one. Slow: not on the game's own thread. */
    static Map<ChunkPos, TownStructure.Expected> towns(ServerLevel level, List<ChunkPos> maybe) {
        Map<ChunkPos, TownStructure.Expected> out = new HashMap<>();
        Optional<TownStructure> town = town(level);
        if (town.isEmpty() || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return out;
        for (ChunkPos c : maybe) {
            if (!level.getServer().isRunning()) break;
            WORKED_OUT.computeIfAbsent(c, k -> town.get().expected(level, k)).filter(e -> !madeWithout(level, c)).ifPresent(e -> out.put(c, e));
        }
        return out;
    }

    /** Whether that land was made and saved without the village: in a world from before the mod, or before its biome had them. */
    private static boolean madeWithout(ServerLevel level, ChunkPos c) {
        var starts = new CollectFields(new FieldSelector("structures", CompoundTag.TYPE, "starts"));
        try {
            level.getChunkSource().chunkScanner().scanChunk(c, starts).join();
        } catch (java.util.concurrent.CompletionException e) {
            return false; // it cannot be read: as if it was still to be made
        }
        if (!(starts.getResult() instanceof CompoundTag chunk) || !chunk.getCompound("structures").contains("starts")) return false;
        String id = BusyBusiness.MOD_ID + ":town";
        return !chunk.getCompound("structures").getCompound("starts").getCompound(id).getString("id").equals(id);
    }

    /** Those already found are heard of. */
    private static void hearOfTowns(ShopWorld world, ServerLevel level) {
        for (Found f = FOUND.peek(); f != null && f.level == level; f = FOUND.peek()) {
            FOUND.remove();
            LOOKING.remove(f.bell);
            ShopWorld.VillageEntry v = world.villages.get(f.bell);
            if (v == null || !Regions.enabled) continue;
            v.lookedForTowns = true;
            f.towns.forEach((c, t) -> {
                // Nobody trades with the tribe nor speaks of it: whoever wants to meet it has to find it (a proposal).
                if (t.culture().equals(io.github.marcbalastegui.busybusiness.core.life.VillageLife.TRIBE)) return;
                // As many as are born in one: more than in any village of the game.
                if (!known(world, t.square())) hear(level, world, t.square(), t.culture(), TOWN, c.toLong(), 80, 21);
            });
            world.setDirty();
        }
    }

    /**
     * The nearest of our own villages within reach that nobody has been to, for whoever knows the roads to tell of it.
     */
    static Optional<FarVillage> townToTellOf(ShopWorld world, BlockPos from) {
        return world.far.values().stream().filter(f -> f.id().startsWith(TOWN))
                .filter(f -> Math.hypot(f.x() - from.getX(), f.z() - from.getZ()) <= TALKED_OF)
                .min(java.util.Comparator.comparingDouble(f -> Math.hypot(f.x() - from.getX(), f.z() - from.getZ())));
    }

    /**
     * For the game tests: what is said of the villages round here and is not so. Slow.
     *
     * @return the towns said to be there first, and then the faults
     */
    public static List<String> townFaults(ServerLevel level, BlockPos from, int reach) {
        List<String> out = new ArrayList<>();
        List<ChunkPos> maybe = maybeTowns(level, from, reach);
        var said = towns(level, maybe);
        out.add(Integer.toString(said.size()));
        var source = level.getChunkSource();
        for (ChunkPos c : maybe) {
            TownStructure town = town(level).orElseThrow();
            var start = town.generate(level.registryAccess(), source.getGenerator(), source.getGenerator().getBiomeSource(),
                    source.randomState(), level.getStructureManager(), level.getSeed(), c, 0, level, town.biomes()::contains);
            var e = said.get(c);
            if (start.isValid() != (e != null)) out.add(c + (start.isValid() ? " has one nobody knows of" : " has none"));
            if (e == null || !start.isValid()) continue;
            TownPlan plan = ((TownPieces.Ground) start.getPieces().get(0)).town.plan();
            if (Math.hypot(plan.bell().getX() - e.square().getX(), plan.bell().getZ() - e.square().getZ()) > SAME_PLACE / 2.0) {
                out.add(c + " has its bell at " + plan.bell() + " and not by " + e.square());
            }
            if (!plan.culture.equals(e.culture())) out.add(c + " is of " + plan.culture + " and not of " + e.culture());
        }
        return out;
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

    private static void hear(ServerLevel level, ShopWorld world, BlockPos at, String culture, String kind, long key,
                             int few, int over) {
        String id = kind + key;
        long seed = level.getSeed() ^ key * 6364136223846793005L;
        int adults = few + (int) Math.floorMod(seed, (long) over);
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
        hearOfTowns(world, level);
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : List.copyOf(world.villages.values())) {
            if (v.life != null && !v.lookedAround) lookAround(level, world, v); // a world from before step 7
            else if (v.life != null && !v.lookedForTowns && Regions.enabled) lookForTowns(level, v.bell); // or from before these were heard of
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
