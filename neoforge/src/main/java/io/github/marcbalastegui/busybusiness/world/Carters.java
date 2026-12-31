package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The carter you can see (DESIGN.md 4.8, deliveries are hybrid): when the morning's deliveries come with someone
 * watching the shop, they wait on a mule ({@code ShopEntry.onCart}) and a carter walks it from the edge of the
 * village to the storeroom, where he unloads them. Nobody watching, or anything going wrong (he gets stuck, the shop
 * is unloaded, night falls), and the goods simply go in, as before.
 * <p>
 * The carter is a wandering trader in looks (no trades) leading a mule with chests. What a producer company sends
 * comes on a {@link Cart} with two mules, from its building if that is near. None of them is saved: they are
 * tagged, and any tagged one found when the world loads is removed. The goods on the cart are saved with the shop.
 */
public final class Carters {
    private Carters() {}

    /** Marks the carter and his mule, so a stray one (after a restart) can be told apart and removed. */
    static final String TAG = "busybusiness_carter";
    /**
     * The carter sets off this far from the storeroom, in blocks: the first of these with a way through. The game
     * tests set it shorter, as their floor is small.
     */
    public static int[] startDistances = {18, 12, 8, 5};
    /** Seconds before giving up a walk that does not get there (the goods go in anyway). */
    static final int GIVE_UP_SECONDS = 60;
    /** Seconds spent unloading at the storeroom. */
    static final int UNLOAD_SECONDS = 3;
    /** Seconds the cart waits for its load, and how many of them for the first sack. */
    static final int LOAD_SECONDS = 100, FIRST_SACK_SECONDS = 60;
    /** Seconds walking away before leaving. */
    static final int LEAVE_SECONDS = 8;

    /** From further than this, a producer's cart sets off from the edge of the village like any other. */
    static final int BAY_REACH = 40;

    /** A mule further than this from the carter has been left behind: he waits for it... */
    static final double MULE_BEHIND = 6;
    /** ...this many seconds, and then it catches up at once (it was stuck somewhere). */
    static final int WAIT_FOR_MULES = 4;

    private enum Phase { SCOUTING, LOADING, COMING, UNLOADING, LEAVING }

    private static final class Trip {
        final ServerLevel level;
        final BlockPos counter;
        final WanderingTrader carter;
        final List<Mule> mules;
        /** The producers' cart, once it has set off; null for a carter with a single mule. */
        Cart cart;
        /** Where he stands to hand the goods over, and what he has to be beside: the counter with its assistant, or the storeroom. */
        BlockPos dropAt, target;
        /** Places to set off from, best first: the carter tries them, unseen, until one has a way through. */
        final List<BlockPos> starts;
        BlockPos home;
        Phase phase = Phase.SCOUTING;
        int seconds;
        int waited;
        /** From where the company's people can load the cart, and which company it is; none if it comes from elsewhere. */
        List<BlockPos> doors = List.of();
        BlockPos bell;
        String company = "";
        /** How fast he walks: more with the mules well shod ({@link Farrier}). */
        double pace = 0.6;

        Trip(ServerLevel level, BlockPos counter, WanderingTrader carter, List<Mule> mules, BlockPos dropAt,
             BlockPos target, List<BlockPos> starts) {
            this.level = level;
            this.counter = counter;
            this.carter = carter;
            this.mules = mules;
            this.dropAt = dropAt;
            this.target = target;
            this.starts = starts;
            this.home = starts.get(0);
        }

        boolean toSomebody() { return target.equals(counter); }

        /** The middle of the mules: the goods, or what pulls the cart. */
        Vec3 team() {
            Vec3 sum = Vec3.ZERO;
            for (Mule m : mules) sum = sum.add(m.position());
            return sum.scale(1.0 / mules.size());
        }

        void leave() {
            if (bell != null) Workers.stopLoading(bell, company);
            carter.discard();
            mules.forEach(Entity::discard);
            if (cart != null) cart.discard();
        }
    }

