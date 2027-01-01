package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.AwningBlock;
import io.github.marcbalastegui.busybusiness.block.ScreenBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The windkeepers of the villages of the desert (Marc, 27 Dec: villagers, in place of the firefighter golems). They blow the
 * horn when a sandstorm ({@link Sandstorms}) is coming, take in the awnings and put up windbreaks; while it blows they go
 * about with a lantern after whoever has lost the way, and drive stakes in the path of the whirlwinds; and when it is over
 * they shovel the sand away and leave all as it was. A fire they put out with sand, as the firefighters do with water
 * ({@link Firefighters}). They are nobody's neighbours, nothing hurts them, and there are two or four. The figures are a proposal.
 */
public final class Windkeepers {
    private Windkeepers() {}

    public static final String TAG = BusyBusiness.MOD_ID + ":windkeeper", NAME = "busybusiness.windkeeper.name";
    /** How many, and from how many grown-ups a village has twice as many. */
    private static final int FEW = 2, MANY = 4, BIG = 40;
    /** The eve: hours of the horn, ticks between one blast and the next, and from when they take in the awnings. */
    private static final int HORN_FROM = 1000, HORN_UNTIL = 9000, HORN_EVERY = 500, TAKES_IN = 5000;
    /** How far they look after whirlwinds, and how far from their post they go when there is nothing to do. */
    private static final int WHIRL_NEAR = 60, BEAT = 7;
    /** How much sand they clear at a time, all round; how big a piece of awning. */
    private static final int SHOVELS = 5, CLOTH = 7, MOST_SCREENS = 8;
    /** Ticks without getting nearer to give it up, and until it is tried again. */
    private static final int STUCK = 140, AGAIN = 900;
    /** Things given up one after another before it is they who are shut in (on a roof), and how far off nobody sees them get out. */
    private static final int SHUT_IN = 4, UNSEEN = 24;
    private static final double STROLL = 0.45, WALK = 0.55, RUN = 0.85;

    /** They go to bed a good while after the neighbours, and get up with them; how far from the bell they go on their round. */
    private static final int LANTERN_FROM = 12000, SLEEPS_FROM = 15500, WAKES = 23700, ROUND = 34;
    /** Out in the storm for so long, whoever was running home is as good as lost. */
    private static final int STRAYS = 20 * 12;
    /** How far behind they may fall, how near the door they are left to go in by themselves, and how long it may take. */
    private static final double BEHIND = 5, AT_THE_DOOR = 4;
    private static final int LEADS = 1200, WAITS = 200;
    /** Their own bed, in their own data. */
    private static final String BED = BusyBusiness.MOD_ID + ":windkeeper_bed";
    private static final int SETTLES = 1200;

    /** What they do, the most pressing first: the people before anything else (Marc, 27 Dec). */
    private enum Kind {
        LOST(Items.LANTERN, 1, 2.6), HOME(Items.LANTERN, 1, 1.5), STAKE(Items.AIR, 18, 2.2), HORN(Items.GOAT_HORN, 70, 5),
        AWNING(Items.AIR, 22, 4.5), SCREEN(Items.AIR, 30, 3.5), UNSCREEN(Items.AIR, 16, 3.5), RAISE(Items.AIR, 22, 4.5),
        SHOVEL(Items.IRON_SHOVEL, 30, 2.6), PATROL(Items.LANTERN, 40, 2.5), SLEEP(Items.AIR, 1, 1.6), ROUND(Items.AIR, 110, 2.5),
        EVENING(Items.LANTERN, 110, 2.5), POST(Items.AIR, 1, BEAT);

        /** What they hold meanwhile, how long it takes and from how near. */
        final Item item;
        final int ticks;
        final double reach;

        Kind(Item item, int ticks, double reach) {
            this.item = item;
            this.ticks = ticks;
            this.reach = reach;
        }
    }

    private record Job(Kind kind, BlockPos at, UUID who) {}
    /** What there was in the village at the last look. */
    private record Seen(long at, List<BlockPos> awnings, List<BlockPos> sand, List<BlockPos> screens) {}

    private static final Map<UUID, ServerLevel> ABOUT = new HashMap<>();
    /** Which windkeeper each neighbour is going home behind. */
    private static final Map<UUID, UUID> LED = new HashMap<>();
    private static final Map<BlockPos, Seen> SEEN = new HashMap<>();
    private static final Map<BlockPos, Long> BLOWN = new HashMap<>();
    /** Where the windbreaks of the next storm go, block by block of the ground. */
    private static final Map<BlockPos, List<List<BlockPos>>> SCREENS = new HashMap<>();
    /** What the wind has not taken: how many times each thing has been done in a village. For the tests. */
    private static final Map<BlockPos, Map<Kind, Integer>> DONE = new HashMap<>();

    public static boolean is(Entity e) { return e instanceof Villager && e.getPersistentData().contains(TAG); }

    /** The same for the client, which does not see the server's tags. */
    public static boolean isNamed(Entity e) {
        return e instanceof Villager && e.getCustomName() != null && e.getCustomName().getContents() instanceof TranslatableContents t && t.getKey().equals(NAME);
    }

