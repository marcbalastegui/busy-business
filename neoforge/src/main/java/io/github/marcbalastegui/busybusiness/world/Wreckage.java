package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a bad storm does to the village (Marc, 27 Dec: that some blocks break, that there is lightning): the wind takes roof
 * tiles, panes, lanterns, awnings and leaves, and the lightning more of them at a time. Only the village's own houses and the
 * trees; never what a player has built round a shop. All of it is written down, and the neighbours put it back when the
 * water has gone. It never sets anything on fire. The figures are a proposal.
 */
public final class Wreckage {
    private Wreckage() {}

    /** With each level: blocks broken in the whole storm at most, seconds between one and the next, and seconds between bolts. */
    private static final int[] AT_MOST = {0, 8, 60, 160}, BREAKS_EVERY = {0, 12, 3, 1}, BOLT_EVERY = {0, 0, 16, 5};
    /** Things break where a player can see it; not this near to a player's shop. */
    private static final int SEEN = 64, SHOP = 9;
    /** Seconds the neighbours take over each block, and wait at most for whoever is to do it. */
    private static final int MENDS_EVERY = 2, WAITS = 7;

    private record Job(BlockPos at, UUID who, long since) {}

    private static final Map<BlockPos, Job> JOBS = new HashMap<>();

    // ---------------------------------------------------------------- it breaks