    /** One trip at most per shop, by counter. */
    private static final Map<BlockPos, Trip> TRIPS = new HashMap<>();

    /** Whether someone is watching this shop: its counter is loaded and a player is close enough to see it. */
    static boolean watched(ServerLevel level, ShopWorld.ShopEntry s) {
        if (!ShopService.loadedCheck.test(level, s.counter)) return false;
        return level.players().stream().anyMatch(p -> !p.isSpectator() && p.distanceToSqr(Vec3.atCenterOf(s.counter))
                <= CustomerVisits.WATCH_RADIUS * CustomerVisits.WATCH_RADIUS);
    }

    /** Called every second from {@link ShopService#onLevelTick}. */
    static void tick(ServerLevel level, ShopWorld world, boolean daytime) {
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (s.onCart.isEmpty() || TRIPS.containsKey(s.counter)) continue;
            if (s.shop == null || !daytime || !watched(level, s) || !start(level, world, s)) {
                ShopService.unloadCart(level, world, s); // nobody to see him: the goods just go in
            }
        }
        for (Iterator<Map.Entry<BlockPos, Trip>> it = TRIPS.entrySet().iterator(); it.hasNext(); ) {
            Trip t = it.next().getValue();
            if (t.level != level) continue;
            ShopWorld.ShopEntry s = world.shops.get(t.counter);
            if (step(level, world, s, t)) {
                it.remove();
                t.leave();
            }
        }
    }

    /** Every tick: the carts roll behind their mules. */
    static void steer(ServerLevel level) {
        for (Trip t : TRIPS.values()) {
            if (t.level != level || t.cart == null) continue;
            if (t.phase == Phase.LOADING) {
                CustomerVisits.stayPut(t.carter);
                t.mules.forEach(CustomerVisits::stayPut);
            }
            t.cart.follow(level, t.team());
        }
    }

    /** Sends a carter with the goods. False if there is nowhere for him to come from or to go to. */
    private static boolean start(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s) {
        var rooms = ShopService.storeroomsOf(level, world, s);
        if (rooms.isEmpty()) return why("no storeroom");
        BlockPos room = rooms.get(0).getBlockPos();
        // To the assistant, if there is one (Marc, 28 Dec); to the storeroom himself, if not.
        BlockPos before = StaffService.behindNow(level, s.counter).isPresent() ? besideTheQueue(level, s.counter) : null;
        BlockPos dropAt = before != null ? before : besideTheRoom(level, room);
        if (dropAt == null) return why("nowhere to stand by the storeroom");
        List<BlockPos> starts = startPoints(level, s, dropAt), doors = List.of();
        if (!s.cartCompany.isEmpty()) {
            // Two mules and a cart need more room than a man with one: the places that have it first, at the shop's
            // level (a flat roof has room too). Before those, the company's own door.
            int level0 = dropAt.getY();
            starts.sort(java.util.Comparator.comparing(p -> !roomForTheCart(level, p)
                    || Math.abs(p.getY() - level0) > 1));
            doors = atItsDoor(level, world, s, dropAt).stream().filter(p -> roomForTheCart(level, p)).toList();
            starts.addAll(0, doors);
        }
        if (starts.isEmpty()) return why("no open ground round " + dropAt.toShortString());
        WanderingTrader carter = EntityType.WANDERING_TRADER.create(level);
        if (carter == null) return why("no carter");
        List<Mule> mules = new ArrayList<>();
        for (int i = 0; i < (s.cartCompany.isEmpty() ? 1 : 2); i++) {
            Mule mule = EntityType.MULE.create(level);
            if (mule == null) return why("no mule");
            mules.add(mule);
        }
        var range = carter.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        if (range != null) range.setBaseValue(48); // to find his way from further than a trader looks
        carter.moveTo(Vec3.atBottomCenterOf(starts.get(0)));
        carter.setCustomName(Component.translatable("busybusiness.carter.name"));
        carter.setDespawnDelay(20 * 60 * 5); // never left behind for long, even if something goes wrong
        carter.setPersistenceRequired();
        carter.setInvisible(true); // unseen until he has found his way
        carter.setSilent(true);
        carter.getPersistentData().putBoolean(TAG, true);
        level.addFreshEntity(carter);
        for (Mule mule : mules) {
            mule.moveTo(Vec3.atBottomCenterOf(starts.get(0)));
            mule.setTamed(true);
            mule.setChest(mules.size() == 1); // with a cart, the goods go on it
            mule.setPersistenceRequired();
            // It comes into the world once he has found his way: unseen mules would push him about meanwhile.
            mule.getPersistentData().putBoolean(TAG, true);
        }
        Trip trip = new Trip(level, s.counter, carter, mules, dropAt, before != null ? s.counter : room, starts);
        trip.doors = doors;
        double shod = Farrier.pace(level, world, s.bell, s.owner);
        trip.pace *= shod;
        if (shod > 1) mules.forEach(Farrier::shod);
        TRIPS.put(s.counter, trip);
        return true;
    }

    /** A spot beside the storeroom, at its level if there is one (not on top of a boundary stone). */
    private static BlockPos besideTheRoom(ServerLevel level, BlockPos room) {
        BlockPos out = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, room.relative(d));
            if (p != null && (out == null || p.getY() == room.getY())) out = p;
            if (p != null && p.getY() == room.getY()) break;
        }
        return out;
    }

    /** At the end of the counter, on the customers' side but out of their way; or null if there is no room. */
    private static BlockPos besideTheQueue(ServerLevel level, BlockPos counter) {
        List<BlockPos> queue = CustomerVisits.queue(level, counter);
        if (queue.isEmpty()) return null;
        BlockPos first = queue.get(0);
        int x = first.getX() - counter.getX(), z = first.getZ() - counter.getZ();
        for (int side : new int[] {1, -1}) {
            BlockPos p = CustomerVisits.standable(level, first.offset(z * side, 0, -x * side));
            if (p != null && Math.abs(p.getY() - counter.getY()) <= 1) return p;
        }
        return first;
    }

    /**
     * Spots outside the loading bay of the company that sends the goods, if its building is near and in view. Not
     * in the bay: a mule is wider than the way between its wall and its posts.
     */
    private static List<BlockPos> atItsDoor(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s, BlockPos dropAt) {
        ShopWorld.VillageEntry v = s.bell == null ? null : world.villages.get(s.bell);
        if (v == null || !ShopService.loadedCheck.test(level, s.bell)) return List.of();
        ProducerBuildings.Place place = ProducerBuildings.placesOf(level, v).get(s.cartCompany);
        if (place == null) return List.of();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : ProducerBuildings.outsideTheBay(place, s.cartCompany)) {
            if (!p.closerThan(dropAt, BAY_REACH) || !ShopService.loadedCheck.test(level, p)) continue;
            BlockPos stand = CustomerVisits.standable(level, p);
            if (stand != null) out.add(stand);
        }
        return out;
    }

    static boolean roomForTheCart(ServerLevel level, BlockPos p) {
        return level.noCollision(new net.minecraft.world.phys.AABB(p).inflate(1.2, 0, 1.2).move(0, 1, 0))
                && level.noCollision(new net.minecraft.world.phys.AABB(p).inflate(0.7, 0, 0.7));
    }

    /** The mules keep up: he waits for one left behind and, if it is stuck, it is brought to him. True if he waits. */
    private static boolean waitForMules(Trip t) {
        boolean behind = false;
        for (Mule m : t.mules) {
            boolean far = m.distanceToSqr(t.carter) > MULE_BEHIND * MULE_BEHIND;
            if (far && t.waited >= WAIT_FOR_MULES) {
                m.moveTo(t.carter.position());
                far = false;
            }
            if (!m.isLeashed()) m.setLeashedTo(t.carter, true);
            behind |= far;
        }
        t.waited = behind ? t.waited + 1 : 0;
        if (behind) t.carter.getNavigation().stop();
        return behind;
    }

    /**
     * Where the carter may come from, best first: spots on open ground some blocks from the storeroom, furthest
     * first, on the side of the village's bell if there is one (he comes from the producers, who live round it).
     */
    private static List<BlockPos> startPoints(ServerLevel level, ShopWorld.ShopEntry s, BlockPos dropAt) {
        double base = s.bell != null && !s.bell.equals(dropAt)
                ? Math.atan2(s.bell.getZ() - dropAt.getZ(), s.bell.getX() - dropAt.getX())
                : level.random.nextDouble() * Math.PI * 2;
        List<BlockPos> out = new ArrayList<>();
        for (int distance : startDistances) {
            for (int i = 0; i < 12; i++) {
                double angle = base + (i % 2 == 0 ? 1 : -1) * (i / 2) * Math.PI / 6;
                int x = dropAt.getX() + (int) Math.round(Math.cos(angle) * distance);
                int z = dropAt.getZ() + (int) Math.round(Math.sin(angle) * distance);
                // Ground near the shop's own level (not a roof or a treetop above it).
                BlockPos stand = null;
                for (int dy : new int[] {0, 2, -2, 4, -4}) {
                    BlockPos at = new BlockPos(x, dropAt.getY() + dy, z);
                    if (!ShopService.loadedCheck.test(level, at)) break;
                    stand = CustomerVisits.standable(level, at);
                    if (stand != null) break;
                }
                if (stand == null || !level.getFluidState(stand.below()).isEmpty()) continue;
                if (!out.contains(stand)) out.add(stand);
            }
        }
        return out;
    }

    /** Moves a trip on. True when it is over (the goods are in and he has gone, or something went wrong). */
    private static boolean step(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s, Trip t) {
        boolean lost = s == null || !t.carter.isAlive() || t.mules.stream().anyMatch(m -> !m.isAlive());
        if (lost || !watched(level, s) && (t.phase == Phase.COMING || t.phase == Phase.LOADING || t.phase == Phase.SCOUTING)) {
            if (s != null) ShopService.unloadCart(level, world, s);
            return true;
        }
        t.seconds++;
        switch (t.phase) {
            case SCOUTING -> {
                // In the world now, he can tell whether there is a way from here; if not, he tries the next place.
                // The path finder only plans for someone standing: give him a moment to land.
                if (!t.carter.onGround() && t.seconds < 3) return false;
                t.seconds = 0;
                // Forget the stroll he may have begun: while there is one, Minecraft gives it back as the way there.
                t.carter.getNavigation().stop();
                var path = t.carter.getNavigation().createPath(t.dropAt, 1);
                if (path != null && path.canReach()) {
                    t.phase = Phase.COMING;
                    t.seconds = 0;
                    t.carter.setInvisible(false);
                    t.carter.setSilent(false);
                    for (int i = 0; i < t.mules.size(); i++) {
                        Mule mule = t.mules.get(i);
                        double aside = i == 0 ? 0.8 : -0.8;
                        mule.moveTo(t.carter.position().add(aside, 0, aside));
                        if (!level.noCollision(mule)) mule.moveTo(t.carter.position()); // a wall there
                        level.addFreshEntity(mule);
                        mule.setLeashedTo(t.carter, true);
                    }
                    if (t.mules.size() > 1) {
                        var first = path.getNodeCount() > 3 ? path.getNodePos(3) : t.dropAt;
                        ShopWorld.VillageEntry v = s.bell == null ? null : world.villages.get(s.bell);
                        boolean loads = t.doors.contains(t.home) && v != null && Workers.hasPeople(level, v, s.cartCompany);
                        t.cart = new Cart(level, t.team(), Vec3.atBottomCenterOf(first), loads);
                        if (loads) {
                            // Its people bring it the sacks (Marc, 29 Dec), and it waits for them.
                            t.phase = Phase.LOADING;
                            t.bell = s.bell;
                            t.company = s.cartCompany;
                            Workers.load(level, t.bell, t.company, t.cart.position(), t.cart.room(), sack(s, t.cart.room()), () -> t.cart.load(level));
                            t.carter.getNavigation().stop();
                            return false;
                        }
                    }
                    t.carter.getNavigation().moveTo(path, t.pace);
                } else {
                    t.starts.remove(0);
                    if (t.starts.isEmpty()) {
                        why("no way through to " + t.dropAt.toShortString());
                        ShopService.unloadCart(level, world, s);
                        return true;
                    }
                    t.home = t.starts.get(0);
                    t.carter.moveTo(Vec3.atBottomCenterOf(t.home));
                }
            }
            case LOADING -> {
                t.carter.getLookControl().setLookAt(t.cart.position());
                if (t.cart.room() > 0 && t.seconds < (t.cart.room() == Cart.CARGO ? FIRST_SACK_SECONDS : LOAD_SECONDS)) return false;
                Workers.stopLoading(t.bell, t.company);
                while (t.cart.room() > 0) t.cart.load(level); // nobody came with the rest: it goes all the same
                t.phase = Phase.COMING;
                t.seconds = 0;
            }
            case COMING -> {
                if (t.toSomebody() && StaffService.behindNow(level, t.counter).isEmpty()) {
                    // Nobody to give it to any more: to the storeroom, then.
                    var rooms = ShopService.storeroomsOf(level, world, s);
                    BlockPos room = rooms.isEmpty() ? null : rooms.get(0).getBlockPos(), by = room == null ? null : besideTheRoom(level, room);
                    if (by != null) {
                        t.target = room;
                        t.dropAt = by;
                    }
                }
                if (!waitForMules(t)) walk(t.carter, t.dropAt, t.pace);
                if (Rounds.isBeside(t.carter, t.target)) { // no further than a block from it (Marc, 28 Dec)
                    furthest = Math.max(furthest, Math.sqrt(t.carter.blockPosition().distSqr(t.target)));
                    t.phase = Phase.UNLOADING;
                    t.seconds = 0;
                    t.carter.getNavigation().stop();
                } else if (t.seconds > GIVE_UP_SECONDS) {
                    why("gave up at " + t.carter.blockPosition().toShortString() + " for " + t.dropAt.toShortString());
                    ShopService.unloadCart(level, world, s);
                    return true;
                }
            }
            case UNLOADING -> {
                t.carter.getLookControl().setLookAt(Vec3.atCenterOf(t.target));
                Vec3 at = (t.cart != null ? t.cart.position() : t.team()).add(0, 1.0, 0);
                for (String good : s.onCart.keySet()) {
                    level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,
                            new ItemStack(ShopService.item(good))), at.x, at.y, at.z, 4, 0.3, 0.2, 0.3, 0.05);
                }
                var taker = t.toSomebody() ? StaffService.behindNow(level, t.counter) : java.util.Optional.<net.minecraft.world.entity.npc.Villager>empty();
                if (t.seconds == 1) {
                    if (t.toSomebody()) t.carter.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    else level.playSound(null, t.target, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.7f, 1f);
                    taker.ifPresent(k -> Gestures.carry(level, k, 20 * UNLOAD_SECONDS, sack(s, 1)));
                }
                if (t.seconds >= UNLOAD_SECONDS) {
                    // What he leaves, over the storeroom (Marc, 15 Dec: it has to be seen).
                    Vec3 label = Vec3.atCenterOf(t.target).add(0, 1.6, 0);
                    for (var e : s.onCart.entrySet()) {
                        Labels.show(level, label, Component.translatable("busybusiness.label.delivered", e.getValue(),
                                ShopService.item(e.getKey()).getDescription())
                                .withStyle(net.minecraft.ChatFormatting.GOLD));
                        label = label.add(0, 0.3, 0);
                    }
                    ShopService.unloadCart(level, world, s);
                    if (t.cart != null) t.cart.unload();
                    if (!t.toSomebody()) level.playSound(null, t.target, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.7f, 1f);
                    level.playSound(null, t.target, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 0.8f);
                    t.phase = Phase.LEAVING;
                    t.seconds = 0;
                }
            }
            case LEAVING -> {
                if (!waitForMules(t)) walk(t.carter, t.home, t.pace);
                if (t.seconds >= LEAVE_SECONDS) {
                    Vec3 gone = t.carter.position().add(0, 0.5, 0);
                    level.sendParticles(ParticleTypes.POOF, gone.x, gone.y, gone.z, 6, 0.3, 0.4, 0.3, 0.02);
                    return true;
                }
            }
        }
        return false;
    }

    private static void walk(WanderingTrader carter, BlockPos to, double speed) {
        carter.setWanderTarget(to);
        carter.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, speed);
    }

    /** The carter does not trade: talking to him does nothing. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget().getPersistentData().getBoolean(TAG)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        }
    }

    /** A carter or mule left over from before a restart (its trip is gone) does not come back into the world. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity e = event.getEntity();
        if (!event.loadedFromDisk() || !e.getPersistentData().getBoolean(TAG)) return;
        boolean ours = TRIPS.values().stream().anyMatch(t -> t.carter == e || t.mules.contains(e)
                || t.cart != null && t.cart.has(e));
        if (!ours) event.setCanceled(true);
    }

    /** Why the last carter could not set off (for the game tests). */
    public static String lastProblem = "";

    private static boolean why(String problem) {
        lastProblem = problem;
        return false;
    }

    /** The counter this carter or mule is bringing goods to, or null if it is none of ours. */
    static BlockPos bringingTo(Entity e) {
        return TRIPS.values().stream().filter(t -> t.carter == e || t.mules.contains(e)).map(t -> t.counter)
                .findFirst().orElse(null);
    }

    /** Whether a trip is under way to this counter (for the game tests). */
    public static boolean onTheWay(BlockPos counter) {
        return TRIPS.containsKey(counter);
    }

    /** How fast he walks (for the game tests); 0 with no trip. */
    public static double pace(BlockPos counter) { return TRIPS.containsKey(counter) ? TRIPS.get(counter).pace : 0; }

    /** Mules, parts of the cart and where the carter set off from (for the game tests), or null with no trip. */
    public static String describe(BlockPos counter) {
        Trip t = TRIPS.get(counter);
        return t == null ? null : t.mules.size() + " mules, " + (t.cart == null ? "no cart" : "cart "
                + String.format(java.util.Locale.ROOT, "%.1f", t.cart.position().distanceTo(t.team())) + " behind")
                + ", furthest mule " + (int) Math.ceil(t.mules.stream().mapToDouble(m -> m.distanceTo(t.carter)).max().orElse(0))
                + ", from " + t.home.toShortString();
    }

    /** The furthest a carter has stood from what he was unloading at, and whether this one goes to the assistant (for the game tests). */
    public static double furthest;

    public static boolean goesToSomebody(BlockPos counter) { return TRIPS.containsKey(counter) && TRIPS.get(counter).toSomebody(); }

    /** The phase of the trip to this counter, or null (for the game tests). */
    public static String phase(BlockPos counter) {
        Trip t = TRIPS.get(counter);
        return t == null ? null : t.phase.name();
    }

    /** What is on its way to this shop, shared among so many sacks: how big each is. */
    private static Sack sack(ShopWorld.ShopEntry s, int among) {
        return Sack.of(Math.ceilDiv(s.onCart.values().stream().mapToInt(Integer::intValue).sum(), Math.max(1, among)));
    }
}
