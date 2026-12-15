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
 * The carter is a wandering trader in looks (no trades) leading a mule with chests. Neither is saved: they are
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
    /** Seconds walking away before leaving. */
    static final int LEAVE_SECONDS = 8;

    private enum Phase { SCOUTING, COMING, UNLOADING, LEAVING }

    private static final class Trip {
        final ServerLevel level;
        final BlockPos counter;
        final WanderingTrader carter;
        final Mule mule;
        final BlockPos dropAt;
        /** Places to set off from, best first: the carter tries them, unseen, until one has a way through. */
        final List<BlockPos> starts;
        BlockPos home;
        Phase phase = Phase.SCOUTING;
        int seconds;

        Trip(ServerLevel level, BlockPos counter, WanderingTrader carter, Mule mule, BlockPos dropAt,
             List<BlockPos> starts) {
            this.level = level;
            this.counter = counter;
            this.carter = carter;
            this.mule = mule;
            this.dropAt = dropAt;
            this.starts = starts;
            this.home = starts.get(0);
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
                t.carter.discard();
                t.mule.discard();
            }
        }
    }

    /** Sends a carter with the goods. False if there is nowhere for him to come from or to go to. */
    private static boolean start(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s) {
        var rooms = ShopService.storeroomsOf(level, world, s);
        if (rooms.isEmpty()) return why("no storeroom");
        BlockPos room = rooms.get(0).getBlockPos();
        // A spot beside the storeroom, at its level if there is one (not on top of a boundary stone).
        BlockPos dropAt = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, room.relative(d));
            if (p != null && (dropAt == null || p.getY() == room.getY())) dropAt = p;
            if (p != null && p.getY() == room.getY()) break;
        }
        if (dropAt == null) return why("nowhere to stand by the storeroom");
        List<BlockPos> starts = startPoints(level, s, dropAt);
        if (starts.isEmpty()) return why("no open ground round " + dropAt.toShortString());
        WanderingTrader carter = EntityType.WANDERING_TRADER.create(level);
        Mule mule = EntityType.MULE.create(level);
        if (carter == null || mule == null) return why("no carter");
        var range = carter.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        if (range != null) range.setBaseValue(48); // to find his way from further than a trader looks
        carter.moveTo(Vec3.atBottomCenterOf(starts.get(0)));
        carter.setCustomName(Component.translatable("busybusiness.carter.name"));
        carter.setDespawnDelay(20 * 60 * 5); // never left behind for long, even if something goes wrong
        carter.setPersistenceRequired();
        carter.setInvisible(true); // unseen until he has found his way
        carter.setSilent(true);
        carter.getPersistentData().putBoolean(TAG, true);
        mule.moveTo(Vec3.atBottomCenterOf(starts.get(0)));
        mule.setTamed(true);
        mule.setChest(true);
        mule.setPersistenceRequired();
        mule.setInvisible(true);
        mule.setSilent(true);
        mule.setNoAi(true);
        mule.getPersistentData().putBoolean(TAG, true);
        level.addFreshEntity(carter);
        level.addFreshEntity(mule);
        TRIPS.put(s.counter, new Trip(level, s.counter, carter, mule, dropAt, starts));
        return true;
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
        boolean lost = s == null || !t.carter.isAlive() || !t.mule.isAlive();
        if (lost || !watched(level, s) && (t.phase == Phase.COMING || t.phase == Phase.SCOUTING)) {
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
                var path = t.carter.getNavigation().createPath(t.dropAt, 1);
                if (path != null && path.canReach()) {
                    t.phase = Phase.COMING;
                    t.seconds = 0;
                    t.carter.setInvisible(false);
                    t.carter.setSilent(false);
                    t.mule.moveTo(t.carter.position().add(0.8, 0, 0.8));
                    t.mule.setNoAi(false);
                    t.mule.setInvisible(false);
                    t.mule.setSilent(false);
                    t.mule.setLeashedTo(t.carter, true);
                    t.carter.getNavigation().moveTo(path, 0.6);
                } else {
                    t.starts.remove(0);
                    if (t.starts.isEmpty()) {
                        why("no way through to " + t.dropAt.toShortString());
                        ShopService.unloadCart(level, world, s);
                        return true;
                    }
                    t.home = t.starts.get(0);
                    t.carter.moveTo(Vec3.atBottomCenterOf(t.home));
                    t.mule.moveTo(Vec3.atBottomCenterOf(t.home));
                }
            }
            case COMING -> {
                walk(t.carter, t.dropAt, 0.6);
                if (t.carter.blockPosition().closerThan(t.dropAt, 1.8)) {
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
                t.carter.getLookControl().setLookAt(Vec3.atCenterOf(t.dropAt));
                Vec3 at = t.mule.position().add(0, 1.0, 0);
                for (String good : s.onCart.keySet()) {
                    level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,
                            new ItemStack(ShopService.item(good))), at.x, at.y, at.z, 4, 0.3, 0.2, 0.3, 0.05);
                }
                if (t.seconds == 1) {
                    level.playSound(null, t.dropAt, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.7f, 1f);
                }
                if (t.seconds >= UNLOAD_SECONDS) {
                    // What he leaves, over the storeroom (Marc, 15 Dec: it has to be seen).
                    Vec3 label = Vec3.atCenterOf(t.dropAt).add(0, 1.6, 0);
                    for (var e : s.onCart.entrySet()) {
                        Labels.show(level, label, Component.translatable("busybusiness.label.delivered", e.getValue(),
                                ShopService.item(e.getKey()).getDescription())
                                .withStyle(net.minecraft.ChatFormatting.GOLD));
                        label = label.add(0, 0.3, 0);
                    }
                    ShopService.unloadCart(level, world, s);
                    level.playSound(null, t.dropAt, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.7f, 1f);
                    level.playSound(null, t.dropAt, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 0.8f);
                    t.phase = Phase.LEAVING;
                    t.seconds = 0;
                }
            }
            case LEAVING -> {
                walk(t.carter, t.home, 0.6);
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
        boolean ours = TRIPS.values().stream().anyMatch(t -> t.carter == e || t.mule == e);
        if (!ours) event.setCanceled(true);
    }

    /** Why the last carter could not set off (for the game tests). */
    public static String lastProblem = "";

    private static boolean why(String problem) {
        lastProblem = problem;
        return false;
    }

    /** Whether a trip is under way to this counter (for the game tests). */
    public static boolean onTheWay(BlockPos counter) {
        return TRIPS.containsKey(counter);
    }

    /** The phase of the trip to this counter, or null (for the game tests). */
    public static String phase(BlockPos counter) {
        Trip t = TRIPS.get(counter);
        return t == null ? null : t.phase.name();
    }
}
