package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.StallTableBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The village's market (DESIGN.md 6): two rows of small stalls face to face under striped awnings, with a wall behind
 * the sellers. It grows with the village, two stalls at a time. A stall nobody has shows its bare timber and a sign.
 * The player rents one of them, as any neighbour. A village without room for it keeps the stalls round a counter.
 *
 * <p>In the market's own coordinates {@code a} goes across (0 to 10: wall, sellers, aisle, sellers, wall) and
 * {@code b} along the aisle, from the end nearest to the bell.
 */
public final class Market {
    private Market() {}

    /** Blocks across, from wall to wall. */
    static final int WIDTH = 11;
    /** Blocks over the ground. */
    private static final int HEIGHT = 5;
    /** Blocks along the aisle from one stall to the next: they share a post. */
    private static final int STEP = 4;
    /** Pairs of stalls: the fewest a village starts with, and the most (provisional). */
    private static final int MIN_PAIRS = 2, MAX_PAIRS = 4;
    /** Villagers for the third and fourth pair of stalls (provisional). */
    private static final int[] VILLAGERS_FOR = {16, 26};
    /** A market goes up with a player this near to the bell, so that all the ground round it is loaded. */
    private static final int NEAR = 64;
    private static final int CHECK_EVERY_TICKS = 100;

    /** Whether villages get their market by themselves (the game tests switch it off). */
    public static boolean automatic = true;

    /** Where a village's market stands. Stalls are numbered by pairs from the bell: even on one side, odd on the other. */
    public static final class Site {
        /** The ground-level corner (a 0, b 0), and how the market is turned. */
        public final BlockPos origin;
        public final Rotation rotation;
        int pairs;
        /** The stalls with their awning up. */
        final TreeSet<Integer> dressed = new TreeSet<>();
        /** The stalls with a neighbour's counter (DESIGN.md 6). */
        final TreeSet<Integer> furnished = new TreeSet<>();
        /**
         * The stalls where a seller from outside has set up today (Marc, 18 Dec): awning and counter while they are
         * there. Not saved: after a restart the seller does not come back, and what was put up comes down.
         */
        final Map<Integer, io.github.marcbalastegui.busybusiness.core.shop.Shop> vendors = new HashMap<>();

        /** The {@link TownDesign} of a market somebody laid out on the square, or null for the mod's own. */
        final String designId;

        Site(BlockPos origin, Rotation rotation, int pairs) { this(origin, rotation, pairs, null); }

        Site(BlockPos origin, Rotation rotation, int pairs, String designId) {
            this.origin = origin;
            this.rotation = rotation;
            this.pairs = pairs;
            this.designId = designId;
        }

        public int pairs() { return pairs; }

        private TownDesign design() { return TownDesign.of(designId); }

        /** How many stalls it has. */
        public int stalls() {
            if (designId == null) return 2 * pairs;
            TownDesign d = design();
            int n = 0;
            while (d != null && d.spots().containsKey("stall" + n)) n++;
            return n;
        }

        /**
         * A block of a stall in a market somebody laid out: {@code side} along its counter (-2 to 2, posts at both
         * ends) and {@code out} from the seller (0) to the counter (1) and the customers (2).
         */
        BlockPos of(int stall, int side, int y, int out) {
            Direction d = aisle(stall), along = d.getClockWise();
            return new Town.Place(origin, rotation, designId).spot("stall" + stall, 0, 0, 0)
                    .relative(d, out).relative(along, side).above(y);
        }

        /** Whether all of it is loaded. */
        boolean isLoaded(ServerLevel level) {
            BoundingBox b = box();
            return level.isLoaded(new BlockPos(b.minX(), b.minY(), b.minZ())) && level.isLoaded(new BlockPos(b.maxX(), b.minY(), b.maxZ()))
                    && level.isLoaded(new BlockPos(b.minX(), b.minY(), b.maxZ())) && level.isLoaded(new BlockPos(b.maxX(), b.minY(), b.minZ()));
        }

        BlockPos at(int a, int y, int b) {
            return origin.offset(new BlockPos(a, 0, b).rotate(rotation)).above(y);
        }

