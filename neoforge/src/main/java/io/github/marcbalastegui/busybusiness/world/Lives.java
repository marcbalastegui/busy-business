package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What the core decides about people, done to the villagers of the world (DESIGN.md 6, decided by Marc on 16 Dec):
 * children are born when the core says so and grow up with its days; the dead die in their beds at dawn, with smoke
 * and the bell; those who leave walk out of the village and those who come walk in. Where the village is not loaded,
 * it happens unseen: whoever left is not there when it loads again. Minecraft's own breeding is off in a living village.
 */
public final class Lives {
    private Lives() {}

    /** What is still to be done to a villager, and on which day the core decided it. */
    public record Move(Kind kind, int day) {
        /** FALL: they sleep rough now, and another takes their place in the world ({@link Vagabonds}). */
        public enum Kind { BORN, ARRIVE, LEAVE, DIE, FARM, FALL }
    }

    /** Marks the babies this class put in the world: Minecraft's own are not let in. */
    static final String CHILD_TAG = "busybusiness_child";
    /** How near to the bell a player must be for the village's day to count as lived with them there. */
    static final int NEAR = 64;
    /** How far from the bell whoever leaves walks before they are gone, and where whoever comes appears. */
    private static int outskirtsOf(int radius) { return radius - 16; }
    private static int gonePast(ShopWorld.VillageEntry v) { return ShopService.radius(v) + 8; }
    /** Seconds somebody walks out (or in) before they are simply taken there. */
    private static final int WALK_SECONDS = 150;
    /** A player this near sees the column; this near the bell they go to, they have got there; steps ahead aimed at. */
    private static final int WATCHED = 64, ARRIVED = 24, STEP = 20;
    /** Days a departure is waited for if the villager never turns up again. */
    private static final int FORGET_AFTER_DAYS = 28;
    private static final int DAY_TICKS = 24000;

    /** Somebody walking in or out of a village: where to, and how many seconds are left. Not saved. */
    private static final class Walk {
        final ServerLevel level;
        final BlockPos bell;
        final BlockPos to;
        final boolean out;
        int seconds = WALK_SECONDS;
        /** In the column of a village that empties: who walks in front of them. */
        Column column;
        /** The bell of the village they go to, if the region knows it. */
        BlockPos far;
        /** For {@link #steer}: where they were a second ago, seconds without getting on, and which way round they try. */
        Vec3 last;
        /** The nearest they have got to where they go, to tell walking round in circles from getting on. */
        double best = Double.MAX_VALUE;
        int stuck;
        /** How many seconds without getting on before they are taken past what is in the way. */
        int patience = 18;
        int detour;
        long nextPath;

        Walk(ServerLevel level, BlockPos bell, BlockPos to, boolean out) {
            this.level = level;
            this.bell = bell;
            this.to = to;
            this.out = out;
        }
    }

    private static final Map<UUID, Walk> WALKS = new HashMap<>();

    /**
     * The whole village leaving together (DESIGN.md 6, "Entre aldeas"; Marc: "todos en fila, con mochilas y bolsas"):
     * one way out for all, each walking behind the one before, with a pack on their backs. Not saved: a column broken by a restart leaves as usual.
     */
    private static final class Column {
        final BlockPos to;
        final List<UUID> order = new java.util.ArrayList<>();
        BlockPos far;
        /** Ticks the first one has waited for the rest to line up. */
        int waited;

        /** The village they leave, and the players they have greeted on the way. */
        String from = "";
        final java.util.Set<UUID> greeted = new java.util.HashSet<>();

        Column(BlockPos to) { this.to = to; }
    }

    private static final Map<BlockPos, Column> COLUMNS = new HashMap<>();
    /** How long the first one waits for the column to form, at least and at most (ticks). */
    private static final int LINE_UP = 20, FORM = 400;
    /** Those who walked out of the world since the last look at the pending moves. */
    private static final java.util.Set<UUID> WALKED_OUT = new java.util.HashSet<>();
    /** While this class adds a baby, it is let in. */
    private static boolean spawning;

    // ---------------------------------------------------------------- what the core decided

