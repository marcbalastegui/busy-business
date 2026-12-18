package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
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
    private static final int OUTSKIRTS = ShopService.VILLAGE_RADIUS - 16;
    private static final int GONE_PAST = ShopService.VILLAGE_RADIUS + 8;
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
        /** In the column of a village that empties: who walks in front of them, and the pack animal they lead. */
        Column column;
        UUID beast;
        /** The bell of the village they go to, if the region knows it; and what they carry in their hand. */
        BlockPos far;
        net.minecraft.world.item.ItemStack carry = net.minecraft.world.item.ItemStack.EMPTY;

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
     * one way out for all, each walking behind the one before, bundles in their hands and loaded mules (camels in the
     * desert). Not saved: a column broken by a restart leaves as usual.
     */
    private static final class Column {
        final BlockPos to;
        final List<UUID> order = new java.util.ArrayList<>();
        BlockPos far;

        Column(BlockPos to) { this.to = to; }
    }

    private static final Map<BlockPos, Column> COLUMNS = new HashMap<>();
    /** A pack animal every so many walkers. */
    private static final int WALKERS_PER_BEAST = 3;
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
            boolean inView = Neighbours.inView(level, v.bell, ShopService.VILLAGE_RADIUS);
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
            away = new Vec3(away.x, 0, away.z).normalize().scale(GONE_PAST + 12);
            BlockPos to = surface(level, v.bell.offset((int) away.x, 0, (int) away.z));
            Walk walk = new Walk(level, v.bell, to, true);
            walk.far = far;
            WALKS.put(mc.getUUID(), walk);
            CustomerVisits.release(mc);
        }
        return false; // done when they are gone (the entity is no longer there)
    }

    /** Into the village's column: the first one sets the way out; the bell tolls for them. */
    private static void joinColumn(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        Column c = COLUMNS.get(v.bell);
        if (c == null) {
            BlockPos far = destination(level, mc);
            // The way out is the way to where they go (Marc, 17 Dec: they must get there walking).
            double a = far != null ? Math.atan2(far.getZ() - v.bell.getZ(), far.getX() - v.bell.getX())
                    : (v.bell.asLong() * 2654435761L % 360) * Math.PI / 180;
            c = new Column(surface(level, v.bell.offset((int) (Math.cos(a) * (GONE_PAST + 12)), 0,
                    (int) (Math.sin(a) * (GONE_PAST + 12)))));
            c.far = far;
            COLUMNS.put(v.bell, c);
            level.playSound(null, v.bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3f, 0.5f);
        }
        Walk w = new Walk(level, v.bell, c.to, true);
        w.column = c;
        w.far = c.far;
        w.seconds = WALK_SECONDS * 2; // the column goes slowly
        c.order.add(mc.getUUID());
        CustomerVisits.release(mc);
        w.carry = new net.minecraft.world.item.ItemStack(c.order.size() % 2 == 0 ? net.minecraft.world.item.Items.CHEST
                : io.github.marcbalastegui.busybusiness.ModContent.TRAVEL_BUNDLE.get());
        mc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, w.carry.copy());
        if (c.order.size() % WALKERS_PER_BEAST == 1) w.beast = beast(level, v, mc);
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

    /** A loaded mule (a camel in the desert) on a lead, behind them. */
    private static UUID beast(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        boolean desert = v.life != null && "desert".equals(v.life.culture());
        var type = desert ? EntityType.CAMEL : EntityType.MULE;
        var animal = type.create(level);
        if (animal == null) return null;
        animal.moveTo(mc.getX() + 1, mc.getY(), mc.getZ() + 1, mc.getYRot(), 0);
        if (animal instanceof net.minecraft.world.entity.animal.horse.AbstractChestedHorse mule) mule.setChest(true);
        if (animal instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse) horse.setTamed(true);
        animal.setPersistenceRequired();
        level.addFreshEntity(animal);
        animal.setLeashedTo(mc, true);
        return animal.getUUID();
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
        Optional<BlockPos> from = outskirts(level, v.bell);
        if (from.isEmpty()) return false;
        Villager mc = create(level, id, from.get());
        if (mc == null) return false;
        WALKS.put(id, new Walk(level, v.bell, v.bell, false));
        return true;
    }

    /** A baby next to one of their parents (or by the bell), as small as the core's days say. */
    private static boolean beBorn(ServerLevel level, ShopWorld.VillageEntry v, UUID id) {
        Person child = v.life.person(id).orElseThrow();
        BlockPos at = null;
        for (UUID parent : new UUID[]{child.parentA(), child.parentB()}) {
            if (parent != null && level.getEntity(parent) instanceof Villager p && p.isAlive()
                    && p.blockPosition().closerThan(v.bell, ShopService.VILLAGE_RADIUS)) {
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

    /** As small as the days the core still counts: Minecraft makes them grow a day each day, in step with it. */
    private static void grow(Villager mc, Person p) {
        mc.setAge(p.isChild() ? -Math.min(p.childDaysLeft() * DAY_TICKS, Integer.MAX_VALUE / 2) : 0);
    }

    /** Each second: walkers head on, and those who left are gone once far enough (or after a while). */
    private static void walk(ServerLevel level) {
        WALKS.entrySet().removeIf(e -> {
            Walk w = e.getValue();
            if (w.level != level) return false;
            if (!(level.getEntity(e.getKey()) instanceof Villager mc) || !mc.isAlive()) return true;
            w.seconds--;
            double fromBell = Math.sqrt(mc.blockPosition().distSqr(w.bell));
            // What they carry: Minecraft empties a villager's hand now and then (Marc's test: the packs got lost).
            if (!w.carry.isEmpty() && mc.getMainHandItem().isEmpty()) {
                mc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, w.carry.copy());
            }
            boolean there = w.far != null && mc.blockPosition().closerThan(w.far, ARRIVED);
            // They leave the world only where nobody sees it: whoever follows them sees them walk on, to the end.
            if (w.out && (there || (fromBell > GONE_PAST || w.seconds <= 0) && !watched(level, mc))) {
                level.sendParticles(ParticleTypes.POOF, mc.getX(), mc.getY() + 0.6, mc.getZ(), 6, 0.2, 0.3, 0.2, 0.02);
                if (w.beast != null && level.getEntity(w.beast) instanceof net.minecraft.world.entity.Mob beast) {
                    level.sendParticles(ParticleTypes.POOF, beast.getX(), beast.getY() + 0.8, beast.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
                    beast.discard();
                }
                if (w.column != null) {
                    w.column.order.remove(e.getKey());
                    if (w.column.order.isEmpty()) COLUMNS.values().remove(w.column);
                }
                goAway(mc);
                WALKED_OUT.add(e.getKey());
                return true;
            }
            if (w.column != null) {
                // Behind the one before, if they are still on their way; the first one to the way out.
                int i = w.column.order.indexOf(e.getKey());
                BlockPos target = w.far != null && fromBell > GONE_PAST - 8 ? onTheWay(level, mc, w.far) : w.to;
                if (i > 0 && level.getEntity(w.column.order.get(i - 1)) instanceof Villager ahead && ahead.isAlive()) {
                    target = ahead.blockPosition();
                }
                mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.5f, i > 0 ? 2 : 1));
                return false;
            }
            if (!w.out && (fromBell < 8 || w.seconds <= 0)) {
                if (fromBell >= 8) mc.moveTo(Vec3.atBottomCenterOf(surface(level, w.bell.offset(2, 0, 2))));
                CustomerVisits.release(mc);
                return true;
            }
            BlockPos aim = w.out && w.far != null && fromBell > GONE_PAST - 8 ? onTheWay(level, mc, w.far) : w.to;
            var target = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
            if (target.isEmpty() || !target.get().getTarget().currentBlockPosition().equals(aim)) {
                mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(aim, 0.55f, 3));
            }
            return false;
        });
    }

    /** A step of the road to a village far away: a place a little ahead, towards it (it is too far to aim at). */
    private static BlockPos onTheWay(ServerLevel level, Villager mc, BlockPos far) {
        Vec3 dir = new Vec3(far.getX() - mc.getX(), 0, far.getZ() - mc.getZ());
        if (dir.horizontalDistance() < STEP) return surface(level, far);
        dir = dir.normalize().scale(STEP);
        return surface(level, BlockPos.containing(mc.getX() + dir.x, mc.getY(), mc.getZ() + dir.z));
    }

    /** Out of the world, giving back their bed and workstation. */
    private static void goAway(Villager mc) {
        for (var memory : List.of(MemoryModuleType.HOME, MemoryModuleType.JOB_SITE, MemoryModuleType.POTENTIAL_JOB_SITE,
                MemoryModuleType.MEETING_POINT)) {
            try {
                mc.releasePoi(memory);
            } catch (RuntimeException ignored) {
                // a point that is no longer there: nothing to give back
            }
        }
        mc.discard();
    }

    // ---------------------------------------------------------------- each dawn

    /** Children as big as their days; babies nobody counts any more (their family left) leave too. */
    static void dawn(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!level.isLoaded(v.bell)) return;
        AABB area = new AABB(v.bell).inflate(ShopService.VILLAGE_RADIUS);
        for (Villager mc : level.getEntitiesOfClass(Villager.class, area, Villager::isAlive)) {
            Optional<Person> p = v.life.person(mc.getUUID());
            if (p.isPresent() && mc.getPersistentData().getBoolean(CHILD_TAG)) grow(mc, p.get());
            else if (p.isEmpty() && mc.getPersistentData().getBoolean(CHILD_TAG) && mc.isBaby() && !isGoing(v, mc.getUUID())) {
                v.moves.put(mc.getUUID(), new Move(Move.Kind.LEAVE, ShopService.today(v)));
            }
        }
    }

    // ---------------------------------------------------------------- the world

    /**
     * Whoever left or died while out of sight does not come back when their chunk loads; and in a living village
     * no baby is born but the core's.
     */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Villager mc) || !(event.getLevel() instanceof ServerLevel level)) return;
        ShopWorld world = ShopWorld.get(level);
        if (event.loadedFromDisk()) {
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
    private static Optional<BlockPos> outskirts(ServerLevel level, BlockPos bell) {
        double start = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 12; i++) {
            double a = start + i * Math.PI / 6;
            BlockPos guess = bell.offset((int) (Math.cos(a) * OUTSKIRTS), 0, (int) (Math.sin(a) * OUTSKIRTS));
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
        WALKED_OUT.clear();
    }
}
