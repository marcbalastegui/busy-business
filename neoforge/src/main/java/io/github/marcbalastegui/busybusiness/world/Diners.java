package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The people who eat at the eating house (Marc, 26 Dec): they come in, order at the counter and pay, take their dish to a
 * table, sit down, eat and go. The food and the money are real ({@code Stores.eat}); how many come and how long they
 * take is a proposal. Nothing of this is saved: after a restart whoever was eating is back in the street.
 */
public final class Diners {
    private Diners() {}

    /** The hours, in ticks of the day: from ten in the morning to half past seven. */
    static final int OPENS = 4000, CLOSES = 13500;
    /** Lunch and dinner: then somebody sets out this often a second; at other times, this often. */
    private static final int LUNCH = 5000, LUNCH_OVER = 8000, DINNER = 11000;
    private static final double AT_MEALTIMES = 0.3, OTHERWISE = 0.08;
    /** With a player this near there is somebody to see it, and people come from this far. */
    private static final double SEEN = 64, FROM = 72;
    /** From the order to the dish, and until they leave the counter; how long they eat; without getting nearer, they give up. */
    private static final int COOKS = 70, TAKES = 95, EATS = 900, EATS_MORE = 500, STUCK = 400, WAITS = 600;
    private static final int BITE = 80;
    private static final double SIT_FROM = 1.8, STOOL = 0.5;

    private enum Stage { COMING, ORDERING, TO_THE_TABLE, EATING }

    private static final class Diner {
        final UUID id;
        final TavernLife.Place seat;
        final BlockPos order;
        Stage stage = Stage.COMING;
        long since, until;
        double nearest = Double.MAX_VALUE;
        Item dish;
        Display.ItemDisplay plate;

        Diner(UUID id, TavernLife.Place seat, BlockPos order, long now) {
            this.id = id;
            this.seat = seat;
            this.order = order;
            this.since = now;
        }

        void next(Stage stage, long now) {
            this.stage = stage;
            since = now;
            nearest = Double.MAX_VALUE;
        }
    }

    private static final class Room {
        final ServerLevel level;
        final List<Diner> diners = new ArrayList<>();
        /** Who could not get there, and until when they do not try again. */
        final Map<UUID, Long> lost = new HashMap<>();

        Room(ServerLevel level) { this.level = level; }
    }

    private static final Map<BlockPos, Room> ROOMS = new HashMap<>();
    /** Meals eaten to the end in sight of somebody, since the game started. */
    private static int eaten;

    /** Whether they are at the eating house, or on their way. */
    public static boolean isHere(UUID id) {
        for (Room r : ROOMS.values()) for (Diner x : r.diners) if (x.id.equals(id)) return true;
        return false;
    }

    /** How many sit at a table with their dish now, and how many have got up from it (for the game tests). */
    public static int seated(BlockPos bell) {
        Room r = ROOMS.get(bell);
        return r == null ? 0 : (int) r.diners.stream().filter(x -> x.stage == Stage.EATING).count();
    }

    /** Who is there and what they are at, for the game tests. */
    public static String report(ServerLevel level, ShopWorld.VillageEntry v) {
        LocalStore s = v.life.stores().eatery().orElse(null);
        if (s == null) return "nobody keeps it";
        Room r = ROOMS.get(v.bell);
        var cook = s.keeper() == null ? null : level.getEntity(s.keeper());
        return "the cook " + (cook == null ? "is not there" : "at " + cook.blockPosition().toShortString() + (Neighbours.isOnDuty(s.keeper()) ? " on duty" : " not on duty"))
                + ", place " + Premises.standOf(v, s).map(x -> x.spot().toShortString()).orElse("none") + ", open " + Neighbours.isOpen(level, v, s) + ", prices " + s.shop().prices() + ", goods " + s.shop().storedGoods().stream().map(s.shop()::stockOf).toList()
                + ", seats " + seats(v.town.eatery).stream().filter(p -> TavernLife.isStool(level, p.at())).count() + ", would eat " + v.village.villagers().stream().filter(x -> v.life.stores().wouldEat(s, x.id())).count()
                + (r == null ? ", nobody came" : ", there " + r.diners.stream().map(x -> x.stage + "").toList() + ", lost " + r.lost.size());
    }

