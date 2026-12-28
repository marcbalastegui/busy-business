package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.block.CaskBlock;
import io.github.marcbalastegui.busybusiness.block.StationBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What there is to do at each producer (Marc, 29 Dec: they only stood before their work block): a round of chores, each
 * at the thing in the building it is done with, where one leaves what the next takes. Only for the eyes: what a company
 * makes is worked out elsewhere, seen or not. In the world only the crops change, and whether the ovens are lit.
 * {@link Workers} takes the people from one to the next. The figures are proposals.
 */
final class Chores {
    private Chores() {}

    /** What happens at the place, each tick of the chore from 0. */
    interface Goes { void on(ServerLevel level, Villager mc, BlockPos place, long tick); }

    /**
     * @param places   what it is done at: the first of these that is in the building
     * @param with     what the hands do there, and with what
     * @param brings   what they do on the way there, or null
     * @param least    how long, in ticks, and at the most
     * @param helped   what somebody else can do at the other side of it meanwhile, or null
     * @param stores   something is put away here: another can take it from their hands
     */
    record Chore(String id, List<Predicate<BlockState>> places, Gesture with, Item item, Gesture brings, Item brought, int least, int most,
                 Gesture helped, Item helper, boolean stores, Goes goes, Goes done) {
        int ticks(ServerLevel level) { return least + level.random.nextInt(most - least + 1); }
    }

    /** Where to stand, and at what. */
    record Place(BlockPos spot, BlockPos at) {}

    // ---------------------------------------------------------------- the things of the buildings