        BoundingBox box() {
            return designId == null ? box(0, STEP * pairs) : new Town.Place(origin, rotation, designId).box(1, 1, 1);
        }

        BoundingBox box(int b0, int b1) { return BoundingBox.fromCorners(at(0, 0, b0), at(WIDTH - 1, HEIGHT - 1, b1)); }

        /** The middle of a stall's 3x3, at ground level. */
        public BlockPos stall(int i) { return designId != null ? of(i, 0, 0, 0) : at(i % 2 == 0 ? 2 : 8, 0, STEP * (i / 2) + 2); }

        /** The blocks of a neighbour's counter (0 to 2), between the seller and the aisle. */
        public BlockPos counter(int i, int n) { return designId != null ? of(i, n - 1, 0, 1) : at(i % 2 == 0 ? 3 : 7, 0, STEP * (i / 2) + 1 + n); }

        /** Which way the aisle is from this stall. */
        public Direction aisle(int i) {
            if (designId != null) return new Town.Place(origin, rotation, designId).facing("stall" + i, Direction.SOUTH);
            return rotation.rotate(i % 2 == 0 ? Direction.EAST : Direction.WEST);
        }

        /** Where customers wait: along the counter, so that they do not fill the aisle up to the stall in front. */
        List<BlockPos> queue(int i) {
            if (designId != null) return List.of(of(i, 0, 0, 2), of(i, 1, 0, 2), of(i, -1, 0, 2));
            int a = i % 2 == 0 ? 4 : 6, b = STEP * (i / 2) + 2;
            return List.of(at(a, 0, b), at(a, 0, b + 1), at(a, 0, b - 1));
        }
    }

    private static int pairsFor(ShopWorld.VillageEntry v) {
        int n = v.village.villagers().size(), pairs = MIN_PAIRS;
        for (int needed : VILLAGERS_FOR) if (n >= needed) pairs++;
        return Math.min(MAX_PAIRS, pairs);
    }

    private static String culture(ServerLevel level, BlockPos square) {
        String planned = TownPlan.cultureAt(level, square);
        return planned != null ? planned : Neighbours.culture(level, square);
    }

    /** The wood of a market: the mod's own is of spruce; one on a square, of what the village is built with. */
    private record Wood(Block slab, Block wallSign, Block sign) {
        static Wood of(ServerLevel level, Site s) {
            return switch (s.designId == null ? "taiga" : culture(level, s.origin)) {
                case "taiga", "snowy", "west" -> new Wood(Blocks.SPRUCE_SLAB, Blocks.SPRUCE_WALL_SIGN, Blocks.SPRUCE_SIGN);
                case "savanna" -> new Wood(Blocks.ACACIA_SLAB, Blocks.ACACIA_WALL_SIGN, Blocks.ACACIA_SIGN);
                case "desert" -> new Wood(Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.BIRCH_WALL_SIGN, Blocks.BIRCH_SIGN);
                default -> new Wood(Blocks.OAK_SLAB, Blocks.OAK_WALL_SIGN, Blocks.OAK_SIGN);
            };
        }
    }

    // ---------------------------------------------------------------- building