    /** Whether somebody is ordering, or about to. */
    static boolean isOrdering(BlockPos bell) {
        Room r = ROOMS.get(bell);
        return r != null && r.diners.stream().anyMatch(x -> x.stage == Stage.ORDERING);
    }

    public static int eaten() { return eaten; }

    /** What the cook makes of it. */
    static Item dish(Item what) {
        return what == Items.BEEF ? Items.COOKED_BEEF : what == Items.POTATO ? Items.BAKED_POTATO : what == Items.CARROT ? Items.RABBIT_STEW
                : what == Items.PORKCHOP ? Items.COOKED_PORKCHOP : what == Items.CHICKEN ? Items.COOKED_CHICKEN : what == Items.MUTTON ? Items.COOKED_MUTTON
                : what == Items.COD ? Items.COOKED_COD : what == Items.SALMON ? Items.COOKED_SALMON : what;
    }

    /** The tables' seats. */
    static List<TavernLife.Place> seats(Town.Place p) {
        List<TavernLife.Place> out = new ArrayList<>();
        TownDesign d = p.design();
        for (int i = 0; d != null && d.spots().containsKey("seat" + i); i++) {
            out.add(new TavernLife.Place(p.spot("seat" + i, 0, 0, 0), p.facing("seat" + i, Direction.NORTH), true, i / 2));
        }
        return out;
    }

    // ---------------------------------------------------------------- once a second: who comes

