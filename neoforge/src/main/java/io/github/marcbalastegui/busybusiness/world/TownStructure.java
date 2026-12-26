package io.github.marcbalastegui.busybusiness.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.IntBinaryOperator;

/**
 * The villages laid out in blocks that come with the world (DESIGN.md 6, "Aldeas propias"). In each place it looks which
 * layout, and turned which way, suits the ground best; where none does, there is no village. How often they are tried is
 * in {@code worldgen/structure_set/town.json}, and in which biomes and how rough the ground may be, in
 * {@code worldgen/structure/town.json}.
 */
public final class TownStructure extends Structure {
    public static final MapCodec<TownStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            Codec.doubleRange(0, 16).optionalFieldOf("roughness", 3.0).forGetter((TownStructure s) -> s.roughness))
            .apply(i, TownStructure::new));

    /** Of the ways that suit the ground, one of this many best ones: two villages on a plain are not the same. */
    private static final int BEST = 6;
    /** More than this between the highest and the lowest ground, and it is not worth looking closer. */
    private static final int HILLY = 26;

    /** Blocks between the heights that are worked out. */
    private static final int GRID = 16;
    /** It may stand a little to one side: no more, as Minecraft builds nothing further than 8 chunks from where it begins. */
    private static final int[][] ASIDE = {{0, 0}, {14, 0}, {-14, 0}, {0, 14}, {0, -14}};

    /** How much may be dug or filled, in blocks, on average. */
    private final double roughness;

    private TownStructure(StructureSettings settings, double roughness) {
        super(settings);
        this.roughness = roughness;
    }

    @Override
    public StructureType<?> type() { return ModContent.TOWN_STRUCTURE.get(); }

    private record Way(TownGround ground, double work) {}

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int x = c.chunkPos().getMiddleBlockX(), z = c.chunkPos().getMiddleBlockZ(), sea = c.chunkGenerator().getSeaLevel();
        var biome = biome(c.chunkGenerator(), c.randomState(), c.chunkPos());
        if (!c.validBiome().test(biome)) return Optional.empty();
        String culture = Neighbours.culture(biome);
        Map<Long, Integer> known = new HashMap<>();
        IntBinaryOperator exact = (a, b) -> known.computeIfAbsent(BlockPos.asLong(a, 0, b), k -> c.chunkGenerator()
                .getBaseHeight(a, b, Heightmap.Types.WORLD_SURFACE_WG, c.heightAccessor(), c.randomState()));
        // Working out a height is slow: one every so many blocks, and the rest in between.
        IntBinaryOperator ground = (a, b) -> {
            int a0 = Math.floorDiv(a, GRID) * GRID, b0 = Math.floorDiv(b, GRID) * GRID, da = a - a0, db = b - b0;
            int near = exact.applyAsInt(a0, b0) * (GRID - da) + (da == 0 ? 0 : exact.applyAsInt(a0 + GRID, b0) * da);
            int far = db == 0 ? 0 : exact.applyAsInt(a0, b0 + GRID) * (GRID - da) + (da == 0 ? 0 : exact.applyAsInt(a0 + GRID, b0 + GRID) * da);
            return Math.floorDiv(near * (GRID - db) + far * db + GRID * GRID / 2, GRID * GRID);
        };
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, wet = 0;
        for (int a = -2; a <= 2; a++) {
            for (int b = -2; b <= 2; b++) {
                int h = ground.applyAsInt(Math.floorDiv(x + a * 32, GRID) * GRID, Math.floorDiv(z + b * 32, GRID) * GRID);
                low = Math.min(low, h);
                high = Math.max(high, h);
                if (h <= sea) wet++;
            }
        }
        if (high - low > HILLY || wet > 5) return Optional.empty();
        List<Way> ways = new ArrayList<>();
        for (ResourceLocation id : TownLayout.all()) {
            for (int turn = 0; turn < 4; turn++) {
                for (int[] off : ASIDE) {
                    TownGround g = TownGround.at(id, culture, turn, x + off[0], z + off[1]);
                    if (g == null) continue;
                    double work = g.settle(ground, sea, roughness);
                    if (work < Double.POSITIVE_INFINITY) ways.add(new Way(g, work));
                }
            }
        }
        if (ways.isEmpty()) return Optional.empty();
        ways.sort(Comparator.comparingDouble(Way::work));
        TownGround town = ways.get(c.random().nextInt(Math.min(BEST, ways.size()))).ground;
        return Optional.of(new GenerationStub(new BlockPos(town.x(), town.levels()[0], town.z()), b -> {
            b.addPiece(new TownPieces.Ground(town));
            for (int i = 0; i < town.levels().length; i++) b.addPiece(new TownPieces.Block(c.structureTemplateManager(), town, i));
        }));
    }

    /** The biome that decides whether a village begins in this chunk, and what it is built with. */
    private static Holder<Biome> biome(ChunkGenerator generator, RandomState random, ChunkPos chunk) {
        return generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(chunk.getMiddleBlockX()),
                QuartPos.fromBlock(generator.getSeaLevel() + 8), QuartPos.fromBlock(chunk.getMiddleBlockZ()), random.sampler());
    }

    /** A village the world has, whether its land is made yet or not: where its square is, and its kind. */
    public record Expected(BlockPos square, String culture) {}

    /** The kind a village begun in this chunk would be; empty if its biome has none. Quick: the ground is not looked at. */
    Optional<String> cultureAt(ServerLevel level, ChunkPos chunk) {
        var biome = biome(level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), chunk);
        return biomes().contains(biome) ? Optional.of(Neighbours.culture(biome)) : Optional.empty();
    }

    /**
     * The village the world puts in this chunk, if the ground there suits one. Nothing is loaded nor made, but it takes a
     * good while: not on the game's own thread.
     */
    Optional<Expected> expected(ServerLevel level, ChunkPos chunk) {
        var source = level.getChunkSource();
        var generator = source.getGenerator();
        return cultureAt(level, chunk).flatMap(culture -> findValidGenerationPoint(new GenerationContext(level.registryAccess(),
                generator, generator.getBiomeSource(), source.randomState(), level.getStructureManager(), level.getSeed(), chunk, level,
                biomes()::contains)).map(stub -> new Expected(stub.position(), culture)));
    }

    /**
     * For the game tests: each layout, turned each way, on this ground. Says what is wrong with it: a building nobody
     * knows, no bell, or a street with a step too high to climb.
     */
    public static List<String> faults(IntBinaryOperator ground, int sea) {
        List<String> out = new ArrayList<>();
        if (TownLayout.all().isEmpty()) out.add("no layouts");
        for (ResourceLocation id : TownLayout.all()) {
            for (int turn = 0; turn < 4; turn++) {
                TownGround g = TownGround.at(id, null, turn, 1000, -1000);
                if (g == null) {
                    out.add(id + " has a block nobody knows");
                    break;
                }
                TownPlan plan = g.settle(ground, sea, 16) < Double.POSITIVE_INFINITY ? g.plan() : null;
                if (plan == null || plan.pieces.stream().anyMatch(p -> p.place().design() == null)) {
                    out.add(id + " turned " + turn + " has no place, no bell or an unknown building");
                    continue;
                }
                for (int x = 1000 - 130; x < 1000 + 130; x++) {
                    for (int z = -1000 - 130; z < -1000 + 130; z++) {
                        if ("wsLT".indexOf(g.cell(x, z)) < 0) continue;
                        int h = g.height(x, z);
                        if ("wsLT".indexOf(g.cell(x + 1, z)) >= 0 && Math.abs(h - g.height(x + 1, z)) > 1
                                || "wsLT".indexOf(g.cell(x, z + 1)) >= 0 && Math.abs(h - g.height(x, z + 1)) > 1) {
                            out.add(id + " turned " + turn + " cannot be walked at " + x + " " + z);
                        }
                    }
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- telling the village what it is

    private record Found(ServerLevel level, TownPlan plan) {}

    /** The villages seen as the world is made or loaded, which is not done on the game's own thread. */
    private static final ConcurrentLinkedQueue<Found> FOUND = new ConcurrentLinkedQueue<>();

    static void found(ServerLevel level, TownGround ground) {
        TownPlan plan = ground.plan();
        if (plan != null) FOUND.add(new Found(level, plan));
    }

    /**
     * In case the world was not saved after the village was made. And the ground that had been something else until the
     * wild plants had grown ({@link TownPalette}) is itself again: once, as the chunk is finished.
     */
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.getChunk().hasAnyStructureReferences()) return;
        for (StructureStart start : event.getChunk().getAllStarts().values()) {
            if (!start.isValid() || !(start.getStructure() instanceof TownStructure)) continue;
            for (StructurePiece p : start.getPieces()) if (p instanceof TownPieces.Ground g && g.town != null) found(level, g.town);
        }
        if (!event.isNewChunk() || !(event.getChunk() instanceof LevelChunk chunk)) return;
        chunk.getAllReferences().forEach((structure, starts) -> {
            if (!(structure instanceof TownStructure)) return;
            for (long at : starts) {
                // Made long before this chunk could be finished: it is there, and nothing is waited for.
                ChunkAccess from = level.getChunkSource().getChunk(ChunkPos.getX(at), ChunkPos.getZ(at), ChunkStatus.STRUCTURE_STARTS, false);
                StructureStart start = from == null ? null : from.getStartForStructure(structure);
                if (start == null) {
                    io.github.marcbalastegui.busybusiness.BusyBusiness.LOGGER.warn("The village begun at {} is not there for {}", new ChunkPos(at), chunk.getPos());
                    continue;
                }
                for (StructurePiece p : start.getPieces()) if (p instanceof TownPieces.Ground g) g.release(chunk);
            }
        });
    }

    public static void onServerStopped(ServerStoppedEvent event) { FOUND.clear(); }

    /** The bell of the village laid out near here, for the game tests; or null. */
    public static BlockPos bellNear(ServerLevel level, BlockPos p) {
        return ShopWorld.get(level).plans.stream().map(TownPlan::bell).filter(b -> b.closerThan(p, 160)).findFirst().orElse(null);
    }

    /** Each second, on the game's thread. */
    static void tick() {
        for (Found f = FOUND.poll(); f != null; f = FOUND.poll()) {
            ShopWorld world = ShopWorld.get(f.level);
            TownPlan plan = f.plan;
            if (world.plans.stream().anyMatch(p -> p.bell().equals(plan.bell()))) continue;
            world.plans.add(plan);
            world.towns.add(plan);
            world.setDirty();
        }
    }

    /** The beds grown-ups are born beside: some are left free, for who comes and for the children when they grow. */
    static boolean bornHere(RandomSource random) { return random.nextFloat() < 0.85f; }

    /** Whether one of our villages stands in this chunk or the ones beside it, while the world is being made. */
    public static boolean isAbout(net.minecraft.world.level.WorldGenLevel level, BlockPos at) {
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) {
                // A lake placed from a chunk's own corner reaches no further than the next one, which is always there.
                if (!level.hasChunk(x, z)) continue;
                var chunk = level.getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_REFERENCES, false);
                if (chunk == null) continue;
                for (var e : chunk.getAllReferences().entrySet()) {
                    if (e.getKey() instanceof TownStructure && !e.getValue().isEmpty()) return true;
                }
            }
        }
        return false;
    }

    /**
     * For the game tests: the ground round a village on this country, as steep places ("x, z: down 5"). Between two
     * blocks side by side outside it there may be no more of a step than there was, and three.
     */
    public static List<String> steps(java.util.function.IntBinaryOperator ground) {
        List<String> out = new ArrayList<>();
        for (ResourceLocation id : TownLayout.all()) {
            TownGround town = TownGround.at(id, null, 0, 0, 0);
            if (town == null || Double.isInfinite(town.settle(ground, 62, 3))) continue;
            int reach = town.layout().radius() + 40;
            for (int x = -reach; x < reach; x++) {
                for (int z = -reach; z < reach; z++) {
                    if (town.outside(x, z) <= 0 || town.cell(x, z) != '.' || town.cell(x + 1, z) != '.' || town.outside(x + 1, z) <= 0) continue;
                    int here = ground.applyAsInt(x, z), there = ground.applyAsInt(x + 1, z);
                    int step = Math.abs(town.blend(x, z, here) - town.blend(x + 1, z, there));
                    if (step > Math.abs(here - there) + 3) out.add(id.getPath() + " " + x + ", " + z + ": " + step);
                }
            }
        }
        return out;
    }

    /** For the game tests: how many trees of the streets of each layout are left out for being before the temple. */
    public static Map<String, Integer> treesNotPlanted() {
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (ResourceLocation id : TownLayout.all()) {
            for (int turn = 0; turn < 4; turn++) {
                TownGround town = TownGround.at(id, null, turn, 0, 0);
                if (town == null) continue;
                int reach = town.layout().radius() + 40, n = 0;
                for (int x = -reach; x <= reach; x++) {
                    for (int z = -reach; z <= reach; z++) if (town.cell(x, z) == 'T' && town.isBeforeTheTemple(x, z)) n++;
                }
                out.put(id.getPath() + "/" + turn, n);
            }
        }
        return out;
    }
}
