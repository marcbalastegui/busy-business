package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.block.ShopPartBlock;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The customers you can see (DESIGN.md 4.3, the hybrid purchases, decided by Marc): while a player is near an open
 * shop, villagers who lack something the shop sells walk up to the counter, queue in front of it, and buy there and
 * then, with the same choices as the day's shopping ({@code Village.visitCounter}): goods leave the storeroom, money
 * goes into the till, the page of the day counts them. That counts as their visit for the day, so the evening does
 * not sell to them twice. The walk itself is not saved: after a restart they go back to what they were doing.
 * <p>
 * Villagers are steered by setting the walk and look targets in their brain every second; when a visit ends both
 * are cleared and the villager's own routine takes over again.
 */
public final class CustomerVisits {
    private CustomerVisits() {}

    /** A player this close to the counter (in blocks) brings the shop to life. */
    static final int WATCH_RADIUS = 48;
    /** Customers come from this close to the counter. */
    static final int CUSTOMER_RADIUS = 32;
    /** On market day they come from further, and so many times as often. */
    private static final int MARKET_RADIUS = 48, MARKET_RUSH = 5;
    /** The day before a storm they come so many times as often (Marc, 27 Dec). */
    private static final int STORM_RUSH = 4;
    /** To a grocery they come from this far, and so long may the walk take (seconds). */
    private static final int INDOORS_RADIUS = 72, INDOORS_GIVE_UP = 110, NEIGHBOURS = 10;
    /** Places in the queue, the first at the counter. */
    static final int QUEUE = 3;
    /** Chance each second that a new customer sets off, while there is room in the queue (the tests raise it). */
    public static double arrivalChance = 0.08;
    /** Seconds a customer spends at the counter. */
    static final int AT_COUNTER_SECONDS = 4;
    /** Seconds before giving up a walk that does not get there. */
    static final int GIVE_UP_SECONDS = 60;
    /** Seconds a customer walks away for before going back to their routine. */
    static final int LEAVE_SECONDS = 6;
    /** A villager does not come back to the same shop for this many ticks (about 3 minutes). */
    static final long COOLDOWN_TICKS = 3600;

    /** A counter with somebody behind it, the player's or a neighbour's (then {@code entry} is null), its queue and, in a shop with walls, the street before the door. */
    record Counter(BlockPos pos, Shop shop, BlockPos bell, List<BlockPos> queue, ShopWorld.ShopEntry entry, BlockPos out) {
        Counter(BlockPos pos, Shop shop, BlockPos bell, List<BlockPos> queue, ShopWorld.ShopEntry entry) { this(pos, shop, bell, queue, entry, null); }

        /** A shop with walls round it: people know where it is and come from further, and go out by the door. */
        boolean isIndoors() { return out != null; }

        /** Where the customers wait: at a neighbour's stall the last place is left for those who only look, or bring a sack. */
        List<BlockPos> places() { return isAlong() && queue.size() > 2 ? queue.subList(0, 2) : queue; }

        /** The places are along the counter: each buys from theirs, and nobody moves up. */
        boolean isAlong() { return entry == null; }
    }

    private enum Phase { WALKING, AT_COUNTER, LEAVING }

    private static final class Visit {
        final UUID villager;
        final BlockPos counter;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        Phase phase = Phase.WALKING;
        int seconds;
        BlockPos away;
        /** Their place in the queue now (null while leaving). */
        BlockPos spot;
        /** Whether they have got to the queue: who comes later is behind them, though they set off before. */
        boolean arrived;
        /** Beside their place now: from there on nobody pushes them. */
        boolean firm;
        /** The first thing they bought, to be seen taking it home (null: nothing). */
        net.minecraft.world.item.Item bought;

        Visit(UUID villager, BlockPos counter, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
            this.villager = villager;
            this.counter = counter;
            this.dimension = dimension;
        }
    }

