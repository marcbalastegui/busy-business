package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Market day in the game (DESIGN.md 6):
 * <ul>
 *   <li>the sellers from outside stand at the free stalls of the market while the stores are open, with the goods the
 *   core gave them; the player buys from them on Minecraft's trading screen;</li>
 *   <li>the kiosk's peddler also sells the exclusive magnifier, only that day.</li>
 * </ul>
 * The sellers are wandering traders that do not move and are never saved: they come back with the day if the game
 * is restarted.
 */
public final class Vendors {
    private Vendors() {}

    /** The tag of a seller from outside: the id of their shop in the core. */
    static final String TAG = "busybusiness_vendor";
    private static final int CHECK_EVERY_TICKS = 100;
    /** When the stores open and close, in ticks of the day (as the neighbours' stores). */
    private static final int OPENS = 1000, CLOSES = 11000;
    /** Emeralds for the exclusive magnifier, on top of a normal one (Marc: 40 to 50; 45 for now). */
    public static final int EXCLUSIVE_PRICE = 45;

    /** A seller from outside, where they sell and since when they are on their way to it. */
    private record Seller(ServerLevel level, UUID entity, BlockPos bell, int stall, long since) {}

    /** The seller for each shop from outside, by the shop's id. */
    private static final Map<UUID, Seller> SELLERS = new HashMap<>();

    /** A seller on their way out, and since when. */
    private record Leaving(ServerLevel level, BlockPos bell, BlockPos to, long since) {}

    /** The nearest each has got to where they are going, since when, and how many ways out have failed them. */
    private static final class Way {
        BlockPos to;
        double nearest = Double.MAX_VALUE;
        long since;
        int failed;
    }

    private static final Map<UUID, Way> WAYS = new HashMap<>();
    /** No nearer in this long: the way is blocked (a house or the temple in between), and they try another. */
    private static final int STUCK_TICKS = 300, TRIES = 4;

