package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.DriftBlock;
import io.github.marcbalastegui.busybusiness.core.town.Storms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The storms of the villages of the desert (Marc, 27 Dec): on the day the others have rain or a flood, by the same calendar
 * ({@link Downpours}), here it is sand. With the first level one sees less and hardly anything else; with the second the
 * souk shuts and the sand piles up against the walls; with the third it is nearly a block deep, and whirlwinds cross the
 * village. The windkeepers ({@link Windkeepers}) see to it before, during and after. The figures are a proposal.
 */
public final class Sandstorms {
    private Sandstorms() {}

    /** Ticks since the dawn of the day of the storm: the sand begins to pile up and is as high as it gets, it stops blowing, and what is left is gone. */
    static final int RISES = 5000, FULL = 7600, ENDS = 24000, GONE = 38000;
    /** How many layers each level gets to, of eight in a block. */
    private static final int[] DEEPEST = {0, 1, 4, 7};
    private static final int CHUNKS_A_TICK = 2, ROOFS = 9;
    /** Seconds from one whirlwind to the next, how many at a time, and from how far they come. */
    private static final int WHIRL_EVERY = 22, WHIRLS = 2, FROM = 46;
    /** Out of so many, one that runs home loses the way; how many at a time, and for how long at most if nobody comes. */
    private static final int LOSES_WAY = 3, MOST_LOST = 4, FINDS_WAY = 20 * 75;

    private static final Map<BlockPos, Integer> SWEEP = new HashMap<>();
    /** Who does not find the way home, in which village and since when. */
    private record Lost(BlockPos bell, long since) {}
    private static final Map<UUID, Lost> LOST = new HashMap<>();
    /** The whirlwinds undone in each village, and the lost taken home. For the tests. */
    private static final Map<BlockPos, Integer> UNDONE = new HashMap<>(), GUIDED = new HashMap<>();

    /** Whether the storms of this village are of sand. */
    public static boolean is(ShopWorld.VillageEntry v) { return v.life != null && "desert".equals(v.life.culture()); }

    /** The level of it here, 1 to 3: what elsewhere is only rain is here the first. */
    public static int level(Storms.Storm s) { return Math.max(1, s.level()); }

    /** The level of the one that blows here now, or 0. */
    public static int blows(ServerLevel level, ShopWorld.VillageEntry v) {
        return !is(v) ? 0 : Downpours.now(level).filter(s -> s.since() >= Downpours.RAINS_FROM && s.since() < ENDS).map(s -> level(s.storm())).orElse(0);
    }

    /** Whether there is sand to be in the streets here now: from the first of it until it is all cleared. */
    private static boolean isAbout(ServerLevel level, ShopWorld.VillageEntry v) {
        return is(v) && Downpours.now(level).filter(s -> s.since() >= -24000 && s.since() < GONE).isPresent();
    }

    // ---------------------------------------------------------------- every second, every tick

