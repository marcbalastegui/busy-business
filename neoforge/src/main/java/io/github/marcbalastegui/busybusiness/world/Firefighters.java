package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The firefighter golems (Marc, 25 Dec): two in each village and up to four in the big ones, slim, with a red helmet and a wooden
 * bucket. They go to the fire or the lava that is loose, put it out and go back to their place. They are no police:
 * they arrest nobody and see no crime. What is where it should be (campfires, the fire of a hearth, the lava of a
 * forge) they leave alone, and so the lava on somebody's plot. In a flood they get out whoever is in the water ({@link Refuge}). Into the houses and the tavern they go by the door, up the stairs if it
 * burns there (Marc, 26 Dec); from the street door they only throw when there is no getting in.
 */
public final class Firefighters {
    private Firefighters() {}

    public static final String FIREFIGHTER = BusyBusiness.MOD_ID + ":firefighter";
    /** From how many grown-ups a village has two, three and four of them (Marc, 26 Dec: one was not enough; the figures are a proposal). */
    private static final int[] ONE_MORE_FROM = {12, 40, 80};
    /** Ticks between one look at the village and the next, and between one bucket and the next. */
    private static final int LOOKS_EVERY = 40, BUCKET_EVERY = 12;
    /** As big as a villager: a little wider, and it is caught on the leaf of the open doors. */
    public static final EntityDimensions SIZE = EntityDimensions.scalable(0.6f, 1.95f).withEyeHeight(1.7f);
    /** How far a bucket goes; and how far if there is no getting nearer (a roof, a room with no way in). */
    private static final double REACH = 4.5, FAR_REACH = 16;
    /** With no way in it throws from the door, which is looked for this near. */
    private static final int DOOR_NEAR = 13;
    /** Ticks without getting nearer until it throws from where it is, and until one out of reach is tried again. */
    private static final int STUCK = 80, AGAIN = 600;
    /** So long in the doorway with no room to step in: then from there. */
    private static final int ON_THE_SILL = 40;
    /** The same with somebody in the way, who is most likely on their way out; and how near the door they take turns. */
    private static final int CROWDED = 160;
    private static final double TURNS = 4;
    /** How far it goes from its place before walking back. */
    private static final int BEAT = 12;
    /** Round the bell, all is village; farther, this near to its houses. That, too, above and below the bell. */
    private static final int MIDDLE = 48, OFF = 20;
    /** Of what burns in a house, how much is looked at to see from where it can be put out. */
    private static final int MOST_LOOKED_AT = 24;
    private static final net.minecraft.core.particles.ParticleOptions SAND = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());
    /** The most lava followed from one block to its spring. */
    private static final int MOST_LAVA = 600;

    /** What is burning in each village, as of the last look. */
    private static final Map<BlockPos, List<BlockPos>> BURNING = new HashMap<>();

    /** Those that are about, whose way through the doors is seen to; and the buckets thrown indoors, for the tests. */
    private static final Map<UUID, ServerLevel> ABOUT = new HashMap<>();
    private static final Map<BlockPos, Integer> INDOORS = new HashMap<>();

    /** The same for the client, which does not see the server's tags. */
    public static boolean isNamed(Entity e) {
        return e.getCustomName() != null && e.getCustomName().getContents() instanceof TranslatableContents t && t.getKey().equals("busybusiness.firefighter.name");
    }

    /** How many buckets they have thrown inside the buildings of this village. For the tests. */
    public static int thrownIndoors(BlockPos bell) { return INDOORS.getOrDefault(bell, 0); }

    /** Every tick: they open the doors on their way, and only while they have something to do inside or are to come out. */
    static void steer(ServerLevel level, ShopWorld world) {
        ABOUT.entrySet().removeIf(e -> {
            if (e.getValue() != level) return e.getValue().getServer() != level.getServer();
            if (!(level.getEntity(e.getKey()) instanceof IronGolem g) || !g.isAlive()) return true;
            ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(g.getPersistentData().getLong(FIREFIGHTER)));
            if (v == null) return true;
            boolean may = duty(g, v).target != null || Refuge.isRescuing(g) || isIndoors(level, v, g.blockPosition());
            if (g.getNavigation() instanceof GroundPathNavigation n) n.setCanOpenDoors(may);
            if (may) Lives.openDoors(level, g);
            Elbows.standsStill(level, g);
            return false;
        });
    }

    private static boolean isIndoors(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        return !level.canSeeSky(p.above()) && (v.town.isBuilding(p) || v.town.isHouse(p));
    }

    public static boolean is(Entity e) { return e instanceof IronGolem && e.getPersistentData().contains(FIREFIGHTER); }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || v.life.occupied()) continue;
            if (now % 100 == 0 && !Sandstorms.is(v)) keep(level, world, v);
            if (now % LOOKS_EVERY != 0) continue;
            List<BlockPos> found = look(level, v);
            BURNING.put(v.bell, found);
            if (!found.isEmpty()) {
                Hazards.alarm(level, v, level.getFluidState(found.get(0)).is(FluidTags.LAVA) ? "busybusiness.hazard.lava" : Sandstorms.is(v) ? "busybusiness.hazard.fire.sand" : "busybusiness.hazard.fire");
            }
            if (Sandstorms.is(v)) { // it has windkeepers (Marc, 27 Dec)
                of(level, v).forEach(Entity::discard);
                continue;
            }
            for (IronGolem g : of(level, v)) {
                ABOUT.put(g.getUUID(), level);
                if (!isNamed(g)) g.setCustomName(Component.translatable("busybusiness.firefighter.name")); // it is what it is by its name
                Duty duty = duty(g, v);
                if (!found.isEmpty() || duty.target != null || g.getTarget() != null || Contraband.isAsleep(g) || Refuge.isShut(v)) continue;
                BlockPos post = post(v);
                if (!g.blockPosition().closerThan(post, BEAT) || isIndoors(level, v, g.blockPosition())) g.getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.6);
            }
        }
    }

    private static BlockPos post(ShopWorld.VillageEntry v) { return v.bell.offset(-4, 0, 4); }

    /** The firefighters of this village that stand now. */
    public static List<IronGolem> of(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(IronGolem.class, new AABB(v.bell).inflate(ShopService.radius(v) + 32),
                g -> g.isAlive() && is(g) && g.getPersistentData().getLong(FIREFIGHTER) == v.bell.asLong());
    }

    /** The village has as many as it should. Public for the tests. */
    public static void keep(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        if (TownPlan.isWithout(level, v.bell, "golems")) return;
        if (!Presence.ready(level, v.bell, 4)) return; // they may be there and not be seen yet
        List<IronGolem> have = new ArrayList<>(of(level, v));
        int want = 1;
        for (int from : ONE_MORE_FROM) if (v.village.villagers().size() >= from) want++;
        have.sort(Comparator.comparingDouble(g -> g.blockPosition().distSqr(v.bell)));
        // One too many (they were far, and not seen): only that, for a village does not lose one of them for a death or two.
        while (have.size() > ONE_MORE_FROM.length + 1) have.remove(have.size() - 1).discard();
        if (have.size() >= want || ShopService.today(v) < v.firefighterBack) return;
        IronGolem g = EntityType.IRON_GOLEM.create(level);
        BlockPos at = Guardians.roomForAGolem(level, post(v));
        if (g == null || at == null) return;
        g.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        g.setCustomName(Component.translatable("busybusiness.firefighter.name"));
        g.setPersistenceRequired();
        g.getPersistentData().putLong(FIREFIGHTER, v.bell.asLong());
        level.addFreshEntity(g);
        ABOUT.put(g.getUUID(), level);
    }

    // ---------------------------------------------------------------- what burns

    /** All that is loose in the village: the lava first, that lights the rest. */
    private static List<BlockPos> look(ServerLevel level, ShopWorld.VillageEntry v) {
        List<BlockPos> lava = new ArrayList<>(), fire = new ArrayList<>();
        int r = ShopService.radius(v);
        for (int cx = (v.bell.getX() - r) >> 4; cx <= (v.bell.getX() + r) >> 4; cx++) {
            for (int cz = (v.bell.getZ() - r) >> 4; cz <= (v.bell.getZ() + r) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                    if (y0 + 15 < v.bell.getY() - OFF || y0 > v.bell.getY() + OFF) continue;
                    LevelChunkSection s = chunk.getSection(i);
                    if (s.hasOnlyAir() || !s.maybeHas(Firefighters::hot)) continue; // nearly all of them: it costs nothing
                    for (int n = 0; n < 4096; n++) {
                        BlockState b = s.getBlockState(n & 15, n >> 8, n >> 4 & 15);
                        if (!hot(b)) continue;
                        BlockPos p = new BlockPos((cx << 4) + (n & 15), y0 + (n >> 8), (cz << 4) + (n >> 4 & 15));
                        if (loose(level, v, p)) (b.getBlock() instanceof BaseFireBlock ? fire : lava).add(p);
                    }
                }
            }
        }
        lava.addAll(fire);
        return lava;
    }

    private static boolean hot(BlockState s) { return s.getBlock() instanceof BaseFireBlock || s.getFluidState().is(FluidTags.LAVA); }

    /** What the firefighters of this village are at, for the debug commands and the tests. */
    public static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        List<BlockPos> burning = BURNING.getOrDefault(v.bell, List.of());
        return "burning " + burning.size() + " " + burning.stream().limit(4).map(BlockPos::toShortString).toList() + "; " + brigade(level, v).stream()
                .map(g -> g.blockPosition().toShortString() + " -> " + (duty(g, v).target == null ? "-" : duty(g, v).target.toShortString())
                        + " from " + duty(g, v).places.size() + " places, path to " + g.getNavigation().getTargetPos()).toList();
    }

    /**
     * The still lava of the village's forge: it has it in a pool, under a chimney that is open to the sky. If it runs
     * out of there, it is no longer that.
     */
    static boolean isHearth(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        return level.getFluidState(p).isSource() && TownPlan.place(level, v.bell, "forge").filter(f -> f.box(0, 0, 0).inflatedBy(1).isInside(p)).isPresent();
    }

    /** Whether something burns there, as of the last look. */
    static boolean burnsIn(ShopWorld.VillageEntry v, java.util.function.Predicate<BlockPos> where) {
        return BURNING.getOrDefault(v.bell, List.of()).stream().anyMatch(where);
    }

    /** The door of the building this is in and, in the street before it, where a golem has room; or null in the open. */
    private static BlockPos[] doorTo(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        if (!isIndoors(level, v, p)) return null;
        BlockPos[] best = null;
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-DOOR_NEAR, -4, -DOOR_NEAR), p.offset(DOOR_NEAR, 3, DOOR_NEAR))) {
            if (best != null && q.distSqr(p) >= best[0].distSqr(p) || !level.isLoaded(q)) continue;
            BlockState s = level.getBlockState(q);
            if (!(s.getBlock() instanceof DoorBlock) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
            for (Direction d : new Direction[] {s.getValue(DoorBlock.FACING), s.getValue(DoorBlock.FACING).getOpposite()}) {
                // From where there is room for it to stand, though a balcony be over it.
                for (int far = 2; far <= 4; far++) {
                    BlockPos out = CustomerVisits.standable(level, q.relative(d, far));
                    if (out == null || v.town.isBuilding(out) || v.town.isHouse(out)) continue;
                    if (!level.noCollision(SIZE.makeBoundingBox(Vec3.atBottomCenterOf(out)))) continue;
                    best = new BlockPos[] {q.immutable(), out};
                    break;
                }
            }
        }
        return best;
    }

    /**
     * The places indoors from which this can be put out: on dry floor or, if it has run all over, with their feet in it;
     * and if there is none, those of the doorway.
     */
    private static List<BlockPos> placesFor(ServerLevel level, ShopWorld.VillageEntry v, Set<BlockPos> floor, BlockPos p) {
        List<BlockPos> inside = new ArrayList<>(), wading = new ArrayList<>(), sill = new ArrayList<>();
        for (BlockPos q : floor) {
            if (q.equals(p) || q.distSqr(p) > REACH * REACH + 9 || !reaches(level, Vec3.atBottomCenterOf(q).add(0, SIZE.eyeHeight(), 0), p)) continue;
            (!isIndoors(level, v, q) ? sill : hot(level.getBlockState(q)) ? wading : inside).add(q);
        }
        List<BlockPos> out = !inside.isEmpty() ? inside : !wading.isEmpty() ? wading : sill;
        out.sort(Comparator.comparingDouble(q -> Math.abs(q.distSqr(p) - 4))); // not on top of it
        return out;
    }

    /** Whether a bucket thrown from these eyes gets there. */
    private static boolean reaches(ServerLevel level, Vec3 eyes, BlockPos p) {
        if (eyes.distanceTo(Vec3.atCenterOf(p)) > REACH) return false;
        var hit = level.clip(new ClipContext(eyes, Vec3.atCenterOf(p), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(p);
    }

    /** Whether this is in the village: round the bell, or by one of its buildings; not in the ravine at the end of it. */
    private static boolean isInVillage(ShopWorld.VillageEntry v, BlockPos p) {
        if (Math.abs(p.getY() - v.bell.getY()) > OFF) return false;
        int dx = p.getX() - v.bell.getX(), dz = p.getZ() - v.bell.getZ();
        return dx * dx + dz * dz <= MIDDLE * MIDDLE || v.town.houses.stream().anyMatch(b -> p.getX() >= b.minX() - OFF && p.getX() <= b.maxX() + OFF
                && p.getZ() >= b.minZ() - OFF && p.getZ() <= b.maxZ() + OFF);
    }

    /** Whether this burns where it should not. Public for the tests. */
    public static boolean loose(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
        if (!isInVillage(v, p)) return false;
        BlockState s = level.getBlockState(p);
        boolean house = v.town.isBuilding(p) || v.town.isHouse(p);
        if (s.getBlock() instanceof BaseFireBlock) {
            // What burns for ever is somebody's hearth; what is under the ground is no business of the village.
            return !level.getBlockState(p.below()).is(BlockTags.INFINIBURN_OVERWORLD) && !level.getBlockState(p.below()).is(BlockTags.SOUL_FIRE_BASE_BLOCKS)
                    && (house || level.getBrightness(LightLayer.SKY, p) > 0);
        }
        FluidState lava = s.getFluidState();
        if (!lava.is(FluidTags.LAVA) || isHeld(v, p) || isHearth(level, v, p)) return false;
        // In a house, that which somebody keeps is still: what runs has been spilt.
        return house ? !lava.isSource() : level.canSeeSky(p.above());
    }

    /** On a plot that is somebody's (a stall of the market is not land to keep lava on). */
    private static boolean isHeld(ShopWorld.VillageEntry v, BlockPos p) {
        return v.townHall.plots().stream().anyMatch(x -> x.holder() != null && x.kind() == io.github.marcbalastegui.busybusiness.core.land.Plot.Kind.PLOT
                && p.getX() >= x.x1() && p.getX() <= x.x2() && p.getZ() >= x.z1() && p.getZ() <= x.z2());
    }

    /** The nearest spring of the lava that runs here, or this very block if it has none left. */
    private static BlockPos spring(ServerLevel level, ShopWorld.VillageEntry v, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>(Set.of(from));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(seen);
        while (!next.isEmpty() && seen.size() < MOST_LAVA) {
            BlockPos p = next.poll();
            if (level.getFluidState(p).isSource() && !isHeld(v, p) && !isHearth(level, v, p)) return p;
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (level.isLoaded(q) && level.getFluidState(q).is(FluidTags.LAVA) && seen.add(q)) next.add(q);
            }
        }
        return from;
    }

    // ---------------------------------------------------------------- at work

    /** A windkeeper of the desert puts out fires too, with sand. */
    static void enlist(Mob who, ShopWorld.VillageEntry v) { duty(who, v); }

    /** Those that see to the fires of this village: golems, or the windkeepers where it is of the desert. */
    private static List<? extends Mob> brigade(ServerLevel level, ShopWorld.VillageEntry v) { return Sandstorms.is(v) ? Windkeepers.of(level, v) : of(level, v); }

    private static Duty duty(Mob g, ShopWorld.VillageEntry v) {
        for (var w : g.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof Duty d) return d;
        // Beside the flames it does not mind to walk.
        for (PathType t : List.of(PathType.DAMAGE_FIRE, PathType.DANGER_FIRE)) g.setPathfindingMalus(t, 0);
        Duty d = new Duty(g, v.bell);
        g.goalSelector.addGoal(0, d);
        return d;
    }

    /** To the fire, bucket after bucket until there is none. */
    private static final class Duty extends Goal {
        private final Mob golem;
        private final BlockPos bell;
        private final Map<BlockPos, Long> beyond = new HashMap<>();
        BlockPos target;
        /** Where it can stand indoors to put it out, if what burns is in a house; none left, and it throws from the door. */
        private List<BlockPos> places = List.of();
        /** The door it throws through and where it stands for that, if there is no getting in. */
        private BlockPos[] door;
        /** Before the street door of that house, while it is not there yet. */
        private BlockPos way;
        private double nearest;
        private int stuck, wait, ticks;
        private boolean wasOutside;

        Duty(Mob golem, BlockPos bell) {
            this.golem = golem;
            this.bell = bell;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private Optional<ShopWorld.VillageEntry> village() {
            return Optional.ofNullable(ShopWorld.get((ServerLevel) golem.level()).villages.get(bell));
        }

        @Override
        public boolean canUse() {
            if (golem.isVehicle() || Contraband.isAsleep(golem)) return false;
            if (target == null) choose();
            return target != null;
        }

        private void choose() {
            ServerLevel level = (ServerLevel) golem.level();
            ShopWorld.VillageEntry v = village().orElse(null);
            List<BlockPos> burning = BURNING.getOrDefault(bell, List.of());
            BlockPos before = target;
            target = null;
            if (v == null || burning.isEmpty()) return;
            long now = level.getGameTime();
            beyond.values().removeIf(t -> now >= t);
            // The other one is at that already.
            List<BlockPos> others = brigade(level, v).stream().filter(g -> g != golem).map(g -> duty(g, v).target).filter(java.util.Objects::nonNull).toList();
            target = burning.stream().filter(p -> level.isLoaded(p) && !beyond.containsKey(p) && loose(level, v, p))
                    .min(Comparator.comparingDouble((BlockPos p) -> golem.distanceToSqr(Vec3.atCenterOf(p))
                            + (others.stream().anyMatch(o -> o.closerThan(p, 4)) ? 10000 : 0))).orElse(null);
            boolean same = target != null && target.equals(before);
            places = List.of();
            if (target != null && isIndoors(level, v, target)) indoors(level, v, burning);
            if (same && target.equals(before)) return;
            // Out in the open it goes round the lava, that may be deep; indoors it is only on the floor.
            golem.setPathfindingMalus(PathType.LAVA, places.isEmpty() ? -1 : 2);
            door = target == null || !places.isEmpty() ? null : doorTo(level, v, target);
            nearest = Double.MAX_VALUE;
            stuck = 0;
        }

        /** In a house the first is the nearest that can be got at. */
        private void indoors(ServerLevel level, ShopWorld.VillageEntry v, List<BlockPos> burning) {
            BlockPos from = isIndoors(level, v, golem.blockPosition()) ? golem.blockPosition() : null;
            List<BlockPos> near = burning.stream().filter(p -> p.closerThan(target, DOOR_NEAR) && level.isLoaded(p) && loose(level, v, p) && isIndoors(level, v, p))
                    .sorted(Comparator.comparingDouble(p -> p.distSqr(golem.blockPosition()))).toList();
            // The way in is that of the floor beside it, for the lava may stand where nobody would.
            BlockPos street = from != null ? null : near.stream().limit(MOST_LOOKED_AT).map(p -> Doorways.street(level, p)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            if (from == null && street == null) return;
            Set<BlockPos> floor = Doorways.floor(level, from != null ? from : street, target, 2 * DOOR_NEAR);
            for (BlockPos p : near.subList(0, Math.min(MOST_LOOKED_AT, near.size()))) {
                List<BlockPos> some = placesFor(level, v, floor, p);
                if (some.isEmpty() || !places.isEmpty() && !isIndoors(level, v, some.get(0))) continue;
                places = some.stream().limit(12).toList();
                target = p;
                way = street;
                if (isIndoors(level, v, some.get(0))) return;
            }
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() { Custody.farSighted(golem); }

        @Override
        public void tick() {
            if (target == null) return; // all out: whether it goes on is only asked every other tick
            ServerLevel level = (ServerLevel) golem.level();
            ShopWorld.VillageEntry v = village().orElse(null);
            if (v == null || !loose(level, v, target)) {
                if (v == null) target = null;
                else choose();
                return;
            }
            Vec3 at = Vec3.atCenterOf(target);
            golem.getLookControl().setLookAt(at.x, at.y, at.z, 30, 30);
            if (wait > 0) wait--;
            // To the street door first, for who is not in.
            if (way != null && (places.isEmpty() || way.distManhattan(golem.blockPosition()) <= 1 || isIndoors(level, v, golem.blockPosition()))) way = null;
            double left = golem.position().distanceTo(way != null ? Vec3.atBottomCenterOf(way) : door == null ? at : Vec3.atBottomCenterOf(door[1]));
            boolean outside = way != null;
            if (outside != wasOutside) { // through the door: from here on it is another walk
                wasOutside = outside;
                nearest = Double.MAX_VALUE;
            }
            if (left < nearest - 0.5) {
                nearest = left;
                stuck = 0;
            } else stuck++;
            boolean here = !places.isEmpty() ? !outside && reaches(level, golem.getEyePosition(), target)
                    && (isIndoors(level, v, golem.blockPosition()) || places.contains(golem.blockPosition()) || stuck > (isCrowded(level) ? CROWDED : ON_THE_SILL)) : left <= (door == null ? REACH : 1.6);
            // Round the houses it may walk a good while without getting nearer.
            if (!here && stuck > (golem.getNavigation().isDone() ? STUCK : 4 * STUCK)) {
                if (!places.isEmpty()) { // no way in, or not to there: from the door, then
                    places = List.of();
                    golem.setPathfindingMalus(PathType.LAVA, -1);
                    way = null;
                    door = doorTo(level, v, target);
                    nearest = Double.MAX_VALUE;
                    stuck = 0;
                    return;
                }
                if (at.subtract(golem.position()).horizontalDistance() > FAR_REACH) {
                    beyond.put(target, level.getGameTime() + AGAIN);
                    choose();
                    return;
                }
                here = true;
            }
            if (!here) {
                // On the way, something nearer may have caught fire.
                if (ticks % LOOKS_EVERY == LOOKS_EVERY - 1) {
                    ticks = 0;
                    choose();
                    return;
                }
                if (letsIn(level, v)) {
                    golem.getNavigation().stop();
                    stuck = 0;
                    ticks++;
                    return;
                }
                if (ticks++ % 20 == 0 || golem.getNavigation().isDone() && ticks % 10 == 0) {
                    var nav = golem.getNavigation();
                    nav.setMaxVisitedNodesMultiplier(2);
                    if (nav instanceof GroundPathNavigation n) n.setCanOpenDoors(true);
                    nav.moveTo(way != null ? nav.createPath(way, 0) : !places.isEmpty() ? nav.createPath(new HashSet<>(places), 0)
                            : nav.createPath(door == null ? target : door[1], door == null ? 2 : 1), 1.1);
                }
                return;
            }
            golem.getNavigation().stop();
            if (door != null) Lives.openDoor(level, golem, door[0]);
            if (wait > 0) return;
            wait = BUCKET_EVERY;
            if (isIndoors(level, v, golem.blockPosition())) INDOORS.merge(bell, 1, Integer::sum);
            throwAt(level, v, target);
        }

        private boolean isCrowded(ServerLevel level) {
            return !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, golem.getBoundingBox().inflate(0.4), x -> x != golem && x.isAlive()).isEmpty();
        }

        /** One at a time through a door: two at once got wedged in it, and put the fire out from there. The nearest goes in first. */
        private boolean letsIn(ServerLevel level, ShopWorld.VillageEntry v) {
            if (places.isEmpty() || isIndoors(level, v, golem.blockPosition())) return false;
            BlockPos street = Doorways.street(level, places.get(0));
            if (street == null) return false;
            Vec3 at = Vec3.atBottomCenterOf(street);
            double mine = golem.position().distanceTo(at);
            if (mine > TURNS) return false;
            for (Mob o : brigade(level, v)) {
                if (o == golem || !o.isAlive() || isIndoors(level, v, o.blockPosition()) || duty(o, v).places.isEmpty()) continue;
                double theirs = o.position().distanceTo(at);
                if (theirs < TURNS && (theirs < mine - 0.01 || theirs <= mine + 0.01 && o.getId() < golem.getId())) return true;
            }
            return false;
        }

        private void throwAt(ServerLevel level, ShopWorld.VillageEntry v, BlockPos p) {
            boolean sand = golem instanceof Villager;
            if (golem instanceof Villager mc) Gestures.play(level, mc, Gesture.GIVE, 12, net.minecraft.world.item.Items.SAND);
            else level.broadcastEntityEvent(golem, (byte) 4); // both arms up
            boolean lava = level.getFluidState(p).is(FluidTags.LAVA);
            BlockPos hit = lava ? spring(level, v, p) : p;
            if (lava) {
                level.setBlock(hit, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            } else {
                // A bucket wets what is round it too: flame by flame, the fire would go faster than the golem.
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                    if (level.getBlockState(q).getBlock() instanceof BaseFireBlock && loose(level, v, q)) level.removeBlock(q, false);
                }
            }
            Vec3 from = golem.position().add(0, 1.4, 0), to = Vec3.atCenterOf(hit);
            for (int i = 1; i <= 8; i++) {
                double t = i / 8.0;
                Vec3 drop = from.lerp(to, t).add(0, Math.sin(t * Math.PI) * 0.8, 0);
                level.sendParticles(sand ? SAND : ParticleTypes.FALLING_WATER, drop.x, drop.y, drop.z, 4, 0.15, 0.1, 0.15, 0);
            }
            level.sendParticles(sand ? SAND : ParticleTypes.SPLASH, to.x, to.y, to.z, 20, 0.5, 0.2, 0.5, 0.1);
            level.sendParticles(ParticleTypes.CLOUD, to.x, to.y + 0.3, to.z, 8, 0.4, 0.2, 0.4, 0.02);
            level.playSound(null, golem.blockPosition(), sand ? SoundEvents.SAND_BREAK : SoundEvents.BUCKET_EMPTY, SoundSource.NEUTRAL, 1f, 0.9f);
            level.playSound(null, hit, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6f, 1f);
            nearest = Double.MAX_VALUE; // the next one is another walk
        }

        @Override
        public void stop() {
            target = null;
            golem.setPathfindingMalus(PathType.LAVA, -1);
            golem.getNavigation().stop();
            Custody.shortSighted(golem);
        }
    }

    // ---------------------------------------------------------------- what they are not

    /** Neither the fire nor the lava hurts them. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!event.getSource().is(DamageTypeTags.IS_FIRE) || !is(event.getEntity())) return;
        event.setCanceled(true);
        event.getEntity().clearFire();
    }

    /** They keep off the monsters, but go for nobody else. */
    public static void onTarget(LivingChangeTargetEvent event) {
        if (is(event.getEntity()) && event.getNewAboutToBeSetTarget() != null && !(event.getNewAboutToBeSetTarget() instanceof Enemy)) event.setCanceled(true);
    }

    /** Another comes the next day. */
    public static void onDeath(LivingDeathEvent event) {
        if (!is(event.getEntity()) || !(event.getEntity().level() instanceof ServerLevel level)) return;
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(event.getEntity().getPersistentData().getLong(FIREFIGHTER)));
        if (v == null) return;
        v.firefighterBack = ShopService.today(v) + 1;
        world.setDirty();
    }
}