    /** On they go. False: they have not got any nearer for a good while. */
    private static boolean goOn(ServerLevel level, WanderingTrader w, BlockPos to) {
        Way way = WAYS.computeIfAbsent(w.getUUID(), k -> new Way());
        long now = level.getGameTime();
        if (!to.equals(way.to)) {
            way.to = to;
            way.nearest = Double.MAX_VALUE;
        }
        double left = Math.sqrt(to.distSqr(w.blockPosition()));
        if (left < way.nearest - 1) {
            way.nearest = left;
            way.since = now;
        }
        // Far enough to see the way round a whole block of houses, not only the wall in front.
        w.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE).setBaseValue(64);
        w.getNavigation().setMaxVisitedNodesMultiplier(4);
        w.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.6);
        return now - way.since <= STUCK_TICKS;
    }

    private static final Map<UUID, Leaving> LEAVING = new HashMap<>();

    /**
     * A trader who walks only where they are sent. Of their own, as soon as they had no path for a moment they went
     * straight at the place, slower and against whatever house stood in between, or for a stroll.
     */
    private static WanderingTrader seller(ServerLevel level) {
        WanderingTrader w = EntityType.WANDERING_TRADER.create(level);
        if (w != null) w.goalSelector.removeAllGoals(g -> g.getFlags().contains(net.minecraft.world.entity.ai.goal.Goal.Flag.MOVE));
        return w;
    }

    /** Every tick: who is on the way does not stop halfway, and does not try the same blocked step for ever. */
    static void steer(ServerLevel level) {
        SELLERS.values().forEach(s -> {
            if (s.level == level) steer(level, s.entity);
        });
        LEAVING.forEach((id, l) -> {
            if (l.level == level) steer(level, id);
        });
    }

    private static void steer(ServerLevel level, UUID id) {
        if (!(level.getEntity(id) instanceof WanderingTrader w) || w.isNoAi()) return;
        Elbows.standsStill(level, w);
        Way way = WAYS.get(id);
        if (level.getGameTime() % 10 == 0 && w.getNavigation().isDone() && way != null && way.to != null)
            w.getNavigation().moveTo(way.to.getX() + 0.5, way.to.getY(), way.to.getZ() + 0.5, 0.6);
    }

    /**
     * Marc, 18 Dec: they come walking from outside and set up their stall. They start this far from their stall; if
     * they have not got there in this long, they are put there (a village where the way is blocked). Going, they are
     * taken out of the world where nobody sees it, or after this long anyway.
     */
    private static final int COME_FROM = 40, ARRIVE_TICKS = 1800, GONE_TICKS = 3600, WATCHED = 48;
    /** For the game tests: the sellers appear at their stall, as before. */
    public static boolean walking = true;

    /** How many stalls of the market nobody has: the most sellers from outside that can come (0 without market). */
    static int freeStalls(ShopWorld.VillageEntry v) {
        return v.market == null ? 0 : freeStallList(v).size();
    }

    private static List<Integer> freeStallList(ShopWorld.VillageEntry v) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < v.market.stalls(); i++) {
            Optional<Plot> plot = Market.plot(v, i);
            if (plot.isPresent() && plot.get().holder() == null) out.add(i);
        }
        return out;
    }

    private static boolean isOpen(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return time >= OPENS && time < CLOSES;
    }

    /** Every few seconds: the sellers come to their stalls or go, and the peddler takes out or puts away the lens. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % CHECK_EVERY_TICKS != 0) return;
        Set<UUID> wanted = new HashSet<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            peddlers(level, v);
            if (v.market == null || !isOpen(level) || Pillagers.occupied(v)) continue;
            List<Shop> vendors = v.life.stores().vendors();
            List<Integer> stalls = freeStallList(v);
            for (int i = 0; i < vendors.size() && i < stalls.size(); i++) {
                Shop shop = vendors.get(i);
                BlockPos at = v.market.stall(stalls.get(i));
                if (!level.isLoaded(at)) continue;
                wanted.add(shop.id());
                Seller s = SELLERS.get(shop.id());
                if (s != null && s.level == level && level.getEntity(s.entity) instanceof WanderingTrader w && w.isAlive()) {
                    if (w.isNoAi()) {
                        if (w.blockPosition().distSqr(at) > 2) place(w, v, s.stall);
                    } else if (w.blockPosition().closerThan(at, 2.5) || level.getGameTime() - s.since > ARRIVE_TICKS || !goOn(level, w, at)) {
                        WAYS.remove(w.getUUID());
                        settle(level, v, w, s.stall, shop);
                    }
                    continue;
                }
                WanderingTrader w = seller(level);
                if (w == null) continue;
                w.setNoAi(true);
                w.setInvulnerable(true);
                w.setCustomName(shop.name().isEmpty() ? Component.translatable("busybusiness.vendor.name")
                        : Component.translatable("busybusiness.vendor.from", shop.name()));
                w.setCustomNameVisible(false);
                w.getPersistentData().putUUID(TAG, shop.id());
                BlockPos from = walking ? outskirts(level, at) : null;
                if (from == null) {
                    place(w, v, stalls.get(i));
                } else {
                    w.setNoAi(false);
                    w.moveTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 0, 0);
                }
                level.addFreshEntity(w);
                if (from == null) Market.vendorStall(level, v, stalls.get(i), shop);
                SELLERS.put(shop.id(), new Seller(level, w.getUUID(), v.bell, stalls.get(i), level.getGameTime()));
            }
        }
        SELLERS.entrySet().removeIf(e -> {
            Seller s = e.getValue();
            if (s.level != level || wanted.contains(e.getKey())) return false;
            ShopWorld.VillageEntry v = world.villages.values().stream().filter(x -> x.bell.equals(s.bell)).findFirst().orElse(null);
            if (v != null) Market.vendorStall(level, v, s.stall, null);
            Entity e2 = level.getEntity(s.entity);
            if (e2 instanceof WanderingTrader w && w.isAlive() && walking) {
                // They take their things and walk off the way they came.
                // By a side they can really walk to: with the temple behind the stall they went straight at it (Marc, 26 Dec).
                w.setNoAi(false);
                w.setOnGround(true);
                BlockPos to = wayOut(level, w, s.bell);
                if (to == null) to = outskirts(level, w.blockPosition());
                if (to != null) {
                    LEAVING.put(w.getUUID(), new Leaving(level, s.bell, to, level.getGameTime()));
                    return true;
                }
            }
            if (e2 != null) e2.discard();
            return true;
        });
        LEAVING.entrySet().removeIf(e -> {
            Leaving l = e.getValue();
            if (l.level != level) return false;
            if (!(level.getEntity(e.getKey()) instanceof WanderingTrader w) || !w.isAlive()) {
                WAYS.remove(e.getKey());
                return true;
            }
            boolean away = w.blockPosition().closerThan(l.to, 4) || !w.blockPosition().closerThan(l.bell, COME_FROM);
            boolean seen = level.getNearestPlayer(w, WATCHED) != null;
            // Not before the eyes of who follows them (Marc, 26 Dec: one vanished behind the church), as long as there is a way.
            if (!seen && (away || level.getGameTime() - l.since > GONE_TICKS) || level.getGameTime() - l.since > 3 * GONE_TICKS) {
                WAYS.remove(e.getKey());
                w.discard();
                return true;
            }
            if (goOn(level, w, l.to)) return false;
            Way way = WAYS.get(e.getKey());
            way.failed++;
            BlockPos other = wayOut(level, w, l.bell);
            if (!seen && (other == null || way.failed > TRIES)) { // shut in somewhere: out on the street, and away from there
                BlockPos street = CustomerVisits.standable(level, level.getHeightmapPos(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, l.bell.offset(3, 0, 3)));
                if (street != null) w.moveTo(street.getX() + 0.5, street.getY(), street.getZ() + 0.5);
                way.failed = 0;
                other = outskirts(level, w.blockPosition());
            }
            if (other != null) e.setValue(new Leaving(l.level, l.bell, other, l.since));
            way.to = null; // counted anew
            way.since = level.getGameTime();
            return false;
        });
    }

    /** The seller is at the stall: they stand behind the counter they put up. */
    private static void settle(ServerLevel level, ShopWorld.VillageEntry v, WanderingTrader w, int stall, Shop shop) {
        w.getNavigation().stop();
        w.setNoAi(true);
        place(w, v, stall);
        Market.vendorStall(level, v, stall, shop);
    }

    /**
     * Where a seller comes from, or goes to: on the ground {@link #COME_FROM} blocks from there, on the side away from
     * the nearest player if one is near (they are not seen appear). Null if that ground is not loaded.
     */
    private static BlockPos outskirts(ServerLevel level, BlockPos from) {
        var player = level.getNearestPlayer(from.getX(), from.getY(), from.getZ(), 96, false);
        double a = player != null ? Math.atan2(from.getZ() - player.getZ(), from.getX() - player.getX())
                : level.random.nextDouble() * Math.PI * 2;
        BlockPos at = from.offset((int) (Math.cos(a) * COME_FROM), 0, (int) (Math.sin(a) * COME_FROM));
        if (!level.isLoaded(at)) return null;
        return level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    /** For the game tests: the stalls of the market from which a seller would find no way out of the village. */
    public static java.util.List<Integer> shutIn(ServerLevel level, ShopWorld.VillageEntry v) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        if (v.market == null) return out;
        WanderingTrader w = net.minecraft.world.entity.EntityType.WANDERING_TRADER.create(level);
        for (int i = 0; i < v.market.stalls(); i++) {
            place(w, v, i);
            w.setOnGround(true);
            if (wayOut(level, w, v.bell) == null) out.add(i);
        }
        w.discard();
        return out;
    }

    /** For the game tests: a seller walks off from each stall of the market, as when it closes. */
    public static void sendOff(ServerLevel level, ShopWorld.VillageEntry v) {
        for (int i = 0; v.market != null && i < v.market.stalls(); i++) {
            WanderingTrader w = seller(level);
            place(w, v, i);
            w.setOnGround(true);
            BlockPos to = wayOut(level, w, v.bell);
            if (to == null) to = outskirts(level, w.blockPosition());
            if (to == null) continue;
            level.addFreshEntity(w);
            LEAVING.put(w.getUUID(), new Leaving(level, v.bell, to, level.getGameTime()));
        }
    }

    /** And those who have not got out of this village yet: where they are and where they go. */
    public static List<String> notOut(ServerLevel level, ShopWorld.VillageEntry v) {
        return LEAVING.entrySet().stream().filter(e -> e.getValue().bell.equals(v.bell) && level.getEntity(e.getKey()) != null
                && level.getEntity(e.getKey()).blockPosition().closerThan(v.bell, COME_FROM) && !level.getEntity(e.getKey()).blockPosition().closerThan(e.getValue().to, 6))
                .map(e -> level.getEntity(e.getKey()).blockPosition().toShortString() + " -> " + e.getValue().to.toShortString()).toList();
    }

    /** Out of the village by any side they can really walk to, or null. */
    private static BlockPos wayOut(ServerLevel level, WanderingTrader w, BlockPos bell) {
        double from = level.random.nextDouble() * Math.PI * 2;
        w.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE).setBaseValue(64);
        w.getNavigation().setMaxVisitedNodesMultiplier(4);
        for (int i = 0; i < 8; i++) {
            double a = from + i * Math.PI / 4;
            BlockPos at = w.blockPosition().offset((int) (Math.cos(a) * COME_FROM), 0, (int) (Math.sin(a) * COME_FROM));
            if (!level.isLoaded(at)) continue;
            at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            var path = w.getNavigation().createPath(at, 1);
            if (path != null && path.canReach()) return at;
        }
        return null;
    }

    private static void place(WanderingTrader w, ShopWorld.VillageEntry v, int stall) {
        Vec3 at = Vec3.atBottomCenterOf(v.market.stall(stall));
        float yaw = v.market.aisle(stall).toYRot();
        w.moveTo(at.x, at.y, at.z, yaw, 0);
        w.setYHeadRot(yaw);
        w.setYBodyRot(yaw);
    }

    /** Talking to a seller from outside opens their stall. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().hasUUID(TAG)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        UUID id = target.getPersistentData().getUUID(TAG);
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null) continue;
            Optional<Shop> shop = v.life.stores().vendors().stream().filter(s -> s.id().equals(id)).findFirst();
            if (shop.isEmpty()) continue;
            if (StoreTrade.lots(shop.get()).isEmpty()) {
                player.displayClientMessage(Component.translatable("busybusiness.neighbour.sold_out"), true);
            } else {
                StoreTrade.openVendor(level, v, shop.get(), target, () -> isOpen(level) && target.isAlive(), player);
            }
            return;
        }
    }

    /** A seller left over from before a restart does not come back: the market day brings them again. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().hasUUID(TAG)) event.setCanceled(true);
    }

    /** How many sellers from outside stand in the market now (for the game tests). */
    public static long standing(ServerLevel level) {
        return SELLERS.values().stream().filter(s -> s.level == level && level.getEntity(s.entity) != null).count();
    }

    /** How many sellers from outside are at their stall, selling (for the game tests). */
    public static long atStall(ServerLevel level) {
        return SELLERS.values().stream().filter(s -> s.level == level
                && level.getEntity(s.entity) instanceof WanderingTrader w && w.isNoAi()).count();
    }

    // ---------------------------------------------------------------- the exclusive magnifier

    /** On market day the village's peddler also sells the exclusive magnifier; on other days it is put away. */
    private static void peddlers(ServerLevel level, ShopWorld.VillageEntry v) {
        boolean market = v.life.isMarketDay(ShopService.today(v));
        AABB around = new AABB(v.bell).inflate(ShopService.radius(v));
        for (Villager mc : level.getEntitiesOfClass(Villager.class, around,
                x -> x.getVillagerData().getProfession() == ModContent.PEDDLER.get())) {
            sellsExclusive(mc, market);
        }
    }

    /** Puts the exclusive magnifier in this peddler's offers, or takes it out. */
    public static void sellsExclusive(Villager peddler, boolean market) {
        var offers = peddler.getOffers();
        // Once loaded from disk it is a plain offer, which knows nothing of fake emeralds: put it out again.
        if (market) offers.removeIf(o -> o.getResult().is(ModContent.EXCLUSIVE_MAGNIFIER.get()) && !(o instanceof EmeraldOffer));
        boolean has = offers.stream().anyMatch(o -> o.getResult().is(ModContent.EXCLUSIVE_MAGNIFIER.get()));
        if (market && !has) {
            offers.add(new EmeraldOffer(new ItemCost(Items.EMERALD, EXCLUSIVE_PRICE),
                    Optional.of(new ItemCost(ModContent.MAGNIFIER.get(), 1)),
                    new ItemStack(ModContent.EXCLUSIVE_MAGNIFIER.get()), Integer.MAX_VALUE, fakes -> {
                        if (peddler.getTradingPlayer() == null || !(peddler.level() instanceof ServerLevel level)) return;
                        Crimes.village(level, peddler.blockPosition()).ifPresent(v -> Contraband.paidWithFakes(level, v,
                                peddler.getTradingPlayer().getUUID(), peddler.getUUID(), null, fakes));
                    }));
        } else if (!market && has) {
            offers.removeIf(o -> o.getResult().is(ModContent.EXCLUSIVE_MAGNIFIER.get()));
        }
    }
}