    static void tick(ServerLevel level, ShopWorld.VillageEntry v, Storms.Storm s, long t) {
        if (t >= GONE) {
            clear(level, v);
            return;
        }
        if (level(s) >= 3 && t >= RISES && t < ENDS) SandGust.tick(level, v);
        if (level(s) < 3 || t < RISES || t >= ENDS || level.getGameTime() / 20 % WHIRL_EVERY != 0 || v.life.occupied()) return;
        List<ServerPlayer> here = level.players().stream().filter(p -> p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 24)).toList();
        if (here.isEmpty() || whirls(level, v).size() >= WHIRLS) return;
        ServerPlayer by = here.get(level.random.nextInt(here.size()));
        // Past the player or past the bell, never far from either: the rest nobody would see.
        BlockPos to = level.random.nextBoolean() && by.blockPosition().closerThan(v.bell, 60) ? by.blockPosition() : v.bell;
        double aside = (level.random.nextDouble() * 2 - 1) * 14;
        whirl(level, v, new Vec3(to.getX() - Surge.WIND_X * FROM - Surge.WIND_Z * aside, 0, to.getZ() - Surge.WIND_Z * FROM + Surge.WIND_X * aside));
    }

    /** One that starts here. Public for the tests. */
    public static Whirlwind whirl(ServerLevel level, ShopWorld.VillageEntry v, Vec3 at) {
        Whirlwind w = new Whirlwind(level, v.bell, new Vec3(at.x, Downpours.street(level, v), at.z));
        level.addFreshEntity(w);
        return w;
    }

    public static List<Whirlwind> whirls(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(Whirlwind.class, new AABB(v.bell).inflate(ShopService.radius(v) + 64));
    }

    static void undone(BlockPos bell) { UNDONE.merge(bell, 1, Integer::sum); }
    public static int undoneAt(BlockPos bell) { return UNDONE.getOrDefault(bell, 0); }
    public static int guidedAt(BlockPos bell) { return GUIDED.getOrDefault(bell, 0); }

    /** Every tick, the sand comes up. It is the windkeepers who take it away. */
    static void steer(ServerLevel level, ShopWorld.VillageEntry v, Storms.Storm s, long t) {
        if (t < RISES || t >= ENDS) return;
        int r = (ShopService.radius(v) >> 4) + 2, side = 2 * r + 1, n = SWEEP.merge(v.bell, 1, Integer::sum);
        for (int i = 0; i < CHUNKS_A_TICK; i++) {
            int k = Math.floorMod(n * CHUNKS_A_TICK + i, side * side);
            chunk(level, v, (v.bell.getX() >> 4) - r + k % side, (v.bell.getZ() >> 4) - r + k / side, level(s), (t - RISES) / (double) (FULL - RISES));
        }
    }

    /** All of it at once. For the tests. */
    public static void sweepAll(ServerLevel level, ShopWorld.VillageEntry v) {
        Downpours.now(level).ifPresent(s -> {
            for (int i = 0; i < 400; i++) steer(level, v, s.storm(), s.since());
        });
    }

    // ---------------------------------------------------------------- the sand

    private static void chunk(ServerLevel level, ShopWorld.VillageEntry v, int cx, int cz, int strength, double risen) {
        if (level.getChunkSource().getChunkNow(cx, cz) == null) return;
        int street = Downpours.street(level, v);
        for (int x = cx << 4; x < (cx + 1) << 4; x++) {
            for (int z = cz << 4; z < (cz + 1) << 4; z++) {
                int edge = Downpours.deepest(v, x, z);
                if (edge == 0) continue;
                int y = ground(level, x, z);
                BlockPos p = new BlockPos(x, y, z);
                boolean roof = y > street + 2;
                if (y < street - 4 || roof && (strength < 3 || y > street + ROOFS || !v.town.isHouse(p) && !v.town.isBuilding(p))) continue;
                int deep = deep(level, p, strength);
                deep = Mth.ceil(Math.min(roof ? Math.min(deep, 3) : deep, DEEPEST[strength]) * Math.min(1, risen) * Math.min(1, edge / 4.0));
                if (deep > 0) pile(level, p, deep);
            }
        }
    }

    /** Where one stands, on the ground under the sand. */
    private static int ground(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        while (p.getY() > level.getMinBuildHeight() && level.getBlockState(p).is(ModContent.DRIFT.get())) p.move(Direction.DOWN);
        return p.getY() + 1;
    }

    /** As in the drawings: in waves over the open ground, and piled up against whatever stands there. */
    private static int deep(ServerLevel level, BlockPos p, int strength) {
        int x = p.getX(), z = p.getZ();
        double wave = 0.5 + 0.5 * Math.sin(x * 0.55 + z * 0.23) * Math.cos(z * 0.47 - x * 0.13) + 0.18 * Math.sin(x * 1.7 + z * 2.3), near = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 2; i >= 1; i--) if (level.isLoaded(p.relative(d, i)) && level.getBlockState(p.relative(d, i)).blocksMotion()) near = Math.max(near, i == 1 ? 1 : 0.55);
        }
        return (int) Math.round(switch (strength) {
            case 1 -> 1.5 * wave + 0.4 * near - 0.7;
            case 2 -> 2.6 * wave + 1.8 * near - 0.3;
            default -> 4.2 * wave + 3.2 * near;
        });
    }

    /** At least this many layers, where there is nothing but air over good ground. */
    private static void pile(ServerLevel level, BlockPos p, int layers) {
        BlockState s = level.getBlockState(p), under = level.getBlockState(p.below());
        boolean sand = s.is(ModContent.DRIFT.get());
        if (sand ? s.getValue(DriftBlock.LAYERS) >= layers : !s.isAir()) return;
        if (!sand && (under.hasBlockEntity() || !under.isFaceSturdy(level, p.below(), Direction.UP) && !under.is(Blocks.DIRT_PATH))) return;
        level.setBlock(p, ModContent.DRIFT.get().defaultBlockState().setValue(DriftBlock.LAYERS, layers), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    static boolean isOurs(BlockState s) { return s.is(ModContent.DRIFT.get()) || s.is(ModContent.WINDBREAK.get()) || s.is(ModContent.WIND_STAKE.get()); }

    static void remove(ServerLevel level, BlockPos p) { level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }

    /** From a storm that is over. */
    public static void forget(ServerLevel level, BlockPos p) {
        if (ShopWorld.get(level).villages.values().stream().noneMatch(v -> v.bell.closerThan(p, ShopService.radius(v) + 48) && isAbout(level, v))) remove(level, p);
    }

    /** Whatever is still about, all of it. */
    public static void clear(ServerLevel level, ShopWorld.VillageEntry v) { find(level, v, Sandstorms::isOurs).forEach(p -> remove(level, p)); }

    /** The blocks of a kind in the village. */
    static List<BlockPos> find(ServerLevel level, ShopWorld.VillageEntry v, Predicate<BlockState> what) {
        List<BlockPos> out = new ArrayList<>();
        int r = ShopService.radius(v) + 16;
        for (int cx = (v.bell.getX() - r) >> 4; cx <= (v.bell.getX() + r) >> 4; cx++) {
            for (int cz = (v.bell.getZ() - r) >> 4; cz <= (v.bell.getZ() + r) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                    if (y0 + 15 < v.bell.getY() - 20 || y0 > v.bell.getY() + 24) continue;
                    LevelChunkSection s = chunk.getSection(i);
                    if (s.hasOnlyAir() || !s.maybeHas(what)) continue;
                    for (int n = 0; n < 4096; n++) {
                        if (what.test(s.getBlockState(n & 15, n >> 8, n >> 4 & 15))) out.add(new BlockPos((cx << 4) + (n & 15), y0 + (n >> 8), (cz << 4) + (n >> 4 & 15)));
                    }
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- whoever loses the way

    /** Whoever runs home without a scarf may not find it, if there is somebody to go and look for them. */
    static void maybeLost(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        if (blows(level, v) < 2 || v.village.hasCover(mc.getUUID()) || level.random.nextInt(LOSES_WAY) != 0
                || LOST.values().stream().filter(l -> l.bell.equals(v.bell)).count() >= MOST_LOST || Windkeepers.of(level, v).isEmpty()) return;
        lose(level, v, mc);
    }

    /** Public for the tests. */
    public static void lose(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) { LOST.put(mc.getUUID(), new Lost(v.bell, level.getGameTime())); }

    /** Whether they are still lost: they stand there or go round in circles. */
    static boolean isLost(ServerLevel level, UUID id) {
        Lost l = LOST.get(id);
        if (l == null) return false;
        long since = level.getGameTime() - l.since;
        if (since >= 0 && since < FINDS_WAY) return true;
        LOST.remove(id);
        return false;
    }

    static List<Villager> lost(ServerLevel level, ShopWorld.VillageEntry v) {
        LOST.keySet().removeIf(id -> LOST.get(id).bell.equals(v.bell) && !(level.getEntity(id) instanceof Villager mc && mc.isAlive() && Downpours.homeOf(id) != null));
        return LOST.entrySet().stream().filter(e -> e.getValue().bell.equals(v.bell)).map(e -> (Villager) level.getEntity(e.getKey())).toList();
    }

    static void found(BlockPos bell, UUID id) { if (LOST.remove(id) != null) GUIDED.merge(bell, 1, Integer::sum); }

    // ---------------------------------------------------------------- the goods

    /** Food with nothing over it but the sky, or a cloth, is full of sand by the end of it. */
    static boolean isOpen(ServerLevel level, BlockPos storeroom) { return level.canSeeSky(storeroom.above()); }

    /** For the debug command. */
    static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        Optional<Downpours.Now> s = Downpours.now(level);
        return "sand " + blows(level, v) + " since " + s.map(Downpours.Now::since).orElse(0L) + ", drifts " + find(level, v, x -> x.is(ModContent.DRIFT.get())).size()
                + ", whirlwinds " + whirls(level, v).size() + " (" + undoneAt(v.bell) + " undone), lost " + LOST.size() + " (" + guidedAt(v.bell) + " taken home); " + Windkeepers.report(level, v);
    }
}