    /** Whether a player was around the village (for the day lived now): far from them, nobody dies or grows old. */
    static boolean playerNear(ServerLevel level, BlockPos bell) {
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.blockPosition().closerThan(bell, NEAR)) return true;
        }
        return false;
    }

    /** Notes what the evening decided, to be done to the villagers as soon as they are in the world. */
    public static void record(ShopWorld.VillageEntry v, List<LifeEvent> events, int day) {
        for (LifeEvent e : events) {
            if (e.kind() == LifeEvent.Kind.EXODUS) v.columnDay = day;
            if (e.who() == null) continue;
            Move.Kind kind = switch (e.kind()) {
                case BORN -> Move.Kind.BORN;
                case CAME_TO_LIVE -> Move.Kind.ARRIVE;
                case LEFT -> Move.Kind.LEAVE;
                case DIED, DIED_OF_OLD_AGE -> Move.Kind.DIE;
                case TOOK_TO_THE_FIELDS -> Move.Kind.FARM;
                case HOMELESS -> Move.Kind.FALL;
                default -> null;
            };
            if (kind == null) continue;
            Move before = v.moves.get(e.who());
            boolean gone = kind == Move.Kind.LEAVE || kind == Move.Kind.DIE || kind == Move.Kind.FALL;
            // Who never got into the world goes without a trace.
            if (gone && before != null && (before.kind() == Move.Kind.BORN || before.kind() == Move.Kind.ARRIVE)) {
                v.moves.remove(e.who());
                continue;
            }
            v.moves.put(e.who(), new Move(kind, day));
        }
    }

    /** Whether the core no longer counts this villager, who is still to leave the world: nobody counts them again. */
    static boolean isGoing(ShopWorld.VillageEntry v, UUID villager) {
        Move m = v.moves.get(villager);
        return m != null && (m.kind() == Move.Kind.LEAVE || m.kind() == Move.Kind.DIE || m.kind() == Move.Kind.FALL);
    }

    /** Whether the core counts on this villager, who is still to come into the world: not missed meanwhile. */
    static boolean isComing(ShopWorld.VillageEntry v, UUID villager) {
        Move m = v.moves.get(villager);
        return m != null && (m.kind() == Move.Kind.BORN || m.kind() == Move.Kind.ARRIVE);
    }

    /** Those the offices need (clerk, banker, mayor, producers' workers...): the core keeps them (see setSteady). */
    static void noteSteady(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Person p : v.life.people()) {
            if (level.getEntity(p.id()) instanceof Villager mc && !"minecraft".equals(BuiltInRegistries.VILLAGER_PROFESSION
                    .getKey(mc.getVillagerData().getProfession()).getNamespace())) v.steady.add(p.id());
        }
        v.steady.removeIf(id -> v.life.person(id).isEmpty());
    }

    // ---------------------------------------------------------------- doing it

    /** Each second: what is pending is done where the villagers are loaded, and walkers keep walking. */
    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.moves.isEmpty() || !level.isLoaded(v.bell)) continue;
            boolean inView = Neighbours.inView(level, v.bell, ShopService.radius(v));
            int today = ShopService.today(v);
            for (Map.Entry<UUID, Move> e : List.copyOf(v.moves.entrySet())) {
                if (apply(level, v, e.getKey(), e.getValue(), inView)
                        || (isGoing(v, e.getKey()) && today - e.getValue().day() > FORGET_AFTER_DAYS)) {
                    v.moves.remove(e.getKey());
                    world.setDirty();
                }
            }
        }
        walk(level);
    }

    /** Returns whether it is done. */
    private static boolean apply(ServerLevel level, ShopWorld.VillageEntry v, UUID id, Move m, boolean inView) {
        Entity e = level.getEntity(id);
        return switch (m.kind()) {
            case DIE -> e instanceof Villager mc && dieInBed(level, v, mc);
            case FALL -> {
                if (e instanceof Villager mc) goAway(mc);
                yield e != null;
            }
            case LEAVE -> WALKED_OUT.remove(id) || e instanceof Villager mc && walkOut(level, v, mc, m.day() == v.columnDay);
            case FARM -> !(e instanceof Villager mc) ? v.life.person(id).isEmpty() : takeToTheFields(mc);
            case ARRIVE -> v.village.villager(id).isEmpty() || inView && (e != null || arrive(level, v, id));
            case BORN -> v.life.person(id).isEmpty() || inView && (e != null || beBorn(level, v, id));
        };
    }

    /** At dawn they do not get up: smoke where they lie, and the bell rings for them. */
    private static boolean dieInBed(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        Vec3 at = mc.position();
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.4, at.z, 6, 0.25, 0.1, 0.25, 0.01);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.4, at.z, 10, 0.3, 0.2, 0.3, 0.01);
        if (level.isLoaded(v.bell)) level.playSound(null, v.bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 0.7f);
        WALKS.remove(mc.getUUID()); // the walk ends with them (not while the walkers are gone through)
        goAway(mc);
        return true;
    }

    /** They set off away from the bell; {@link #walk} takes them out of the world once they are far enough. */
    private static boolean walkOut(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, boolean column) {
        Walk w = WALKS.get(mc.getUUID());
        if (column && (w == null || w.level != level)) {
            joinColumn(level, v, mc);
            return false;
        }
        if (w == null || w.level != level) {
            BlockPos far = destination(level, mc);
            Vec3 away = far != null ? new Vec3(far.getX() - v.bell.getX(), 0, far.getZ() - v.bell.getZ())
                    : mc.position().subtract(Vec3.atCenterOf(v.bell));
            if (away.horizontalDistanceSqr() < 1) away = new Vec3(level.random.nextDouble() - 0.5, 0, level.random.nextDouble() - 0.5);
            away = new Vec3(away.x, 0, away.z).normalize().scale(gonePast(v) + 12);
            BlockPos to = surface(level, v.bell.offset((int) away.x, 0, (int) away.z));
            Walk walk = new Walk(level, v.bell, to, true);
            walk.far = far;
            WALKS.put(mc.getUUID(), walk);
            packUp(mc);
            CustomerVisits.release(mc);
        }
        return false; // done when they are gone (the entity is no longer there)
    }

    /** The way out is the way to where they go (Marc, 17 Dec: they must get there walking). */
    private static Column form(ServerLevel level, ShopWorld.VillageEntry v, Villager first) {
        BlockPos far = destination(level, first);
        double a = far != null ? Math.atan2(far.getZ() - v.bell.getZ(), far.getX() - v.bell.getX())
                : (v.bell.asLong() * 2654435761L % 360) * Math.PI / 180;
        Column c = new Column(surface(level, v.bell.offset((int) (Math.cos(a) * (gonePast(v) + 12)), 0,
                (int) (Math.sin(a) * (gonePast(v) + 12)))));
        c.far = far;
        c.from = Regions.name(v);
        level.playSound(null, v.bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3f, 0.5f);
        return c;
    }

    /** Into the village's column: the first one sets the way out; the bell tolls for them. */
    private static void joinColumn(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        Column c = COLUMNS.computeIfAbsent(v.bell, k -> form(level, v, mc));
        Walk w = new Walk(level, v.bell, c.to, true);
        w.column = c;
        w.far = c.far;
        w.seconds = WALK_SECONDS * 2; // the column goes slowly
        c.order.add(mc.getUUID());
        // The nearest to the way out go first, so that nobody crosses the column.
        c.order.sort(java.util.Comparator.comparingDouble(id -> level.getEntity(id) instanceof Villager x
                ? x.blockPosition().distSqr(c.to) : Double.MAX_VALUE));
        CustomerVisits.release(mc);
        packUp(mc);
        WALKS.put(mc.getUUID(), w);
    }

    /** The bell of the village this villager is on their way to, if the region sent them to one. */
    private static BlockPos destination(ServerLevel level, Villager mc) {
        return ShopWorld.get(level).region.headingTo(mc.getUUID())
                .map(m -> new BlockPos(m.x(), mc.getBlockY(), m.z())).orElse(null);
    }

    /** Whether a player is near enough to see them walk. */
    private static boolean watched(ServerLevel level, Villager mc) {
        return level.getNearestPlayer(mc, WATCHED) != null;
    }

    /**
     * The pack goes where villagers wear nothing (the chest's place) and not in the hand, which Minecraft empties now
     * and then: that is why packs flickered and got lost (Marc's test, 18 Dec). client/TravelPackLayer draws it.
     */
    private static void packUp(Villager mc) {
        mc.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModContent.TRAVEL_BUNDLE.get()));
        mc.setDropChance(EquipmentSlot.CHEST, 0);
    }

    private static void unpack(Villager mc) {
        if (hasPack(mc)) mc.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
    }

    /** Whether they carry their things on their back. */
    public static boolean hasPack(Villager mc) {
        return mc.getItemBySlot(EquipmentSlot.CHEST).is(ModContent.TRAVEL_BUNDLE.get());
    }

    private static boolean takeToTheFields(Villager mc) {
        // With a little experience Minecraft does not take the trade back while they look for a composter.
        mc.setVillagerData(mc.getVillagerData().setProfession(VillagerProfession.FARMER));
        if (mc.getVillagerXp() == 0) mc.setVillagerXp(1);
        if (mc.level() instanceof ServerLevel level) mc.refreshBrain(level);
        return true;
    }

    /** Somebody from another village appears on the outskirts and walks to the bell. */
    private static boolean arrive(ServerLevel level, ShopWorld.VillageEntry v, UUID id) {
        Optional<BlockPos> from = outskirts(level, v.bell, outskirtsOf(ShopService.radius(v)));
        if (from.isEmpty()) return false;
        Villager mc = create(level, id, from.get());
        if (mc == null) return false;
        WALKS.put(id, new Walk(level, v.bell, v.bell, false));
        packUp(mc);
        return true;
    }

    /** A baby next to one of their parents (or by the bell), as small as the core's days say. */
    private static boolean beBorn(ServerLevel level, ShopWorld.VillageEntry v, UUID id) {
        Person child = v.life.person(id).orElseThrow();
        BlockPos at = null;
        for (UUID parent : new UUID[]{child.parentA(), child.parentB()}) {
            if (parent != null && level.getEntity(parent) instanceof Villager p && p.isAlive()
                    && p.blockPosition().closerThan(v.bell, ShopService.radius(v))) {
                at = p.blockPosition();
                break;
            }
        }
        if (at == null) at = CustomerVisits.standable(level, v.bell.north(2));
        if (at == null) at = surface(level, v.bell.offset(2, 0, 2));
        spawning = true;
        try {
            Villager mc = create(level, id, at);
            if (mc == null) return false;
            mc.getPersistentData().putBoolean(CHILD_TAG, true);
            grow(mc, child);
            level.sendParticles(ParticleTypes.HEART, mc.getX(), mc.getY() + 0.8, mc.getZ(), 3, 0.3, 0.2, 0.3, 0);
        } finally {
            spawning = false;
        }
        return true;
    }

    /** So many children more by this place, as if a family had let them in: to try things ({@code /busybusiness children bring}). */
    public static int bringChildren(ServerLevel level, ShopWorld.VillageEntry v, BlockPos near, int many) {
        int came = 0;
        spawning = true;
        try {
            for (int i = 0; i < many; i++) {
                BlockPos at = CustomerVisits.standable(level, near.offset(i % 2 * 2 - 1, 0, i / 2 * 2 - 1));
                Villager mc = create(level, UUID.randomUUID(), at == null ? near : at);
                if (mc == null) continue;
                mc.setBaby(true);
                came++;
            }
        } finally {
            spawning = false;
        }
        Neighbours.look(level, v); // the core takes them in
        return came;
    }

    static Villager create(ServerLevel level, UUID id, BlockPos at) {
        if (level.getEntity(id) != null) return null;
        Villager mc = EntityType.VILLAGER.create(level);
        if (mc == null) return null;
        mc.setUUID(id);
        mc.moveTo(Vec3.atBottomCenterOf(at), level.random.nextFloat() * 360, 0);
        // Without group data Minecraft could make a newcomer a baby by chance.
        mc.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.BREEDING,
                new net.minecraft.world.entity.AgeableMob.AgeableMobGroupData(false));
        mc.setVillagerData(mc.getVillagerData().setProfession(VillagerProfession.NONE));
        level.addFreshEntityWithPassengers(mc);
        return mc.isAddedToLevel() ? mc : null;
    }

    /** A baby of Minecraft's is from now on one of the core's children. */
    static void takeIn(Villager mc, Person p) {
        mc.getPersistentData().putBoolean(CHILD_TAG, true);
        grow(mc, p);
    }

    /** As small as the days the core still counts: Minecraft makes them grow a day each day, in step with it. */
    private static void grow(Villager mc, Person p) {
        mc.setAge(p.isChild() ? -Math.min(p.childDaysLeft() * DAY_TICKS, Integer.MAX_VALUE / 2) : 0);
    }

    /** Each second: who left is gone once far enough with nobody looking, and who gets to their new village lives there. */
    private static void walk(ServerLevel level) {
        ShopWorld world = ShopWorld.get(level);
        for (Map.Entry<UUID, Walk> e : List.copyOf(WALKS.entrySet())) {
            Walk w = e.getValue();
            UUID id = e.getKey();
            if (w.level != level) continue;
            if (!(level.getEntity(id) instanceof Villager mc) || !mc.isAlive()) {
                done(id, w);
                continue;
            }
            w.seconds--;
            double fromBell = Math.sqrt(mc.blockPosition().distSqr(w.bell));
            if (!w.out) {
                if (fromBell >= 8 && w.seconds > 0) continue;
                if (fromBell >= 8) mc.moveTo(Vec3.atBottomCenterOf(surface(level, w.bell.offset(2, 0, 2))));
                done(id, w);
                settle(level, mc);
                continue;
            }
            ShopWorld.VillageEntry home = newHome(world, id, w);
            if (home != null) {
                w.far = home.bell;
                if (w.column != null) w.column.far = w.far;
                if (mc.position().subtract(Vec3.atCenterOf(home.bell)).horizontalDistance() < ARRIVED) {
                    arrived(level, world, mc, w, home);
                    continue;
                }
            }
            if (w.column != null && fromBell > GREET_FROM) greet(level, mc, w.column);
            // They leave the world only where nobody sees it: whoever follows them sees them walk on, to the end.
            if ((fromBell > ShopService.radius(level, w.bell) + 8 || w.seconds <= 0) && !watched(level, mc)) {
                done(id, w);
                goAway(mc);
                WALKED_OUT.add(id);
            }
        }
    }

    /** Out of their own village, and this near: whoever of the column meets a player first speaks for all of them. */
    private static final int GREET_FROM = 40, GREETS = 7;

    /** "We come in peace" (Marc, 21 Dec): once to each player who meets the column on its way. */
    private static void greet(ServerLevel level, Villager mc, Column c) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.distanceTo(mc) > GREETS || !mc.hasLineOfSight(p) || !c.greeted.add(p.getUUID())) continue;
            mc.getLookControl().setLookAt(p, 30, 30);
            Oddfolk.say(p, mc.getDisplayName(), Component.translatable("busybusiness.exodus.peace", c.from));
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 1f);
        }
    }

    /** The village they go to, once it is a real one: one only heard of is found when the player gets near. */
    private static ShopWorld.VillageEntry newHome(ShopWorld world, UUID id, Walk w) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life != null && !v.bell.equals(w.bell) && v.life.person(id).isPresent()) return v;
        }
        var heading = world.region.headingTo(id);
        if (heading.isEmpty() || heading.get().id().startsWith("far:")) return null;
        ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(Long.parseLong(heading.get().id())));
        return v == null || v.life == null ? null : v;
    }

    /** They got there on foot: from now on they live here, with their family, and walk on to the bell. */
    private static void arrived(ServerLevel level, ShopWorld world, Villager mc, Walk w, ShopWorld.VillageEntry home) {
        UUID id = mc.getUUID();
        int today = ShopService.today(home);
        record(home, world.region.arriveNow(Regions.id(home), id, today), today);
        ShopWorld.VillageEntry left = world.villages.get(w.bell);
        if (left != null) left.moves.remove(id);
        home.moves.remove(id); // they need nobody to bring them
        forgetPlaces(mc);
        done(id, w);
        WALKS.put(id, new Walk(level, home.bell, home.bell, false));
        world.setDirty();
    }

    private static void done(UUID id, Walk w) {
        WALKS.remove(id);
        if (w.column == null) return;
        w.column.order.remove(id);
        if (w.column.order.isEmpty()) COLUMNS.values().remove(w.column);
    }

    /** The road is over: their own ways back, and the pack off. */
    private static void settle(ServerLevel level, Villager mc) {
        unpack(mc);
        mc.getNavigation().stop();
        mc.refreshBrain(level);
    }

    // ---------------------------------------------------------------- on the road

    /**
     * Every tick: walkers walk. Their own ways (sleep, work, the hour of the day) are put aside until they get there:
     * they fought over where to go, which is why they turned round, and kept them in bed at night (Marc's test, 18 Dec).
     */
    static void steer(ServerLevel level) {
        for (Map.Entry<UUID, Walk> e : List.copyOf(WALKS.entrySet())) {
            if (e.getValue().level == level && level.getEntity(e.getKey()) instanceof Villager mc && mc.isAlive()
                    && !Contraband.isAsleep(mc)) steer(level, mc, e.getValue());
        }
        if (level.getGameTime() % 10 == 0) shutDoors(level);
    }

    /** Somebody who is no neighbour walks to a place as those on the road do (the nomad). */
    static final class Guide {
        private final Walk walk;

        Guide(ServerLevel level, BlockPos to) {
            walk = new Walk(level, to, to, true);
            walk.patience = 7;
        }

        /** Every tick on the way. */
        void step(ServerLevel level, Villager mc) {
            steer(level, mc, walk);
            if (level.getGameTime() % 10 == 0) shutDoors(level);
        }
    }

    private static void steer(ServerLevel level, Villager mc, Walk w) {
        var brain = mc.getBrain();
        if (mc.isSleeping()) mc.stopSleeping();
        if (mc.isPassenger()) mc.stopRiding();
        if (w.last == null || !brain.getRunningBehaviors().isEmpty()) {
            brain.stopAll(level, mc);
            brain.removeAllBehaviors();
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        }
        if (w.last == null) w.last = mc.position();
        if (mc.isInWater() && mc.getFluidHeight(net.minecraft.tags.FluidTags.WATER) > 0.3) mc.getJumpControl().jump();
        openDoors(level, mc);
        long now = level.getGameTime();
        Villager ahead = ahead(level, mc, w);
        Vec3 goal = ahead != null ? ahead.position() : Vec3.atBottomCenterOf(w.out && w.far != null ? w.far : w.to);
        boolean wait = ahead != null ? mc.position().closerThan(goal, 2.3)
                : waitsForTheRest(level, mc, w) || mc.position().subtract(goal).horizontalDistance() < 3;
        if (now % 20 == 0) getOn(level, mc, w, goal, wait, ahead == null);
        if (wait) {
            mc.getNavigation().stop();
            mc.getLookControl().setLookAt(goal.x, mc.getEyeY(), goal.z);
            return;
        }
        Vec3 look = mc.getEyePosition().add(towards(mc, goal, 4));
        mc.getLookControl().setLookAt(look.x, look.y, look.z);
        double gap = ahead == null ? 0 : mc.distanceTo(ahead);
        double speed = ahead == null ? 0.5 : gap > 10 ? 0.75 : gap > 4 ? 0.62 : 0.5;
        if (now >= w.nextPath || mc.getNavigation().isDone()) {
            w.nextPath = now + (ahead != null ? 10 : 100);
            BlockPos to = w.detour == 0 && mc.position().closerThan(goal, STEP) ? ahead != null ? ahead.blockPosition()
                    : surface(level, BlockPos.containing(goal))
                    : surface(level, BlockPos.containing(mc.position().add(towards(mc, goal, STEP).yRot(turn(w.detour)))));
            mc.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, speed);
        }
        mc.getNavigation().setSpeedModifier(speed);
    }

    /** Once a second: whoever does not get on tries round one side, then round the other, and in the end gets through. */
    private static void getOn(ServerLevel level, Villager mc, Walk w, Vec3 goal, boolean wait, boolean first) {
        double on = mc.position().subtract(w.last).horizontalDistance();
        w.last = mc.position();
        // The first one gets on if they get nearer; the rest, if they move behind them.
        double left = mc.position().subtract(goal).horizontalDistance();
        boolean nearer = left < w.best - 0.5;
        if (nearer || !first) w.best = Math.min(w.best, left);
        if (wait || (first ? nearer : on > 0.6)) {
            w.stuck = Math.max(0, w.stuck - 2);
            if (w.stuck == 0) w.detour = 0;
            return;
        }
        w.stuck++;
        w.nextPath = 0;
        if (w.stuck % 4 == 3) w.detour++;
        if (w.stuck <= w.patience) return;
        // No way through (a ravine, a wall, water): to the first dry ground on the way.
        BlockPos at = surface(level, BlockPos.containing(mc.position().add(towards(mc, goal, 6))));
        for (int far = 6; far <= Math.min(48, left); far += 3) {
            BlockPos dry = surface(level, BlockPos.containing(mc.position().add(towards(mc, goal, far))));
            if (!level.isLoaded(dry)) break;
            if (!level.getFluidState(dry.below()).isEmpty()) continue;
            at = dry;
            break;
        }
        mc.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        w.stuck = w.detour = 0;
        w.best = Double.MAX_VALUE;
    }

    private static float turn(int detour) {
        return detour == 0 ? 0 : (detour % 2 == 1 ? 1 : -1) * Math.min(1.9f, 0.5f * ((detour + 1) / 2));
    }

    private static Vec3 towards(Villager mc, Vec3 goal, double far) {
        Vec3 way = goal.subtract(mc.position()).multiply(1, 0, 1);
        return way.lengthSqr() < 0.01 ? Vec3.ZERO : way.normalize().scale(far);
    }

    /** Who walks in front of them in the column, if they are near enough to be followed. */
    private static Villager ahead(ServerLevel level, Villager mc, Walk w) {
        if (w.column == null) return null;
        int i = w.column.order.indexOf(mc.getUUID());
        return i > 0 && level.getEntity(w.column.order.get(i - 1)) instanceof Villager x && x.isAlive()
                && mc.distanceTo(x) < 48 ? x : null;
    }

    /** The first one gives the others time to line up behind before setting off. */
    private static boolean waitsForTheRest(ServerLevel level, Villager mc, Walk w) {
        Column c = w.column;
        if (c == null || c.waited > FORM || c.order.isEmpty() || !c.order.get(0).equals(mc.getUUID())) return false;
        c.waited++;
        boolean apart = c.order.stream().anyMatch(id -> level.getEntity(id) instanceof Villager x
                && ahead(level, x, w) instanceof Villager y && x.distanceTo(y) > 8);
        if (!apart && c.waited > LINE_UP) c.waited = FORM + 1;
        return c.waited <= FORM;
    }

    /** The doors walkers opened, and when to shut them (game time). */
    private static final Map<BlockPos, Long> OPENED = new HashMap<>();

    static void openDoors(ServerLevel level, net.minecraft.world.entity.Mob mc) {
        var path = mc.getNavigation().getPath();
        BlockPos here = mc.blockPosition();
        openDoor(level, mc, here);
        if (path != null && !path.isDone()) openDoor(level, mc, path.getNextNodePos());
    }

    /** Opens the door here, if there is one; it is shut after them. */
    static void openDoor(ServerLevel level, net.minecraft.world.entity.Entity who, BlockPos p) {
        var s = level.getBlockState(p);
        if (!(s.getBlock() instanceof DoorBlock d) || !d.type().canOpenByHand()) return;
        if (!d.isOpen(s)) d.setOpen(who, level, s, p, true);
        else if (!OPENED.containsKey(p)) return; // somebody left it open: so it stays
        OPENED.put(p.immutable(), level.getGameTime() + 60);
    }

    private static void shutDoors(ServerLevel level) {
        OPENED.entrySet().removeIf(o -> {
            if (level.getGameTime() < o.getValue() || !level.isLoaded(o.getKey())) return false;
            var s = level.getBlockState(o.getKey());
            if (s.getBlock() instanceof DoorBlock d && d.isOpen(s)) d.setOpen(null, level, s, o.getKey(), false);
            return true;
        });
    }

    /** Out of the world, giving back their bed and workstation. */
    private static void goAway(Villager mc) {
        forgetPlaces(mc);
        mc.discard();
    }

    private static void forgetPlaces(Villager mc) {
        for (var memory : List.of(MemoryModuleType.HOME, MemoryModuleType.JOB_SITE, MemoryModuleType.POTENTIAL_JOB_SITE,
                MemoryModuleType.MEETING_POINT)) forget(mc, memory);
    }

    /** They no longer hold this place: somebody else may take it. */
    static void forget(Villager mc, MemoryModuleType<net.minecraft.core.GlobalPos> memory) {
        try {
            mc.releasePoi(memory);
        } catch (RuntimeException ignored) {
            // a point that is no longer there: nothing to give back
        }
        mc.getBrain().eraseMemory(memory);
    }

    // ---------------------------------------------------------------- each dawn

    /** Children as big as their days; babies nobody counts any more (their family left) leave too. */
    static void dawn(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!level.isLoaded(v.bell)) return;
        AABB area = new AABB(v.bell).inflate(ShopService.radius(v));
        for (Villager mc : level.getEntitiesOfClass(Villager.class, area, Villager::isAlive)) {
            Optional<Person> p = v.life.person(mc.getUUID());
            if (p.isPresent() && mc.getPersistentData().getBoolean(CHILD_TAG)) grow(mc, p.get());
            else if (p.isEmpty() && mc.getPersistentData().getBoolean(CHILD_TAG) && mc.isBaby() && !isGoing(v, mc.getUUID())) {
                v.moves.put(mc.getUUID(), new Move(Move.Kind.LEAVE, ShopService.today(v)));
            }
        }
    }

    // ---------------------------------------------------------------- the world

    private static final net.minecraft.world.entity.ai.attributes.AttributeModifier UNDER_THE_LINTEL = new net.minecraft.world.entity.ai.attributes.AttributeModifier(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(io.github.marcbalastegui.busybusiness.BusyBusiness.MOD_ID, "under_the_lintel"),
            -0.01, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    /**
     * Whoever left or died while out of sight does not come back when their chunk loads; and in a living village
     * no baby is born but the core's.
     */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Villager mc) || !(event.getLevel() instanceof ServerLevel level)) return;
        // A hair shorter: at their full height they did not fit through a door with a carpet behind it.
        var size = mc.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (size != null) size.addOrUpdateTransientModifier(UNDER_THE_LINTEL);
        ShopWorld world = ShopWorld.get(level);
        if (event.loadedFromDisk()) {
            unpack(mc); // the game was closed with them on the road
            for (ShopWorld.VillageEntry v : world.villages.values()) {
                if (!isGoing(v, mc.getUUID())) continue;
                // Leaving was not seen: they are simply no longer there.
                v.moves.remove(mc.getUUID());
                world.setDirty();
                event.setCanceled(true);
                return;
            }
            return;
        }
        if (spawning || !mc.isBaby()) return;
        Optional<BlockPos> bell = ShopService.bellNear(level, mc.blockPosition());
        if (bell.isEmpty()) return;
        ShopWorld.VillageEntry v = world.villages.get(bell.get());
        if (v != null && v.life != null) event.setCanceled(true); // Minecraft's breeding: the core decides births
    }

    /** A baby who dies in the world is let go of by the core too. */
    static void childDied(ShopWorld.VillageEntry v, UUID id) {
        v.life.forgetChild(id);
        v.moves.remove(id);
    }

    // ---------------------------------------------------------------- places

    /** A free spot on the ground on the outskirts, loaded, to come from. */
    private static Optional<BlockPos> outskirts(ServerLevel level, BlockPos bell, int off) {
        double start = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 12; i++) {
            double a = start + i * Math.PI / 6;
            BlockPos guess = bell.offset((int) (Math.cos(a) * off), 0, (int) (Math.sin(a) * off));
            if (!level.isLoaded(guess)) continue;
            BlockPos ground = surface(level, guess);
            if (level.getBlockState(ground.below()).getFluidState().isEmpty()
                    && CustomerVisits.standable(level, ground) != null) return Optional.of(ground);
        }
        return Optional.empty();
    }

    private static BlockPos surface(ServerLevel level, BlockPos at) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    // ---------------------------------------------------------------- saving

    static CompoundTag save(Map<UUID, Move> moves) {
        CompoundTag t = new CompoundTag();
        moves.forEach((id, m) -> {
            CompoundTag x = new CompoundTag();
            x.putString("kind", m.kind().name());
            x.putInt("day", m.day());
            t.put(id.toString(), x);
        });
        return t;
    }

    static void load(CompoundTag t, Map<UUID, Move> into) {
        for (String k : t.getAllKeys()) {
            CompoundTag x = t.getCompound(k);
            try {
                into.put(UUID.fromString(k), new Move(Move.Kind.valueOf(x.getString("kind")), x.getInt("day")));
            } catch (IllegalArgumentException ignored) {
                // a move from a later version: dropped
            }
        }
    }

    /** The villagers walking in or out (for the game tests). */
    public static boolean walking(UUID villager) {
        return WALKS.containsKey(villager);
    }

    /** Forgets the walkers (a new world, or a test). */
    static void clear() {
        WALKS.clear();
        COLUMNS.clear();
        OPENED.clear();
        WALKED_OUT.clear();
    }
}
