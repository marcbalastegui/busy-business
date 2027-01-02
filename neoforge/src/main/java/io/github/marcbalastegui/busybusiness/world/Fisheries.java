package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.region.Fishery;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The fisheries of the coast (Marc, 31 Dec), loose in the country like the estates: a hut, a table to salt at
 * and a jetty; the large ones are a small port, with a salting house, a quay and a boat with a sail. They live in the core ({@link Fishery}); their fish goes to the villages with the muleteer
 * ({@link Muleteers}), and the master sells it to whoever has the licence. The first time a player comes near, it is built.
 */
public final class Fisheries {
    private Fisheries() {}

    /** What marks the master and the fishermen: which fishery they are of. */
    public static final String KIND = "fishery";
    private static final String OF = Oddfolk.TAG + "_fishery", MASTER = Oddfolk.TAG + "_master", SPOT = Oddfolk.TAG + "_spot";
    public static final Fishery.Tuning TUNING = Fishery.Tuning.defaults();
    private static final int EVERY = 100;
    /** From this near a player sees it, and it is built. */
    private static final int SEEN = 96;
    /** What is bought in one go. */
    public static final int FEW = 16, MANY = 64;

    public static final class Entry {
        public final Fishery fishery;
        /** Where the shore begins at its left end, on its floor, and which way the sea is; null until it is built. */
        public BlockPos origin;
        public Direction sea;
        /** Who was seen stealing, and until what date the master sells them nothing. */
        final Map<String, Integer> thieves = new HashMap<>();

        public Entry(Fishery fishery, BlockPos origin, Direction sea) {
            this.fishery = fishery;
            this.origin = origin;
            this.sea = sea;
        }

        /** {@code a} along the shore, {@code b} out to sea (less than 0, on land). */
        public BlockPos at(int a, int y, int b) { return origin.relative(sea.getClockWise(), a).relative(sea, b).above(y); }

        boolean large() { return fishery.size() == Fishery.Size.LARGE; }

        int width() { return large() ? 33 : 9; }

        /** How far in from the water it reaches. */
        int land() { return large() ? 14 : 8; }

        /** Where the master stands: at the door of the hut, or of the salting house. */
        public BlockPos door() { return large() ? at(12, 0, -2) : at(3, 0, -1); }
    }

    // ---------------------------------------------------------------- finding them

    /** How far from a village one is looked for, and how far apart they are, from villages and from each other. */
    private static final int NEAREST = 160, FURTHEST = 900, FROM_A_BELL = 130, APART = 700;

    /** The coast nearest to this village gets a fishery, if it has none near. */
    static void lookForCoast(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        v.lookedForCoast = true;
        world.setDirty();
        Random random = new Random(level.getSeed() ^ v.bell.asLong() * 40503L);
        double start = random.nextDouble() * Math.PI * 2;
        for (int r = NEAREST; r <= FURTHEST; r += 40) {
            for (int i = 0; i < 24; i++) {
                double angle = start + Math.PI * 2 * i / 24;
                BlockPos at = new BlockPos(v.bell.getX() + (int) (Math.cos(angle) * r), level.getSeaLevel(), v.bell.getZ() + (int) (Math.sin(angle) * r));
                if (isWater(level, at) || !isCoast(level, at)) continue;
                if (world.fisheries.values().stream().anyMatch(e -> flat(e.fishery.x(), e.fishery.z(), at) < APART)) {
                    return; // this coast has one already: its muleteer comes here too
                }
                if (world.villages.keySet().stream().anyMatch(b -> flat(b.getX(), b.getZ(), at) < FROM_A_BELL)) continue;
                found(level, world, at, random.nextInt(3) == 0 ? Fishery.Size.LARGE : Fishery.Size.SMALL);
                return;
            }
        }
    }