    static void tick(ServerLevel level, ShopWorld world) {
        ROOMS.values().removeIf(r -> r.level.getServer() != level.getServer());
        long now = level.getGameTime();
        int hour = (int) Math.floorMod(level.getDayTime(), 24000L);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.town.eatery == null) continue;
            LocalStore s = v.life.stores().eatery().orElse(null);
            Premises.Stand stand = s == null ? null : Premises.standOf(v, s).orElse(null);
            if (stand == null || !level.isLoaded(stand.spot()) || Pillagers.occupied(v) || Firefighters.burnsIn(v, v.town::isPremises)
                    || level.getNearestPlayer(stand.spot().getX(), stand.spot().getY(), stand.spot().getZ(), SEEN, false) == null) continue;
            if (!Neighbours.isOnDuty(s.keeper())) continue;
            boolean mealtime = hour >= LUNCH && hour < LUNCH_OVER || hour >= DINNER;
            if (level.random.nextDouble() >= (mealtime ? AT_MEALTIMES : OTHERWISE)) continue;
            Room r = ROOMS.computeIfAbsent(v.bell, k -> new Room(level));
            r.lost.values().removeIf(t -> now >= t);
            come(r, v, s, stand, now);
        }
    }

    private static void come(Room r, ShopWorld.VillageEntry v, LocalStore s, Premises.Stand stand, long now) {
        ServerLevel level = r.level;
        BlockPos order = stand.queue().stream().map(p -> CustomerVisits.standable(level, p)).filter(java.util.Objects::nonNull)
                .filter(p -> r.diners.stream().noneMatch(x -> x.stage.ordinal() <= Stage.ORDERING.ordinal() && x.order.equals(p))).findFirst().orElse(null);
        List<TavernLife.Place> free = seats(v.town.eatery).stream().filter(p -> TavernLife.isStool(level, p.at()) && !Town.isTaken(level, p.at())
                && r.diners.stream().noneMatch(x -> x.seat.at().equals(p.at()))).toList();
        if (order == null || free.isEmpty()) return;
        List<Villager> who = level.getEntitiesOfClass(Villager.class, new AABB(stand.spot()).inflate(FROM, 24, FROM),
                mc -> !r.lost.containsKey(mc.getUUID()) && Rounds.isFree(v, mc) && v.life.stores().wouldEat(s, mc.getUUID()));
        if (who.isEmpty()) return;
        // Half of the times beside somebody, to talk.
        List<TavernLife.Place> beside = free.stream().filter(p -> r.diners.stream().anyMatch(x -> x.seat.table() == p.table())).toList();
        List<TavernLife.Place> from = beside.isEmpty() || level.random.nextBoolean() ? free : beside;
        r.diners.add(new Diner(Neighbours.oneWithTime(level, v, who).getUUID(), from.get(level.random.nextInt(from.size())), order, now));
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (var e : List.copyOf(ROOMS.entrySet())) {
            Room r = e.getValue();
            if (r.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            LocalStore s = v == null || v.life == null ? null : v.life.stores().eatery().orElse(null);
            Premises.Stand stand = s == null ? null : Premises.standOf(v, s).orElse(null);
            boolean burns = stand != null && Firefighters.burnsIn(v, v.town::isPremises);
            for (Diner x : List.copyOf(r.diners)) {
                Villager mc = level.getEntity(x.id) instanceof Villager m ? m : null;
                if (stand == null || burns || mc == null || !stays(r, v, s, stand, x, mc)) leave(r, x, mc);
            }
            if (stand == null) ROOMS.remove(e.getKey());
        }
    }

    /** One tick of one of them. False: they go. */
    private static boolean stays(Room r, ShopWorld.VillageEntry v, LocalStore s, Premises.Stand stand, Diner x, Villager mc) {
        ServerLevel level = r.level;
        long now = level.getGameTime(), t = now - x.since;
        var brain = mc.getBrain();
        if (!mc.isAlive() || mc.isSleeping() || Hazards.isFleeing(x.id) || brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE)
                || brain.isActive(Activity.RAID) || !TavernLife.isStool(level, x.seat.at())) return false;
        BlockPos counter = x.order.relative(stand.front().getOpposite());
        Villager cook = level.getEntity(s.keeper() == null ? x.id : s.keeper()) instanceof Villager c && c != mc ? c : null;
        switch (x.stage) {
            case COMING -> {
                CustomerVisits.hold(mc, x.order, counter);
                if (mc.position().closerThan(Vec3.atBottomCenterOf(x.order), 0.8)) x.next(Stage.ORDERING, now);
                else return gets(r, x, mc, x.order, now);
            }
            case ORDERING -> {
                CustomerVisits.hold(mc, x.order, counter);
                boolean served = cook != null && Neighbours.isOnDuty(cook.getUUID()) && !StoreTrade.isBusy(s.id());
                if (x.dish == null && !served) { // the cook is out, or busy with a player
                    x.until += 1;
                    return x.until < WAITS;
                }
                t -= x.until;
                if (t == 10) {
                    Gestures.play(level, mc, Gesture.POINT, 40);
                    Gestures.play(level, cook, Gesture.WORK, COOKS - 15, Items.BOWL);
                    level.playSound(null, cook.blockPosition(), SoundEvents.SMOKER_SMOKE, SoundSource.BLOCKS, 0.8f, 1f);
                } else if (x.dish == null && t >= COOKS) {
                    if (!pay(level, v, s, x, mc)) return false;
                    Gestures.play(level, cook, Gesture.GIVE, 30, x.dish);
                } else if (t >= TAKES) x.next(Stage.TO_THE_TABLE, now);
            }
            case TO_THE_TABLE -> {
                Gestures.hold(level, mc, Gesture.HOLD, x.dish);
                Vec3 at = Vec3.atBottomCenterOf(x.seat.at());
                if (mc.position().closerThan(at, SIT_FROM)) {
                    if (!Town.sit(level, mc, x.seat.at(), x.seat.looks(), STOOL)) return false;
                    Gestures.stop(level, mc);
                    x.next(Stage.EATING, now);
                    x.until = now + EATS + level.random.nextInt(EATS_MORE);
                    Direction looks = x.seat.looks();
                    x.plate = Neighbours.display(level, new ItemStack(x.dish), Vec3.atBottomCenterOf(x.seat.at().relative(looks)).add(looks.getStepX() * -0.22, 1.06, looks.getStepZ() * -0.22), looks.getOpposite());
                } else {
                    Rounds.walk(mc, TavernLife.beside(level, x.seat), 0);
                    return gets(r, x, mc, x.seat.at(), now);
                }
            }
            case EATING -> {
                if (!mc.isPassenger()) return false;
                CustomerVisits.look(mc, x.seat.at().relative(x.seat.looks()).above());
                if (now >= x.until) {
                    eaten++;
                    return false;
                }
                bite(r, x, mc, t);
            }
        }
        return true;
    }

    /** Whether they still get nearer. */
    private static boolean gets(Room r, Diner x, Villager mc, BlockPos to, long now) {
        double left = mc.position().distanceTo(Vec3.atBottomCenterOf(to));
        if (left < x.nearest - 1 || now < x.since) {
            x.nearest = left;
            x.since = now;
        }
        if (now - x.since <= STUCK) return true;
        r.lost.put(x.id, now + 3600);
        return false;
    }

    /** What there is today, for its price: said over their head, as at any counter. */
    private static boolean pay(ServerLevel level, ShopWorld.VillageEntry v, LocalStore s, Diner x, Villager mc) {
        Vec3 head = mc.position().add(0, mc.getBbHeight() + 0.6, 0);
        var dish = v.life.stores().eat(s, x.id, Analyst.clock(level));
        if (dish.isEmpty()) {
            Labels.show(level, head, Component.translatable("busybusiness.label.left_empty").withStyle(ChatFormatting.RED));
            Gestures.play(level, mc, Gesture.SHRUG);
            return false;
        }
        ShopWorld.get(level).setDirty();
        x.dish = dish(ShopService.item(dish.get().good()));
        Labels.show(level, head, Component.translatable("busybusiness.label.bought", 1, x.dish.getDescription(), Money.format(dish.get().cents())).withStyle(ChatFormatting.GREEN));
        level.playSound(null, x.order, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.4f);
        Gestures.play(level, mc, Gesture.GIVE, TAKES - COOKS, Items.EMERALD);
        return true;
    }

    private static void bite(Room r, Diner x, Villager mc, long t) {
        ServerLevel level = r.level;
        if (t % BITE == 20) {
            Villager mate = r.diners.stream().filter(y -> y != x && y.stage == Stage.EATING && y.seat.table() == x.seat.table())
                    .map(y -> level.getEntity(y.id)).filter(Villager.class::isInstance).map(Villager.class::cast).findFirst().orElse(null);
            if (mate != null && level.random.nextInt(4) == 0) {
                Gestures.play(level, mc, Gesture.TALK);
                Ambience.say(level, mc, 0.4f);
            } else Gestures.play(level, mc, Gesture.EAT, 60, x.dish);
        } else if (Gestures.of(mc).filter(g -> g == Gesture.EAT).isPresent() && t % BITE > 30 && t % 8 == 0) {
            Vec3 at = mc.getEyePosition().add(mc.getLookAngle().scale(0.45)).add(0, -0.25, 0);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(x.dish)), at.x, at.y, at.z, 2, 0.08, 0.05, 0.08, 0.02);
        }
    }

    private static void leave(Room r, Diner x, Villager mc) {
        r.diners.remove(x);
        if (x.plate != null) x.plate.discard();
        if (mc == null) return;
        if (x.stage.ordinal() >= Stage.TO_THE_TABLE.ordinal()) Gestures.stop(r.level, mc);
        TavernLife.rise(r.level, mc, x.seat);
        if (!mc.isSleeping()) CustomerVisits.release(mc);
    }

    /** The stool here, if it is one of an eating house: a player may sit there too. */
    static Optional<Direction> stoolAt(ServerLevel level, BlockPos at) {
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.town.eatery == null || !v.town.isPremises(at)) continue;
            for (TavernLife.Place p : seats(v.town.eatery)) if (p.at().equals(at)) return Optional.of(p.looks());
        }
        return Optional.empty();
    }
}
