package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The people of the producers (Marc, 26 Dec): while the shops are open they stay in their building, each going round its
 * {@link Chores} (Marc, 29 Dec), now and then two at the same. At noon they sit down together to eat; in a breakdown they
 * stand round what has broken while one mends it; and they load the company's cart. One of them, always the same, is the
 * carrier: only that one goes out, with the sack ({@link Rounds}). On a holiday nobody works. Nothing is saved. The figures are a proposal.
 */
public final class Workers {
    private Workers() {}

    private static final int OPENS = 1000, CLOSES = 11000;
    /** They sit down to eat from the first to the second. */
    private static final int NOON = 5800, NOON_ENDS = 6800;
    /** How often it is looked up where the buildings are. */
    private static final int LOOK_AGAIN = 200;
    /** How often somebody gives a hand with what is for two, and sweeps between one round and the next. Not final for the game tests. */
    public static double together = 0.45;
    private static final double SWEEPS = 0.5;
    /** Whoever holds out a sack waits this long for the other to come. */
    private static final int WAITS = 20 * 8;
    /** Without getting there in this long, somewhere else; and outside, without getting nearer, they are put there. */
    private static final int TOO_LONG = 20 * 20, LOST = 20 * 45;

    private static final class Shift {
        final ServerLevel level;
        final BlockPos bell;
        final UUID company;
        BoundingBox building;
        boolean carrier;
        String type;
        /** Nothing works today. */
        boolean broken;
        BlockPos spot, look;
        /** Since when they go there, and until when they stay; 0 on the way. */
        long since, until;
        double nearest = Double.MAX_VALUE;
        long nearer;
        /** Whether they are being kept now, and not about something else. */
        boolean kept;
        Doing doing = Doing.NOTHING;
        Chores.Chore chore;
        /** How far they are in the round, or -1 before their first; and since when they are at the place. */
        int turn = -1;
        long there, tried;
        /** Who does it with them. */
        UUID mate;
        boolean sweeps, met;

        Shift(ServerLevel level, BlockPos bell, UUID company) {
            this.level = level;
            this.bell = bell;
            this.company = company;
        }
    }

    /** Besides the chores of the round: a hand to somebody, from hand to hand, sweeping, noon, a breakdown, the cart. */
    private enum Doing { NOTHING, CHORE, HELPS, HANDS_OVER, TAKES_IN, SWEEPS, EATS, MENDS, LOOKS_ON, FETCHES, LOADS }

    /** A company's cart waiting for its load: how many sacks more, and what to do with each. */
    private static final class Loading {
        final ServerLevel level;
        final Vec3 cart;
        final Runnable loaded;
        final Sack sack;
        int left;

        Loading(ServerLevel level, Vec3 cart, int left, Sack sack, Runnable loaded) {
            this.sack = sack;
            this.level = level;
            this.cart = cart;
            this.left = left;
            this.loaded = loaded;
        }
    }

    private record Company(BlockPos bell, String type) {}

    private static final Map<Company, Loading> LOADING = new HashMap<>();
    /** The buildings with their fires lit. */
    private static final Map<BoundingBox, ServerLevel> LIT = new HashMap<>();
    private static final Map<String, Integer> DONE = new TreeMap<>();

    private record Buildings(ServerLevel level, long at, Map<String, BoundingBox> boxes) {}

    private static final Map<UUID, Shift> SHIFTS = new HashMap<>();
    private static final Map<BlockPos, Buildings> BUILDINGS = new HashMap<>();

    /** Whether they are at work today at this hour: nobody calls them away for a walk or a purchase. */
    public static boolean isOnShift(UUID id) { return SHIFTS.containsKey(id) || Infirmary.isBusy(id); }