    private static final Predicate<BlockState>
            OVEN = s -> s.getBlock() instanceof AbstractFurnaceBlock,
            ANVIL = s -> s.getBlock() instanceof AnvilBlock,
            WATER = s -> s.is(Blocks.WATER_CAULDRON) || s.is(Blocks.WATER) && s.getFluidState().is(FluidTags.WATER),
            STATION = s -> s.getBlock() instanceof StationBlock,
            CHEST = s -> s.is(Blocks.CHEST) || s.is(Blocks.BARREL),
            CASK = s -> s.getBlock() instanceof CaskBlock || s.getBlock() instanceof DecoratedPotBlock,
            HAY = s -> s.is(Blocks.HAY_BLOCK),
            CUTTER = s -> s.is(Blocks.STONECUTTER),
            ROCK = s -> s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.COAL_ORES) || s.is(BlockTags.IRON_ORES),
            RIPE = s -> s.getBlock() instanceof CropBlock c && c.isMaxAge(s),
            CROP = s -> s.getBlock() instanceof CropBlock;

    private static final List<Predicate<BlockState>> STORE = List.of(CHEST, HAY, CASK, CUTTER, STATION);

    // ---------------------------------------------------------------- the rounds

    private static final Item HOT = Items.IRON_INGOT;

    private static final List<Chore> FORGE = List.of(
            new Chore("coal", List.of(OVEN), Gesture.WORK, Items.COAL, Gesture.HOLD, Items.COAL, 120, 180, null, Items.AIR, false, Chores::coal, null),
            new Chore("iron", List.of(OVEN), Gesture.PEEL, HOT, null, Items.AIR, 80, 80, null, Items.AIR, false, Chores::iron, null),
            new Chore("anvil", List.of(ANVIL, STATION), Gesture.HAMMER, HOT, Gesture.HOLD, HOT, 192, 320, Gesture.HOLD, HOT, false, null, null),
            new Chore("cool", List.of(WATER), Gesture.HOLD, HOT, Gesture.HOLD, HOT, 70, 70, null, Items.AIR, false, Chores::cool, null),
            new Chore("store", STORE, Gesture.GIVE, Items.AIR, Gesture.CARRY, Items.AIR, 40, 40, null, Items.AIR, true, Chores::store, null));

    private static final List<Chore> BAKERY = List.of(
            new Chore("flour", STORE, Gesture.GIVE, Items.AIR, null, Items.AIR, 40, 40, null, Items.AIR, false, Chores::store, null),
            new Chore("knead", List.of(STATION), Gesture.KNEAD, Items.AIR, Gesture.CARRY, Items.AIR, 200, 340, Gesture.KNEAD, Items.AIR, false, Chores::knead, null),
            new Chore("bake", List.of(OVEN), Gesture.PEEL, Items.WHEAT, null, Items.AIR, 80, 120, null, Items.AIR, false, Chores::bake, null),
            new Chore("bread", List.of(OVEN), Gesture.PEEL, Items.BREAD, null, Items.AIR, 80, 120, null, Items.AIR, false, Chores::bread, null),
            new Chore("store", STORE, Gesture.GIVE, Items.BREAD, Gesture.HOLD, Items.BREAD, 40, 40, null, Items.AIR, true, Chores::store, null));

    private static final List<Chore> QUARRY = List.of(
            new Chore("pick", List.of(ROCK), Gesture.HAMMER, Items.IRON_PICKAXE, null, Items.AIR, 192, 352, null, Items.AIR, false, Chores::pick, null),
            new Chore("cut", List.of(CUTTER, STATION), Gesture.WORK, Items.AIR, Gesture.HOLD, Items.COBBLESTONE, 160, 260, Gesture.HOLD, Items.COBBLESTONE, false, Chores::cut, null),
            new Chore("pick", List.of(ROCK), Gesture.HAMMER, Items.IRON_PICKAXE, null, Items.AIR, 192, 352, null, Items.AIR, false, Chores::pick, null),
            new Chore("chisel", List.of(STATION), Gesture.HAMMER, Items.AIR, Gesture.HOLD, Items.COBBLESTONE, 192, 288, Gesture.HOLD, Items.COBBLESTONE, false, Chores::cut, null),
            new Chore("stack", STORE, Gesture.GIVE, Items.STONE_BRICKS, Gesture.HOLD, Items.STONE_BRICKS, 40, 40, null, Items.AIR, true, Chores::store, null));

    private static final List<Chore> FARM = List.of(
            new Chore("fill", List.of(WATER), Gesture.GIVE, Items.BUCKET, null, Items.AIR, 40, 40, null, Items.AIR, false, Chores::fill, null),
            new Chore("water", List.of(CROP), Gesture.GIVE, Items.WATER_BUCKET, Gesture.HOLD, Items.WATER_BUCKET, 60, 80, null, Items.AIR, false, Chores::water, Chores::grow),
            new Chore("reap", List.of(RIPE, CROP), Gesture.WORK, Items.IRON_HOE, null, Items.AIR, 160, 240, null, Items.AIR, false, Chores::reap, Chores::reaped),
            new Chore("bale", List.of(HAY, STATION), Gesture.WORK, Items.WHEAT, Gesture.HOLD, Items.WHEAT, 140, 220, Gesture.HOLD, Items.WHEAT, false, Chores::bale, null),
            new Chore("store", STORE, Gesture.GIVE, Items.AIR, Gesture.CARRY, Items.AIR, 40, 40, null, Items.AIR, true, Chores::store, null));

    private static final Map<String, List<Chore>> ROUNDS = Map.of("forge", FORGE, "bakery", BAKERY, "quarry", QUARRY, "farm", FARM);

    static List<Chore> of(String type) { return ROUNDS.getOrDefault(type, List.of()); }

    /** The first sack for the cart is taken from here. */
    static final Chore FETCH = new Chore("fetch", STORE, Gesture.GIVE, Items.AIR, null, Items.AIR, 30, 30, null, Items.AIR, false, Chores::store, null);

    /** What stops working in a breakdown: they all stand round it, and one mends it. */
    static final Map<String, List<Predicate<BlockState>>> BREAKS = Map.of("forge", List.of(OVEN, STATION), "bakery", List.of(OVEN, STATION),
            "quarry", List.of(CUTTER, STATION), "farm", List.of(STATION, WATER));

    // ---------------------------------------------------------------- what is seen of each

    private static boolean every(long tick, int each, int from) { return tick >= from && (tick - from) % each == 0; }

    /** The side of the place that looks to them, this high over its floor. */
    private static Vec3 front(Villager mc, BlockPos place, double up) {
        Vec3 middle = Vec3.atBottomCenterOf(place), to = mc.position().subtract(middle).multiply(1, 0, 1);
        if (to.lengthSqr() > 0.01) middle = middle.add(to.normalize().scale(0.58));
        return middle.add(0, up, 0);
    }

    private static void puff(ServerLevel level, ParticleOptions what, Vec3 at, int many, double wide, double speed) {
        level.sendParticles(what, at.x, at.y, at.z, many, wide, wide * 0.6, wide, speed);
    }

    private static void sound(ServerLevel level, BlockPos at, SoundEvent what, float loud, float pitch) {
        level.playSound(null, at, what, SoundSource.BLOCKS, loud, pitch + level.random.nextFloat() * 0.1f);
    }

    private static void coal(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (!every(t, 28, 14)) return;
        puff(level, ParticleTypes.FLAME, front(mc, p, 0.4), 4, 0.12, 0.02);
        puff(level, ParticleTypes.SMOKE, front(mc, p, 0.7), 5, 0.12, 0.02);
        sound(level, p, SoundEvents.FURNACE_FIRE_CRACKLE, 0.8f, 0.9f);
    }

    private static void iron(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (every(t, 40, 20)) {
            puff(level, ParticleTypes.LAVA, front(mc, p, 0.5), 2, 0.05, 0);
            sound(level, p, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 0.8f, 1);
        }
    }

    private static void cool(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (t == 10) sound(level, p, SoundEvents.LAVA_EXTINGUISH, 0.3f, 1.1f);
        if (t >= 10 && t < 55 && t % 3 == 0) puff(level, ParticleTypes.CLOUD, Vec3.atCenterOf(p).add(0, 0.6, 0), 2, 0.12, 0.03);
    }

    private static void knead(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (t == 0) puff(level, dust(Blocks.WHITE_CONCRETE_POWDER), Vec3.atCenterOf(p).add(0, 0.7, 0), 20, 0.3, 0.05); // the sack is emptied
        if (every(t, 22, 11)) {
            puff(level, dust(Blocks.WHITE_CONCRETE_POWDER), Vec3.atCenterOf(p).add(0, 0.6, 0), 4, 0.2, 0.02);
            sound(level, p, SoundEvents.WOOL_HIT, 0.25f, 0.7f);
        }
    }

    private static void bake(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (every(t, 40, 18)) sound(level, p, SoundEvents.SMOKER_SMOKE, 0.7f, 1);
    }

    private static void bread(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (every(t, 40, 20)) sound(level, p, SoundEvents.FURNACE_FIRE_CRACKLE, 0.6f, 1.1f);
        if (t % 40 >= 20 && t % 4 == 0) puff(level, ParticleTypes.CLOUD, front(mc, p, 1.1), 1, 0.08, 0.01);
    }

    private static void pick(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (every(t, 16, 16)) puff(level, dust(level.getBlockState(p).getBlock()), front(mc, p, 0.6), 8, 0.15, 0.08);
    }

    private static void cut(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (every(t, 16, 16)) puff(level, dust(Blocks.STONE), Vec3.atCenterOf(p).add(0, 0.55, 0), 4, 0.15, 0.04);
        if (every(t, 80, 40) && level.getBlockState(p).is(Blocks.STONECUTTER)) sound(level, p, SoundEvents.UI_STONECUTTER_TAKE_RESULT, 0.4f, 0.9f);
    }

    private static void fill(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (t != 14) return;
        puff(level, ParticleTypes.SPLASH, Vec3.atCenterOf(p).add(0, 0.6, 0), 12, 0.2, 0.1);
        sound(level, p, SoundEvents.BUCKET_FILL, 0.6f, 0.95f);
    }

    private static void water(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (t == 10) sound(level, p, SoundEvents.BUCKET_EMPTY, 0.5f, 1.05f);
        if (t >= 10 && t % 3 == 0) puff(level, ParticleTypes.SPLASH, Vec3.atCenterOf(p).add(0, 0.2, 0), 6, 0.3, 0.1);
    }

    /** What is watered comes up: what has been reaped is there again after a while, whatever the day is like. */
    private static void grow(ServerLevel level, Villager mc, BlockPos p, long t) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 0, 1))) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof CropBlock c && !c.isMaxAge(s)) level.setBlock(q, c.getStateForAge(Math.min(c.getMaxAge(), c.getAge(s) + 2)), Block.UPDATE_CLIENTS);
        }
        puff(level, ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(p), 6, 0.5, 0);
    }

    private static void reap(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (!every(t, 28, 14)) return;
        puff(level, dust(level.getBlockState(p).getBlock()), Vec3.atCenterOf(p), 6, 0.25, 0.05);
        sound(level, p, SoundEvents.CROP_BREAK, 0.5f, 0.95f);
    }

    /** Cut and sown again. */
    private static void reaped(ServerLevel level, Villager mc, BlockPos p, long t) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof CropBlock c) || !c.isMaxAge(s)) return;
        puff(level, dust(s.getBlock()), Vec3.atCenterOf(p), 16, 0.3, 0.05);
        level.setBlock(p, c.getStateForAge(0), Block.UPDATE_CLIENTS);
        sound(level, p, SoundEvents.CROP_PLANTED, 0.6f, 1);
    }

    private static void bale(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (!every(t, 24, 12)) return;
        puff(level, dust(Blocks.HAY_BLOCK), front(mc, p, 0.8), 5, 0.2, 0.04);
        sound(level, p, SoundEvents.GRASS_HIT, 0.4f, 0.9f);
    }

    private static void store(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (t == 4) {
            if (CHEST.test(level.getBlockState(p))) HouseChests.open(level, p, true);
            else sound(level, p, SoundEvents.WOOL_PLACE, 0.5f, 0.9f);
        }
        if (t == 28 && CHEST.test(level.getBlockState(p))) HouseChests.open(level, p, false);
    }

    /** The thing that has broken down smokes, and who mends it knocks sparks from it. */
    static void broken(ServerLevel level, Villager mc, BlockPos p, long t) {
        if (t % 5 == 0) puff(level, ParticleTypes.LARGE_SMOKE, Vec3.atCenterOf(p).add(0, 0.7, 0), 1, 0.2, 0.01);
        if (every(t, 16, 16)) puff(level, ParticleTypes.CRIT, front(mc, p, 0.7), 5, 0.1, 0.1);
    }

    private static ParticleOptions dust(Block block) { return new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState()); }

    // ---------------------------------------------------------------- where

    private static final int MOST = 400;

    /** The floor they can walk to from there: neither in a doorway nor up on the things. In no set order. */
    static Set<BlockPos> floor(ServerLevel level, BoundingBox building, BlockPos from) {
        Set<BlockPos> out = new java.util.LinkedHashSet<>(), seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(from));
        while (!next.isEmpty() && seen.size() < MOST) {
            BlockPos p = CustomerVisits.standable(level, next.poll());
            if (p == null || !building.isInside(p) || !seen.add(p)) continue;
            BlockState in = level.getBlockState(p), under = level.getBlockState(p.below());
            if (!in.getFluidState().isEmpty() || !under.getFluidState().isEmpty()) continue;
            boolean passage = in.getBlock() instanceof DoorBlock || in.getBlock() instanceof FenceGateBlock || in.getBlock() instanceof TrapDoorBlock;
            if (!passage && !isFloor(level, p, under)) continue; // on top of a chest, or of a wall
            if (!passage) out.add(p);
            for (Direction d : Direction.Plane.HORIZONTAL) next.add(p.relative(d));
        }
        return out;
    }

    private static boolean isFloor(ServerLevel level, BlockPos p, BlockState under) {
        if (OVEN.or(ANVIL).or(STATION).or(CHEST).or(CASK).or(HAY).or(CUTTER).or(WATER).test(under)) return false;
        var shape = under.getCollisionShape(level, p.below());
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 1 && shape.max(Direction.Axis.X) - shape.min(Direction.Axis.X) > 0.9;
    }

    /** Somewhere to stand next to the first of these things there is, not among the crops if it can be helped; or null. */
    static Place find(ServerLevel level, Set<BlockPos> floor, Chore chore, Predicate<BlockPos> taken) {
        Place p = find(level, floor, chore.places, taken);
        if (p == null || chore.with != Gesture.PEEL || chore.item == HOT) return p;
        // A step back from the oven, for the long shovel.
        BlockPos back = p.spot.offset(p.spot.getX() - p.at.getX(), 0, p.spot.getZ() - p.at.getZ());
        return floor.contains(back) && !taken.test(back) ? new Place(back, p.at) : p;
    }

    static Place find(ServerLevel level, Set<BlockPos> floor, List<Predicate<BlockState>> places, Predicate<BlockPos> taken) {
        for (Predicate<BlockState> wanted : places) {
            List<Place> clear = new ArrayList<>(), among = new ArrayList<>();
            for (BlockPos p : floor) {
                if (taken.test(p)) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos q = p.relative(d);
                    for (BlockPos at : new BlockPos[] {q, q.above(), q.below()}) {
                        BlockState s = level.getBlockState(at);
                        if (!wanted.test(s) || at.getY() < p.getY() && !WATER.test(s)) continue;
                        (level.getBlockState(p).isAir() ? clear : among).add(new Place(p, at));
                        break;
                    }
                }
            }
            List<Place> all = clear.isEmpty() ? among : clear;
            if (!all.isEmpty()) return all.get(level.random.nextInt(all.size()));
        }
        return null;
    }

    /** Beside the same thing as somebody else, at another side of it; or null. */
    static BlockPos otherSide(Set<BlockPos> floor, BlockPos thing, Predicate<BlockPos> taken) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int up = 0; up >= -1; up--) {
                BlockPos p = thing.relative(d).above(up);
                if (floor.contains(p) && !taken.test(p)) return p;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- the fires

    /** The ovens of the building are lit, or go out; one that burns a player's things is left alone. */
    static void light(ServerLevel level, BoundingBox building, boolean on) {
        for (BlockPos p : BlockPos.betweenClosed(building.minX(), building.minY(), building.minZ(), building.maxX(), building.maxY(), building.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (!OVEN.test(s) || s.getValue(AbstractFurnaceBlock.LIT) == on) continue;
            if (!on && level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity oven) {
                CompoundTag t = oven.saveWithoutMetadata(level.registryAccess());
                if (t.getShort("BurnTime") > 0) continue;
            }
            level.setBlock(p, s.setValue(AbstractFurnaceBlock.LIT, on), Block.UPDATE_ALL);
        }
    }
}