    /** The villages the server knows get their market once a player is near; without room, it is tried again next day. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (!automatic || level.getGameTime() % CHECK_EVERY_TICKS != 0) return;
        long today = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.market != null || v.marketTried == today || !level.isLoaded(v.bell)
                    || level.players().stream().noneMatch(p -> p.blockPosition().closerThan(v.bell, NEAR))) continue;
            v.marketTried = today;
            build(level, v);
        }
    }

    /** Puts the market up on the free ground nearest to the bell. Empty if it has one already or there is no room. */
    public static Optional<Site> build(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.market != null) return Optional.empty();
        Optional<Town.Place> planned = TownPlan.place(level, v.bell, "market");
        if (planned.isPresent()) return Optional.of(onTheSquare(level, v, planned.get()));
        if (TownPlan.isWithout(level, v.bell, "market")) return Optional.empty();
        for (int pairs = pairsFor(v); pairs > 0; pairs--) {
            int length = STEP * pairs + 1;
            var found = BuildingSite.find(level, v.bell, WIDTH, length, HEIGHT, ProducerBuildings.taken(level, v));
            if (found.isEmpty()) continue;
            BuildingSite.Site ground = found.get();
            BuildingSite.prepare(level, ground, HEIGHT);
            Site site = new Site(StructureTemplate.getZeroPositionWithTransform(ground.corner(), Mirror.NONE,
                    ground.rotation(), WIDTH, length), ground.rotation(), pairs);
            v.market = site;
            raise(level, v, site, 0);
            return Optional.of(site);
        }
        return Optional.empty();
    }

    /** The market somebody laid out on the square: its stalls are the village's, all of them from the first day. */
    private static Site onTheSquare(ServerLevel level, ShopWorld.VillageEntry v, Town.Place p) {
        Site s = new Site(p.origin(), p.rotation(), 0, p.designId());
        v.market = s;
        p.design().furnish(level, p);
        for (int i = 0; i < s.stalls(); i++) {
            BlockPos c = s.stall(i);
            v.townHall.addMarketStall(c.getX() - 1, c.getZ() - 1, c.getX() + 1, c.getZ() + 1);
            awning(level, s, i);
            sign(level, s, i);
        }
        ShopWorld.get(level).setDirty();
        return s;
    }

    /** At dawn, with the bell loaded: one more pair of stalls if the village has grown and the ground there is free. */
    static void growIfNeeded(ServerLevel level, ShopWorld.VillageEntry v) {
        Site s = v.market;
        if (s == null || s.designId != null || s.pairs >= pairsFor(v)) return;
        int from = STEP * s.pairs + 1;
        BoundingBox more = s.box(from, from + STEP - 1);
        List<BoundingBox> taken = new ArrayList<>(ProducerBuildings.taken(level, v));
        taken.removeIf(b -> b.equals(s.box()));
        BuildingSite.Site ground = new BuildingSite.Site(new BlockPos(more.minX(), s.origin.getY(), more.minZ()),
                s.rotation, more.getXSpan(), more.getZSpan());
        if (!BuildingSite.fits(level, ground, HEIGHT, taken)) return;
        BuildingSite.prepare(level, ground, HEIGHT);
        s.pairs++;
        raise(level, v, s, s.pairs - 1);
    }

    /** Puts up the pairs of stalls from this one on, and writes them down at the town hall. */
    private static void raise(ServerLevel level, ShopWorld.VillageEntry v, Site s, int firstPair) {
        for (int b = firstPair == 0 ? 0 : STEP * firstPair + 1; b <= STEP * s.pairs; b++) {
            boolean post = b % STEP == 0;
            for (int a = 0; a < WIDTH; a++) {
                int row = Math.min(a, WIDTH - 1 - a); // the same on both sides of the aisle
                int mix = Math.floorMod(a * 31 + b * 17 + a * b * 7, 10);
                set(level, s, a, -1, b, row >= 4 ? (mix < 5 ? Blocks.COBBLESTONE : mix < 7 ? Blocks.MOSSY_COBBLESTONE
                        : Blocks.GRAVEL) : row > 0 && mix < 3 ? Blocks.COARSE_DIRT : Blocks.SPRUCE_PLANKS);
                if (row == 0) {
                    for (int y = 0; y < 4; y++) {
                        set(level, s, a, y, b, post ? Blocks.SPRUCE_LOG : y < 2 ? Blocks.SPRUCE_PLANKS
                                : Blocks.WHITE_TERRACOTTA);
                    }
                } else if (post && (row == 1 || row == 3)) {
                    for (int y = 0; y < (row == 3 ? 3 : 4); y++) set(level, s, a, y, b, Blocks.SPRUCE_FENCE);
                }
                if (row == 3) set(level, s, a, 3, b, Blocks.SPRUCE_SLAB);
            }
        }
        // A tree beside the market must not hang over the way in.
        for (int out = 1; out <= 3; out++) {
            for (int b : new int[] {-out, STEP * s.pairs + out}) {
                for (int a = 3; a <= WIDTH - 4; a++) {
                    for (int y = 0; y < 4; y++) {
                        if (BuildingSite.isWildLeaf(level.getBlockState(s.at(a, y, b)))) set(level, s, a, y, b, Blocks.AIR);
                    }
                }
            }
        }
        for (int i = 2 * firstPair; i < 2 * s.pairs; i++) {
            BlockPos c = s.stall(i);
            v.townHall.addMarketStall(c.getX() - 1, c.getZ() - 1, c.getX() + 1, c.getZ() + 1);
            sign(level, s, i);
        }
        BuildingSite.freeTrapped(level, s.box());
        ShopWorld.get(level).setDirty();
    }

    private static void set(ServerLevel level, Site s, int a, int y, int b, Block block) {
        set(level, s, a, y, b, block.defaultBlockState());
    }

    private static void set(ServerLevel level, Site s, int a, int y, int b, BlockState state) {
        BlockPos at = s.at(a, y, b);
        level.setBlock(at, Block.updateFromNeighbourShapes(state, level, at), Block.UPDATE_ALL);
    }

    // ---------------------------------------------------------------- awnings and signs

    /** The town hall's plot of this stall, if it is there. */
    public static Optional<Plot> plot(ShopWorld.VillageEntry v, int stall) {
        BlockPos c = v.market.stall(stall);
        return v.townHall.marketStalls().stream().filter(p -> p.overlaps(c.getX(), c.getZ(), c.getX(), c.getZ()))
                .findFirst();
    }

    /** The stall of a neighbour's store, empty if the village has no market or no stall was free. */
    static OptionalInt stallOf(ShopWorld.VillageEntry v, UUID store) {
        if (v.market == null) return OptionalInt.empty();
        Optional<Plot> has = v.townHall.stallOf(store);
        if (has.isEmpty()) return OptionalInt.empty();
        for (int i = 0; i < v.market.stalls(); i++) {
            BlockPos c = v.market.stall(i);
            if (has.get().overlaps(c.getX(), c.getZ(), c.getX(), c.getZ())) return OptionalInt.of(i);
        }
        return OptionalInt.empty();
    }

    /**
     * Puts a counter in the stalls neighbours have just got and takes it away from those they gave up, as
     * {@link #dress} does with the awnings, and keeps the name of who sells there up to date.
     */
    static void furnish(ServerLevel level, ShopWorld.VillageEntry v) {
        Site s = v.market;
        if (s == null || !s.isLoaded(level)) return;
        Map<Integer, LocalStore> stores = new HashMap<>();
        for (LocalStore x : v.life.stores().all()) stallOf(v, x.id()).ifPresent(i -> stores.put(i, x));
        for (int i = 0; i < s.stalls(); i++) {
            boolean want = stores.containsKey(i) || s.vendors.containsKey(i);
            if (want != s.furnished.contains(i)) {
                if (want) s.furnished.add(i);
                else s.furnished.remove(i);
                counter(level, s, i, want);
                ShopWorld.get(level).setDirty();
            } else if (want && level.getBlockState(s.counter(i, 1)).is(Blocks.SPRUCE_STAIRS)) {
                counter(level, s, i, true); // the stairs of before become the stall's table
            }
            if (want && stores.containsKey(i)) storeSign(level, v, s, i, stores.get(i));
            else if (want) vendorSign(level, s, i, s.vendors.get(i));
        }
    }

    private static void counter(ServerLevel level, Site s, int stall, boolean put) {
        Direction aisle = s.aisle(stall);
        BlockPos sign = s.queue(stall).get(0);
        Block board = Wood.of(level, s).wallSign;
        if (!put && level.getBlockState(sign).is(board)) level.removeBlock(sign, false);
        for (int n = 0; n < 3; n++) {
            BlockPos at = s.counter(stall, n);
            BlockState there = level.getBlockState(at);
            // A table: its skirt to the aisle. Spruce stairs were the table before there was one of its own.
            boolean ours = there.is(ModContent.STALL_TABLE.get()) || there.is(Blocks.SPRUCE_STAIRS);
            if (put && (there.canBeReplaced() || there.is(Blocks.SPRUCE_STAIRS))) {
                level.setBlock(at, ModContent.STALL_TABLE.get().defaultBlockState()
                        .setValue(StallTableBlock.FACING, aisle), Block.UPDATE_ALL);
            } else if (!put && ours) {
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        if (put) BuildingSite.freeTrapped(level, s.box());
        if (put && level.getBlockState(sign).isAir() && level.getBlockState(s.counter(stall, 1)).is(ModContent.STALL_TABLE.get())) {
            level.setBlock(sign, board.defaultBlockState().setValue(WallSignBlock.FACING, aisle), Block.UPDATE_ALL);
        }
    }

    /** Who keeps the store and what they sell, on the front of the counter. */
    private static void storeSign(ServerLevel level, ShopWorld.VillageEntry v, Site s, int stall, LocalStore store) {
        if (!(level.getBlockEntity(s.queue(stall).get(0)) instanceof SignBlockEntity sign)) return;
        Component name = v.life.person(store.keeper()).<Component>map(p -> Component.literal(p.name()))
                .orElseGet(() -> Component.translatable("busybusiness.neighbour.for_sale"));
        if (sign.getFrontText().getMessage(0, false).equals(name)) return;
        var text = sign.getFrontText().setMessage(0, name);
        int line = 1;
        for (String sector : store.shop().sectors().stream().sorted().toList()) {
            if (line < 4) text = text.setMessage(line++, Component.translatable("busybusiness.sector." + sector));
        }
        sign.setText(text, true);
        sign.setWaxed(true);
    }

    /** The seller from outside and what they bring, on the front of their counter. */
    private static void vendorSign(ServerLevel level, Site s, int stall, io.github.marcbalastegui.busybusiness.core.shop.Shop shop) {
        if (!(level.getBlockEntity(s.queue(stall).get(0)) instanceof SignBlockEntity sign)) return;
        Component name = shop.name().isEmpty() ? Component.translatable("busybusiness.vendor.name") : Component.literal(shop.name());
        if (sign.getFrontText().getMessage(0, false).equals(name)) return;
        var text = sign.getFrontText().setMessage(0, name);
        int line = 1;
        for (String sector : shop.sectors().stream().sorted().toList()) {
            if (line < 4) text = text.setMessage(line++, Component.translatable("busybusiness.sector." + sector));
        }
        sign.setText(text, true);
        sign.setWaxed(true);
    }

    /** A seller from outside sets up their stall (awning, counter and sign) or takes it down when they go. */
    static void vendorStall(ServerLevel level, ShopWorld.VillageEntry v, int stall,
                            io.github.marcbalastegui.busybusiness.core.shop.Shop shop) {
        Site s = v.market;
        if (s == null) return;
        if (shop != null) {
            s.vendors.put(stall, shop);
            dress(level, v); // the "free stall" sign goes first, where the counter is put
            furnish(level, v);
        } else if (s.vendors.remove(stall) != null) {
            furnish(level, v);
            dress(level, v);
        }
    }

    /** Whether a seller from outside has their stall set up there (for the game tests). */
    public static boolean vendorSetUp(ShopWorld.VillageEntry v, int stall) {
        return v.market != null && v.market.vendors.containsKey(stall) && v.market.furnished.contains(stall);
    }

    /**
     * Puts up the awning of the stalls just rented and takes down that of those given up. Only when a stall changes
     * hands, and only over what the market itself put there: what a player builds stays.
     */
    static void dress(ServerLevel level, ShopWorld.VillageEntry v) {
        Site s = v.market;
        if (s == null || !s.isLoaded(level)) return;
        // With the awnings taken in on account of a sandstorm (Windkeepers), who has which stall is seen to when they hang again.
        BoundingBox all = s.box();
        if (v.town.broken.entrySet().stream().anyMatch(e -> e.getValue().is(ModContent.AWNING.get()) && all.isInside(e.getKey()))) return;
        for (int i = 0; i < s.stalls(); i++) {
            boolean held = plot(v, i).map(p -> p.holder() != null).orElse(false) || s.vendors.containsKey(i);
            if (held == s.dressed.contains(i)) continue;
            if (held) s.dressed.add(i);
            else s.dressed.remove(i);
            awning(level, s, i);
            if (held) unsign(level, s, i);
            else sign(level, s, i);
            ShopWorld.get(level).setDirty();
        }
    }

    /** For the game tests: the awnings as the stalls are let now. */
    public static void dressNow(ServerLevel level, ShopWorld.VillageEntry v) { dress(level, v); }

    private static void awning(ServerLevel level, Site s, int stall) {
        if (s.designId != null) {
            awningOnTheSquare(level, s, stall);
            return;
        }
        int pair = stall / 2, side = stall % 2;
        // The lamp first: with nothing over it, it would fall to the ground as an item (Marc, 25 Dec).
        BlockPos hung = s.at(side == 0 ? 2 : WIDTH - 3, 3, STEP * pair + 2);
        if (!s.dressed.contains(stall) && level.getBlockState(hung).is(Blocks.LANTERN)) level.setBlock(hung, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (int k = 0; k <= STEP; k++) {
            int b = STEP * pair + k;
            // The end column is shared with the stall next to it.
            boolean up = s.dressed.contains(stall) || k == 0 && s.dressed.contains(stall - 2)
                    || k == STEP && s.dressed.contains(stall + 2);
            Block stripe = b % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL;
            for (int row = 0; row <= 3; row++) {
                int a = side == 0 ? row : WIDTH - 1 - row, y = row == 3 ? 3 : 4;
                BlockState there = level.getBlockState(s.at(a, y, b));
                if (!there.isAir() && !there.is(Blocks.RED_WOOL) && !there.is(Blocks.WHITE_WOOL)
                        && !there.is(Blocks.SPRUCE_SLAB)) continue;
                set(level, s, a, y, b, up ? stripe : row == 3 ? Blocks.SPRUCE_SLAB : Blocks.AIR);
            }
        }
        int a = side == 0 ? 2 : WIDTH - 3, b = STEP * pair + 2;
        BlockState lamp = level.getBlockState(s.at(a, 3, b));
        if (s.dressed.contains(stall) && lamp.isAir()) {
            set(level, s, a, 3, b, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    /** A roof of stripes over the posts; without it, the beam over the counter. */
    private static void awningOnTheSquare(ServerLevel level, Site s, int stall) {
        boolean up = s.dressed.contains(stall);
        Block beam = Wood.of(level, s).slab;
        BlockPos at = s.of(stall, 0, 2, 0);
        if (!up && level.getBlockState(at).is(Blocks.LANTERN)) level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); // before its roof
        for (int side = -2; side <= 2; side++) {
            for (int out = -1; out <= 1; out++) {
                BlockPos roof = s.of(stall, side, 3, out);
                BlockState there = level.getBlockState(roof);
                if (!there.isAir() && !there.is(Blocks.RED_WOOL) && !there.is(Blocks.WHITE_WOOL) && !there.is(beam)) continue;
                Block block = up ? side % 2 == 0 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL : out == 1 ? beam : Blocks.AIR;
                level.setBlock(roof, block.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        if (up && level.getBlockState(at).isAir()) {
            level.setBlock(at, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), Block.UPDATE_ALL);
        }
    }

    private static BlockPos signAt(Site s, int stall) {
        if (s.designId != null) return s.counter(stall, 1);
        return s.at(stall % 2 == 0 ? 3 : WIDTH - 4, 0, STEP * (stall / 2) + 2);
    }

    /** "Free stall" and its rent, looking at the aisle; if something stands there, nothing. */
    private static void sign(ServerLevel level, Site s, int stall) {
        BlockPos at = signAt(s, stall);
        if (!level.getBlockState(at).isAir()) return;
        Direction aisle = s.aisle(stall);
        level.setBlock(at, Wood.of(level, s).sign.defaultBlockState().setValue(StandingSignBlock.ROTATION,
                RotationSegment.convertToSegment(aisle)), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            sign.setText(sign.getFrontText().setMessage(1, Component.translatable("busybusiness.market.free"))
                    .setMessage(2, Component.translatable("busybusiness.market.rent",
                            Money.format(LandTuning.defaults().stallRent()))), true);
            sign.setWaxed(true);
        }
    }

    private static void unsign(ServerLevel level, Site s, int stall) {
        BlockPos at = signAt(s, stall);
        if (level.getBlockState(at).is(Wood.of(level, s).sign)) level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }
}
