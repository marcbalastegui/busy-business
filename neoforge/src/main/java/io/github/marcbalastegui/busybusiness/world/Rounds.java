package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The neighbours have things to do (DESIGN.md 6, "VIDA"): they take a present to a relative, carry a sack from their
 * work to a stall of the market, take home what they bought, and stop to talk in the street. Only what is seen: no
 * goods or money move here, the village's days go on in the core. Nothing is saved: after a restart they go back to
 * their routine.
 */
public final class Rounds {
    private Rounds() {}

    public enum Kind { VISIT, SACK, HOME, CHAT, BROWSE, READ, PRAY }

    /** Switched off to compare. */
    public static boolean enabled = true;

    /** Hours of the day (ticks) in which they set out; what is under way ends a little later, before the evening. */
    private static final int FROM = 1000, UNTIL = 10000, ALL_BACK = 10900;
    /** They set out within this distance of a player, and go no further than this. */
    private static final double NEAR_PLAYER = 40, REACH = 72;
    /** One on the way for so many neighbours, and no more than so many; the same for those who talk. */
    private static final int ONE_IN = 15, AT_MOST = 6;
    /** Chance each second that somebody sets out, or stops to talk, in a village with room for it. */
    private static final double SET_OUT = 0.25, STOP = 0.2;
    /** How long the same neighbour stays at their own things afterwards, in ticks. */
    private static final int REST = 20 * 90;
    /** How near two have to be to stop and talk, and how near they stand. */
    private static final double MEET = 7, FACE = 2.4;
    private static final int TURN = 50;
    /** Not getting any nearer for this long: behind a stall with its keeper in the way, or for good. */
    private static final int BLOCKED = 60, STUCK = 400;
    /** To a place and not to somebody, they may be longer without getting nearer: out of a yard, or round to the street door of a house. */
    private static final int STUCK_ON_THE_WAY = 900;
    /** Units in a sack; how soon somebody goes when a stall has run short (one second in so many). */
    private static final int SACKFUL = 16, SHORT_ONE_IN = 4;
    /**
     * Out for a walk with somewhere to go (Marc, 25 Dec: they wandered about with no purpose): to look at the stalls, to
     * read the board of the town hall, to say a prayer. One neighbour in so many at a time, and no more than so many; on
     * market day half the village is in the market, and they come from further. The figures are a proposal.
     */
    private static final int OUT_ONE_IN = 8, OUT_AT_MOST = 9, MARKET_ONE_IN = 2, MARKET_AT_MOST = 34, MARKET_REST = 20 * 12;
    private static final double GO_OUT = 0.35, MARKET_NEAR = 80, BUYS = 0.6;

    /** What the carriers have not brought by this hour comes by itself. */
    private static final int THE_REST = 8000;
    /** Of a carrier with nothing asked for, one second in so many they go all the same; and the stalls of one trip. */
    private static final int STALLS_A_TRIP = 3;
    /** Late, and this long without getting nearer: they leave it. */
    private static final int NEARLY = 20 * 10;

    private static final Item[] PRESENTS = {Items.BREAD, Items.COOKIE, Items.APPLE, Items.PUMPKIN_PIE, Items.POPPY, Items.OXEYE_DAISY};

    private static final class Round {
        final Kind kind;
        final ServerLevel level;
        final BlockPos bell;
        final UUID who, other;
        /** Where to, when it is a place. */
        BlockPos to;
        final Item with;
        final long giveUp;
        /** Game time at which they met, or -1 on the way. */
        long met = -1;
        /** Where to stand there. */
        BlockPos stand;
        long until;
        int turn = -1;
        /** Looking round the market on its day: soon out again. */
        boolean market;
        /** Whose goods are in the sack: a company's or a villager's own. Null if it is not for a stall. */
        UUID maker;
        /** The store it is for, and the units in it, by which it is big or small. */
        UUID store;
        int units;
        Sack sack = Sack.USUAL;
        /** How many stalls they have been to with this sack, this one too. */
        int stalls = 1;
        /** What they take home from there, if anything. */
        Item bought;
        /** The chest of their house, to put it away in. */
        BlockPos chest;
        /** The nearest they have got, and since when. */
        double nearest = Double.MAX_VALUE;
        long since;

        Round(Kind kind, ServerLevel level, BlockPos bell, UUID who, UUID other, BlockPos to, Item with, double far) {
            this.kind = kind;
            this.level = level;
            this.bell = bell;
            this.who = who;
            this.other = other;
            this.to = to;
            this.stand = to;
            this.with = with;
            // Well over what the walk should take: the streets go round the houses.
            this.giveUp = level.getGameTime() + 400 + (long) (far * 35);
        }
    }

    private static final List<Round> ROUNDS = new ArrayList<>();
    private static final Map<UUID, Long> RESTING = new HashMap<>();
    private static final Map<Kind, int[]> COUNT = new EnumMap<>(Kind.class);