    /** The visits under way, in the order the customers set off (that is their place in the queue). */
    private static final List<Visit> VISITS = new ArrayList<>();
    /** Who was served last at each counter: until they are out of the way nobody takes their place. */
    private static final Map<BlockPos, UUID> SERVED_LAST = new HashMap<>();
    /** When each villager last left a shop (game time). */
    private static final Map<UUID, Long> LAST_VISIT = new HashMap<>();

    /** Called every second from {@link ShopService#onLevelTick}. */
    static void tick(ServerLevel level, ShopWorld world, boolean daytime) {
        Map<BlockPos, Counter> lively = new java.util.LinkedHashMap<>();
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (daytime && lively(level, s) && !(s.bell != null && Downpours.keepsHome(level, world.villages.get(s.bell)))) {
                lively.put(s.counter, new Counter(s.counter, s.shop, s.bell, queue(level, s.counter), s));
            }
        }
        for (Counter c : Neighbours.counters(level, world)) {
            if (watched(level, c.pos())) lively.put(c.pos(), c);
        }
        // Visits to shops that closed (night, the owner left, unloaded) end where they are.
        for (Iterator<Visit> it = VISITS.iterator(); it.hasNext(); ) {
            Visit v = it.next();
            if (v.dimension != level.dimension()) continue; // another dimension's shop
            Villager villager = level.getEntity(v.villager) instanceof Villager x ? x : null;
            if (villager == null || !villager.isAlive() || villager.isSleeping()) {
                if (villager != null) release(villager);
                it.remove();
            } else if (Hazards.isFleeing(v.villager) || !lively.containsKey(v.counter) && v.phase != Phase.LEAVING) {
                release(villager);
                it.remove();
            }
        }
        for (Counter s : lively.values()) {
            if (s.queue().isEmpty()) continue;
            step(level, world, s);
            long waiting = VISITS.stream().filter(v -> v.dimension == level.dimension() && v.counter.equals(s.pos())
                    && v.phase != Phase.LEAVING).count();
            boolean market = isMarketDay(world, s);
            // Along a counter, a place is free once whoever was served has gone from it.
            if (s.isAlong()) waiting += SERVED_LAST.get(s.pos()) instanceof UUID last && level.getEntity(last) instanceof Villager x
                    && s.places().stream().anyMatch(p -> x.position().closerThan(Vec3.atBottomCenterOf(p), 1.1)) ? 1 : 0;
            if (waiting < s.places().size() && level.random.nextDouble() < arrivalChance * Math.max(market ? MARKET_RUSH : s.isIndoors() ? 3 : 1, beforeAStorm(world, s) ? STORM_RUSH : 1)) send(level, world, s, market);
        }
    }

    /** A shop comes to life when it can sell (premises, not on holiday, someone at the counter) and a player can see it. */
    private static boolean lively(ServerLevel level, ShopWorld.ShopEntry s) {
        Shop shop = s.shop;
        if (shop == null || !shop.isOpenForBusiness() || !ShopService.loadedCheck.test(level, s.counter)) return false;
        boolean minded = shop.isStaffed() || level.getPlayerByUUID(s.owner) instanceof ServerPlayer owner
                && owner.distanceToSqr(Vec3.atCenterOf(s.counter)) <= 64;
        return minded && watched(level, s.counter);
    }

    private static boolean watched(ServerLevel level, BlockPos counter) {
        return level.players().stream().anyMatch(p -> !p.isSpectator()
                && p.distanceToSqr(Vec3.atCenterOf(counter)) <= WATCH_RADIUS * WATCH_RADIUS);
    }

    /**
     * The places to stand in, in a line out from the counter's front (the side it faces). The line stops at the first
     * place a villager cannot stand on.
     */
    public static List<BlockPos> queue(ServerLevel level, BlockPos counter) {
        BlockState state = level.getBlockState(counter);
        if (!state.hasProperty(ShopPartBlock.FACING)) return List.of();
        Direction front = state.getValue(ShopPartBlock.FACING);
        List<BlockPos> out = new ArrayList<>();
        BlockPos at = counter;
        for (int i = 0; i < QUEUE; i++) {
            at = at.relative(front);
            BlockPos stand = standable(level, at);
            if (stand == null) break;
            out.add(stand);
            at = stand;
        }
        return out;
    }

    /**
     * Where a villager can stand at this column: the block itself, one up or one down. A low block (a carpet, like
     * the stall's, or a bottom slab) is something to stand on inside the same block, not a step up.
     */
    static BlockPos standable(ServerLevel level, BlockPos pos) {
        for (BlockPos p : List.of(pos, pos.above(), pos.below())) {
            var feet = level.getBlockState(p).getCollisionShape(level, p);
            boolean low = feet.isEmpty() || feet.max(Direction.Axis.Y) <= 0.5;
            boolean head = level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
            boolean ground = !feet.isEmpty() || !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty();
            if (low && head && ground) return p;
        }
        return null;
    }

    /** The place nearest to them that nobody has taken or stands in. */
    private static BlockPos nearestFree(ServerLevel level, Counter s, List<BlockPos> places, Villager villager) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos p : places) {
            boolean taken = VISITS.stream().anyMatch(o -> !o.villager.equals(villager.getUUID()) && p.equals(o.spot) && o.counter.equals(s.pos()));
            double far = Math.sqrt(p.distToCenterSqr(villager.position())) + (taken ? 1000 : 0);
            if (far < least) {
                best = p;
                least = far;
            }
        }
        return best;
    }

    /** Moves the customers of one shop on. */
    private static void step(ServerLevel level, ShopWorld world, Counter s) {
        List<BlockPos> queue = s.places();
        int place = 0;
        boolean blocked = SERVED_LAST.get(s.pos()) instanceof UUID last && level.getGameTime() - LAST_VISIT.getOrDefault(last, 0L) < 160 && level.getEntity(last) instanceof Villager x
                && x.position().closerThan(Vec3.atBottomCenterOf(queue.get(0)), 1.1);
        if (!blocked) SERVED_LAST.remove(s.pos());
        VISITS.sort(java.util.Comparator.comparingInt(v -> v.arrived ? 0 : 1));
        for (Iterator<Visit> it = VISITS.iterator(); it.hasNext(); ) {
            Visit v = it.next();
            if (v.dimension != level.dimension() || !v.counter.equals(s.pos())) continue;
            Villager villager = (Villager) level.getEntity(v.villager);
            v.seconds++;
            if (v.phase == Phase.LEAVING) {
                v.spot = null;
                if (v.seconds >= LEAVE_SECONDS || v.bought != null) {
                    release(villager);
                    it.remove();
                    if (v.bought != null) Rounds.takeHome(level, s.bell(), villager, v.bought);
                } else {
                    walk(villager, v.away, 2);
                }
                continue;
            }
            if (place >= queue.size()) { // the queue got shorter (something was built in it)
                release(villager);
                it.remove();
                continue;
            }
            // Along a counter each keeps the nearest that was free; in a line, while the last one is still going, everybody waits.
            BlockPos spot = s.isAlong() ? v.spot != null && queue.contains(v.spot) ? v.spot : nearestFree(level, s, queue, villager) : !blocked ? queue.get(place) : v.spot != null ? v.spot : queue.get(Math.min(place + 1, queue.size() - 1));
            v.spot = spot;
            if (!isBeside(villager, spot)) walk(villager, spot, 0);
            look(villager, s.pos());
            Vec3 at = villager.position(), centre = Vec3.atBottomCenterOf(spot);
            boolean there = Math.abs(at.x - centre.x) < 0.7 && Math.abs(at.z - centre.z) < 0.7
                    && Math.abs(at.y - centre.y) < 0.7;
            if (there) v.arrived = true;
            else if (at.closerThan(centre, 5)) for (BlockPos p : s.isAlong() ? queue : List.of(spot)) makeWay(level, s, p);
            if (v.phase == Phase.WALKING) {
                boolean turn = s.isAlong() ? VISITS.stream().noneMatch(o -> o.phase == Phase.AT_COUNTER && o.counter.equals(s.pos()) && o.dimension == v.dimension)
                        : place == 0 && spot.equals(queue.get(0));
                if (there && turn) {
                    v.phase = Phase.AT_COUNTER;
                    v.seconds = 0;
                } else if (!there && v.seconds > (s.isIndoors() ? INDOORS_GIVE_UP : GIVE_UP_SECONDS)) {
                    release(villager);
                    LAST_VISIT.put(v.villager, level.getGameTime());
                    it.remove();
                    continue;
                } else if (there) {
                    v.seconds = 0; // waiting in the queue is not getting lost
                }
            } else if (v.seconds >= AT_COUNTER_SECONDS && !StoreTrade.isBusy(s.shop().id())) {
                v.bought = served(level, world, s, villager);
                SERVED_LAST.put(s.pos(), v.villager);
                v.phase = Phase.LEAVING;
                v.seconds = 0;
                v.away = s.isIndoors() ? s.out() : s.entry() != null ? awayFrom(level, s.pos(), villager) : alongTheAisle(level, s);
                LAST_VISIT.put(v.villager, level.getGameTime());
                continue; // the place at the counter is free for the next one
            }
            place++;
        }
    }

    /**
     * The customer is served, for real: they buy what they lack, if the price and their purse allow it. Pleased
     * (green sparks, "yes", the money changes hands) if they bought; cross (angry cloud, "no") if they left without
     * something they wanted from this shop; a plain "no" if they could not pay for it. Returns what they take home.
     */
    private static net.minecraft.world.item.Item served(ServerLevel level, ShopWorld world, Counter s, Villager villager) {
        Map<String, Long> prices = Map.copyOf(s.shop().prices());
        var visit = s.entry() != null ? ShopService.sellAtCounter(level, world, s.entry(), villager.getUUID())
                : ShopService.sellAtStore(level, world, s.bell(), s.shop(), villager.getUUID());
        Vec3 head = villager.position().add(0, villager.getBbHeight() + 0.3, 0);
        Vec3 label = head.add(0, 0.3, 0);
        if (visit.boughtSomething()) {
            // What they take and what they pay, over their head (Marc, 15 Dec: it has to be seen).
            for (var e : visit.bought().entrySet()) {
                long paid = e.getValue() * prices.getOrDefault(e.getKey(), 0L);
                Labels.show(level, label, Component.translatable("busybusiness.label.bought", e.getValue(),
                        ShopService.item(e.getKey()).getDescription(), io.github.marcbalastegui.busybusiness.core.econ
                                .Money.format(paid)).withStyle(net.minecraft.ChatFormatting.GREEN));
                label = label.add(0, 0.3, 0);
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, head.x, head.y, head.z, 5, 0.3, 0.2, 0.3, 0);
            level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.6f, 1f);
            level.playSound(null, s.pos(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.4f);
            var what = ShopService.item(visit.bought().keySet().iterator().next());
            Gestures.play(level, villager, Gesture.GIVE, 30, net.minecraft.world.item.Items.EMERALD);
            return what;
        } else if (visit.disappointed() && visit.why() != io.github.marcbalastegui.busybusiness.core.village.Diary.Kind.NO_MONEY) {
            // What they came for and why they go without it (Marc, 27 Dec: "they come and do not buy, why?").
            String why = visit.why() == null ? "left_empty" : switch (visit.why()) {
                case TOO_DEAR -> "too_dear";
                // There may be plenty of it, but with no price it is not on sale.
                case SOLD_OUT -> visit.what() != null && s.shop().stockOf(visit.what()) > 0 && !s.shop().prices().containsKey(visit.what()) ? "no_price" : "sold_out";
                case DISTRUST -> "distrust";
                default -> "left_empty";
            };
            Labels.show(level, label, Component.translatable("busybusiness.label." + why, visit.what() == null ? "" : ShopService.item(visit.what()).getDescription())
                    .withStyle(net.minecraft.ChatFormatting.RED));
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, head.x, head.y, head.z, 2, 0.2, 0.1, 0.2, 0);
            level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.6f, 1f);
        } else {
            Labels.show(level, label, Component.translatable(visit.why() == null ? "busybusiness.label.no_need" : "busybusiness.label.no_money")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
            level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.6f, 1f);
        }
        Gestures.play(level, villager, Gesture.SHRUG);
        return null;
    }

    private static boolean beforeAStorm(ShopWorld world, Counter s) {
        ShopWorld.VillageEntry v = s.bell() == null ? null : world.villages.get(s.bell());
        return v != null && v.village.weather() == io.github.marcbalastegui.busybusiness.core.town.Storms.Weather.WARNED;
    }

    /** Sends a villager of the village nearby to the shop, if there is one free. */
    private static boolean isMarketDay(ShopWorld world, Counter s) {
        ShopWorld.VillageEntry v = s.bell() == null ? null : world.villages.get(s.bell());
        return v != null && v.life != null && v.life.isMarketDay(ShopService.today(v));
    }

    private static void send(ServerLevel level, ShopWorld world, Counter s, boolean market) {
        int reach = s.isIndoors() ? INDOORS_RADIUS : market ? MARKET_RADIUS : CUSTOMER_RADIUS;
        Set<UUID> busy = new HashSet<>();
        VISITS.forEach(v -> busy.add(v.villager));
        ShopWorld.VillageEntry village = s.bell() == null ? null : world.villages().get(s.bell());
        if (village != null) village.staff.employees().forEach(e -> busy.add(e.villager()));
        long now = level.getGameTime();
        if (village != null) {
            for (Villager x : level.getEntitiesOfClass(Villager.class, new AABB(s.pos()).inflate(reach))) {
                ShopService.meetVillager(level, village, x);
            }
        }
        List<Villager> free = level.getEntitiesOfClass(Villager.class,
                new AABB(s.pos()).inflate(reach), x -> x.isAlive() && !x.isBaby() && !x.isSleeping()
                        && !x.isPassenger() && !busy.contains(x.getUUID()) && !OfficeLife.isIn(x.getUUID()) && !Workers.isWorkingDay(level, village, x.getUUID()) && !Rounds.isBusy(x.getUUID()) && !TavernLife.isHere(x.getUUID()) && !Rites.isIn(x.getUUID())
                        && !Neighbours.isKeeper(village, x.getUUID())
                        && now - LAST_VISIT.getOrDefault(x.getUUID(), -COOLDOWN_TICKS) >= COOLDOWN_TICKS
                        && (s.bell() == null || x.blockPosition().closerThan(s.bell(), ShopService.radius(level, s.bell())))
                        // Only those who lack something this shop sells, and have not been today, come.
                        && village != null && village.village.wantsFrom(x.getUUID(), s.shop()));
        if (free.isEmpty()) return;
        if (s.isIndoors() && free.size() > NEIGHBOURS) {
            // The people of the streets around: whoever crosses the whole town takes more than a minute to get there.
            free = new ArrayList<>(free);
            free.sort(java.util.Comparator.comparingDouble(x -> x.blockPosition().distSqr(s.pos())));
            free = free.subList(0, NEIGHBOURS);
        }
        Villager chosen = Neighbours.oneWithTime(level, village, free);
        VISITS.add(new Visit(chosen.getUUID(), s.pos(), level.dimension()));
    }

    /** Who is on their way to buy now. */
    static void onTheWay(ServerLevel level, java.util.function.Consumer<Villager> to) {
        for (Visit v : VISITS) if (v.dimension == level.dimension() && !v.arrived && level.getEntity(v.villager) instanceof Villager mc) to.accept(mc);
    }

    /**
     * Every tick: each customer keeps heading for their place, and stays put once there. A villager's own routine
     * sends them for a stroll as soon as they reach where they were going; checked only once a second, that showed
     * as a couple of steps away and back.
     */
    static void steer(ServerLevel level) {
        for (Visit v : VISITS) {
            if (v.dimension != level.dimension() || v.spot == null) continue;
            if (!(level.getEntity(v.villager) instanceof Villager villager)) continue;
            boolean was = v.firm;
            v.firm = isBeside(villager, v.spot);
            if (v.firm && !was) goAnotherWay(level, v);
            hold(villager, v.spot, v.counter);
        }
    }

    /** Whoever comes to this counter by the place that has just been taken looks for a way round it. */
    private static void goAnotherWay(ServerLevel level, Visit taken) {
        for (Visit o : VISITS) {
            if (o == taken || o.firm || o.dimension != taken.dimension || !o.counter.equals(taken.counter) || !(level.getEntity(o.villager) instanceof Villager x)) continue;
            var path = x.getNavigation().getPath();
            if (path == null) continue;
            for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
                if (!path.getNodePos(i).equals(taken.spot)) continue;
                x.getNavigation().stop();
                break;
            }
        }
    }

    /** Whether another customer stands in this place: for customers there is no way through it. */
    static boolean isTaken(UUID customer, int x, int y, int z) {
        boolean one = false, taken = false;
        for (Visit v : VISITS) {
            if (v.villager.equals(customer)) one = true;
            else if (v.firm && v.spot != null && v.spot.getX() == x && v.spot.getY() == y && v.spot.getZ() == z) taken = true;
        }
        return one && taken;
    }

    /** This near to their place they do not walk any more: they are eased into it, this fast, until this near its middle. */
    private static final double BESIDE = 0.95, EASE = 0.09, SETTLED = 0.12;

    private static boolean isBeside(Villager villager, BlockPos spot) {
        Vec3 left = Vec3.atBottomCenterOf(spot).subtract(villager.position());
        return left.horizontalDistance() < BESIDE && Math.abs(left.y) < 0.7;
    }

    /**
     * Walks to the spot and, once there, stays facing the counter: no wandering off. The path finder gives a walk for
     * done anywhere in the block, up to 0.7 from its middle. Asked to walk again from there they set off, stopped and
     * set off, to and fro against the counter: the last step is not a walk.
     */
    static void hold(Villager villager, BlockPos spot, BlockPos counter) {
        if (isBeside(villager, spot)) {
            stay(villager);
            Vec3 left = Vec3.atBottomCenterOf(spot).subtract(villager.position()).multiply(1, 0, 1);
            double far = left.length();
            Vec3 step = far <= SETTLED ? Vec3.ZERO : left.scale(Math.min(EASE, far / 2) / far);
            villager.setDeltaMovement(step.x, villager.getDeltaMovement().y, step.z);
        } else {
            var target = villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
            if (target.isEmpty() || !target.get().getTarget().currentBlockPosition().equals(spot)) walk(villager, spot, 0);
        }
        look(villager, counter);
    }

    /** Whoever stands idle in a place for customers steps aside: the customer pushed, was pushed back, and so on for a minute. */
    private static void makeWay(ServerLevel level, Counter s, BlockPos spot) {
        Vec3 centre = Vec3.atBottomCenterOf(spot);
        for (Villager x : level.getEntitiesOfClass(Villager.class, new AABB(spot).inflate(1), x -> x.isAlive() && !x.isSleeping() && !x.isPassenger() && !x.isNoAi())) {
            if (x.position().subtract(centre).horizontalDistance() > 0.95 || !x.getNavigation().isDone() || isCustomer(x.getUUID()) || standsFirm(x.getUUID())
                    || Rites.isIn(x.getUUID()) || Parade.isIn(x.getUUID()) || !Rounds.leavesOff(x)) continue;
            BlockPos to = aside(level, s, x.position().subtract(centre), spot);
            if (to == null) continue;
            x.getBrain().eraseMemory(MemoryModuleType.INTERACTION_TARGET); // or they walk back to whom they talk to
            walk(x, to, 1);
            x.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.5); // at once: by themselves they take up to two seconds
        }
    }

    /** Out of a place by the side they are nearer to: along the counter where the places are, and across the line where they queue. */
    private static BlockPos aside(ServerLevel level, Counter s, Vec3 off, BlockPos spot) {
        BlockPos way = s.queue().size() > 1 ? s.queue().get(1).subtract(s.queue().get(0)) : spot.subtract(s.pos());
        int dx = s.isAlong() ? way.getX() : -way.getZ(), dz = s.isAlong() ? way.getZ() : way.getX();
        int side = off.x * dx + off.z * dz >= 0 ? 1 : -1;
        for (int far : new int[]{4 * side, -4 * side}) {
            BlockPos p = standable(level, spot.offset(dx * far, 0, dz * far));
            if (p != null) return p;
        }
        return null;
    }

    /** In the market they leave along the aisle: any other way is over somebody's counter. */
    private static BlockPos alongTheAisle(ServerLevel level, Counter s) {
        if (s.queue().size() < 2) return s.queue().get(0);
        BlockPos way = s.queue().get(1).subtract(s.queue().get(0));
        int steps = level.random.nextBoolean() ? 7 : -7;
        return s.queue().get(0).offset(way.getX() * steps, 0, way.getZ() * steps);
    }

    /** A spot a few blocks away from the counter, on the customer's side, to walk off to. */
    private static BlockPos awayFrom(ServerLevel level, BlockPos counter, Villager villager) {
        Vec3 out = villager.position().subtract(Vec3.atCenterOf(counter)).normalize();
        double angle = (level.random.nextDouble() - 0.5) * Math.PI / 1.5;
        double x = out.x * Math.cos(angle) - out.z * Math.sin(angle);
        double z = out.x * Math.sin(angle) + out.z * Math.cos(angle);
        return BlockPos.containing(villager.getX() + x * 7, villager.getY(), villager.getZ() + z * 7);
    }

    private static void walk(Villager villager, BlockPos to, int closeEnough) {
        villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, 0.5f, closeEnough));
    }

    static void look(Villager villager, BlockPos at) {
        villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at));
    }

    /** Where they are, without taking a step. */
    static void stay(Villager villager) {
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.getNavigation().stop();
    }

    /** An animal or a carter that waits where it is. */
    static void stayPut(net.minecraft.world.entity.Mob mob) {
        mob.getNavigation().stop();
        mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
    }

    /** Gives the villager back to its own routine. */
    static void release(Villager villager) {
        if (villager == null) return;
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
    }

    static boolean isCustomer(UUID id) {
        for (Visit v : VISITS) if (v.villager.equals(id)) return true;
        return false;
    }

    /** Who is in their place at the counter, on either side of it, is not pushed about. Who comes or goes makes way. */
    public static boolean standsFirm(UUID id) {
        for (Visit v : VISITS) if (v.villager.equals(id)) return v.firm && v.spot != null;
        return Neighbours.isOnDuty(id);
    }

    /** Whether they are on their way to a counter or in the queue, and not leaving (for the game tests). */
    public static boolean isWaiting(UUID id) {
        for (Visit v : VISITS) if (v.villager.equals(id)) return v.phase != Phase.LEAVING;
        return false;
    }

    /** How many customers are on their way to, or at, this counter (for the game tests). */
    public static long visitorsAt(BlockPos counter) {
        return VISITS.stream().filter(v -> v.counter.equals(counter)).count();
    }

    /** Forgets every visit (a new world, or a test). */
    static void clear() {
        VISITS.clear();
        SERVED_LAST.clear();
        LAST_VISIT.clear();
    }
}
