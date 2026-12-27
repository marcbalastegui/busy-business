package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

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
 * The golems' refuge (Marc, 27 Dec: they stood in the worst flood as if nothing were the matter): a hall with its floor over
 * the water, open at the front, for no golem opens a door. From the hour the village shuts because of a flood, its golems and
 * the commander wait in there. The firefighters first get out whoever the water has caught: the neighbours to their homes and
 * the animals to the refuge, in their arms; when there is nobody left they come in too. The figures are a proposal.
 */
public final class Refuge {
    private Refuge() {}

    static final String ID = "busybusiness:refuge";
    /** Blocks across, over the ground and from the street to the back; and where along the front the steps are. */
    static final int W = 13, H = 9, D = 12, DOOR = 6;
    /** How high the floor is over the street: as much as the worst water. */
    private static final int FLOOR = 2;
    /** The corners of the places, two by two blocks each, the ones at the back first. */
    private static final int[] ROWS = {7, 5, 3}, COLUMNS = {5, 7, 3, 9, 1};
    /** How many animals there is room for besides. */
    private static final int ANIMALS = 8;
    /** How far from the bell somebody in the water is looked for. */
    private static final int LOOKS = 64;
    /** How much lower than the streets a golem still goes for them. */
    private static final int TOO_LOW = 2;
    /** Blocks a tick it gets on in the water, and how far ahead of who is carried along it goes to meet them. */
    private static final double PACE = 0.1, AHEAD = 18;
    /** Ticks after somebody until giving up, until they are tried again, and with them in its arms until they are just there. */
    private static final int CHASE = 400, AGAIN = 300, TOO_LONG = 900;
    /** Whoever cannot get in while nobody is this near is there after so long. */
    private static final int LOST = 20 * 45, UNSEEN = 24;
    /** How far a golem's way is thought out. */
    private static final int THOROUGH = 12;
    /** In there they mind no monster further than this. */
    private static final double MINDS = 8;

    /** The villages that are shut now because of a flood. */
    private static final Set<BlockPos> SHUT = new HashSet<>();
    /** The animals brought in, that stay till the water is gone. */
    private static final Map<BlockPos, Set<UUID>> SAVED = new HashMap<>();
    /** Those that make themselves as narrow as a firefighter: they are too wide for the lanes, and would not get out of the square. */
    private static final Set<UUID> SLIM = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** How many have been got out of the water in each village. For the tests. */
    private static final Map<BlockPos, Integer> RESCUED = new HashMap<>();

    // ---------------------------------------------------------------- the building

    static BoundingBox box(Town.Place p) { return p.box(W, H, D); }

    /** Puts it up, on ground no lower than the streets if there is any. */
    static Optional<Town.Place> build(ServerLevel level, ShopWorld.VillageEntry v) {
        String id = TownDesign.idFor(ID, v.life.culture());
        TownDesign d = TownDesign.of(id);
        if (d == null || v.town.refuge != null) return Optional.ofNullable(v.town.refuge);
        var taken = ProducerBuildings.taken(level, v);
        var found = BuildingSite.byTheStreet(level, v.bell, W, D, H, DOOR, Downpours.street(level, v), taken);
        if (found.isEmpty()) found = BuildingSite.byTheStreet(level, v.bell, W, D, H, DOOR, taken);
        if (found.isEmpty()) return Optional.empty();
        BuildingSite.Site site = found.get();
        BuildingSite.prepare(level, site, H);
        Town.Place p = placeOn(site, id);
        d.furnish(level, p, v.life.culture());
        BuildingSite.freeTrapped(level, box(p));
        v.town.refuge = p;
        Premises.path(level, p, DOOR);
        Town.write(level, p.spot("sign", 0, 0, 0), Component.empty(), Component.translatable("busybusiness.refuge.name"));
        ShopWorld.get(level).setDirty();
        return Optional.of(p);
    }

    private static Town.Place placeOn(BuildingSite.Site s, String id) {
        return new Town.Place(StructureTemplate.getZeroPositionWithTransform(s.corner(), Mirror.NONE, s.rotation(), W, D), s.rotation(), id);
    }

    /** At the top of the steps, or null. For the game tests. */
    public static BlockPos door(ShopWorld.VillageEntry v) { return v.town.refuge == null ? null : v.town.refuge.spot("door", 0, 0, 0); }