    private static boolean isWater(ServerLevel level, BlockPos at) {
        var biome = level.getBiome(at);
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER);
    }

    private static boolean isCoast(ServerLevel level, BlockPos at) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBiome(at.relative(d, 36)).is(BiomeTags.IS_OCEAN)) return true;
        return false;
    }

    private static double flat(int x, int z, BlockPos b) { return Math.hypot(x - b.getX(), z - b.getZ()); }

    /** A new one here. Public for the debug command and the tests. */
    public static Entry found(ServerLevel level, ShopWorld world, BlockPos at, Fishery.Size size) {
        String id = "fishery:" + at.asLong();
        Entry e = new Entry(Fishery.found(TUNING, id, size, at.getX(), at.getZ(), Neighbours.culture(level, at),
                level.getSeed() ^ at.asLong(), FarVillages.date(level)), null, null);
        world.fisheries.put(id, e);
        world.setDirty();
        return e;
    }

    // ---------------------------------------------------------------- every few seconds

    /** When a place on the shore was last looked for, by fishery. Not saved. */
    private static final Map<String, Long> LOOKED = new HashMap<>();
    private static final long LOOK_AGAIN = 20 * 60;
    /** How many times it did not fit, with a player near, and how many are enough. Not saved. */
    private static final Map<String, Integer> TRIES = new HashMap<>();
    private static final int ENOUGH = 3;

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD || level.getGameTime() % EVERY != 0) return;
        if (Regions.enabled) {
            // One village at a time: looking for the sea is not free.
            world.villages.values().stream().filter(v -> v.life != null && !v.lookedForCoast).findFirst().ifPresent(v -> lookForCoast(level, world, v));
        }
        int date = FarVillages.date(level);
        for (Entry e : List.copyOf(world.fisheries.values())) {
            if (e.fishery.date() < date) {
                e.fishery.liveUntil(world.region, BusyBusiness.CATALOG, date);
                world.setDirty();
            }
            BlockPos centre = e.origin != null ? e.origin : new BlockPos(e.fishery.x(), level.getSeaLevel(), e.fishery.z());
            if (!level.isLoaded(centre) || !Oddfolk.playerNear(level, new BlockPos(centre.getX(), level.getSeaLevel(), centre.getZ()), SEEN)) continue;
            if (e.origin == null && LOOKED.getOrDefault(e.fishery.id(), Long.MIN_VALUE / 2) <= level.getGameTime() - LOOK_AGAIN) {
                LOOKED.put(e.fishery.id(), level.getGameTime());
                if (build(level, world, e)) TRIES.remove(e.fishery.id());
                else if (TRIES.merge(e.fishery.id(), 1, Integer::sum) >= ENOUGH && e.large()) {
                    // No room on this coast for a large one: a small one, then.
                    TRIES.remove(e.fishery.id());
                    e = new Entry(Fishery.found(TUNING, e.fishery.id(), Fishery.Size.SMALL, e.fishery.x(), e.fishery.z(),
                            Neighbours.culture(level, centre), level.getSeed() ^ centre.asLong(), date), null, null);
                    world.fisheries.put(e.fishery.id(), e);
                    LOOKED.remove(e.fishery.id());
                    world.setDirty();
                }
            }
            if (e.origin != null && Presence.ready(level, e.origin, 1)) stand(level, e);
        }
    }

    // ---------------------------------------------------------------- building it

    /**
     * How far from where it was heard of it may stand; how uneven the shore may be, and which part of the land may have to be won
     * from the sea, or of the sea dug out (in hundredths): the best places first.
     */
    private static final int REACH = 60;
    private static final int[][] SLOPES = {{2, 0}, {4, 10}, {8, 20}, {8, 40}};
    /** The deepest it is filled up, and the highest bank that is dug away for the boats. */
    private static final int FILL = 9, DIG = 3;

    /** A jetty: its first block along the shore, how wide and how long it is. */
    private record Jetty(int a, int width, int length) {}

    private static final Jetty QUAY = new Jetty(14, 3, 20);
    /** The fishing boat of a large one lies along the quay: its left side, its stern, and half its beam from stern to bow. */
    private static final int SHIP_A = 18, SHIP_B = 7;
    private static final int[] BEAM = {1, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 0};

    /** On the shore nearest to where it was heard of. False if there is none with water enough for the boats. */
    public static boolean build(ServerLevel level, ShopWorld world, Entry e) { return build(level, world, e, level.getSeaLevel()); }

    /** With the water just under this height: a flat world has its sea somewhere else. */
    public static boolean build(ServerLevel level, ShopWorld world, Entry e, int seaLevel) {
        Shore shore = new Shore(level, e.fishery.x(), e.fishery.z(), seaLevel);
        for (int[] slope : SLOPES) {
            for (int r = 0; r <= REACH; r += 4) {
                for (int dx = -r; dx <= r; dx += 4) {
                    for (int dz = -r; dz <= r; dz += 4) {
                        if (r > 0 && Math.abs(dx) != r && Math.abs(dz) != r) continue;
                        for (Direction sea : Direction.Plane.HORIZONTAL) {
                            e.origin = new BlockPos(e.fishery.x() + dx, seaLevel + 1, e.fishery.z() + dz);
                            e.sea = sea;
                            if (!fits(shore, e, slope[0], slope[1])) continue;
                            raise(level, e);
                            world.setDirty();
                            return true;
                        }
                    }
                }
            }
        }
        e.origin = null;
        e.sea = null;
        return false;
    }

    /** The air just above the ground, under the trees. */
    private static BlockPos ground(ServerLevel level, BlockPos at) {
        BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        while (p.getY() > level.getMinBuildHeight() + 1 && tree(level.getBlockState(p.below()))) p = p.below();
        return p;
    }

    private static boolean tree(BlockState s) { return s.isAir() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES); }

    private static List<Jetty> jetties(Entry e) {
        return e.large() ? List.of(new Jetty(2, 2, 12), QUAY, new Jetty(28, 2, 12)) : List.of(new Jetty(5, 2, 12));
    }

    /** The ground round about, looked at once however many places are tried on it. */
    private static final class Shore {
        /** Not loaded, or too deep to say. */
        static final int UNKNOWN = Integer.MIN_VALUE, DEEP = -64;
        private static final int HALF = REACH + 48, SIDE = 2 * HALF + 1;
        private final ServerLevel level;
        private final int x0, z0, base;
        private final int[] floor = new int[SIDE * SIDE];
        private final boolean[] seen = new boolean[SIDE * SIDE], open = new boolean[SIDE * SIDE];

        Shore(ServerLevel level, int x, int z, int seaLevel) {
            this.level = level;
            this.x0 = x - HALF;
            this.z0 = z - HALF;
            this.base = seaLevel + 1;
        }

        private int look(BlockPos at) {
            int i = (at.getX() - x0) * SIDE + at.getZ() - z0;
            if (seen[i]) return i;
            seen[i] = true;
            BlockPos p = new BlockPos(at.getX(), base, at.getZ());
            if (!level.isLoaded(p)) {
                floor[i] = UNKNOWN;
                return i;
            }
            p = ground(level, p);
            while (p.getY() > base + DEEP && p.getY() > level.getMinBuildHeight() + 1) {
                BlockState s = level.getBlockState(p.below());
                if (s.isSolid() && s.getFluidState().isEmpty()) break;
                p = p.below();
            }
            floor[i] = p.getY() - base;
            BlockPos top = new BlockPos(at.getX(), base - 2, at.getZ());
            open[i] = level.getFluidState(top).is(FluidTags.WATER) && level.getBlockState(top.above()).isAir();
            return i;
        }

        /** How far over the quay's height the solid ground is; less than 0, under it. */
        int floor(BlockPos at) { return floor[look(at)]; }

        /** Two blocks of water or more, under the open sky. */
        boolean deep(BlockPos at) {
            int i = look(at);
            return open[i] && floor[i] <= -3;
        }
    }

    /** The sea it needs: along the jetties, and where the fishing boat lies. */
    private static List<BlockPos> basin(Entry e) {
        List<BlockPos> out = new ArrayList<>();
        for (Jetty j : jetties(e)) {
            for (int b = 5; b < j.length() + 2; b++) for (int a = j.a() - 1; a <= j.a() + j.width() + 2; a++) out.add(e.at(a, 0, b));
        }
        if (e.large()) for (int b = -1; b <= BEAM.length; b++) for (int a = 2; a <= 5; a++) out.add(e.at(SHIP_A + a, 0, SHIP_B + b));
        return out;
    }

    private static boolean fits(Shore shore, Entry e, int slope, int part) {
        List<BlockPos> basin = basin(e);
        int dug = basin.size() * part / 100, won = (e.width() + 2) * e.land() * part / 100;
        for (BlockPos p : basin) {
            if (shore.deep(p)) continue;
            int floor = shore.floor(p);
            if (floor == Shore.UNKNOWN || floor > DIG || --dug < 0) return false;
        }
        for (int a = -1; a <= e.width(); a++) {
            for (int b = -e.land(); b < 0; b++) {
                int floor = shore.floor(e.at(a, 0, b));
                if (floor > slope || floor < -FILL) return false;
                if (floor < -slope && --won < 0) return false;
            }
        }
        return true;
    }

    private static void set(ServerLevel level, Entry e, int a, int y, int b, BlockState s) { level.setBlock(e.at(a, y, b), s, 2); }

    private static void set(ServerLevel level, Entry e, int a, int y, int b, Block block) { set(level, e, a, y, b, block.defaultBlockState()); }

    /** Terraces the shore and builds it all. */
    public static void raise(ServerLevel level, Entry e) {
        BlockState shore = level.getBlockState(ground(level, e.at(e.width() / 2, 0, -2)).below());
        if (!shore.is(BlockTags.DIRT) && !shore.is(BlockTags.SAND)) shore = Blocks.SAND.defaultBlockState();
        BlockState under = shore.is(BlockTags.SAND) ? Blocks.SANDSTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
        for (int a = -1; a <= e.width(); a++) {
            for (int b = -e.land(); b <= 1; b++) {
                for (int up = 0; up <= 24; up++) {
                    BlockState s = level.getBlockState(e.at(a, up, b));
                    if (!s.isAir() && (up <= 9 || tree(s))) set(level, e, a, up, b, Blocks.AIR);
                }
                for (int down = 1; down <= FILL + 1; down++) {
                    BlockState s = level.getBlockState(e.at(a, -down, b));
                    if (down > 1 && s.isSolid() && s.getFluidState().isEmpty() && !tree(s)) break;
                    set(level, e, a, -down, b, e.large() && b == 1 ? Blocks.COBBLESTONE.defaultBlockState() : down == 1 ? shore : under);
                }
            }
        }
        for (BlockPos p : basin(e)) {
            if (level.getFluidState(p.below(2)).is(FluidTags.WATER) && level.getFluidState(p.below(3)).is(FluidTags.WATER)) continue;
            for (int up = -1; up <= 12; up++) if (up <= DIG || tree(level.getBlockState(p.above(up)))) level.setBlock(p.above(up), Blocks.AIR.defaultBlockState(), 2);
            for (int down = 2; down <= 3; down++) level.setBlock(p.below(down), Blocks.WATER.defaultBlockState(), 2);
        }
        for (Jetty j : jetties(e)) jetty(level, e, j);
        if (!e.large()) {
            hut(level, e, 0);
            // Where the fish is gutted and salted, with the salt and the casks.
            for (int b = -6; b <= -4; b++) set(level, e, 7, 0, b, TABLE);
            for (BlockPos p : List.of(e.at(7, 0, -7), e.at(6, 0, -7), e.at(7, 1, -7))) level.setBlock(p, ModContent.CASK.get().defaultBlockState(), 2);
            set(level, e, 7, 0, -3, BRINE);
            return;
        }
        hut(level, e, 0);
        hut(level, e, 27);
        saltingHouse(level, e);
        ship(level, e);
        // The nets, drying behind the huts.
        for (int a0 : new int[] {0, 27}) {
            for (int a = a0; a < a0 + 5; a++) {
                boolean post = a == a0 || a == a0 + 4;
                set(level, e, a, 0, -11, post ? Blocks.SPRUCE_FENCE : Blocks.AIR);
                set(level, e, a, 1, -11, post ? Blocks.SPRUCE_FENCE : Blocks.COBWEB);
                set(level, e, a, 2, -11, Blocks.SPRUCE_FENCE);
            }
            for (int a = a0; a < a0 + 5; a++) for (int y = 0; y < 3; y++) join(level, e.at(a, y, -11));
        }
        // The hoist at the end of the quay, with a cask on its way.
        for (int y = 0; y < 4; y++) set(level, e, 14, y, 18, Blocks.STRIPPED_SPRUCE_LOG);
        set(level, e, 13, 3, 18, Blocks.SPRUCE_FENCE);
        set(level, e, 12, 3, 18, Blocks.SPRUCE_FENCE);
        for (int a = 12; a <= 13; a++) join(level, e.at(a, 3, 18));
        set(level, e, 12, 2, 18, Blocks.CHAIN);
        set(level, e, 12, 1, 18, ModContent.CASK.get());
        for (int b : new int[] {4, 5}) set(level, e, 14, 0, b, ModContent.CASK.get());
        set(level, e, 14, 1, 4, ModContent.CASK.get());
    }

    private static final BlockState TABLE = Blocks.SPRUCE_SLAB.defaultBlockState()
            .setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP);
    private static final BlockState BRINE = Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3);
    private static final BlockState HANGING = Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true);

    /** A fence or a pane takes the shape its neighbours ask for. */
    private static void join(ServerLevel level, BlockPos p) { level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2); }

    /** Walls over a course of stone and a gabled roof whose ridge runs out to sea, from {@code back} to {@code front}. */
    private static void shell(ServerLevel level, Entry e, int a0, int width, int back, int front, int height) {
        Direction right = e.sea.getClockWise();
        BlockState stairs = Blocks.SPRUCE_STAIRS.defaultBlockState();
        int last = width - 1, half = (width + 1) / 2;
        for (int a = 0; a < width; a++) {
            for (int b = back; b <= front; b++) {
                boolean side = a == 0 || a == last, end = b == back || b == front;
                boolean post = side && (end || (b - back) % 4 == 0) || end && a % 4 == 0;
                set(level, e, a0 + a, -1, b, Blocks.SPRUCE_PLANKS);
                for (int y = 0; (side || end) && y < height; y++) {
                    set(level, e, a0 + a, y, b, post ? Blocks.STRIPPED_SPRUCE_LOG : y == 0 ? Blocks.COBBLESTONE : Blocks.SPRUCE_PLANKS);
                }
            }
        }
        for (int b : new int[] {back, front}) {
            for (int y = 0; y < half - 1; y++) for (int a = 1 + y; a <= last - 1 - y; a++) set(level, e, a0 + a, height + y, b, Blocks.SPRUCE_PLANKS);
        }
        for (int b = back - 1; b <= front + 1; b++) {
            for (int i = 0; i < half; i++) {
                set(level, e, a0 + i - 1, height - 1 + i, b, stairs.setValue(StairBlock.FACING, right));
                set(level, e, a0 + width - i, height - 1 + i, b, stairs.setValue(StairBlock.FACING, right.getOpposite()));
            }
            set(level, e, a0 + width / 2, height - 1 + half, b, Blocks.SPRUCE_SLAB);
        }
    }

    /** Thirteen by nine, open to the quay: tables down both sides, and the casks against the walls. */
    private static void saltingHouse(ServerLevel level, Entry e) {
        int a0 = 9, back = -12, front = -4;
        shell(level, e, a0, 13, back, front, 5);
        for (int a = 14; a <= 16; a++) for (int y = 0; y < 4; y++) set(level, e, a, y, front, Blocks.AIR);
        for (int b : new int[] {-10, -6}) {
            for (int a = 10; a <= 20; a++) set(level, e, a, 4, b, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, e.sea.getClockWise().getAxis()));
            set(level, e, 15, 3, b, HANGING);
            for (int a : new int[] {a0, a0 + 12}) {
                set(level, e, a, 2, b, Blocks.GLASS_PANE);
                join(level, e.at(a, 2, b));
            }
        }
        for (int b = -10; b <= -6; b++) {
            set(level, e, 12, 0, b, b == -8 ? BRINE : TABLE);
            set(level, e, 18, 0, b, b == -8 ? BRINE : TABLE);
        }
        for (int b = -11; b <= -5; b++) {
            for (int a : new int[] {10, 20}) {
                set(level, e, a, 0, b, ModContent.CASK.get());
                if (b % 2 == 0) set(level, e, a, 1, b, ModContent.CASK.get());
            }
        }
        for (int a = 14; a <= 16; a++) set(level, e, a, 0, -11, ModContent.CASK.get());
        set(level, e, 15, 1, -11, ModContent.CASK.get());
    }

    /** The fishing boat, alongside: a deck between low sides, a mast with its sail, and a plank to the quay. */
    private static void ship(ServerLevel level, Entry e) {
        int middle = SHIP_A + 2;
        for (int i = 0; i < BEAM.length; i++) {
            int b = SHIP_B + i, half = BEAM[i], before = i == 0 ? -1 : BEAM[i - 1], after = i == BEAM.length - 1 ? -1 : BEAM[i + 1];
            for (int d = -half; d <= half; d++) {
                boolean side = Math.abs(d) == half || Math.abs(d) > before || Math.abs(d) > after;
                set(level, e, middle + d, -2, b, Blocks.SPRUCE_PLANKS);
                set(level, e, middle + d, -1, b, side ? Blocks.DARK_OAK_PLANKS : Blocks.AIR);
                if (Math.abs(d) < half) set(level, e, middle + d, -3, b, Blocks.DARK_OAK_PLANKS);
            }
        }
        int mast = SHIP_B + 5;
        for (int y = -1; y <= 8; y++) set(level, e, middle, y, mast, Blocks.STRIPPED_SPRUCE_LOG);
        for (int d = -2; d <= 2; d++) {
            set(level, e, middle + d, 7, mast + 1, Blocks.SPRUCE_FENCE);
            for (int y = 3; y <= 6; y++) set(level, e, middle + d, y, mast + 1, Blocks.WHITE_WOOL);
        }
        for (int d = -2; d <= 2; d++) join(level, e.at(middle + d, 7, mast + 1));
        set(level, e, middle, 0, SHIP_B + BEAM.length - 1, Blocks.LANTERN);
        set(level, e, middle + 1, -1, SHIP_B + 2, ModContent.CASK.get());
        set(level, e, middle - 1, -1, SHIP_B + 7, ModContent.CASK.get());
        set(level, e, SHIP_A - 1, -1, SHIP_B + 3, Blocks.SPRUCE_PLANKS);
    }

    /** Five by five, of spruce over a course of stone, with its door to the sea and a gabled roof. */
    private static void hut(ServerLevel level, Entry e, int a0) {
        shell(level, e, a0, 5, -7, -3, 3);
        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, e.sea.getOpposite());
        set(level, e, a0 + 2, 0, -3, door);
        set(level, e, a0 + 2, 1, -3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int a : new int[] {a0, a0 + 4}) {
            set(level, e, a, 1, -5, Blocks.GLASS_PANE);
            join(level, e.at(a, 1, -5));
        }
        set(level, e, a0 + 1, 0, -6, ModContent.CASK.get());
        set(level, e, a0 + 3, 0, -6, Blocks.CRAFTING_TABLE);
        set(level, e, a0 + 2, 2, -5, HANGING);
        set(level, e, a0 + 2, 3, -5, Blocks.SPRUCE_PLANKS);
        set(level, e, a0 + 1, 3, -5, Blocks.SPRUCE_PLANKS);
        set(level, e, a0 + 3, 3, -5, Blocks.SPRUCE_PLANKS);
    }

    /** On posts, with a lamp at its end and a rowing boat tied up. */
    private static void jetty(ServerLevel level, Entry e, Jetty j) {
        int last = j.a() + j.width() - 1;
        for (int b = 0; b < j.length(); b++) {
            for (int a = j.a(); a <= last; a++) {
                set(level, e, a, 0, b, Blocks.AIR);
                set(level, e, a, 1, b, Blocks.AIR);
                set(level, e, a, -1, b, Blocks.SPRUCE_PLANKS);
                if (b % 4 != 3 || a != j.a() && a != last) continue;
                for (int down = 2; down < 30; down++) {
                    BlockState s = level.getBlockState(e.at(a, -down, b));
                    if (s.isSolid() && s.getFluidState().isEmpty()) break;
                    set(level, e, a, -down, b, Blocks.SPRUCE_LOG);
                }
            }
        }
        set(level, e, j.a(), 0, j.length() - 1, Blocks.SPRUCE_FENCE);
        set(level, e, j.a(), 1, j.length() - 1, Blocks.LANTERN);
        if (j == QUAY) return; // the fishing boat is there
        Boat boat = new Boat(level, 0, 0, 0);
        boat.setVariant(Boat.Type.SPRUCE);
        BlockPos by = e.at(last + 2, -1, 8);
        boat.moveTo(by.getX() + 0.5, by.getY(), by.getZ() + 0.5, e.sea.toYRot(), 0);
        level.addFreshEntity(boat);
    }

    // ---------------------------------------------------------------- its people

    /** The master at the first hut's door, and the fishermen on the jetty and at the tables: those it can pay. */
    public static void stand(ServerLevel level, Entry e) {
        List<Villager> there = level.getEntitiesOfClass(Villager.class, new AABB(e.at(e.width() / 2, 0, 0)).inflate(28),
                x -> x.isAlive() && Oddfolk.is(x, KIND) && e.fishery.id().equals(x.getPersistentData().getString(OF)));
        List<BlockPos> spots = new ArrayList<>(List.of(e.door()));
        List<Direction> looks = new ArrayList<>(List.of(e.sea));
        List<Fishermen.Job> jobs = new ArrayList<>(List.of(Fishermen.Job.MASTER));
        Direction right = e.sea.getClockWise(), left = right.getOpposite();
        // Whoever is there, some fish and some salt: with few hands too.
        int[][] places = e.large() ? new int[][] {{14, 11, -1, 0}, {13, -7, -1, 1}, {3, 6, 1, 0}, {17, -9, 1, 1}, {28, 9, -1, 0}, {20, 9, 1, 2}, {17, -7, 1, 1},
                {14, 14, -1, 0}, {2, 9, -1, 0}, {13, -9, -1, 1}, {29, 6, 1, 0}, {20, 14, 1, 2}, {16, 19, 0, 0}, {14, 8, -1, 0}}
                : new int[][] {{6, 6, 1, 0}, {5, 9, -1, 0}, {6, -5, 1, 1}};
        for (int[] p : places) {
            spots.add(e.at(p[0], p[3] == 2 ? -1 : 0, p[1]));
            looks.add(p[2] == 0 ? e.sea : p[2] > 0 ? right : left);
            jobs.add(p[3] == 1 ? Fishermen.Job.SALT : p[3] == 2 ? Fishermen.Job.ABOARD : Fishermen.Job.FISH);
        }
        int want = 1 + Math.min(spots.size() - 1, e.fishery.hands());
        for (Villager x : there) {
            int i = x.getPersistentData().getInt(SPOT);
            if (i >= want || there.stream().anyMatch(y -> y != x && !y.isRemoved() && y.getPersistentData().getInt(SPOT) == i)) x.discard();
        }
        for (int i = 0; i < want; i++) {
            BlockPos at = spots.get(i);
            int spot = i;
            // The casks at the back of the salting house, or those by the small one's table.
            int c = e.large() ? 14 + i % 3 : 6;
            BlockPos store = e.at(c, 0, e.large() ? -10 : -6), cask = e.at(c, 0, e.large() ? -11 : -7);
            Villager here = there.stream().filter(x -> !x.isRemoved() && x.getPersistentData().getInt(SPOT) == spot).findFirst().orElse(null);
            if (here != null) { // from before the game was closed: back to work
                if (!Fishermen.knows(here)) Fishermen.employ(level, here, e.fishery.id(), jobs.get(i), at, looks.get(i), store, cask);
                continue;
            }
            boolean master = i == 0;
            Villager x = Oddfolk.stand(level, null, KIND, master ? Component.translatable("busybusiness.fishery.master", e.fishery.owner())
                    : Component.translatable("busybusiness.fishery.hand"), at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.FISHERMAN).setLevel(master ? 3 : 2)
                    .setType(Neighbours.looks(level.getBiome(at))));
            x.getPersistentData().putString(OF, e.fishery.id());
            x.getPersistentData().putBoolean(MASTER, master);
            x.getPersistentData().putInt(SPOT, i);
            Oddfolk.turn(x, looks.get(i).toYRot());
            if (!master && jobs.get(i) != Fishermen.Job.SALT) x.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.FISHING_ROD));
            Fishermen.employ(level, x, e.fishery.id(), jobs.get(i), at, looks.get(i), store, cask);
        }
    }

    // ---------------------------------------------------------------- the master

    /** Whether this player's company, in whatever village, has the licence to buy at the fisheries. */
    public static boolean licensed(ShopWorld world, UUID player) {
        return world.villages.values().stream().filter(v -> v.agency != null)
                .anyMatch(v -> v.agency.companyOf(player).filter(Company::buysAtFisheries).isPresent());
    }

    static void talk(ServerLevel level, ServerPlayer player, net.minecraft.world.entity.Entity target) {
        ShopWorld world = ShopWorld.get(level);
        Entry e = world.fisheries.get(target.getPersistentData().getString(OF));
        if (e == null) return;
        if (!target.getPersistentData().getBoolean(MASTER)) {
            player.displayClientMessage(Component.translatable("busybusiness.fishery.ask_master"), true);
            return;
        }
        Component who = target.getDisplayName();
        Fishery f = e.fishery;
        Oddfolk.say(player, who, Component.translatable("busybusiness.fishery.hello", f.name(), f.hands(),
                f.stock(DefaultCatalog.FRESH_FISH), f.stock(DefaultCatalog.SALT_FISH)));
        if (isThief(e, player)) {
            Oddfolk.say(player, who, Component.translatable("busybusiness.fishery.not_to_thieves"));
            return;
        }
        if (!licensed(world, player.getUUID())) {
            Oddfolk.say(player, who, Component.translatable("busybusiness.fishery.no_licence"));
            return;
        }
        List<MutableComponent> options = new ArrayList<>();
        for (String good : List.of(DefaultCatalog.FRESH_FISH, DefaultCatalog.SALT_FISH)) {
            for (int units : new int[] {FEW, MANY}) {
                if (f.stock(good) < units) continue;
                Component text = Component.translatable("busybusiness.fishery.buy", units, name(good), emeralds(f.price(BusyBusiness.CATALOG, good, units)));
                options.add(Oddfolk.option(COMMAND + " \"" + f.id() + "\" " + (good.equals(DefaultCatalog.FRESH_FISH) ? "fresh" : "salted") + " " + units, text, text));
            }
        }
        if (options.isEmpty()) Oddfolk.say(player, who, Component.translatable("busybusiness.fishery.nothing"));
        else Oddfolk.options(player, options);
    }

    /** What is in a cask, for who opens it: in a fishery, its salt fish. */
    public static Component inside(ServerLevel level, BlockPos cask) {
        return of(level, cask).<Component>map(e -> Component.translatable("busybusiness.fishery.cask", name(DefaultCatalog.SALT_FISH), e.fishery.stock(DefaultCatalog.SALT_FISH), e.fishery.owner()))
                .orElseGet(() -> Component.translatable("busybusiness.cask.not_yours"));
    }

    private static Optional<Entry> of(ServerLevel level, BlockPos cask) {
        return ShopWorld.get(level).fisheries.values().stream().filter(e -> e.origin != null && cask.closerThan(e.at(e.width() / 2, 0, 0), 32)).findFirst();
    }

    // ---------------------------------------------------------------- stealing (Marc, 1 Jan); the how and the figures are a proposal

    /** What is taken at once, for how many days the master remembers, and for how long what is taken is still the same theft, in ticks. */
    public static final int ARMFUL = 4, REMEMBERS = 7;
    private static final int SAME = 600;
    /** Closer than this they notice, wherever they look. */
    private static final double HEARD = 2.5;
    private static final Map<UUID, Long> SEEN_AT = new HashMap<>();

    /** Crouching, whatever is in the hand: an armful out of the cask. Standing it is only looked into. */
    public static void onUseBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isSecondaryUseActive() || !event.getLevel().getBlockState(event.getPos()).is(ModContent.CASK.get())) return;
        // On the player's side too: or they would eat, or put down, what they hold.
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (of(player.serverLevel(), event.getPos()).isPresent()) steal(player, event.getPos());
        else player.displayClientMessage(inside(player.serverLevel(), event.getPos()), true);
    }

    /** How many fish they get: none while the lid is still up from the last time. */
    public static int steal(ServerPlayer player, BlockPos cask) {
        ServerLevel level = player.serverLevel();
        Entry e = of(level, cask).orElse(null);
        BlockState s = level.getBlockState(cask);
        if (e == null || player.isSpectator() || !s.is(ModContent.CASK.get()) || s.getValue(io.github.marcbalastegui.busybusiness.block.CaskBlock.OPEN)) return 0;
        io.github.marcbalastegui.busybusiness.block.CaskBlock.open(level, cask);
        int taken = e.fishery.steal(ARMFUL);
        if (taken == 0) {
            player.displayClientMessage(Component.translatable("busybusiness.fishery.cask_empty"), true);
            return 0;
        }
        ItemStack fish = new ItemStack(ShopService.item(DefaultCatalog.SALT_FISH), taken);
        player.displayClientMessage(Component.translatable("busybusiness.fishery.stolen", taken, fish.getHoverName(), e.fishery.stock(DefaultCatalog.SALT_FISH)), true);
        if (!player.getInventory().add(fish)) player.drop(fish, false);
        ShopWorld world = ShopWorld.get(level);
        world.setDirty();
        if (!Crimes.counts(player)) return taken;
        List<Villager> saw = whoSees(level, player, e);
        if (saw.isEmpty()) return taken;
        e.thieves.put(player.getStringUUID(), e.fishery.date() + REMEMBERS);
        long now = level.getGameTime(), last = SEEN_AT.getOrDefault(player.getUUID(), Long.MIN_VALUE);
        if (last <= now && last > now - SAME) return taken;
        SEEN_AT.put(player.getUUID(), now);
        Oddfolk.say(player, saw.get(0).getDisplayName(), Component.translatable("busybusiness.fishery.thief." + level.random.nextInt(2)));
        level.playSound(null, saw.get(0).blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.2f, 1f);
        saw.forEach(x -> Fishermen.startle(level, x, player));
        world.villages.values().stream().filter(x -> x.life != null).min(java.util.Comparator.comparingDouble(x -> x.bell.distSqr(player.blockPosition())))
                .ifPresent(v -> Crimes.caught(level, player, v, io.github.marcbalastegui.busybusiness.core.crime.Crime.THEFT,
                        taken * BusyBusiness.CATALOG.good(DefaultCatalog.SALT_FISH).baseValue()));
        Crimes.seen(level, player, saw.stream().map(net.minecraft.world.entity.Entity::getUUID).toList(), List.of());
        return taken;
    }

    /** Those of the fishery who have them before their eyes, as far as anybody sees; who works with his back turned does not. */
    private static List<Villager> whoSees(ServerLevel level, ServerPlayer player, Entry e) {
        double sight = Crimes.sight(level, player);
        return level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(sight), x -> {
            if (!Oddfolk.is(x, KIND) || !e.fishery.id().equals(x.getPersistentData().getString(OF)) || x.distanceTo(player) > sight || !x.hasLineOfSight(player)) return false;
            var to = player.position().subtract(x.position()).multiply(1, 0, 1);
            return to.length() < HEARD || net.minecraft.world.phys.Vec3.directionFromRotation(0, x.getYHeadRot()).dot(to) > 0;
        });
    }

    private static boolean isThief(Entry e, ServerPlayer player) { return e.thieves.getOrDefault(player.getStringUUID(), Integer.MIN_VALUE) > e.fishery.date(); }

    static Component name(String good) { return new ItemStack(ShopService.item(good)).getHoverName(); }

    private static int emeralds(long cents) { return (int) Math.max(1, (cents + Money.SCALE - 1) / Money.SCALE); }

    public static final String COMMAND = BusyBusiness.MOD_ID + "_fishery";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND).then(Commands.argument("fishery", StringArgumentType.string())
                .then(Commands.argument("fish", StringArgumentType.word())
                        .then(Commands.argument("units", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, MANY))
                                .executes(ctx -> buy(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "fishery"),
                                        StringArgumentType.getString(ctx, "fish").equals("fresh") ? DefaultCatalog.FRESH_FISH : DefaultCatalog.SALT_FISH,
                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "units")))))));
    }

    /** Anybody may type it: the licence, the money, the fish and being there are all looked at again. */
    public static int buy(ServerPlayer player, String id, String good, int units) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        Entry e = world.fisheries.get(id);
        if (e == null || e.origin == null || !player.blockPosition().closerThan(e.origin, 40) || units != FEW && units != MANY
                || isThief(e, player) || !licensed(world, player.getUUID()) || e.fishery.stock(good) < units) return 0;
        int price = emeralds(e.fishery.price(BusyBusiness.CATALOG, good, units));
        ShopWorld.VillageEntry near = world.villages.values().stream().filter(x -> x.life != null)
                .min(java.util.Comparator.comparingDouble(x -> x.bell.distSqr(player.blockPosition()))).orElse(null);
        if (!Contraband.pay(player, price, near)) return 0;
        e.fishery.sell(good, units, price * Money.SCALE);
        ItemStack goods = new ItemStack(ShopService.item(good), units);
        if (!player.getInventory().add(goods)) player.drop(goods, false);
        Oddfolk.say(player, Component.translatable("busybusiness.fishery.master", e.fishery.owner()),
                Component.translatable("busybusiness.fishery.sold", units, name(good)));
        level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
        world.setDirty();
        return 1;
    }

    // ---------------------------------------------------------------- saving

    public record Saved(Fishery.State fishery, Long origin, String sea, Map<String, Integer> thieves) {}

    static Saved save(Entry e) { return new Saved(e.fishery.snapshot(), e.origin == null ? null : e.origin.asLong(), e.sea == null ? null : e.sea.getName(), Map.copyOf(e.thieves)); }

    static Entry load(Saved s) {
        Entry e = new Entry(Fishery.restore(TUNING, s.fishery()), s.origin() == null ? null : BlockPos.of(s.origin()), Direction.byName(s.sea()));
        if (s.thieves() != null) e.thieves.putAll(s.thieves());
        return e;
    }

    static Optional<Entry> byId(ShopWorld world, String id) { return Optional.ofNullable(world.fisheries.get(id)); }
}