    public static List<Villager> of(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v) + 32),
                x -> x.isAlive() && is(x) && x.getPersistentData().getLong(TAG) == v.bell.asLong());
    }

    /** Whom this neighbour is to go home behind, or null: they do as they are told (Marc, 27 Dec: nobody minded them). */
    static Villager leader(ServerLevel level, Villager mc) {
        UUID id = LED.get(mc.getUUID());
        if (id == null) return null;
        if (level.getEntity(id) instanceof Villager x && x.isAlive()) return x;
        LED.remove(mc.getUUID());
        return null;
    }

    /** Whether somebody goes home behind a windkeeper now. For the tests. */
    public static boolean isLed(UUID id) { return LED.containsKey(id); }

    /** Those who could not follow (Marc, 1 Jan: one was stuck in a hole), and the windkeeper who has them by the hand. */
    private static final Map<UUID, UUID> HELD = new HashMap<>();

    public static boolean isHeld(UUID id) { return HELD.containsKey(id); }

    /** Ticks without coming on until they are gone back for, and then grabbed from a little further; from how near; how close behind they are pulled, and how fast. */
    private static final int LAGS = 30, LAGS_LONG = 140;
    private static final double GRASP = 2.6, GRASP_FAR = 5, AT_HAND = 1.1, PULLS = 0.3, HURRIES = 0.75;

    /** When somebody was last seen out in each village, and for how long after that they still ask (Marc, 1 Jan: they went on asking for ever). */
    private static final Map<BlockPos, Long> LAST_OUT = new HashMap<>();
    private static final int ASKS = 20 * 30;

    static boolean asks(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v == null) return false;
        long now = level.getGameTime();
        if (!Downpours.outFor(level, v, 0).isEmpty()) LAST_OUT.put(v.bell, now);
        Long last = LAST_OUT.get(v.bell);
        return last != null && now >= last && now - last < ASKS;
    }

    /** Lost, or running home for too long and still in the open. */
    private static List<Villager> strays(ServerLevel level, ShopWorld.VillageEntry v) {
        List<Villager> out = new ArrayList<>(Sandstorms.lost(level, v));
        for (Villager mc : Downpours.outFor(level, v, STRAYS)) if (!out.contains(mc)) out.add(mc);
        return out;
    }

    /** Whether they are still to be fetched. */
    private static boolean isStray(ServerLevel level, UUID id) { return Sandstorms.isLost(level, id) || Downpours.isOutFor(level, id, STRAYS); }

    // ---- where they live (Marc, 27 Dec: they are people too)

    /** Their bed, theirs from the day there is one to spare in a house of the village; or null. */
    private static BlockPos bed(ServerLevel level, ShopWorld.VillageEntry v, Villager x) {
        var data = x.getPersistentData();
        if (data.contains(BED)) {
            BlockPos at = BlockPos.of(data.getLong(BED));
            if (!level.isLoaded(at) || level.getBlockState(at).getBlock() instanceof BedBlock) return at;
            data.remove(BED);
        }
        // The neighbours have the first choice.
        if (x.tickCount < SETTLES) return null;
        var poi = level.getPoiManager();
        BlockPos post = post(v);
        BlockPos free = poi.getInRange(h -> h.is(PoiTypes.HOME), v.bell, ShopService.radius(v), PoiManager.Occupancy.HAS_SPACE).map(r -> r.getPos())
                .filter(p -> v.town.isHouse(p) && level.getBlockState(p).getBlock() instanceof BedBlock && !level.canSeeSky(p.above()))
                .min(Comparator.comparingDouble(p -> p.distSqr(post))).map(BlockPos::immutable).orElse(null);
        if (free == null || poi.take(h -> h.is(PoiTypes.HOME), (h, p) -> p.equals(free), free, 1).isEmpty()) return null;
        data.putLong(BED, free.asLong());
        return free;
    }

    private static void leaveBed(ServerLevel level, Villager x) {
        if (!x.getPersistentData().contains(BED)) return;
        BlockPos at = BlockPos.of(x.getPersistentData().getLong(BED));
        if (level.getPoiManager().exists(at, h -> h.is(PoiTypes.HOME))) level.getPoiManager().release(at);
        x.getPersistentData().remove(BED);
    }

    /** Where this one sleeps. For the tests. */
    public static java.util.Optional<BlockPos> bedOf(Villager x) { return x.getPersistentData().contains(BED) ? java.util.Optional.of(BlockPos.of(x.getPersistentData().getLong(BED))) : java.util.Optional.empty(); }

    /** At the guard tower; without one, by the bell. */
    public static BlockPos post(ShopWorld.VillageEntry v) { return v.town.hasCell() ? v.town.commanderPost() : v.bell.offset(-4, 0, 4); }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (!Sandstorms.is(v) || !level.isLoaded(v.bell) || v.life.occupied()) continue;
            if (now % 100 == 0) {
                keep(level, v);
                dress(level, v);
            }
            for (Villager x : of(level, v)) {
                ABOUT.put(x.getUUID(), level);
                tend(x, v);
            }
        }
    }

    /** Every tick: the doors on their way. */
    static void steer(ServerLevel level) {
        ABOUT.entrySet().removeIf(e -> {
            if (e.getValue() != level) return e.getValue().getServer() != level.getServer();
            if (!(level.getEntity(e.getKey()) instanceof Villager x) || !x.isAlive()) return true;
            Lives.openDoors(level, x);
            Elbows.standsStill(level, x);
            return false;
        });
    }

    /** Its neighbours are of the desert, whatever they were laid out as: their clothes and their skins go by that. */
    private static void dress(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Villager x : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v) + 16), x -> x.getVillagerData().getType() != VillagerType.DESERT)) {
            if (v.life.person(x.getUUID()).isPresent()) x.setVillagerData(x.getVillagerData().setType(VillagerType.DESERT));
        }
    }

    /** The village has as many as it should. Public for the tests. */
    public static void keep(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!Presence.ready(level, v.bell, 4)) return; // they may be there and not be seen yet
        List<Villager> have = new ArrayList<>(of(level, v));
        while (have.size() > MANY) {
            Villager x = have.remove(have.size() - 1);
            leaveBed(level, x);
            x.discard();
        }
        for (Villager x : have) bed(level, v, x);
        int want = v.village.villagers().size() >= BIG ? MANY : FEW;
        if (have.size() >= want) return;
        Villager x = EntityType.VILLAGER.create(level);
        BlockPos at = Guardians.roomForAGolem(level, post(v));
        if (x == null || at == null) return;
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        x.setVillagerData(x.getVillagerData().setType(VillagerType.DESERT));
        x.setCustomName(Component.translatable(NAME));
        x.setPersistenceRequired();
        x.setInvulnerable(true);
        x.getPersistentData().putLong(TAG, v.bell.asLong());
        level.addFreshEntity(x);
        ABOUT.put(x.getUUID(), level);
        tend(x, v);
    }

    /** They do not live a villager's day: no bed, no trade, no fears. What they do is this. */
    private static Watch tend(Villager x, ShopWorld.VillageEntry v) {
        for (var w : x.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof Watch d) return d;
        x.getBrain().removeAllBehaviors();
        Firefighters.enlist(x, v);
        Watch d = new Watch(x, v.bell);
        x.goalSelector.addGoal(2, d);
        return d;
    }

    // ---------------------------------------------------------------- what there is to do

    private static Seen seen(ServerLevel level, ShopWorld.VillageEntry v) {
        Seen s = SEEN.get(v.bell);
        long now = level.getGameTime();
        if (s != null && now >= s.at && now - s.at < 60) return s;
        List<BlockPos> all = Sandstorms.find(level, v, b -> b.getBlock() instanceof AwningBlock || Sandstorms.isOurs(b)), awnings = new ArrayList<>(), sand = new ArrayList<>(), screens = new ArrayList<>();
        for (BlockPos p : all) {
            BlockState b = level.getBlockState(p);
            (b.getBlock() instanceof AwningBlock ? awnings : b.is(ModContent.DRIFT.get()) ? sand : screens).add(p);
        }
        SEEN.put(v.bell, s = new Seen(now, awnings, sand, screens));
        return s;
    }

    /** Where there is sand, as last looked at. */
    static List<BlockPos> sand(ServerLevel level, ShopWorld.VillageEntry v) { return seen(level, v).sand; }

    /** What hangs together with this, no farther than a man can reach along it. */
    private static Set<BlockPos> together(BlockPos from, Predicate<BlockPos> is) {
        Set<BlockPos> out = new HashSet<>(Set.of(from));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(out);
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                if (Math.abs(q.getX() - from.getX()) > CLOTH || Math.abs(q.getZ() - from.getZ()) > CLOTH || out.contains(q) || !is.test(q)) continue;
                BlockPos k = q.immutable();
                out.add(k);
                next.add(k);
            }
        }
        return out;
    }

    /** To windward of each group of stalls; and where there is none, of the bell. */
    private static List<List<BlockPos>> screens(ServerLevel level, ShopWorld.VillageEntry v, List<BlockPos> awnings) {
        List<List<BlockPos>> out = new ArrayList<>();
        Set<BlockPos> left = new HashSet<>(awnings);
        List<BlockPos> order = new ArrayList<>(awnings);
        order.sort(Comparator.comparingDouble(p -> p.distSqr(v.bell)));
        for (BlockPos p : order) {
            if (!left.contains(p) || out.size() >= MOST_SCREENS) continue;
            Set<BlockPos> stall = together(p, left::contains);
            left.removeAll(stall);
            if (stall.size() < 4) continue;
            int x = stall.stream().mapToInt(BlockPos::getX).min().orElseThrow() - 1;
            line(level, v, x, stall.stream().mapToInt(BlockPos::getZ).min().orElseThrow(), stall.stream().mapToInt(BlockPos::getZ).max().orElseThrow(), out);
        }
        if (out.isEmpty()) line(level, v, v.bell.getX() - 6, v.bell.getZ() - 3, v.bell.getZ() + 3, out);
        return out;
    }

    private static void line(ServerLevel level, ShopWorld.VillageEntry v, int x, int from, int to, List<List<BlockPos>> out) {
        List<BlockPos> line = new ArrayList<>();
        int street = Downpours.street(level, v);
        for (int z = from; z <= to; z++) {
            BlockPos p = CustomerVisits.standable(level, new BlockPos(x, street, z));
            if (p == null || !level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()) continue;
            boolean door = false;
            for (Direction d : Direction.Plane.HORIZONTAL) for (int i = 1; i <= 2; i++) door |= level.getBlockState(p.relative(d, i)).getBlock() instanceof DoorBlock;
            if (!door) line.add(p);
        }
        if (line.size() >= 2) out.add(line);
    }

    /** Whether the awnings are in on account of a storm: the neighbours leave them be. */
    static boolean holdsBack(ServerLevel level, ShopWorld.VillageEntry v, long t) { return Sandstorms.is(v) && t >= -24000 && t < Sandstorms.ENDS; }

    /** One of them at it, from beginning to end. */
    private static final class Watch extends Goal {
        private final Villager me;
        private final BlockPos bell;
        private final Map<BlockPos, Long> refused = new HashMap<>();
        private Job job;
        private double nearest;
        private int ticks, stuck, work, led, waits, failed;
        private boolean atDoor;

        Watch(Villager me, BlockPos bell) {
            this.me = me;
            this.bell = bell;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private ServerLevel level() { return (ServerLevel) me.level(); }

        private ShopWorld.VillageEntry village() { return ShopWorld.get(level()).villages.get(bell); }

        @Override
        public boolean canUse() { return !Contraband.isAsleep(me) && village() instanceof ShopWorld.VillageEntry v && v.life != null && !v.life.occupied(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void stop() {
            if (me.isSleeping()) me.stopSleeping();
            letGo();
            job = null;
            me.getNavigation().stop();
        }

        /** Whoever was behind goes on alone. */
        private void letGo() {
            LED.values().removeIf(id -> id.equals(me.getUUID()));
            if (!HELD.values().removeIf(id -> id.equals(me.getUUID()))) return;
            trail.clear();
            if (me.level() instanceof ServerLevel level) Gestures.stop(level, me);
        }

        /** Where the one behind was when they last came on, and for how long they have not; and where this one has walked since taking their hand. */
        private Vec3 was = Vec3.ZERO;
        private int lags;
        private final java.util.ArrayDeque<Vec3> trail = new java.util.ArrayDeque<>();

        /** Whether whoever is behind cannot come: then back for them, and by the hand. */
        private boolean fetch(ServerLevel level, Villager who) {
            if (HELD.containsKey(who.getUUID())) return false;
            double far = me.distanceTo(who);
            if (far < 2 && Math.abs(me.getY() - who.getY()) < 0.6 || who.position().distanceTo(was) > 0.8) {
                was = who.position();
                lags = 0;
                return false;
            }
            if (++lags < LAGS) return false;
            if (far > (lags < LAGS_LONG ? GRASP : GRASP_FAR)) {
                if (ticks % 10 == 0) walk(who.blockPosition(), 1, RUN);
                return true;
            }
            HELD.put(who.getUUID(), me.getUUID());
            trail.clear();
            trail.add(me.position());
            lags = 0;
            atDoor = false;
            me.getNavigation().stop();
            Gestures.stop(level, who);
            Labels.show(level, me.position().add(0, me.getBbHeight() + 0.5, 0), Component.translatable("busybusiness.windkeeper.hand." + level.random.nextInt(2)));
            Ambience.say(level, me, 1.3f);
            return true;
        }

        /** They come behind by where this one has walked, so that they get through wherever this one does; out of a hole first of all. */
        private void pull(ServerLevel level, Villager who) {
            if (trail.isEmpty() || trail.peekLast().distanceTo(me.position()) > 0.3) trail.addLast(me.position());
            Gestures.hold(level, me, Gesture.TOW, Items.LANTERN);
            Gestures.hold(level, who, Gesture.COVER);
            who.fallDistance = 0;
            who.setDeltaMovement(Vec3.ZERO);
            Vec3 left = me.position().subtract(who.position());
            Oddfolk.turn(who, (float) Math.toDegrees(Math.atan2(left.z, left.x)) - 90);
            if (left.length() < AT_HAND) return;
            while (trail.size() > 1 && trail.peekFirst().distanceTo(who.position()) < 0.15) trail.pollFirst();
            Vec3 on = trail.peekFirst().subtract(who.position());
            if (on.y > 0.15) on = new Vec3(0, on.y, 0);
            who.setPos(who.position().add(on.length() <= PULLS ? on : on.normalize().scale(PULLS)));
        }

        private void take(Job next) {
            if (next == null || next.kind != Kind.HOME) letGo();
            else LED.put(next.who, me.getUUID());
            job = next;
            nearest = Double.MAX_VALUE;
            stuck = work = led = waits = 0;
            atDoor = false;
            lags = 0;
            Item item = next == null ? Items.AIR : next.kind.item;
            if (!me.getMainHandItem().is(item)) {
                me.setItemInHand(InteractionHand.MAIN_HAND, item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item));
                me.setDropChance(EquipmentSlot.MAINHAND, 0);
            }
        }

        @Override
        public void tick() {
            ServerLevel level = level();
            ShopWorld.VillageEntry v = village();
            if (v == null) return;
            ticks++;
            if (me.isSleeping()) {
                if (ticks % 10 != 1 || choose(level, v) instanceof Job up && up.kind == Kind.SLEEP) return;
                me.stopSleeping();
                job = null;
                ticks = 1;
            }
            if (ticks % 10 == 1) {
                Job next = choose(level, v);
                // What is more pressing goes before; otherwise they finish what they are at.
                if (job == null || next.kind.ordinal() < job.kind.ordinal() && work == 0 || job.kind == Kind.POST && next.kind == Kind.POST && !next.equals(job)) take(next);
            }
            if (job == null) return;
            Villager who = job.who == null ? null : level.getEntity(job.who) instanceof Villager x && x.isAlive() ? x : null;
            if (job.kind == Kind.LOST && (who == null || !isStray(level, job.who)) || job.kind == Kind.HOME && (who == null || Downpours.homeOf(job.who) == null || ++led > LEADS)) {
                take(null);
                ticks = 0;
                return;
            }
            BlockPos at = who == null ? job.at : who.blockPosition();
            if (job.kind == Kind.HOME) { // they walk before them, and wait if they fall behind
                BlockPos home = Downpours.homeOf(job.who);
                // An arch or a cloth is no home.
                if (!level.canSeeSky(who.blockPosition().above()) && (v.town.isHouse(who.blockPosition()) || v.town.isBuilding(who.blockPosition()) || home.closerToCenterThan(who.position(), 8))) {
                    take(null);
                    ticks = 0;
                    return;
                }
                boolean held = HELD.containsKey(job.who);
                if (held) pull(level, who);
                else {
                    me.getLookControl().setLookAt(who, 20, 20);
                    if (fetch(level, who)) return;
                }
                // By the street door: as the crow flies they ended up at the back of the house.
                BlockPos door = Doorways.first(level, me, home);
                // Whoever had to be pulled is taken right in.
                atDoor |= !held && (door == null ? home : door).closerToCenterThan(me.position(), AT_THE_DOOR);
                if (atDoor) { // and in they go
                    LED.remove(job.who);
                    me.getNavigation().stop();
                    if (++waits > WAITS) {
                        take(null);
                        ticks = 0;
                    }
                    return;
                }
                LED.put(job.who, me.getUUID());
                if (me.distanceTo(who) > BEHIND) {
                    // It goes back for whoever does not come.
                    if (ticks % 20 == 0) walk(who.blockPosition(), 2, RUN);
                } else if (ticks % 20 == 0 || me.getNavigation().isDone() && ticks % 5 == 0) walk(door == null ? home : door, 1, HURRIES);
                return;
            }
            Vec3 to = Vec3.atBottomCenterOf(at);
            double left = to.subtract(me.position()).horizontalDistance();
            if (job.kind == Kind.SLEEP && Math.abs(to.y - me.getY()) > 1.5) left += 4; // on another floor
            if (left <= job.kind.reach || work > 0) {
                me.getNavigation().stop();
                if (job.kind.ordinal() < Kind.PATROL.ordinal()) me.getLookControl().setLookAt(to.x, job.kind == Kind.AWNING || job.kind == Kind.RAISE ? to.y + 3 : to.y + 0.3, to.z, 30, 40);
                if (job.kind == Kind.POST) return;
                if (work++ == 0) begin(level);
                if (work < job.kind.ticks) return;
                failed = 0;
                Job done = job;
                take(null);
                ticks = 0;
                finish(level, v, done);
                return;
            }
            if (left < nearest - 0.5) {
                nearest = left;
                stuck = 0;
            } else if (++stuck > (job.kind == Kind.SHOVEL ? STUCK / 3 : STUCK)) {
                // Near enough to do it with a pole, or not today.
                if (job.kind.ordinal() < Kind.PATROL.ordinal() && job.kind != Kind.LOST && job.kind != Kind.HORN && left < 9
                        || job.kind == Kind.SLEEP && level.getNearestPlayer(me, 20) == null) work = 1;
                else {
                    refused.put(job.at, level.getGameTime() + AGAIN);
                    if (++failed >= SHUT_IN && level.getNearestPlayer(me, UNSEEN) == null) getOut(level, v);
                    take(null);
                    ticks = 0;
                    return;
                }
            }
            if (ticks % 20 == 2 || me.getNavigation().isDone() && ticks % 5 == 0) walk(job.kind == Kind.SLEEP && Doorways.first(level, me, at) instanceof BlockPos door ? door : at, 1, job.kind.ordinal() <= Kind.STAKE.ordinal() ? RUN : job.kind == Kind.ROUND || job.kind == Kind.EVENING ? STROLL : Downpours.keepsHome(level, v) ? HURRIES : WALK);
        }

        /** To the nearest bit of street. */
        private void getOut(ServerLevel level, ShopWorld.VillageEntry v) {
            BlockPos here = me.blockPosition(), to = null;
            for (int x = -12; x <= 12; x += 2) {
                for (int z = -12; z <= 12; z += 2) {
                    BlockPos p = Downpours.outdoors(level, v, here.offset(x, 0, z));
                    if (p != null && (to == null || p.distSqr(here) < to.distSqr(here))) to = p;
                }
            }
            if (to == null) return;
            BusyBusiness.LOGGER.debug("A windkeeper shut in at {} gets out to {}", here.toShortString(), to.toShortString());
            me.moveTo(Vec3.atBottomCenterOf(to));
            failed = 0;
        }

        private void walk(BlockPos at, int near, double speed) {
            var nav = me.getNavigation();
            nav.setMaxVisitedNodesMultiplier(4);
            nav.moveTo(nav.createPath(at, near), speed);
        }

        // ---- which

        private Job choose(ServerLevel level, ShopWorld.VillageEntry v) {
            long now = level.getGameTime();
            refused.values().removeIf(t -> now >= t);
            List<Job> others = of(level, v).stream().filter(x -> x != me).map(x -> tend(x, v).job).filter(java.util.Objects::nonNull).toList();
            Downpours.Now storm = Downpours.now(level).orElse(null);
            Job post = new Job(Kind.POST, post(v), null);
            if (storm == null) return idle(level, v, post);
            long t = storm.since();
            int strength = Sandstorms.level(storm.storm());
            if (job != null && job.kind == Kind.HOME) return job; // nobody is left half way
            for (Villager mc : strays(level, v)) {
                if (others.stream().noneMatch(o -> mc.getUUID().equals(o.who)) && !refused.containsKey(mc.blockPosition())) return new Job(Kind.LOST, mc.blockPosition(), mc.getUUID());
            }
            Job whirl = whirl(level, v, others);
            if (whirl != null) return whirl;
            boolean first = of(level, v).stream().min(Comparator.comparing(Entity::getUUID)).filter(x -> x == me).isPresent();
            boolean cries = t < 0 && t + 24000 >= HORN_FROM && t + 24000 < HORN_UNTIL || t >= Downpours.RAINS_FROM && t < Downpours.RAINS_FROM + 600;
            if (first && cries) {
                Long blown = BLOWN.get(bell);
                if (blown == null || now < blown || now - blown >= HORN_EVERY) return new Job(Kind.HORN, bell, null);
                if (t >= 0 || strength < 2 || t + 24000 < TAKES_IN) return new Job(Kind.POST, bell, null);
            }
            if (strength >= 2 && (t < 0 && t + 24000 >= TAKES_IN || t >= 0 && t < Sandstorms.ENDS)) {
                Seen s = seen(level, v);
                List<List<BlockPos>> screens = SCREENS.get(bell);
                if (screens == null) SCREENS.put(bell, screens = new ArrayList<>(screens(level, v, s.awnings)));
                BlockPos cloth = nearest(s.awnings, p -> level.getBlockState(p).getBlock() instanceof AwningBlock, Kind.AWNING, others);
                if (cloth != null) return new Job(Kind.AWNING, under(level, cloth), null);
                BlockPos where = nearest(screens.stream().map(l -> l.get(l.size() / 2)).toList(), p -> true, Kind.SCREEN, others);
                if (where != null && t < Sandstorms.RISES) return new Job(Kind.SCREEN, where, null);
            }
            if (t >= Sandstorms.ENDS) {
                SCREENS.remove(bell);
                if (Math.floorMod(level.getDayTime(), 24000L) > 13000) return idle(level, v, post);
                Seen s = seen(level, v);
                // The windbreaks first: with the stalls set up again they were shut in behind them (Marc, 27 Dec).
                BlockPos next = nearest(s.screens, p -> Sandstorms.isOurs(level.getBlockState(p)), Kind.UNSCREEN, others);
                if (next != null) return new Job(Kind.UNSCREEN, next, null);
                next = nearest(v.town.broken.entrySet().stream().filter(e -> e.getValue().getBlock() instanceof AwningBlock).map(Map.Entry::getKey).toList(), p -> true, Kind.RAISE, others);
                if (next != null) return new Job(Kind.RAISE, under(level, next), null);
                // The streets first: with them goes most of what there is on the roofs.
                int street = Downpours.street(level, v);
                next = nearest(s.sand, p -> p.getY() <= street + 2 && level.getBlockState(p).is(ModContent.DRIFT.get()), Kind.SHOVEL, others);
                if (next == null) next = nearest(s.sand, p -> level.getBlockState(p).is(ModContent.DRIFT.get()), Kind.SHOVEL, others);
                return next == null ? idle(level, v, post) : new Job(Kind.SHOVEL, next, null);
            }
            if (!Downpours.keepsHome(level, v)) return idle(level, v, post);
            // Up and down the streets, with the lantern for whoever sees it.
            BlockPos on = Downpours.outdoors(level, v, bell.offset(level.random.nextInt(37) - 18, 0, level.random.nextInt(37) - 18));
            return on == null ? post : new Job(Kind.PATROL, on, null);
        }

        /** Nothing the matter: about the village by day, with the lantern when it gets dark, and late to bed (Marc, 27 Dec: they stood still). */
        private Job idle(ServerLevel level, ShopWorld.VillageEntry v, Job post) {
            long time = Math.floorMod(level.getDayTime(), 24000L);
            if (time >= SLEEPS_FROM && time < WAKES && bed(level, v, me) instanceof BlockPos bed && !refused.containsKey(bed)) return new Job(Kind.SLEEP, bed, null);
            Kind kind = time >= LANTERN_FROM && time < WAKES ? Kind.EVENING : Kind.ROUND;
            if (job != null && job.kind == kind) return job;
            BlockPos on = Downpours.outdoors(level, v, bell.offset(level.random.nextInt(2 * ROUND + 1) - ROUND, 0, level.random.nextInt(2 * ROUND + 1) - ROUND));
            return on == null || refused.containsKey(on) || me.blockPosition().closerThan(on, 8) ? post : new Job(kind, on, null);
        }

        /** Where to drive the stake: as near as it can be there in time before the wind. */
        private Job whirl(ServerLevel level, ShopWorld.VillageEntry v, List<Job> others) {
            for (Whirlwind w : Sandstorms.whirls(level, v)) {
                if (w.distanceTo(me) > WHIRL_NEAR || others.stream().anyMatch(o -> w.getUUID().equals(o.who))) continue;
                for (int k = 60; k <= 300; k += 20) {
                    Vec3 there = w.ahead(k);
                    if (there.distanceTo(me.position()) / 0.17 + 40 > k) continue;
                    BlockPos p = Downpours.outdoors(level, v, BlockPos.containing(there));
                    if (p != null && !refused.containsKey(p)) return new Job(Kind.STAKE, p, w.getUUID());
                }
            }
            return null;
        }

        private BlockPos nearest(List<BlockPos> from, Predicate<BlockPos> still, Kind kind, List<Job> others) {
            return from.stream().filter(p -> !refused.containsKey(p) && others.stream().noneMatch(o -> o.kind == kind && o.at.distSqr(p.atY(o.at.getY())) < 36) && still.test(p))
                    .min(Comparator.comparingDouble(p -> p.distSqr(me.blockPosition()))).orElse(null);
        }

        /** The ground under a cloth. */
        private BlockPos under(ServerLevel level, BlockPos p) {
            for (int i = 1; i < 7; i++) if (!level.getBlockState(p.below(i + 1)).getCollisionShape(level, p.below(i + 1)).isEmpty()) return p.below(i);
            return p.below(2);
        }

        // ---- and how

        private void begin(ServerLevel level) {
            switch (job.kind) {
                case STAKE, SCREEN -> Gestures.play(level, me, Gesture.HAMMER, job.kind.ticks);
                case AWNING, RAISE, UNSCREEN -> Gestures.play(level, me, Gesture.GIVE, job.kind.ticks);
                case HORN -> {
                    BLOWN.put(bell, level.getGameTime());
                    level.playSound(null, me.blockPosition(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), SoundSource.NEUTRAL, 3f, 1f);
                }
                case ROUND, EVENING -> { // a word with whoever is there
                    Villager by = level.getNearestEntity(Villager.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(6), me, me.getX(), me.getY(), me.getZ(), me.getBoundingBox().inflate(6, 2, 6));
                    if (by == null || by.isSleeping()) return;
                    me.getLookControl().setLookAt(by, 30, 30);
                    Gestures.play(level, me, Gesture.WAVE);
                    if (level.random.nextInt(3) == 0) Ambience.say(level, me, 0.8f);
                }
                case PATROL -> { // for whoever hears it, while there may be somebody
                    if (!asks(level, village())) return;
                    Gestures.play(level, me, Gesture.WAVE);
                    Ambience.say(level, me, 1.4f);
                    Labels.show(level, me.position().add(0, me.getBbHeight() + 0.5, 0), Component.translatable("busybusiness.windkeeper.calls." + level.random.nextInt(3)));
                }
                default -> { }
            }
        }

        private void finish(ServerLevel level, ShopWorld.VillageEntry v, Job done) {
            DONE.computeIfAbsent(bell, k -> new HashMap<>()).merge(done.kind, 1, Integer::sum);
            BlockPos at = done.at;
            switch (done.kind) {
                case STAKE -> {
                    if (level.getBlockState(at).canBeReplaced()) set(level, at, ModContent.WIND_STAKE.get().defaultBlockState());
                    level.playSound(null, at, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1f, 0.8f);
                }
                case LOST -> {
                    Sandstorms.found(bell, done.who);
                    if (level.getEntity(done.who) instanceof Villager mc) {
                        Labels.show(level, me.position().add(0, me.getBbHeight() + 0.5, 0), Component.translatable("busybusiness.windkeeper.found." + level.random.nextInt(3)));
                        Ambience.say(level, mc, 1f);
                    }
                    take(new Job(Kind.HOME, at, done.who));
                }
                case HORN -> cry(level, v);
                case SLEEP -> {
                    if (!(level.getBlockState(at).getBlock() instanceof BedBlock) || level.getBlockState(at).getValue(BedBlock.OCCUPIED)) refused.put(at, level.getGameTime() + AGAIN);
                    else me.startSleeping(at);
                }
                case AWNING -> {
                    seen(level, v).awnings.stream().filter(p -> p.distSqr(at.atY(p.getY())) < 9 && level.getBlockState(p).getBlock() instanceof AwningBlock).findFirst().ifPresent(from -> {
                        for (BlockPos p : together(from, q -> level.getBlockState(q).getBlock() instanceof AwningBlock)) {
                            v.town.broken.put(p, level.getBlockState(p));
                            Sandstorms.remove(level, p);
                            Wreckage.unhang(level, v, p);
                        }
                    });
                    cloth(level, v, at);
                }
                case RAISE -> {
                    v.town.broken.entrySet().stream().filter(e -> e.getValue().getBlock() instanceof AwningBlock && e.getKey().distSqr(at.atY(e.getKey().getY())) < 9).map(Map.Entry::getKey).findFirst().ifPresent(from -> {
                        for (BlockPos p : together(from, q -> v.town.broken.get(q) instanceof BlockState b && b.getBlock() instanceof AwningBlock)) {
                            BlockState b = v.town.broken.remove(p);
                            if (level.getBlockState(p).isAir() || Sandstorms.isOurs(level.getBlockState(p))) set(level, p, b);
                            for (BlockPos q = p.below(); Wreckage.hangs(v.town.broken.get(q)); q = q.below()) {
                                BlockState hung = v.town.broken.remove(q);
                                if (level.getBlockState(q).isAir() || Sandstorms.isOurs(level.getBlockState(q))) set(level, q, hung);
                            }
                        }
                    });
                    cloth(level, v, at);
                }
                case SCREEN -> {
                    List<List<BlockPos>> all = SCREENS.getOrDefault(bell, List.of());
                    all.stream().filter(l -> l.contains(at)).findFirst().ifPresent(line -> {
                        all.remove(line);
                        for (BlockPos p : line) {
                            for (BlockPos q : new BlockPos[] {p, p.above()}) {
                                if (level.getBlockState(q).isAir() || level.getBlockState(q).is(ModContent.DRIFT.get())) set(level, q, ModContent.WINDBREAK.get().defaultBlockState().setValue(ScreenBlock.AXIS, Direction.Axis.Z));
                            }
                        }
                    });
                    cloth(level, v, at);
                }
                case UNSCREEN -> {
                    for (BlockPos p : together(at, q -> level.getBlockState(q) instanceof BlockState b && Sandstorms.isOurs(b) && !b.is(ModContent.DRIFT.get()))) Sandstorms.remove(level, p);
                    cloth(level, v, at);
                }
                case SHOVEL -> {
                    for (BlockPos p : BlockPos.betweenClosed(at.offset(-SHOVELS, -4, -SHOVELS), at.offset(SHOVELS, 10, SHOVELS))) {
                        if (level.getBlockState(p).is(ModContent.DRIFT.get())) Sandstorms.remove(level, p);
                    }
                    level.playSound(null, at, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 1f, 0.8f);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), at.getX() + 0.5, at.getY() + 0.4, at.getZ() + 0.5, 50, 1.2, 0.3, 1.2, 0.1);
                }
                default -> { }
            }
        }

        private void set(ServerLevel level, BlockPos p, BlockState s) { level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }

        private void cloth(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at) {
            SEEN.remove(bell);
            ShopWorld.get(level).setDirty();
            level.playSound(null, at, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.2f, 0.8f);
        }

        private void cry(ServerLevel level, ShopWorld.VillageEntry v) {
            Gestures.play(level, me, Gesture.WAVE);
            Ambience.say(level, me, 1.4f);
            Downpours.now(level).filter(s -> s.since() < 0).ifPresent(s -> {
                Component says = Component.translatable("busybusiness.errand.says", Component.translatable(NAME), Component.translatable("busybusiness.sand.crier." + Sandstorms.level(s.storm())));
                for (ServerPlayer p : level.players()) if (p.distanceTo(me) < 64 && Downpours.tellOnce(p, v, s.storm())) p.sendSystemMessage(says);
            });
        }
    }

    /** How many times they have done a thing in this village: for the tests. */
    public static int done(BlockPos bell, String kind) { return DONE.getOrDefault(bell, Map.of()).getOrDefault(Kind.valueOf(kind), 0); }

    static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        return "windkeepers " + of(level, v).stream().map(x -> x.blockPosition().subtract(v.bell).toShortString() + " "
                + (tend(x, v).job == null ? "-" : tend(x, v).job.kind + " " + tend(x, v).job.at.subtract(v.bell).toShortString())).toList() + " done " + DONE.getOrDefault(v.bell, Map.of());
    }
}