    /** Whether this is on the floor of the refuge, under its roof. */
    public static boolean isInside(ShopWorld.VillageEntry v, Vec3 at) {
        Town.Place p = v.town.refuge;
        return p != null && BoundingBox.fromCorners(p.at(1, FLOOR, 2), p.at(W - 2, FLOOR + 3, D - 3)).isInside(BlockPos.containing(at));
    }

    /** The middle of the two by two blocks from this corner: a golem is wider than one. */
    private static Vec3 middle(Town.Place p, int a, int b) {
        return Vec3.atBottomCenterOf(p.at(a, FLOOR, b)).add(Vec3.atBottomCenterOf(p.at(a + 1, FLOOR, b + 1))).scale(0.5);
    }

    // ---------------------------------------------------------------- in a storm

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            boolean shut = !v.life.occupied() && Downpours.keepsHome(level, v);
            if (shut) SHUT.add(v.bell);
            else if (SHUT.remove(v.bell)) over(level, v);
            if (!SLIM.isEmpty()) for (IronGolem g : golems(level, v)) if (SLIM.contains(g.getUUID()) && !isHomeward(g)) grow(level, g);
            for (IronGolem g : Firefighters.of(level, v)) {
                // Saved with somebody in its arms, and loaded again: it knows nothing of them.
                if (g.isVehicle() && find(g).filter(s -> s.who != null).isEmpty()) g.ejectPassengers();
                if (shut) of(g, v);
            }
            if (!shut || v.town.refuge == null) continue;
            for (IronGolem g : level.getEntitiesOfClass(IronGolem.class, new AABB(v.bell).inflate(ShopService.radius(v)),
                    x -> x.isAlive() && !x.isNoAi() && !x.isLeashed() && !Firefighters.is(x))) of(g, v);
        }
    }

    public static boolean isSlim(IronGolem g) { return SLIM.contains(g.getUUID()); }

    /** As big as ever, once there is room for it. */
    private static void grow(ServerLevel level, IronGolem g) {
        if (!level.noCollision(g, g.getType().getDimensions().makeBoundingBox(g.position()).deflate(0.01))) return;
        SLIM.remove(g.getUUID());
        g.refreshDimensions();
    }

    /** The animals go where they like again. */
    private static void over(ServerLevel level, ShopWorld.VillageEntry v) {
        Set<UUID> saved = SAVED.remove(v.bell);
        if (saved == null) return;
        for (UUID id : saved) if (level.getEntity(id) instanceof Mob m) m.clearRestriction();
    }

    private static Optional<Shelter> find(IronGolem g) {
        for (var w : g.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof Shelter s) return Optional.of(s);
        return Optional.empty();
    }

    private static Shelter of(IronGolem g, ShopWorld.VillageEntry v) {
        return find(g).orElseGet(() -> {
            Shelter s = new Shelter(g, v.bell);
            g.goalSelector.addGoal(1, s); // after a fire, and after an arrest
            return s;
        });
    }

    /** Whether it is on its way in, or after somebody: the water does not take it along. */
    static boolean isHomeward(IronGolem g) { return find(g).filter(s -> s.running).isPresent(); }

    /** Whether this firefighter is after somebody or has them in its arms: then it opens the doors on its way. */
    static boolean isRescuing(IronGolem g) { return find(g).filter(s -> s.running && s.who != null).isPresent(); }

    static boolean isShut(ShopWorld.VillageEntry v) { return SHUT.contains(v.bell); }

    public static int rescued(BlockPos bell) { return RESCUED.getOrDefault(bell, 0); }

    /** In there they do not go out after a monster that is not at the steps. */
    public static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity who = event.getNewAboutToBeSetTarget();
        if (who == null || who instanceof Player || !(event.getEntity() instanceof IronGolem g) || !(g.level() instanceof ServerLevel level)) return;
        find(g).filter(s -> SHUT.contains(s.bell)).map(s -> ShopWorld.get(level).villages.get(s.bell))
                .filter(v -> v != null && isInside(v, g.position()) && g.distanceTo(who) > MINDS).ifPresent(v -> event.setCanceled(true));
    }

    /** Whether somebody carries them now. */
    static boolean isCarried(Mob m) { return m.getVehicle() instanceof IronGolem; }

    /** Those the flood has caught: in water one swims in, which is the storm's and no river. The neighbours first. */
    private static Optional<Mob> caught(ServerLevel level, ShopWorld.VillageEntry v, IronGolem golem, Map<UUID, Long> refused) {
        Set<UUID> taken = new HashSet<>();
        for (IronGolem g : Firefighters.of(level, v)) if (g != golem) find(g).filter(s -> s.who != null).ifPresent(s -> taken.add(s.who.getUUID()));
        boolean room = v.town.refuge != null && SAVED.getOrDefault(v.bell, Set.of()).size() < ANIMALS;
        return level.getEntitiesOfClass(Mob.class, new AABB(v.bell).inflate(LOOKS, 16, LOOKS), m -> m.isAlive() && m.isInWater() && !m.isPassenger() && !m.isVehicle()
                        && !m.isLeashed() && !m.isNoAi() && !taken.contains(m.getUUID()) && !refused.containsKey(m.getUUID()) && isFlood(level, m.blockPosition())
                        && !isGone(level, v, m) && (m instanceof Villager mc ? isOut(level, mc) && homeOf(level, mc) != null : room && m instanceof Animal && !m.canBreatheUnderwater() && m.getBbWidth() < 1))
                .stream().min(Comparator.comparingDouble(m -> golem.distanceToSqr(m) + (m instanceof Villager ? 0 : 100000)));
    }

    /** Carried out of the village, or over ground so low that a golem would not get up from it again: it walks on the bottom. */
    private static boolean isGone(ServerLevel level, ShopWorld.VillageEntry v, Mob m) {
        BlockPos bed = m.blockPosition();
        for (int i = 0; i < 9 && level.getBlockState(bed.below()).getCollisionShape(level, bed.below()).isEmpty(); i++) bed = bed.below();
        return !m.blockPosition().atY(0).closerThan(v.bell.atY(0), LOOKS) || bed.getY() < Downpours.street(level, v) - TOO_LOW;
    }

    /** Under a roof they are safe, though their feet be wet. */
    private static boolean isOut(ServerLevel level, Mob m) { return level.canSeeSky(m.blockPosition().above()); }

    private static boolean isFlood(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).is(ModContent.FLOOD.get()) || level.getBlockState(p.below()).is(ModContent.FLOOD.get());
    }

    /** Where this neighbour was running to, under a roof; or null. */
    private static BlockPos homeOf(ServerLevel level, Villager mc) {
        BlockPos home = Downpours.homeOf(mc.getUUID());
        return home == null ? null : Downpours.indoors(level, home);
    }

    /** What a golem does in a flood. */
    private static final class Shelter extends Goal {
        private final IronGolem golem;
        private final BlockPos bell;
        private final Map<UUID, Long> refused = new HashMap<>();
        private boolean running;
        /** Whom it is after or carries, where to, and since when. */
        private Mob who;
        private BlockPos to;
        private long since;
        /** Where they were at the last look, and how fast the water takes them. */
        private Vec3 seenAt, drift = Vec3.ZERO;
        private long seen;
        /** Which place in there is its own, and since when it is on its way. */
        private int place = -1;
        private long away;
        private int ticks;

        Shelter(IronGolem golem, BlockPos bell) {
            this.golem = golem;
            this.bell = bell;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private ServerLevel level() { return (ServerLevel) golem.level(); }

        private ShopWorld.VillageEntry village() { return ShopWorld.get(level()).villages.get(bell); }

        private boolean isHolding() { return who != null && who.getVehicle() == golem; }

        @Override
        public boolean canUse() {
            ShopWorld.VillageEntry v = village();
            return v != null && SHUT.contains(bell) && (v.town.refuge != null || Firefighters.is(golem))
                    && golem.getTarget() == null && !Contraband.isAsleep(golem) && !(golem.getFirstPassenger() instanceof Player);
        }

        /** Nobody is dropped half way because the rain is over, or a zombie comes. */
        @Override
        public boolean canContinueToUse() { return isHolding() && village() != null || canUse(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            running = true;
            away = level().getGameTime();
            ticks = 0;
            if (!Firefighters.is(golem) && SLIM.add(golem.getUUID())) golem.refreshDimensions();
            golem.setPathfindingMalus(PathType.WATER, 0);
            golem.setPathfindingMalus(PathType.WATER_BORDER, 0);
            Custody.farSighted(golem);
            golem.getNavigation().setMaxVisitedNodesMultiplier(THOROUGH);
        }

        @Override
        public void stop() {
            running = false;
            if (isHolding()) who.stopRiding();
            who = null;
            place = -1;
            golem.setPathfindingMalus(PathType.WATER, PathType.WATER.getMalus());
            golem.setPathfindingMalus(PathType.WATER_BORDER, PathType.WATER_BORDER.getMalus());
            golem.getNavigation().stop();
            Custody.shortSighted(golem);
        }

        @Override
        public void tick() {
            ServerLevel level = level();
            ShopWorld.VillageEntry v = village();
            if (v == null) return;
            ticks++;
            Downpours.swim(golem);
            if (who == null && Firefighters.is(golem) && ticks % 20 == 1) {
                long now = level.getGameTime();
                refused.values().removeIf(t -> now >= t);
                caught(level, v, golem, refused).ifPresent(m -> {
                    who = m;
                    seenAt = null;
                    since = now;
                    golem.getNavigation().stop();
                });
            }
            if (who == null) wait(level, v);
            else if (isHolding()) bring(level, v);
            else fetch(level, v);
        }

        private void walk(BlockPos at, int near, double speed) {
            var nav = golem.getNavigation();
            if (nav instanceof GroundPathNavigation n && Firefighters.is(golem)) n.setCanOpenDoors(true);
            nav.moveTo(nav.createPath(at, near), speed);
        }

        private void fetch(ServerLevel level, ShopWorld.VillageEntry v) {
            long now = level.getGameTime();
            // Out by themselves, or taken by another: all the better.
            if (!who.isAlive() || who.isPassenger() || !who.isInWater() && !isFlood(level, who.blockPosition()) || who instanceof Villager && !isOut(level, who) || who.level() != level) {
                who = null;
                away = now;
                return;
            }
            golem.getLookControl().setLookAt(who, 30, 30);
            Vec3 way = who.position().subtract(golem.position());
            if (way.horizontalDistance() < 2.4 && Math.abs(way.y) < 3) {
                to = who instanceof Villager mc ? homeOf(level, mc) : floor(level, v);
                if (to == null || !who.startRiding(golem, true)) {
                    refuse(now);
                    return;
                }
                since = now;
                ticks = 0;
                golem.getNavigation().stop();
                level.playSound(null, golem.blockPosition(), SoundEvents.PLAYER_SPLASH, SoundSource.NEUTRAL, 0.7f, 1f);
                return;
            }
            if (now - since > CHASE || isGone(level, v, who)) {
                refuse(now);
                return;
            }
            // It walks on the ground, and they float.
            if (seenAt == null || now - seen >= 10) {
                drift = seenAt == null || now - seen > 40 ? Vec3.ZERO : who.position().subtract(seenAt).multiply(1, 0, 1).scale(1.0 / (now - seen));
                seenAt = who.position();
                seen = now;
            }
            Vec3 lead = drift.scale(Math.min(way.horizontalDistance() / PACE, 200));
            if (lead.length() > AHEAD) lead = lead.normalize().scale(AHEAD);
            BlockPos under = BlockPos.containing(who.position().add(lead));
            for (int i = 0; i < 4 && level.getBlockState(under.below()).getCollisionShape(level, under.below()).isEmpty(); i++) under = under.below();
            if (ticks % 10 == 0 || golem.getNavigation().isDone() && ticks % 4 == 0) walk(under, 1, 1.3);
        }

        private void refuse(long now) {
            refused.put(who.getUUID(), now + AGAIN);
            who = null;
            away = now;
        }

        private void bring(ServerLevel level, ShopWorld.VillageEntry v) {
            long now = level.getGameTime();
            who.setAirSupply(who.getMaxAirSupply());
            who.setYRot(golem.yBodyRot);
            who.setYHeadRot(golem.yBodyRot);
            who.setYBodyRot(golem.yBodyRot);
            who.getNavigation().stop();
            double left = golem.position().distanceTo(Vec3.atBottomCenterOf(to));
            boolean there = left < 1.6 || left < 4 && golem.getNavigation().isDone() && !level.canSeeSky(golem.blockPosition().above()) && !golem.isInWater();
            if (!there && now - since < TOO_LONG) {
                if (ticks % 20 == 1 || golem.getNavigation().isDone() && ticks % 5 == 0) walk(to, 1, 1.15);
                return;
            }
            Mob m = who;
            who = null;
            away = now;
            m.stopRiding();
            refused.put(m.getUUID(), now + AGAIN);
            m.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
            RESCUED.merge(bell, 1, Integer::sum);
            if (!(m instanceof Villager)) {
                SAVED.computeIfAbsent(bell, k -> new HashSet<>()).add(m.getUUID());
                m.restrictTo(BlockPos.containing(middle(v.town.refuge, 5, 6)), 4);
            }
        }

        /** Somewhere on the floor of the refuge for an animal, or null. */
        private BlockPos floor(ServerLevel level, ShopWorld.VillageEntry v) {
            Town.Place p = v.town.refuge;
            return p == null ? null : p.at(2 + level.random.nextInt(9), FLOOR, 4 + level.random.nextInt(4));
        }

        private void wait(ServerLevel level, ShopWorld.VillageEntry v) {
            Town.Place p = v.town.refuge;
            if (p == null) return; // a village with no ground for one: it stands where it is till somebody calls
            if (place < 0) place = free(level, v);
            Vec3 at = middle(p, COLUMNS[place % COLUMNS.length], ROWS[place / COLUMNS.length % ROWS.length]);
            boolean in = isInside(v, golem.position());
            double left = golem.position().subtract(at).horizontalDistance();
            if (in && (left < 0.8 || golem.getNavigation().isDone() && level.getGameTime() - away > 200)) {
                golem.getNavigation().stop();
                if (left < 0.8 && isSlim(golem)) grow(level, golem);
                Vec3 out = Vec3.atCenterOf(p.at(DOOR, FLOOR + 1, -4));
                golem.getLookControl().setLookAt(out.x, out.y, out.z, 10, 10);
                return;
            }
            if (in && left >= 0.8 && golem.getNavigation().isDone()) golem.getMoveControl().setWantedPosition(at.x, at.y, at.z, 0.8);
            if (!in && level.getGameTime() - away > LOST && level.getNearestPlayer(golem, UNSEEN) == null) {
                golem.teleportTo(at.x, at.y, at.z);
                return;
            }
            // The corner with the lowest coordinates is where a path for something this wide ends.
            boolean wide = golem.getBbWidth() > 1;
            if (ticks % 100 == 1 || golem.getNavigation().isDone() && ticks % 20 == 0) walk(BlockPos.containing(at.x - (wide ? 0.5 : 0), at.y, at.z - (wide ? 0.5 : 0)), 0, in ? 1 : 1.4);
        }

        /** The first place that is no other golem's; with more golems than places, they share. */
        private int free(ServerLevel level, ShopWorld.VillageEntry v) {
            Set<Integer> had = new HashSet<>();
            for (IronGolem g : golems(level, v)) if (g != golem) find(g).ifPresent(s -> had.add(s.place));
            int all = ROWS.length * COLUMNS.length;
            for (int i = 0; i < all; i++) if (!had.contains(i)) return i;
            return level.random.nextInt(all);
        }
    }

    private static List<IronGolem> golems(ServerLevel level, ShopWorld.VillageEntry v) {
        return new ArrayList<>(level.getEntitiesOfClass(IronGolem.class, new AABB(v.bell).inflate(ShopService.radius(v) + 32), IronGolem::isAlive));
    }

    /** What the golems of this village are at, for the tests. */
    public static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        return "shut " + SHUT.contains(v.bell) + ", rescued " + rescued(v.bell) + ", " + golems(level, v).stream().map(g -> (Firefighters.is(g) ? "firefighter " : "golem ")
                + g.blockPosition().subtract(v.bell).toShortString() + (isInside(v, g.position()) ? " in" : " out") + (g.getNavigation().getPath() == null ? "" : g.getNavigation().getPath().canReach() ? " on its way" : " no way")
                + find(g).map(s -> (s.running ? " sheltering" : " idle") + (s.who == null ? "" : (s.isHolding() ? " carries " : " after ") + s.who.getType().toShortString())).orElse("")).toList();
    }
}