    /** In the books of a producer and at an hour of work, be their building there to be seen or not: they buy nothing then (Marc, 26 Dec). */
    static boolean isWorkingDay(ServerLevel level, ShopWorld.VillageEntry v, UUID id) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return isOnShift(id) || v != null && time >= OPENS && time < CLOSES && !v.producers.isHoliday()
                && v.producers.companies().stream().anyMatch(c -> v.producers.workers(c).stream().anyMatch(w -> w.id().equals(id)));
    }

    /** Whether they are kept in their building now. */
    static boolean isKept(UUID id) {
        Shift s = SHIFTS.get(id);
        return s != null && s.kept;
    }

    /** Going to another place of it: whatever their hands were at waits. */
    static boolean isGoing(UUID id) {
        Shift s = SHIFTS.get(id);
        return s != null && s.kept && s.until == 0;
    }

    /** The one of this company who takes the sack: the first in its books, as long as they work there. */
    public static boolean isCarrier(ShopWorld.VillageEntry v, UUID id) {
        return v.producers.companies().stream().anyMatch(c -> v.producers.workers(c).stream().findFirst().filter(w -> w.id().equals(id)).isPresent());
    }

    /** The carriers who are in their building with nothing on their hands, and the company of each. */
    static Map<Villager, UUID> readyCarriers(ServerLevel level, ShopWorld.VillageEntry v) {
        Map<Villager, UUID> out = new HashMap<>();
        SHIFTS.forEach((id, s) -> {
            if (s.level == level && s.carrier && s.kept && s.bell.equals(v.bell) && level.getEntity(id) instanceof Villager mc
                    && s.building.isInside(mc.blockPosition())) out.put(mc, s.company);
        });
        return out;
    }

    /** How many of this village are on their shift, and how many of those in their building. For the tests and the debug command. */
    public static int[] count(ServerLevel level, ShopWorld.VillageEntry v) {
        int[] n = new int[2];
        SHIFTS.forEach((id, s) -> {
            if (s.level != level || !s.bell.equals(v.bell) || level.getEntity(id) == null) return;
            n[0]++;
            if (s.building.isInside(level.getEntity(id).blockPosition())) n[1]++;
        });
        return n;
    }

    /** Those at work now in the same building, for each building: they can call to each other ({@link Ambience}). */
    public static java.util.Collection<List<Villager>> crews(ServerLevel level) {
        Map<UUID, List<Villager>> out = new HashMap<>();
        SHIFTS.forEach((id, s) -> {
            if (s.level == level && s.kept && level.getEntity(id) instanceof Villager mc && s.building.isInside(mc.blockPosition()))
                out.computeIfAbsent(s.company, k -> new ArrayList<>()).add(mc);
        });
        return out.values();
    }

    /** Those at work in this carrier's building besides them: one of these can call them ({@link Ambience#whistle}). */
    static List<Villager> mates(ServerLevel level, Villager carrier) {
        return crews(level).stream().filter(c -> c.contains(carrier)).findFirst().map(c -> c.stream().filter(mc -> mc != carrier).toList()).orElse(List.of());
    }

    /** The buildings with somebody at work in them now, and what is made in each. */
    static Map<BoundingBox, String> going(ServerLevel level) {
        Map<BoundingBox, String> out = new HashMap<>();
        SHIFTS.forEach((id, s) -> {
            if (s.level == level && s.kept && level.getEntity(id) instanceof Villager mc && s.building.isInside(mc.blockPosition())) out.put(s.building, s.type);
        });
        return out;
    }

    /** The cart of this company is before its door: whoever works there brings it so many sacks, from as soon as they are up. */
    public static void load(ServerLevel level, BlockPos bell, String type, Vec3 cart, int sacks, Runnable loaded) { load(level, bell, type, cart, sacks, Sack.USUAL, loaded); }

    static void load(ServerLevel level, BlockPos bell, String type, Vec3 cart, int sacks, Sack sack, Runnable loaded) {
        LOADING.put(new Company(bell, type), new Loading(level, cart, sacks, sack, loaded));
    }

    static void stopLoading(BlockPos bell, String type) { LOADING.remove(new Company(bell, type)); }

    /** Whether anybody who works there is about. */
    static boolean hasPeople(ServerLevel level, ShopWorld.VillageEntry v, String type) {
        return !v.producers.isHoliday() && v.producers.ofType(type).filter(c -> !v.producers.inBreakdown(c)).stream()
                .anyMatch(c -> v.producers.workers(c).stream().anyMatch(w -> level.getEntity(w.id()) instanceof Villager mc && mc.isAlive() && !mc.isBaby()));
    }

    /** How often each thing has been done, by company and what it is (for the game tests and the debug command). */
    public static Map<String, Integer> done() { return DONE; }

    /** Whether they have sat down to eat with the others. */
    static boolean isAtTable(UUID id) {
        Shift s = SHIFTS.get(id);
        return s != null && s.doing == Doing.EATS;
    }

    /** How many of this company sit eating now (for the game tests). */
    public static int seated(ServerLevel level) {
        return (int) SHIFTS.entrySet().stream().filter(e -> e.getValue().level == level && e.getValue().doing == Doing.EATS
                && level.getEntity(e.getKey()) instanceof Villager mc && mc.isPassenger()).count();
    }

    // ---------------------------------------------------------------- who is on

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        Set<UUID> on = new HashSet<>();
        LOADING.values().removeIf(l -> l.level.getServer() != level.getServer());
        if (time < CLOSES) {
            for (ShopWorld.VillageEntry v : world.villages.values()) {
                if (v.life == null || !level.isLoaded(v.bell) || v.producers.companies().isEmpty() || v.producers.isHoliday() || Pillagers.occupied(v) || Downpours.keepsHome(level, v) || Sweepers.isOn(level, v)) continue;
                Map<String, BoundingBox> boxes = buildings(level, v);
                for (ProducerCompany c : v.producers.companies()) {
                    BoundingBox box = boxes.get(c.type().id());
                    if (box == null || !level.isLoaded(box.getCenter()) || time < OPENS && !LOADING.containsKey(new Company(v.bell, c.type().id()))) continue;
                    boolean first = true;
                    for (var w : v.producers.workers(c)) {
                        boolean carrier = first;
                        first = false;
                        if (!(level.getEntity(w.id()) instanceof Villager mc) || !mc.isAlive() || mc.isBaby() || mc.isNoAi()) continue;
                        Shift s = SHIFTS.compute(w.id(), (id, old) -> old != null && old.level == level && old.company.equals(c.id()) ? old : new Shift(level, v.bell, c.id()));
                        s.building = box;
                        s.carrier = carrier;
                        s.type = c.type().id();
                        s.broken = v.producers.inBreakdown(c);
                        on.add(w.id());
                    }
                }
            }
        }
        SHIFTS.entrySet().removeIf(e -> {
            Shift s = e.getValue();
            if (s.level != level) return s.level.getServer() != level.getServer();
            if (on.contains(e.getKey())) return false;
            if (level.getEntity(e.getKey()) instanceof Villager mc) {
                drop(level, s, mc);
                if (s.kept) CustomerVisits.release(mc);
            }
            return true;
        });
        fires(level);
    }

    /** The ovens burn while somebody works there, and not in a breakdown. */
    private static void fires(ServerLevel level) {
        Set<BoundingBox> burn = new HashSet<>();
        SHIFTS.forEach((id, s) -> { if (s.level == level && s.kept && !s.broken) burn.add(s.building); });
        for (BoundingBox b : burn) if (LIT.put(b, level) == null) Chores.light(level, b, true);
        LIT.entrySet().removeIf(e -> {
            if (e.getValue() != level) return e.getValue().getServer() != level.getServer();
            if (burn.contains(e.getKey()) || !level.isLoaded(e.getKey().getCenter())) return false;
            Chores.light(level, e.getKey(), false);
            return true;
        });
        // One that breaks down before anybody has come in today, or was left lit when the game was closed.
        SHIFTS.values().stream().filter(s -> s.level == level && s.broken).map(s -> s.building).distinct().forEach(b -> Chores.light(level, b, false));
    }

    private static Map<String, BoundingBox> buildings(ServerLevel level, ShopWorld.VillageEntry v) {
        Buildings known = BUILDINGS.get(v.bell);
        long now = level.getGameTime();
        if (known != null && known.level == level && now >= known.at && now - known.at < LOOK_AGAIN) return known.boxes;
        Map<String, BoundingBox> boxes = new TreeMap<>();
        ProducerBuildings.placesOf(level, v).forEach((type, p) -> boxes.put(type, ProducerBuildings.box(p, type)));
        BUILDINGS.values().removeIf(b -> b.level.getServer() != level.getServer());
        BUILDINGS.put(v.bell, new Buildings(level, now, boxes));
        return boxes;
    }

    // ---------------------------------------------------------------- at work

    private static boolean isNoon(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return time >= NOON && time < NOON_ENDS;
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        SHIFTS.forEach((id, s) -> {
            if (s.level != level || !(level.getEntity(id) instanceof Villager mc)) return;
            ShopWorld.VillageEntry v = world.villages.get(s.bell);
            if (s.doing == Doing.EATS && s.until > 0 && !mc.isPassenger()) drop(level, s, mc); // made to get up
            if (s.doing == Doing.EATS && mc.isPassenger()) {
                if (isNoon(level) && v != null && v.life != null && mc.hurtTime == 0 && !Gestures.isScared(mc) && !Hazards.isFleeing(id)
                        && !Town.isGathered(v, id) && !CustomerVisits.isCustomer(id)) {
                    eats(level, s, mc);
                    return;
                }
                drop(level, s, mc);
            }
            boolean keeps = v != null && v.life != null && !Rounds.isBusy(id) && !Gestures.isScared(mc) && mc.hurtTime == 0 && Rounds.canGoOn(v, mc);
            if (keeps) keep(level, s, mc);
            else if (s.kept) {
                s.kept = false;
                drop(level, s, mc);
                if (!mc.isTrading()) CustomerVisits.release(mc);
            }
        });
    }

    /** They leave whatever they were at. */
    private static void drop(ServerLevel level, Shift s, Villager mc) {
        if (s.doing == Doing.EATS) Town.getUp(mc);
        if (s.doing != Doing.NOTHING && !Rounds.isBusy(mc.getUUID())) Gestures.stop(level, mc);
        s.doing = Doing.NOTHING;
        s.chore = null;
        s.mate = null;
        s.spot = null;
        s.until = 0;
    }

    private static void keep(ServerLevel level, Shift s, Villager mc) {
        long now = level.getGameTime();
        if (!s.kept) {
            s.kept = true;
            s.nearest = Double.MAX_VALUE;
            s.nearer = now;
        }
        boolean inside = s.building.isInside(mc.blockPosition()), carries = s.doing == Doing.FETCHES || s.doing == Doing.LOADS;
        boolean calledAway = !carries && now - s.since > 100 && (isWanted(s) || isNoon(level) != (s.doing == Doing.EATS)
                || !isNoon(level) && s.broken != (s.doing == Doing.MENDS || s.doing == Doing.LOOKS_ON));
        if (s.spot != null && s.until > 0 && now >= s.until) finish(level, s, mc);
        if (s.spot == null || calledAway || inside && s.until == 0 && now - s.since > TOO_LONG) {
            if (s.spot == null && now < s.tried + 20) return;
            s.tried = now;
            drop(level, s, mc);
            next(level, s, mc);
        }
        if (s.spot == null) return;
        if (s.until > 0) {
            CustomerVisits.hold(mc, s.spot, s.look);
            at(level, s, mc, now - s.there);
            return;
        }
        if (mc.position().closerThan(Vec3.atBottomCenterOf(s.spot), s.doing == Doing.EATS ? 0.6 : 0.95)) {
            arrive(level, s, mc);
            return;
        }
        if (!inside) {
            s.since = now;
            double left = Math.sqrt(s.spot.distToCenterSqr(mc.position()));
            if (left < s.nearest - 2) {
                s.nearest = left;
                s.nearer = now;
            } else if (now - s.nearer > LOST) { // as the keepers of the stalls
                mc.moveTo(Vec3.atBottomCenterOf(s.spot));
                mc.getNavigation().stop();
                s.nearest = Double.MAX_VALUE;
                s.nearer = now;
                return;
            }
        }
        switch (s.doing) {
            case CHORE, HANDS_OVER -> { if (s.chore.brings() != null) Gestures.hold(level, mc, s.chore.brings(), s.chore.brought()); }
            case LOADS -> {
                Loading l = LOADING.get(new Company(s.bell, s.type));
                Gestures.hold(level, mc, l == null ? Sack.USUAL : l.sack);
            }
            default -> { }
        }
        // A long way is not one they cannot get to the end of: the game would take their work block from them for it.
        mc.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        Lives.openDoors(level, mc);
        CustomerVisits.hold(mc, s.spot, s.look);
    }

    private static void arrive(ServerLevel level, Shift s, Villager mc) {
        long now = level.getGameTime();
        s.there = now;
        s.met = false;
        s.until = now + switch (s.doing) {
            case CHORE -> s.chore.ticks(level);
            case HELPS, HANDS_OVER, TAKES_IN -> WAITS; // until the other is there too
            case SWEEPS -> Gesture.SWEEP.ticks;
            case FETCHES -> Chores.FETCH.least();
            case LOADS -> 16;
            case EATS -> NOON_ENDS;
            case MENDS -> 20 * 40;
            default -> 20 * 15 + level.random.nextInt(20 * 20);
        };
        Shift other = s.mate == null ? null : SHIFTS.get(s.mate);
        if (s.doing == Doing.EATS) {
            BlockState under = level.getBlockState(s.spot);
            double low = under.isAir() ? 0 : Math.max(0, under.getCollisionShape(level, s.spot).max(Direction.Axis.Y));
            if (Town.sit(level, mc, s.spot, facing(s.spot, s.look), low)) did(s, "eats");
            else s.spot = null;
        } else if (s.doing == Doing.HELPS && other != null && other.chore != null && other.until > 0) s.until = Math.max(now + 1, other.until);
        else if (s.doing == Doing.CHORE && other != null && other.doing == Doing.HELPS && other.until > 0) other.until = s.until;
        at(level, s, mc, 0);
    }

    private static Direction facing(BlockPos from, BlockPos to) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (from.relative(d).equals(to)) return d;
        return Direction.NORTH;
    }

    /** One tick at the place. */
    private static void at(ServerLevel level, Shift s, Villager mc, long tick) {
        switch (s.doing) {
            case CHORE -> {
                hands(level, s, mc, s.chore.with(), s.chore.item());
                if (s.chore.goes() != null) s.chore.goes().on(level, mc, s.look, tick);
            }
            case FETCHES -> {
                hands(level, s, mc, Chores.FETCH.with(), Chores.FETCH.item());
                Chores.FETCH.goes().on(level, mc, s.look, tick);
            }
            case HELPS -> hands(level, s, mc, s.chore.helped(), s.chore.helper());
            case SWEEPS -> hands(level, s, mc, Gesture.SWEEP, Items.AIR);
            case LOADS -> hands(level, s, mc, Gesture.GIVE, Items.AIR);
            case MENDS -> {
                hands(level, s, mc, Gesture.HAMMER, Items.AIR);
                Chores.broken(level, mc, s.look, tick);
            }
            case LOOKS_ON -> {
                if (tick % 20 == 10 && level.random.nextInt(6) == 0 && Gestures.of(mc).isEmpty())
                    Gestures.play(level, mc, level.random.nextBoolean() ? Gesture.SHRUG : level.random.nextBoolean() ? Gesture.POINT : Gesture.TALK);
            }
            case HANDS_OVER -> {
                Shift other = SHIFTS.get(s.mate);
                if (!s.met && (other == null || other.doing != Doing.TAKES_IN || other.until == 0)) {
                    Gestures.hold(level, mc, s.chore.brings(), s.chore.brought());
                    if (other == null || other.doing != Doing.TAKES_IN) s.until = level.getGameTime();
                } else if (!s.met) {
                    // Both are there: out of these hands and into those.
                    long now = level.getGameTime();
                    s.met = other.met = true;
                    s.until = now + 24;
                    other.until = now + 80;
                    other.there = now;
                    Gestures.play(level, mc, Gesture.GIVE, 24, s.chore.brought());
                    did(s, "from hand to hand");
                }
            }
            case TAKES_IN -> {
                if (!s.met) {
                    if (level.getEntity(s.mate) instanceof Villager giver) CustomerVisits.look(mc, giver.blockPosition().above());
                } else if (tick < 16) {
                    if (tick <= 1) Gestures.play(level, mc, Gesture.GIVE, 16);
                    if (level.getEntity(s.mate) instanceof Villager giver) CustomerVisits.look(mc, giver.blockPosition().above());
                } else if (tick < 44) Gestures.hold(level, mc, s.chore.brings(), s.chore.brought());
                else {
                    hands(level, s, mc, Gesture.GIVE, s.chore.item());
                    s.chore.goes().on(level, mc, s.look, tick - 44);
                }
            }
            default -> { }
        }
    }

    /** Their hands go on with it until it is time; after a wave to somebody, again. */
    private static void hands(ServerLevel level, Shift s, Villager mc, Gesture gesture, Item item) {
        long now = level.getGameTime();
        Gesture doing = Gestures.of(mc).orElse(null);
        if (doing == gesture && now > s.there || doing != null && doing != Gesture.HOLD && doing != Gesture.CARRY && doing != gesture) return;
        int left = (int) (s.until - now);
        if (left > 0) Gestures.play(level, mc, gesture, left, item);
    }

    private static void did(Shift s, String what) { DONE.merge(s.type + " " + what, 1, Integer::sum); }

    /** The time of what they were at is over. */
    private static void finish(ServerLevel level, Shift s, Villager mc) {
        switch (s.doing) {
            case CHORE -> {
                did(s, s.chore.id());
                if (s.chore.done() != null) s.chore.done().on(level, mc, s.look, 0);
            }
            case HELPS -> did(s, "helps");
            case SWEEPS -> did(s, "sweeps");
            case MENDS -> did(s, "mends");
            case LOOKS_ON -> did(s, "looks on");
            case LOADS -> {
                Loading l = LOADING.get(new Company(s.bell, s.type));
                if (l != null && l.left > 0) {
                    l.left--;
                    did(s, "loads");
                    level.playSound(null, s.spot, net.minecraft.sounds.SoundEvents.BARREL_CLOSE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.6f, 0.8f);
                    l.loaded.run();
                    if (l.left == 0) LOADING.remove(new Company(s.bell, s.type), l);
                }
            }
            default -> { }
        }
        boolean toTheCart = s.doing == Doing.FETCHES;
        drop(level, s, mc);
        if (toTheCart) toTheCart(level, s, mc);
    }

    // ---------------------------------------------------------------- what next

    /** Whether the cart wants more sacks than are on their way. */
    private static boolean isWanted(Shift s) {
        Loading l = LOADING.get(new Company(s.bell, s.type));
        if (l == null || l.level != s.level || s.broken) return false;
        long coming = SHIFTS.values().stream().filter(o -> o.company.equals(s.company) && (o.doing == Doing.FETCHES || o.doing == Doing.LOADS)).count();
        return coming < l.left;
    }

    private static void go(ServerLevel level, Shift s, Doing doing, Chores.Chore chore, BlockPos spot, BlockPos look) {
        s.doing = doing;
        s.chore = chore;
        s.spot = spot;
        s.look = look;
        s.since = level.getGameTime();
        s.until = 0;
    }

    /** With the sack, to beside the cart. */
    private static void toTheCart(ServerLevel level, Shift s, Villager mc) {
        Loading l = LOADING.get(new Company(s.bell, s.type));
        if (l == null) return;
        BlockPos cart = BlockPos.containing(l.cart), best = null;
        for (BlockPos p : BlockPos.betweenClosed(cart.offset(-2, 0, -2), cart.offset(2, 0, 2))) {
            BlockPos q = CustomerVisits.standable(level, p.immutable());
            if (q == null || Vec3.atBottomCenterOf(q).subtract(l.cart).horizontalDistance() < 1.3 || isTaken(level, s, q)) continue;
            if (best == null || q.distToCenterSqr(mc.position()) < best.distToCenterSqr(mc.position())) best = q;
        }
        if (best != null) go(level, s, Doing.LOADS, null, best, cart.above());
    }

    private static void next(ServerLevel level, Shift s, Villager mc) {
        java.util.function.Predicate<BlockPos> taken = p -> isTaken(level, s, p);
        BlockPos from = mc.blockPosition();
        if (!s.building.isInside(from)) {
            BlockPos bench = bench(level, s, mc);
            from = bench == null ? null : beside(level, s, mc, bench);
            if (from == null) from = s.building.getCenter();
        }
        Set<BlockPos> floor = Chores.floor(level, s.building, from);
        if (floor.isEmpty()) return; // left to the game's own routine until there is
        if (isWanted(s)) {
            Chores.Place store = Chores.find(level, floor, Chores.FETCH.places(), taken);
            if (store != null) {
                go(level, s, Doing.FETCHES, Chores.FETCH, store.spot(), store.at());
                return;
            }
        }
        if (isNoon(level)) sitDown(level, s, floor, taken);
        else if (s.broken) roundTheBroken(level, s, floor, taken);
        else goRound(level, s, floor, taken);
        if (s.spot != null) return;
        // No room for anything: about the building, as before.
        List<BlockPos> free = floor.stream().filter(p -> !isTaken(level, s, p)).toList();
        if (free.isEmpty()) return;
        BlockPos spot = free.get(level.random.nextInt(free.size()));
        go(level, s, s.broken ? Doing.LOOKS_ON : Doing.SWEEPS, null, spot, spot.relative(Direction.Plane.HORIZONTAL.getRandomDirection(level.random)));
    }

    private static List<Shift> crew(Shift s) {
        return SHIFTS.values().stream().filter(o -> o != s && o.level == s.level && o.company.equals(s.company)).toList();
    }

    /** In rings of four, looking at each other. */
    private static void sitDown(ServerLevel level, Shift s, Set<BlockPos> floor, java.util.function.Predicate<BlockPos> taken) {
        for (Shift o : crew(s)) {
            if (o.doing != Doing.EATS) continue;
            BlockPos seat = Chores.otherSide(floor, o.look, taken);
            if (seat == null || seat.getY() != o.look.getY()) continue;
            go(level, s, Doing.EATS, null, seat, o.look);
            return;
        }
        BlockPos middle = null, centre = s.building.getCenter();
        double best = -1;
        for (BlockPos p : floor) {
            if (taken.test(p)) continue;
            int round = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) if (floor.contains(p.relative(d)) && !taken.test(p.relative(d))) round++;
            double worth = round - Math.sqrt(p.distSqr(centre)) * 0.05 + (level.getBlockState(p).isAir() ? 1 : 0);
            if (round == 0 || worth <= best) continue;
            best = worth;
            middle = p;
        }
        BlockPos seat = middle == null ? null : Chores.otherSide(floor, middle, taken);
        if (seat != null) go(level, s, Doing.EATS, null, seat, middle);
    }

    private static void eats(ServerLevel level, Shift s, Villager mc) {
        CustomerVisits.look(mc, s.look.above());
        if ((level.getGameTime() + mc.getId()) % 20 != 0 || Gestures.of(mc).isPresent()) return;
        int what = level.random.nextInt(10);
        if (what < 4) Gestures.play(level, mc, Gesture.EAT, Gesture.EAT.ticks, Items.BREAD);
        else if (what < 7) Gestures.play(level, mc, Gesture.TALK);
        else if (what == 7) Gestures.play(level, mc, Gesture.LAUGH);
    }

    private static void roundTheBroken(ServerLevel level, Shift s, Set<BlockPos> floor, java.util.function.Predicate<BlockPos> taken) {
        Shift mends = crew(s).stream().filter(o -> o.doing == Doing.MENDS).findFirst().orElse(null);
        if (mends == null) {
            Chores.Place p = Chores.find(level, floor, Chores.BREAKS.getOrDefault(s.type, List.of()), taken);
            if (p != null) go(level, s, Doing.MENDS, null, p.spot(), p.at());
            return;
        }
        List<BlockPos> near = floor.stream().filter(p -> !taken.test(p) && p.distSqr(mends.look) >= 4 && p.distSqr(mends.look) <= 14 && !p.closerThan(mends.spot, 1.2)).toList();
        if (!near.isEmpty()) go(level, s, Doing.LOOKS_ON, null, near.get(level.random.nextInt(near.size())), mends.look);
    }

    private static void goRound(ServerLevel level, Shift s, Set<BlockPos> floor, java.util.function.Predicate<BlockPos> taken) {
        List<Chores.Chore> round = Chores.of(s.type);
        if (round.isEmpty()) return;
        // Each begins at another point, so that all of it is seen at once.
        if (s.turn < 0) s.turn = crew(s).size() - 1;
        for (int i = 0; i < round.size(); i++) {
            s.turn++;
            if (s.turn % round.size() == 0 && !s.sweeps && level.random.nextDouble() < SWEEPS) {
                List<BlockPos> clear = floor.stream().filter(p -> !taken.test(p) && level.getBlockState(p).isAir()).toList();
                if (!clear.isEmpty()) {
                    BlockPos spot = clear.get(level.random.nextInt(clear.size()));
                    BlockPos side = Direction.Plane.HORIZONTAL.stream().map(spot::relative).filter(floor::contains).findFirst().orElse(spot.north());
                    s.sweeps = true;
                    s.turn--;
                    go(level, s, Doing.SWEEPS, null, spot, side);
                    return;
                }
            }
            s.sweeps = false;
            Chores.Chore c = round.get(s.turn % round.size());
            Chores.Place p = Chores.find(level, floor, c, taken);
            if (p == null) continue; // there is none of it in this building, or no room at it
            go(level, s, Doing.CHORE, c, p.spot(), p.at());
            withSomebody(level, s, floor);
            return;
        }
    }

    /** Now and then another of them leaves their own to give a hand, or takes what is brought from their hands. */
    private static void withSomebody(ServerLevel level, Shift s, Set<BlockPos> floor) {
        if (s.chore.helped() == null && !s.chore.stores() || level.random.nextDouble() >= together) return;
        Shift other = crew(s).stream().filter(o -> o.kept && o.until > 0 && o.mate == null && (o.doing == Doing.CHORE || o.doing == Doing.SWEEPS)
                && level.getEntity(idOf(o)) instanceof Villager x && s.building.isInside(x.blockPosition())).findFirst().orElse(null);
        if (other == null || !(level.getEntity(idOf(other)) instanceof Villager mc)) return;
        java.util.function.Predicate<BlockPos> taken = p -> p.equals(s.spot) || isTaken(level, other, p);
        BlockPos place = s.look;
        if (s.chore.stores()) {
            // The other goes to the chest; they come up behind with it.
            BlockPos chest = s.spot, giver = Chores.otherSide(floor, chest, p -> isTaken(level, s, p) || p.equals(place) || p.equals(other.spot));
            if (giver == null) return;
            Chores.Chore c = s.chore;
            drop(level, other, mc);
            go(level, s, Doing.HANDS_OVER, c, giver, chest.above());
            go(level, other, Doing.TAKES_IN, c, chest, place);
        } else {
            BlockPos side = Chores.otherSide(floor, place, taken);
            if (side == null) return;
            drop(level, other, mc);
            go(level, other, Doing.HELPS, s.chore, side, place);
        }
        other.mate = idOf(s);
        s.mate = idOf(other);
    }

    private static UUID idOf(Shift s) {
        for (var e : SHIFTS.entrySet()) if (e.getValue() == s) return e.getKey();
        return null;
    }

    /** Their own work block or, if they have none here, the nearest in the building. */
    private static BlockPos bench(ServerLevel level, Shift s, Villager mc) {
        BlockPos own = mc.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
        if (own != null && s.building.isInside(own)) return own;
        BlockPos middle = s.building.getCenter();
        int reach = Math.max(s.building.getXSpan(), s.building.getZSpan());
        return level.getPoiManager().findAll(mc.getVillagerData().getProfession().heldJobSite(), s.building::isInside, middle, reach, PoiManager.Occupancy.ANY)
                .min(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(mc.position()))).orElse(null);
    }

    private static BlockPos beside(ServerLevel level, Shift s, Villager mc, BlockPos bench) {
        BlockPos best = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, bench.relative(d));
            if (p == null || !s.building.isInside(p) || p.getY() > bench.getY() || Elbows.isBench(level, p.below()) || isTaken(level, s, p)) continue;
            if (best == null || p.distToCenterSqr(mc.position()) < best.distToCenterSqr(mc.position())) best = p;
        }
        return best;
    }

    private static boolean isTaken(ServerLevel level, Shift mine, BlockPos p) {
        for (Shift s : SHIFTS.values()) if (s != mine && s.level == level && (p.equals(s.spot) || s.doing == Doing.EATS && p.equals(s.look))) return true;
        return false;
    }
}