    /** Once a second, while it pours. */
    static void tick(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, int strength) {
        long second = level.getGameTime() / 20;
        if (strength == 0) return;
        List<ServerPlayer> here = level.players().stream().filter(p -> p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 32)).toList();
        if (here.isEmpty()) return;
        ServerPlayer by = here.get(level.random.nextInt(here.size()));
        if (second % BREAKS_EVERY[strength] == 0 && v.town.broken.size() < AT_MOST[strength]) {
            BlockPos p = level.random.nextInt(3) == 0 ? tree(level, v, by.blockPosition()) : loose(level, world, v, by.blockPosition());
            if (p != null) snap(level, v, p, true);
        }
        if (BOLT_EVERY[strength] > 0 && level.random.nextInt(BOLT_EVERY[strength]) == 0) bolt(level, world, v, by, strength);
    }

    /** Something of a house near there that the wind can take, or null. */
    private static BlockPos loose(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, BlockPos by) {
        List<BoundingBox> near = new ArrayList<>(v.town.houses);
        near.removeIf(b -> !b.getCenter().closerThan(by, SEEN));
        if (near.isEmpty()) return null;
        BoundingBox b = near.get(level.random.nextInt(near.size()));
        for (int i = 0; i < 80; i++) {
            BlockPos p = new BlockPos(b.minX() + level.random.nextInt(b.getXSpan()), b.minY() + level.random.nextInt(b.getYSpan()), b.minZ() + level.random.nextInt(b.getZSpan()));
            if (level.isLoaded(p) && canGo(level, world, p)) return p.immutable();
        }
        return null;
    }

    private static BlockPos tree(ServerLevel level, ShopWorld.VillageEntry v, BlockPos by) {
        for (int i = 0; i < 30; i++) {
            BlockPos p = by.offset(level.random.nextInt(81) - 40, 0, level.random.nextInt(81) - 40);
            if (!level.isLoaded(p) || !p.closerThan(v.bell.atY(p.getY()), ShopService.radius(v))) continue;
            p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p).below();
            if (level.getBlockState(p).is(BlockTags.LEAVES)) return p;
        }
        return null;
    }

    /** A whirlwind goes by: something light round there goes with it. False if there is nothing left. */
    static boolean tear(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at, int wide, int high) {
        ShopWorld world = ShopWorld.get(level);
        for (int i = 0; i < 60; i++) {
            BlockPos p = at.offset(level.random.nextInt(2 * wide + 1) - wide, level.random.nextInt(high), level.random.nextInt(2 * wide + 1) - wide);
            BlockState s = level.getBlockState(p);
            // Not the roof nor the windows: this is wind, and no flood.
            if (s.getBlock() instanceof StairBlock || s.getBlock() instanceof SlabBlock || s.is(Blocks.GLASS_PANE) || s.getBlock() instanceof StainedGlassPaneBlock) continue;
            if (!canGo(level, world, p)) continue;
            snap(level, v, p.immutable(), true);
            return true;
        }
        return false;
    }

    /** Light things out in the weather, and the tiles on top of a roof. */
    private static boolean canGo(ServerLevel level, ShopWorld world, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || s.hasBlockEntity()) return false;
        Block b = s.getBlock();
        boolean tile = b instanceof StairBlock || b instanceof SlabBlock, light = s.is(BlockTags.LEAVES) || s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS)
                || b instanceof LanternBlock || b instanceof FlowerPotBlock || b instanceof StainedGlassPaneBlock || s.is(Blocks.GLASS_PANE)
                || b instanceof TrapDoorBlock && !s.is(Blocks.IRON_TRAPDOOR) || b instanceof io.github.marcbalastegui.busybusiness.block.AwningBlock;
        if (!tile && !light) return false;
        if (tile && !level.canSeeSky(p.above())) return false;
        if (tile && level.getBlockState(p.below()).is(BlockTags.DIRT)) return false; // a doorstep
        if (light) {
            boolean out = level.canSeeSky(p.above());
            for (Direction d : Direction.Plane.HORIZONTAL) out |= level.canSeeSky(p.relative(d));
            if (!out) return false;
        }
        return world.shops.keySet().stream().noneMatch(c -> c.closerThan(p, SHOP));
    }

    /** Whether it hangs from what is over it. */
    static boolean hangs(BlockState s) {
        return s != null && (s.getBlock() instanceof LanternBlock && s.getValue(LanternBlock.HANGING)
                || s.is(Blocks.CHAIN) && s.getValue(net.minecraft.world.level.block.ChainBlock.AXIS) == Direction.Axis.Y);
    }

    /** What hung from there goes as well, and is written down (Marc, 27 Dec: the lanterns stayed in the air). */
    static void unhang(ServerLevel level, ShopWorld.VillageEntry v, BlockPos from) {
        for (BlockPos p = from.below(); hangs(level.getBlockState(p)) && !v.town.broken.containsKey(p); p = p.below()) {
            v.town.broken.put(p, Downpours.dryOf(v, p, level.getBlockState(p)));
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** It breaks off and flies away; the place is written down. */
    private static void snap(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p, boolean flies) {
        BlockState s = level.getBlockState(p);
        if (v.town.broken.containsKey(p)) return;
        v.town.broken.put(p.immutable(), Downpours.dryOf(v, p, s));
        ShopWorld.get(level).setDirty();
        // As it is, without its neighbours having a say: nothing is dropped.
        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        unhang(level, v, p);
        level.playSound(null, p, s.getSoundType().getBreakSound(), SoundSource.WEATHER, 1.6f, 0.7f + level.random.nextFloat() * 0.3f);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 30, 0.4, 0.4, 0.4, 0.15);
        if (!flies) return;
        FallingBlockEntity piece = EntityType.FALLING_BLOCK.create(level);
        if (piece == null) return;
        CompoundTag t = new CompoundTag();
        t.put("BlockState", NbtUtils.writeBlockState(s));
        t.putInt("Time", 1);
        t.putBoolean("DropItem", false);
        t.putBoolean("CancelDrop", true); // where it falls it is gone
        piece.load(t);
        piece.moveTo(p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5);
        double hard = 0.35 + level.random.nextDouble() * 0.45;
        piece.setDeltaMovement(Surge.WIND_X * hard + level.random.nextGaussian() * 0.08, 0.35 + level.random.nextDouble() * 0.3, Surge.WIND_Z * hard + level.random.nextGaussian() * 0.08);
        level.addFreshEntity(piece);
    }

    /** On the highest of a few places round there, and what is light about it comes off. Only for the eyes: no fire, and nobody hurt. */
    private static void bolt(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, ServerPlayer player, int strength) {
        BlockPos at = null, by = player.blockPosition();
        // Two out of three where they are looking, or most would go unseen.
        double ahead = Math.toRadians(player.getYRot() + 90), wide = level.random.nextInt(3) == 0 ? Math.PI : Math.PI / 5;
        for (int i = 0; i < 7; i++) {
            double turn = ahead + (level.random.nextDouble() * 2 - 1) * wide, far = 10 + level.random.nextDouble() * (strength == 3 ? 16 : 32); // the fog hides the rest
            BlockPos p = by.offset((int) (Math.cos(turn) * far), 0, (int) (Math.sin(turn) * far));
            if (!level.isLoaded(p)) continue;
            p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p);
            if (at == null || p.getY() > at.getY()) at = p;
        }
        LightningBolt bolt = at == null ? null : EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
        int left = strength * 2;
        for (BlockPos p : BlockPos.withinManhattan(at, 2, 3, 2)) {
            if (left == 0 || v.town.broken.size() >= AT_MOST[strength]) break;
            boolean tree = level.getBlockState(p).is(BlockTags.LEAVES);
            if (!(tree || v.town.isHouse(p)) || !canGo(level, world, p)) continue;
            snap(level, v, p.immutable(), left % 2 == 0);
            left--;
        }
    }

    // ---------------------------------------------------------------- and they put it back

    /** Once a second, when it is over. What nobody sees is done sooner. */
    static void mend(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        if (v.town.broken.isEmpty()) {
            JOBS.remove(v.bell);
            return;
        }
        boolean seen = level.players().stream().anyMatch(p -> p.blockPosition().closerThan(v.bell, ShopService.radius(v) + SEEN));
        if (!seen) {
            for (int i = 0; i < 20 && !v.town.broken.isEmpty(); i++) if (!putBack(level, world, v, v.town.broken.keySet().iterator().next())) break;
            return;
        }
        long now = level.getGameTime(), time = Math.floorMod(level.getDayTime(), 24000L);
        if (time > 12000 || now / 20 % MENDS_EVERY != 0) return;
        Job job = JOBS.get(v.bell);
        if (job == null || !v.town.broken.containsKey(job.at)) {
            Map.Entry<BlockPos, Villager> next = nextJob(level, v);
            JOBS.put(v.bell, new Job(next.getKey(), next.getValue() == null ? null : next.getValue().getUUID(), now));
            return;
        }
        Villager mc = job.who != null && level.getEntity(job.who) instanceof Villager x && Rounds.isFree(v, x) ? x : null;
        BlockPos foot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, job.at.offset(2, 0, 2));
        boolean there = mc != null && mc.position().multiply(1, 0, 1).closerThan(job.at.getCenter().multiply(1, 0, 1), 6);
        if (mc != null && !there && now - job.since < WAITS * 20) {
            Rounds.walk(mc, foot.atY(mc.getBlockY()), 3);
            return;
        }
        if (there) {
            CustomerVisits.stay(mc);
            CustomerVisits.look(mc, job.at);
            Gestures.play(level, mc, Gesture.HAMMER);
        }
        if (!putBack(level, world, v, job.at)) v.town.broken.put(job.at, v.town.broken.remove(job.at)); // too far for now: the last
        JOBS.remove(v.bell);
    }

    /** The one nearest to somebody who is free. */
    private static Map.Entry<BlockPos, Villager> nextJob(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos first = v.town.broken.keySet().iterator().next();
        Villager who = level.getEntitiesOfClass(Villager.class, new AABB(first).inflate(24, 16, 24), x -> Rounds.isFree(v, x)).stream()
                .min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(first.getCenter()))).orElse(null);
        return new java.util.AbstractMap.SimpleEntry<>(first, who);
    }

    /** False if it cannot be done now. What somebody has built there meanwhile stays. */
    private static boolean putBack(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, BlockPos p) {
        if (!level.isLoaded(p)) return false;
        BlockState s = v.town.broken.remove(p), now = level.getBlockState(p);
        world.setDirty();
        if (!now.isAir() && !now.is(ModContent.FLOOD.get()) && !Sandstorms.isOurs(now)) return true;
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.playSound(null, p, s.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.9f, 0.9f);
        return true;
    }

    /** All of it now. For the tests. */
    public static void mendAll(ServerLevel level, ShopWorld.VillageEntry v) {
        ShopWorld world = ShopWorld.get(level);
        while (!v.town.broken.isEmpty() && putBack(level, world, v, v.town.broken.keySet().iterator().next())) { }
    }

    /** How many blocks are missing. */
    public static int missing(ShopWorld.VillageEntry v) { return v.town.broken.size(); }

    // ---------------------------------------------------------------- saved

    static ListTag save(Map<BlockPos, BlockState> blocks) {
        ListTag out = new ListTag();
        blocks.forEach((p, s) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("at", p.asLong());
            t.put("block", NbtUtils.writeBlockState(s));
            out.add(t);
        });
        return out;
    }

    static void load(ListTag from, Map<BlockPos, BlockState> into) {
        for (Tag x : from) {
            CompoundTag t = (CompoundTag) x;
            into.put(BlockPos.of(t.getLong("at")), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), t.getCompound("block")));
        }
    }
}