    /** Whether this villager is about something of their own. */
    public static boolean isBusy(UUID id) {
        if (Dealer.isOut(id) || Hazards.isFleeing(id) || Downpours.isBusy(id) || Sweepers.isBusy(id) || Diners.isHere(id)) return true;
        for (Round r : ROUNDS) if (r.who.equals(id) || id.equals(r.other)) return true;
        return false;
    }

    /** How many of a kind have been finished since the game started, and how many were given up. */
    public static int[] count(Kind kind) { return COUNT.computeIfAbsent(kind, k -> new int[2]).clone(); }

    // ---------------------------------------------------------------- setting out

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime(), time = Math.floorMod(level.getDayTime(), 24000L);
        RESTING.values().removeIf(t -> now >= t || t > now + REST);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null) continue;
            boolean about = enabled && level.isLoaded(v.bell) && !Pillagers.occupied(v) && level.players().stream()
                    .anyMatch(p -> !p.isSpectator() && p.blockPosition().closerThan(v.bell, ShopService.radius(v) + NEAR_PLAYER));
            v.life.stores().setByCarrier(about);
            if (!v.life.stores().isWaiting() || about && time < THE_REST && !level.isRaining() && !v.producers.isHoliday()) continue;
            if (v.life.stores().all().stream().anyMatch(s -> StoreTrade.isBusy(s.id()))) continue; // not under a player's hands
            v.life.stores().bringTheRest();
            world.setDirty();
        }
        if (!enabled || time < FROM || time >= UNTIL || level.isRaining()) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || Pillagers.occupied(v)) continue;
            int room = Math.min(AT_MOST, 1 + v.life.people().size() / ONE_IN);
            if (!v.producers.companies().isEmpty()) carriers(level, world, v);
            else if (level.random.nextInt(SHORT_ONE_IN) == 0) sack(level, world, v);
            boolean goes = level.random.nextDouble() < SET_OUT && under(level, v, false) < room;
            boolean stops = level.random.nextDouble() < STOP && under(level, v, true) < room;
            boolean market = v.life.isMarketDay(ShopService.today(v));
            int people = v.life.people().size();
            int most = market ? Math.min(MARKET_AT_MOST, 2 + people / MARKET_ONE_IN) : Math.min(OUT_AT_MOST, 1 + people / OUT_ONE_IN);
            boolean out = outNow(level, v) < most && (market || level.random.nextDouble() < GO_OUT);
            if (!goes && !stops && !out) continue;
            List<Villager> free = free(level, v, market ? MARKET_NEAR : NEAR_PLAYER);
            if (out && !free.isEmpty()) goOut(level, world, v, Neighbours.oneWithTime(level, v, free), market);
            if (goes && v.producers.companies().isEmpty() && level.random.nextInt(3) == 0 && sack(level, world, v)) goes = false;
            if (free.isEmpty()) continue;
            if (goes) visit(level, v, free.get(level.random.nextInt(free.size())));
            if (stops) chat(level, v, free.get(level.random.nextInt(free.size())), free);
        }
    }

    private static long under(ServerLevel level, ShopWorld.VillageEntry v, boolean talking) {
        return ROUNDS.stream().filter(r -> r.level == level && r.bell.equals(v.bell) && !isOuting(r.kind)
                && (r.kind == Kind.CHAT) == talking).count();
    }

    private static boolean isOuting(Kind k) { return k == Kind.BROWSE || k == Kind.READ || k == Kind.PRAY; }

    /** How many of the village are out to look at something now. */
    public static long outNow(ServerLevel level, ShopWorld.VillageEntry v) {
        return ROUNDS.stream().filter(r -> r.level == level && r.bell.equals(v.bell) && isOuting(r.kind)).count();
    }

    /** A place to go: where to stand, what to look at, and what is sold there, if anything. */
    private record Sight(Kind kind, BlockPos stand, BlockPos look, Item sold) {}

    /** Sends them to look at something. Public for the tests. */
    public static boolean goOut(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, Villager mc, boolean market) {
        if (isBusy(mc.getUUID())) return false;
        List<Sight> stalls = stalls(level, world, v), all = new ArrayList<>(stalls);
        if (!market || stalls.isEmpty()) {
            if (v.town.hasHall()) {
                for (BlockPos board : List.of(v.town.board(), v.town.calendar())) {
                    if (!level.isLoaded(board)) continue;
                    for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) { // before it, in the street
                        BlockPos stand = CustomerVisits.standable(level, board.relative(d).atY(v.town.hallDoor().getY()));
                        if (stand == null || !level.canSeeSky(stand.above())) continue;
                        all.add(new Sight(Kind.READ, stand, board, null));
                        break;
                    }
                }
            }
            if (v.town.hasTemple()) {
                for (BlockPos pew : v.town.pews()) {
                    if (level.isLoaded(pew)) all.add(new Sight(Kind.PRAY, pew, v.town.priestSpot().above(), null));
                }
            }
        }
        all.removeIf(s -> !s.stand.closerThan(mc.blockPosition(), REACH) || s.stand.closerThan(mc.blockPosition(), 3)
                || ROUNDS.stream().anyMatch(r -> r.level == level && s.stand.equals(r.stand)));
        if (all.isEmpty()) return false;
        // The kind first: a temple has more pews than the market stalls.
        List<Kind> kinds = all.stream().map(Sight::kind).distinct().toList();
        Kind kind = kinds.get(level.random.nextInt(kinds.size()));
        List<Sight> of = all.stream().filter(s -> s.kind == kind).toList();
        Sight s = of.get(level.random.nextInt(of.size()));
        Round r = new Round(kind, level, v.bell, mc.getUUID(), null, s.look, Items.AIR, Math.sqrt(s.stand.distSqr(mc.blockPosition())));
        r.stand = s.stand;
        r.market = market;
        if (s.sold != null && level.random.nextDouble() < BUYS) r.bought = s.sold;
        return ROUNDS.add(r);
    }

    /** Before every stall that is open. At a neighbour's they only look on from the end: its customers queue in front. */
    private static List<Sight> stalls(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        List<Sight> out = new ArrayList<>();
        if (v.market == null) return out;
        for (CustomerVisits.Counter c : Neighbours.counters(level, world)) {
            if (v.bell.equals(c.bell()) && c.queue().size() > 2) out.add(new Sight(Kind.BROWSE, c.queue().get(2), c.pos().above(), null));
        }
        v.market.vendors.forEach((stall, shop) -> {
            var lots = StoreTrade.lots(shop);
            for (BlockPos p : v.market.queue(stall)) {
                BlockPos stand = CustomerVisits.standable(level, p);
                if (stand != null) out.add(new Sight(Kind.BROWSE, stand, v.market.counter(stall, 1).above(),
                        lots.isEmpty() ? null : ShopService.item(lots.get(level.random.nextInt(lots.size())).good())));
            }
        });
        return out;
    }

    /** The neighbours a player can see who have nothing better to do. */
    private static List<Villager> free(ServerLevel level, ShopWorld.VillageEntry v) { return free(level, v, NEAR_PLAYER); }

    private static List<Villager> free(ServerLevel level, ShopWorld.VillageEntry v, double near) {
        Map<UUID, Villager> out = new java.util.LinkedHashMap<>();
        for (var p : level.players()) {
            if (p.isSpectator() || !p.blockPosition().closerThan(v.bell, ShopService.radius(v) + NEAR_PLAYER)) continue;
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(p.blockPosition()).inflate(near, 16, near))) {
                if (isFree(v, mc)) out.put(mc.getUUID(), mc);
            }
        }
        return new ArrayList<>(out.values());
    }

    /** Whether they have nothing better to do. Public for the tests. */
    public static boolean isFree(ShopWorld.VillageEntry v, Villager mc) {
        return !RESTING.containsKey(mc.getUUID()) && !Neighbours.isKeeper(v, mc.getUUID()) && canLeave(v, mc);
    }

    /** For what the whole village goes to: whoever is only out for a walk, or back from one, can come too. */
    static boolean isAvailable(ShopWorld.VillageEntry v, Villager mc) {
        if (Neighbours.isKeeper(v, mc.getUUID())) return false;
        return canLeave(v, mc) || !Dealer.isOut(mc.getUUID()) && canGoOn(v, mc)
                && ROUNDS.stream().anyMatch(r -> r.who.equals(mc.getUUID()) && isOuting(r.kind));
    }

    static void callAway(Villager mc) { ROUNDS.removeIf(r -> r.who.equals(mc.getUUID()) && isOuting(r.kind)); }

    /** Asked to make way: talk and looking about are over. False if they have something to do there, such as a sack to leave. */
    static boolean leavesOff(Villager mc) {
        for (Round r : ROUNDS) {
            if ((r.who.equals(mc.getUUID()) || mc.getUUID().equals(r.other)) && r.kind != Kind.CHAT && !isOuting(r.kind)) return false;
        }
        for (Round r : List.copyOf(ROUNDS)) if (r.who.equals(mc.getUUID()) || mc.getUUID().equals(r.other)) end(r, mc, null, false);
        return !isBusy(mc.getUUID());
    }

    /** Whatever errand they were on, it is over: they run home. */
    static void dropAll(Villager mc) {
        for (Round r : List.copyOf(ROUNDS)) {
            if (r.who.equals(mc.getUUID()) || mc.getUUID().equals(r.other)) end(r, mc, null, false);
        }
    }

    /** A grown neighbour who may leave what they are at: nobody waits for them at a desk. */
    static boolean canLeave(ShopWorld.VillageEntry v, Villager mc) {
        UUID id = mc.getUUID();
        return !mc.isBaby() && !mc.isNoAi() && !isBusy(id) && !Workers.isWorkingDay((ServerLevel) mc.level(), v, id) && canGoOn(v, mc) && !StaffService.hasTag(mc) && !holdsOffice(mc.getVillagerData().getProfession())
                && v.life.person(id).filter(p -> !p.isChild()).isPresent();
    }

    /** What calls them away from it, before setting out or on the way. */
    static boolean canGoOn(ShopWorld.VillageEntry v, Villager mc) {
        var brain = mc.getBrain();
        return mc.isAlive() && !mc.isSleeping() && !mc.isPassenger() && !mc.isTrading() && !v.moves.containsKey(mc.getUUID())
                && !brain.isActive(Activity.PANIC) && !brain.isActive(Activity.HIDE) && !brain.isActive(Activity.RAID)
                && !Hazards.isFleeing(mc.getUUID()) && !Town.isGathered(v, mc.getUUID()) && !CustomerVisits.isCustomer(mc.getUUID()) && !HorseRace.isWatching(mc.getUUID());
    }

    /** Whoever the player has to find at their desk stays there. */
    private static boolean holdsOffice(VillagerProfession t) {
        return t == ModContent.CLERK.get() || t == ModContent.BANKER.get() || t == ModContent.MAYOR.get() || t == ModContent.PEDDLER.get();
    }

    private static void visit(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        Person me = v.life.person(mc.getUUID()).orElseThrow();
        List<Villager> family = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (isFamily(me, p) && level.getEntity(p.id()) instanceof Villager x && !x.isBaby() && !isBusy(p.id()) && !Workers.isOnShift(p.id())
                    && !x.isNoAi() && canGoOn(v, x) && x.distanceTo(mc) > 6 && x.distanceTo(mc) < REACH) family.add(x);
        }
        if (!family.isEmpty()) visit(level, v, mc, family.get(level.random.nextInt(family.size())));
    }

    /** Sends one to see the other with a present. Public for the tests. */
    public static void visit(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, Villager other) {
        ROUNDS.add(new Round(Kind.VISIT, level, v.bell, mc.getUUID(), other.getUUID(), null,
                PRESENTS[level.random.nextInt(PRESENTS.length)], mc.distanceTo(other)));
    }

    private static boolean isFamily(Person a, Person b) {
        if (a.id().equals(b.id())) return false;
        return b.id().equals(a.partner()) || a.isChildOf(b.id()) || b.isChildOf(a.id())
                || a.parentA() != null && b.isChildOf(a.parentA()) || a.parentB() != null && b.isChildOf(a.parentB());
    }

    /** Who makes or grows things and could leave it for a while. They work far from the square, out of the player's sight. */
    private static List<Villager> makers(ServerLevel level, ShopWorld.VillageEntry v) {
        if (level.players().stream().noneMatch(p -> !p.isSpectator() && p.blockPosition().closerThan(v.bell, ShopService.radius(v) + NEAR_PLAYER)))
            return List.of();
        return level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v), 32, ShopService.radius(v)),
                mc -> makes(mc.getVillagerData().getProfession()) && level.isPositionEntityTicking(mc.blockPosition()) && isFree(v, mc));
    }

    private static boolean makes(VillagerProfession t) {
        return t == VillagerProfession.FARMER || t == ModContent.FARM_HAND.get() || t == ModContent.BAKER.get()
                || t == ModContent.QUARRYMAN.get() || t == VillagerProfession.FISHERMAN || t == VillagerProfession.BUTCHER;
    }

    private record Load(Villager who, UUID maker, CustomerVisits.Counter to) {}

    /**
     * A sack goes to an open stall, one at a time to each. In a village with producers only their carriers take them;
     * in one without, whoever makes things takes their own. First to a stall that has run short of what they have left
     * today, and what is in it is put on sale there; to one they have nothing left for, nobody goes.
     */
    private static boolean sack(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        List<CustomerVisits.Counter> open = openStalls(level, world, v);
        if (open.isEmpty()) return false;
        Map<Villager, UUID> from = new HashMap<>();
        makers(level, v).forEach(mc -> from.put(mc, mc.getUUID()));
        return sack(level, v, open, from) != null;
    }

    /** The open stalls nobody is taking a sack to. */
    private static List<CustomerVisits.Counter> openStalls(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        return Neighbours.counters(level, world).stream().filter(c -> v.bell.equals(c.bell())
                && !c.queue().isEmpty() && ROUNDS.stream().noneMatch(r -> r.kind == Kind.SACK && c.pos().equals(r.to))).toList();
    }

    /**
     * The carriers of the producers (Marc, 26 Dec: few were seen): each on their own, as soon as they are back and a stall
     * has run short. Nobody goes with a sack that would leave nothing there: it looked as if it were not put on sale.
     */
    private static void carriers(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        Workers.readyCarriers(level, v).forEach((mc, company) -> {
            if (level.random.nextInt(SHORT_ONE_IN) == 0 && sack(level, v, openStalls(level, world, v), Map.of(mc, company)) != null) Ambience.whistle(level, v.bell, mc);
        });
    }

    private static Round sack(ServerLevel level, ShopWorld.VillageEntry v, List<CustomerVisits.Counter> open, Map<Villager, UUID> from) {
        List<Load> needed = new ArrayList<>();
        from.forEach((mc, maker) -> {
            for (CustomerVisits.Counter c : open) {
                var store = storeAt(v, c);
                if (store.isEmpty()) continue;
                if (v.life.stores().canRestock(store.get(), maker)) needed.add(new Load(mc, maker, c));
            }
        });
        if (needed.isEmpty()) return null;
        Load l = needed.get(level.random.nextInt(needed.size()));
        Round r = new Round(Kind.SACK, level, v.bell, l.who.getUUID(), null, l.to.pos(), Items.AIR, Math.sqrt(l.to.pos().distSqr(l.who.blockPosition())));
        r.stand = besides(level, l.to);
        r.maker = l.maker;
        r.store = l.to.shop().id();
        r.units = storeAt(v, l.to).map(s -> v.life.stores().sackful(s, l.maker, SACKFUL)).orElse(SACKFUL);
        r.sack = Sack.of(r.units);
        CARRIED.merge(r.sack, 1, Integer::sum);
        ROUNDS.add(r);
        return r;
    }

    private static Optional<io.github.marcbalastegui.busybusiness.core.life.LocalStore> storeAt(ShopWorld.VillageEntry v, CustomerVisits.Counter c) {
        return v.life.stores().all().stream().filter(s -> s.id().equals(c.shop().id())).findFirst();
    }

    /** The counter this sack goes to, if somebody is behind it. */
    private static Optional<CustomerVisits.Counter> counterOf(Round r) {
        return Neighbours.counters(r.level, ShopWorld.get(r.level)).stream().filter(c -> r.bell.equals(c.bell()) && c.pos().equals(r.to)).findFirst();
    }

    /** Whether a player is buying there: what is on sale does not change under their hands. */
    private static boolean mustWait(Round r) {
        return r.store != null && StoreTrade.isBusy(r.store);
    }

    private static boolean stillWanted(Round r, ShopWorld.VillageEntry v) {
        return v.life.stores().all().stream().filter(s -> s.id().equals(r.store)).findFirst().filter(s -> v.life.stores().canRestock(s, r.maker)).isPresent();
    }

    private static final Map<Sack, Integer> CARRIED = new java.util.EnumMap<>(Sack.class);

    /** How many sacks of each size have set out to the stalls (for the game tests). */
    public static Map<Sack, Integer> carried() { return CARRIED; }

    private static int leftNothing;

    /** How many sacks have been left at a stall without anything of it going on sale (for the game tests). */
    public static int leftNothing() { return leftNothing; }

    /** What is in the sack goes on sale, be the keeper looking or not, and over the counter it says what it is. */
    private static void unload(Round r) {
        ShopWorld world = ShopWorld.get(r.level);
        ShopWorld.VillageEntry v = world.villages.get(r.bell);
        if (r.maker == null || v == null || v.life == null) return;
        v.life.stores().all().stream().filter(s -> s.id().equals(r.store)).findFirst().ifPresent(s -> {
            Map<String, Integer> before = new HashMap<>();
            for (String g : s.shop().storedGoods()) before.put(g, s.shop().stockOf(g));
            if (v.life.stores().restock(s, r.maker, r.units) == 0) {
                leftNothing++;
                return;
            }
            world.setDirty();
            var text = net.minecraft.network.chat.Component.empty();
            for (String g : s.shop().storedGoods().stream().sorted().toList()) {
                int more = s.shop().stockOf(g) - before.getOrDefault(g, 0);
                if (more > 0) text.append(text.getSiblings().isEmpty() ? "+" + more + " " : ", +" + more + " ").append(ShopService.item(g).getDescription());
            }
            Labels.show(r.level, Vec3.atBottomCenterOf(r.to.above(2)), text.withStyle(net.minecraft.ChatFormatting.GREEN));
        });
    }

    /** To a shop, to lift what is on the floor. */
    static void porter(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, BlockPos counter) {
        ROUNDS.add(new Round(Kind.SACK, level, v.bell, mc.getUUID(), null, counter, Items.AIR, Math.sqrt(counter.distSqr(mc.blockPosition()))));
    }

    /** From the counter home, with what they bought: into the chest of the house. Public for the tests. */
    public static boolean takeHome(ServerLevel level, BlockPos bell, Villager mc, Item what) {
        BlockPos home = mc.getBrain().getMemory(MemoryModuleType.HOME).filter(g -> g.dimension() == level.dimension())
                .map(GlobalPos::pos).orElse(null);
        if (!enabled || bell == null || home == null || holdsOffice(mc.getVillagerData().getProfession()) || isBusy(mc.getUUID()) || !home.closerThan(mc.blockPosition(), REACH)) return false;
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(bell);
        BlockPos chest = v == null ? null : HouseChests.of(level, v, home);
        Round r = new Round(Kind.HOME, level, bell, mc.getUUID(), null, chest == null ? home : chest, what, Math.sqrt(home.distSqr(mc.blockPosition())));
        if (chest != null) {
            r.chest = chest;
            r.stand = HouseChests.standBefore(level, chest);
        }
        return ROUNDS.add(r);
    }

    /** The neighbour nearest to there who can take a carrot home does so now. For the debug command. */
    public static Optional<Villager> sendHome(ServerLevel level, ShopWorld.VillageEntry v, net.minecraft.world.phys.Vec3 from) {
        List<Villager> free = new java.util.ArrayList<>(free(level, v));
        free.sort(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(from)));
        for (Villager mc : free) {
            takeHome(level, v.bell, mc, Items.CARROT);
            if (ROUNDS.stream().anyMatch(r -> r.kind == Kind.HOME && r.chest != null && r.who.equals(mc.getUUID()))) return Optional.of(mc);
        }
        return Optional.empty();
    }

    private static void chat(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, List<Villager> free) {
        if (isBusy(mc.getUUID())) return;
        free.stream().filter(x -> x != mc && !isBusy(x.getUUID()) && x.distanceTo(mc) < MEET && Math.abs(x.getY() - mc.getY()) < 1.5
                && x.hasLineOfSight(mc)).findFirst().ifPresent(x -> ROUNDS.add(new Round(Kind.CHAT, level, v.bell, mc.getUUID(),
                x.getUUID(), null, Items.AIR, MEET)));
    }

    // ---------------------------------------------------------------- on the way and there

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        if (ROUNDS.isEmpty()) return;
        long now = level.getGameTime(), time = Math.floorMod(level.getDayTime(), 24000L);
        for (Round r : List.copyOf(ROUNDS)) {
            if (r.level != level) {
                if (r.level.getServer() != level.getServer()) ROUNDS.remove(r); // of a world that was closed
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(r.bell);
            Villager mc = level.getEntity(r.who) instanceof Villager x ? x : null;
            Villager other = r.other != null && level.getEntity(r.other) instanceof Villager x ? x : null;
            if (r.kind == Kind.SACK && r.met < 0 && r.maker != null && v != null && v.life != null && mc != null && now % 20 == 0 && !stillWanted(r, v)) {
                // Another carrier has been there first: with this sack to whom it is of use, or back with it.
                ROUNDS.remove(r);
                if (sack(level, v, openStalls(level, world, v), Map.of(mc, r.maker)) == null) CustomerVisits.release(mc);
                continue;
            }
            boolean goesOn = v != null && v.life != null && mc != null && canGoOn(v, mc) && time < ALL_BACK
                    && (r.other == null || other != null && canGoOn(v, other));
            if (!goesOn || r.met < 0 && (standsStill(r, mc, other, now) > (r.other == null ? STUCK_ON_THE_WAY : STUCK) || isLate(r, now))) {
                end(r, mc, other, false);
            } else if (r.met < 0) {
                if (go(r, mc, other)) {
                    r.met = now;
                    r.until = now + switch (r.kind) {
                        case SACK -> 50;
                        case HOME -> r.chest == null ? 50 : 64;
                        case VISIT -> 60 + TURN * (2 + level.random.nextInt(3));
                        case CHAT -> TURN * (3 + level.random.nextInt(4));
                        case BROWSE -> 140 + level.random.nextInt(120);
                        case READ -> 100 + level.random.nextInt(80);
                        case PRAY -> 180 + level.random.nextInt(160);
                    };
                }
            } else if (now < r.until) {
                there(r, mc, other, now);
            } else {
                end(r, mc, other, true);
            }
        }
    }

    /** Whoever is late but still getting nearer goes on: on the stairs of their house they were called back at the last step. */
    private static boolean isLate(Round r, long now) { return now > r.giveUp && (now - r.since > NEARLY || now > r.giveUp + 20 * 60); }

    /** For how many ticks they have not got any nearer. */
    private static long standsStill(Round r, Villager mc, Villager other, long now) {
        double left = other != null ? mc.distanceTo(other) : Math.sqrt(r.to.distToCenterSqr(mc.position()));
        if (left < r.nearest - 1) {
            r.nearest = left;
            r.since = now;
        }
        return now - r.since;
    }

    /** One tick of the way. Returns whether they are there. */
    private static boolean go(Round r, Villager mc, Villager other) {
        switch (r.kind) {
            case SACK -> Gestures.hold(r.level, mc, r.sack);
            case VISIT, HOME -> Gestures.hold(r.level, mc, Gesture.HOLD, r.with);
            default -> { }
        }
        if (isOuting(r.kind)) {
            if (mc.position().closerThan(Vec3.atBottomCenterOf(r.stand), 1.2)) return true;
            Lives.openDoors(r.level, mc);
            walk(mc, r.stand, 0);
            return false;
        }
        if (other != null) {
            double left = mc.distanceTo(other);
            // The other sees them coming and waits.
            if (left < MEET) face(other, mc);
            if (left < FACE && Math.abs(mc.getY() - other.getY()) < 1.2) return true;
            walk(mc, other.blockPosition(), 1);
            return false;
        }
        if (r.chest != null && r.stand != null) { // before the chest, and not at the other side of the wall
            if (mc.position().closerThan(Vec3.atBottomCenterOf(r.stand), 1)) return true;
            Lives.openDoors(r.level, mc);
            walk(mc, r.stand, 0);
            return false;
        }
        // A sack is handed over at the counter itself, no further than a block from it (Marc, 28 Dec: they left it from afar).
        if (r.kind == Kind.SACK ? isBeside(mc, r.to) : r.to.closerToCenterThan(mc.position(), 2)) return true;
        if (r.kind == Kind.SACK && r.level.getGameTime() - r.since > BLOCKED && r.level.getGameTime() % 20 == 0) {
            // The way through the stalls ends at another counter: the sack is for them, then, but they still walk up to it.
            for (CustomerVisits.Counter c : Neighbours.counters(r.level, ShopWorld.get(r.level))) {
                if (!r.bell.equals(c.bell()) || c.pos().equals(r.to) || !c.pos().closerToCenterThan(mc.position(), 4)) continue;
                ShopWorld.VillageEntry v = ShopWorld.get(r.level).villages.get(r.bell);
                if (r.maker != null && (v == null || storeAt(v, c).filter(s -> v.life.stores().canRestock(s, r.maker)).isEmpty())) continue; // nothing for them in it
                r.to = c.pos();
                r.store = c.shop().id();
                r.stand = besides(r.level, c);
                r.nearest = Double.MAX_VALUE;
                r.since = r.level.getGameTime();
                break;
            }
        }
        Lives.openDoors(r.level, mc);
        if (r.kind == Kind.SACK) {
            // Straight to the place, and not to one near it, where they went before.
            var now = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
            if (now.isPresent() && !now.get().getTarget().currentBlockPosition().equals(r.stand)) mc.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        }
        walk(mc, r.stand, r.kind == Kind.SACK ? 0 : 1);
        return false;
    }

    /** Whether they stand at one of the blocks round this one. */
    static boolean isBeside(net.minecraft.world.entity.Entity who, BlockPos p) {
        BlockPos at = who.blockPosition();
        return Math.abs(at.getX() - p.getX()) <= 1 && Math.abs(at.getZ() - p.getZ()) <= 1 && Math.abs(at.getY() - p.getY()) <= 1;
    }

    /** How far the furthest sack was handed over from its counter, in blocks (for the game tests). */
    public static int furthestSack() { return furthestSack; }

    private static int furthestSack;

    /** Who is on their way somewhere now. */
    static void onTheWay(ServerLevel level, java.util.function.Consumer<Villager> to) {
        for (Round r : ROUNDS) if (r.level == level && r.met < 0 && level.getEntity(r.who) instanceof Villager mc) to.accept(mc);
    }

    /** At the end of the counter, not where the customers queue. */
    private static BlockPos besides(ServerLevel level, CustomerVisits.Counter c) {
        BlockPos first = c.queue().get(0), out = first.subtract(c.pos());
        BlockPos side = CustomerVisits.standable(level, first.offset(out.getZ(), 0, -out.getX()));
        return side != null ? side : first;
    }

    private static void there(Round r, Villager mc, Villager other, long now) {
        long t = now - r.met;
        if (isOuting(r.kind)) {
            CustomerVisits.hold(mc, r.stand, r.to);
            if (r.kind == Kind.PRAY) Gestures.hold(r.level, mc, Gesture.PRAY);
            else if (r.turn < 0 && t >= 30) {
                r.turn = 0;
                Gestures.play(r.level, mc, Gesture.POINT);
                if (r.level.random.nextBoolean()) voice(mc);
            } else if (r.turn == 0 && r.until - now <= 50 && r.bought != null) {
                r.turn = 1;
                Gestures.play(r.level, mc, Gesture.GIVE, 40, Items.EMERALD);
                r.level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.6f, mc.getVoicePitch());
            }
            return;
        }
        if (r.chest != null && r.stand != null) {
            putAway(r, mc, t);
            return;
        }
        if (other == null) {
            CustomerVisits.stay(mc);
            CustomerVisits.look(mc, r.to);
            if (r.turn == -1) {
                if (r.kind == Kind.SACK && !isBeside(mc, r.to)) {
                    // Somebody has pushed them away while they waited: up to the counter again before handing it over.
                    r.met = -1;
                    r.nearest = Double.MAX_VALUE;
                    r.since = now;
                    return;
                }
                if (mustWait(r)) {
                    Gestures.hold(r.level, mc, r.sack);
                    r.until = now + 50;
                    return;
                }
                if (r.kind == Kind.SACK && r.maker != null && counterOf(r).isEmpty()) {
                    end(r, mc, null, false); // the keeper has gone: there is nobody to give it to
                    return;
                }
                r.turn = 0;
                if (r.kind == Kind.SACK) {
                    furthestSack = Math.max(furthestSack, Math.max(Math.abs(mc.getBlockX() - r.to.getX()), Math.abs(mc.getBlockZ() - r.to.getZ())));
                    unload(r);
                    // Out of their hands into the keeper's.
                    keeperAt(r).ifPresent(k -> Gestures.carry(r.level, k, 40, r.sack));
                }
                Gestures.play(r.level, mc, Gesture.GIVE, 40, r.with);
                r.level.playSound(null, mc.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.NEUTRAL, 0.6f, 0.8f);
            }
            return;
        }
        face(mc, other);
        face(other, mc);
        long talk = t;
        if (r.kind == Kind.VISIT) {
            if (r.turn == -1) {
                r.turn = 0;
                Gestures.play(r.level, mc, Gesture.GIVE, 40, r.with);
            } else if (t >= 40 && r.turn == 0) {
                r.turn = 1;
                Gestures.play(r.level, other, Gesture.HOLD, 100, r.with);
                Gestures.play(r.level, mc, Gesture.WAVE);
                voice(other);
            }
            talk = t - 60;
            if (talk < 0) return;
        }
        // They take turns to speak.
        int turn = 2 + (int) (talk / TURN);
        if (turn == r.turn) return;
        r.turn = turn;
        Villager speaks = turn % 2 == 0 ? mc : other, listens = speaks == mc ? other : mc;
        voice(speaks);
        Gestures.play(r.level, speaks, Gesture.TALK, TURN);
        int answer = r.level.random.nextInt(6);
        if (answer < 2 && Gestures.of(listens).isEmpty()) Gestures.play(r.level, listens, answer == 0 ? Gesture.LAUGH : Gesture.SHRUG);
    }

    /** They open the chest, put it in and shut it. */
    private static void putAway(Round r, Villager mc, long t) {
        CustomerVisits.hold(mc, r.stand, r.chest);
        if (r.turn < 1) Gestures.hold(r.level, mc, Gesture.HOLD, r.with);
        if (r.turn < 0 && t >= 10) {
            r.turn = 0;
            HouseChests.open(r.level, r.chest, true);
        } else if (r.turn == 0 && t >= 26) {
            r.turn = 1;
            Gestures.play(r.level, mc, Gesture.GIVE, 24, r.with);
        } else if (r.turn == 1 && t >= 40) {
            r.turn = 2;
            HouseChests.put(r.level, mc, r.chest, r.with);
            Gestures.stop(r.level, mc); // it is in the chest now, and not in their hand
        } else if (r.turn == 2 && t >= 54) {
            r.turn = 3;
            HouseChests.open(r.level, r.chest, false);
        }
    }

    private static Optional<Villager> keeperAt(Round r) {
        return r.level.getEntitiesOfClass(Villager.class, new AABB(r.to).inflate(3), Neighbours::isIdleAtStall).stream().findFirst();
    }

    private static void voice(Villager mc) {
        if (mc.level() instanceof ServerLevel level) Ambience.say(level, mc, 0.45f);
    }

    private static void face(Villager mc, Villager whom) {
        CustomerVisits.stay(mc);
        Vec3 m = mc.getDeltaMovement();
        mc.setDeltaMovement(0, m.y, 0);
        mc.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(whom, true));
    }

    static void walk(Villager mc, BlockPos to, int near) {
        // A long way is not one they cannot get to the end of: the game would take their work block from them for it.
        mc.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        var now = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
        // A new way only when whom they go to see has moved: looking for it is what costs.
        if (now.isPresent() && now.get().getTarget().currentBlockPosition().closerThan(to, 3)) return;
        mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, 0.5f, near));
    }

    private static void end(Round r, Villager mc, Villager other, boolean done) {
        ROUNDS.remove(r);
        if (r.chest != null && r.turn >= 0 && r.turn < 3) HouseChests.open(r.level, r.chest, false); // called away halfway
        COUNT.computeIfAbsent(r.kind, k -> new int[2])[done ? 0 : 1]++;
        long rest = r.level.getGameTime() + (r.market && done ? MARKET_REST : REST);
        for (Villager x : new Villager[] {mc, other}) {
            if (x == null) continue;
            RESTING.put(x.getUUID(), rest);
            if (!x.isSleeping()) CustomerVisits.release(x);
        }
        // With the same sack to the next stall that wants something, before going back.
        ShopWorld world = ShopWorld.get(r.level);
        ShopWorld.VillageEntry v = world.villages.get(r.bell);
        if (done && r.kind == Kind.SACK && r.stalls < STALLS_A_TRIP && r.maker != null && mc != null && v != null && v.life != null && !v.producers.companies().isEmpty()) {
            Round next = sack(r.level, v, openStalls(r.level, world, v), Map.of(mc, r.maker));
            if (next != null) next.stalls = r.stalls + 1;
        }
        if (done && r.kind == Kind.BROWSE && r.bought != null && mc != null) takeHome(r.level, r.bell, mc, r.bought);
    }

    /** For the debug command: three of each that can be, now, whatever the hour's chance. */
    public static int startSome(ServerLevel level, ShopWorld.VillageEntry v) {
        RESTING.clear();
        int before = ROUNDS.size();
        List<Villager> free = free(level, v);
        java.util.Collections.shuffle(free);
        for (int i = 0; i < 3; i++) sack(level, ShopWorld.get(level), v);
        int visits = 0, chats = 0;
        for (Villager mc : free) {
            if (isBusy(mc.getUUID())) continue;
            int n = ROUNDS.size();
            if (visits < 3) {
                visit(level, v, mc);
                visits += ROUNDS.size() - n;
            }
            if (ROUNDS.size() == n && chats < 3) {
                chat(level, v, mc, free);
                chats += ROUNDS.size() - n;
            }
        }
        return ROUNDS.size() - before;
    }
}
