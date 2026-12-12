package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import io.github.marcbalastegui.busybusiness.network.BoardPayload;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import io.github.marcbalastegui.busybusiness.network.TillPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The shop in the world (DESIGN.md 4.4): what happens when a counter is placed or broken, what each block opens,
 * and the day of each village. Everything here runs on the server; the money logic itself is the core's.
 * All figures are provisional.
 */
public final class ShopService {
    private ShopService() {}

    /** How far from the counter the storerooms, till and board may stand, and the owner counts as present. */
    public static final int SHOP_RADIUS = 8;
    /** How far from the counter a bell makes it part of that village. */
    public static final int VILLAGE_RADIUS = 64;
    /** The most days lived at once when a village comes back into view (a long trip should not freeze the game). */
    public static final int MAX_CATCH_UP_DAYS = 7;
    /** A villager not seen this many days in a row is taken as dead or gone. */
    public static final int UNSEEN_DAYS_TO_FORGET = 3;
    /** Daytime ticks of a Minecraft day: the share of them spent at the counter is the presence. */
    private static final int DAYTIME_TICKS = 12000;
    private static final int CHECK_EVERY_TICKS = 20;

    // ---- placing and breaking the counter

    public static void counterPlaced(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        Component custom = stack.get(DataComponents.CUSTOM_NAME);
        registerCounter(level, pos, player.getUUID(), player.getGameProfile().getName(),
                custom == null ? null : custom.getString());
        player.sendSystemMessage(Component.translatable("busybusiness.counter.placed"));
    }

    /** A counter now stands here: the shop exists, still without a sector. */
    public static void registerCounter(ServerLevel level, BlockPos pos, UUID owner, String ownerName, String customName) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = new ShopWorld.ShopEntry(pos.immutable(), owner, ownerName, customName);
        world.shops.put(entry.counter, entry);
        world.setDirty();
    }

    /** The owner chose the sector: the shop opens and joins the nearest village. Returns false if it could not. */
    public static boolean startShop(ServerLevel level, BlockPos pos, String sector) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = world.shops.get(pos);
        if (entry == null || entry.shop != null) return false;
        if (BusyBusiness.CATALOG.goods().stream().noneMatch(g -> g.sector().equals(sector))) return false;
        entry.shop = new Shop(UUID.randomUUID(), entry.displayName(), sector);
        attachToVillage(level, world, entry);
        world.setDirty();
        return true;
    }

    public static void counterRemoved(ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = world.shops.remove(pos);
        if (entry == null) return;
        if (entry.shop != null) {
            if (entry.bell != null && world.villages.containsKey(entry.bell)) {
                world.villages.get(entry.bell).village.removeShop(entry.shop.id());
            }
            // The whole emeralds in the till drop; the fraction written down is lost with the book.
            int emeralds = (int) (entry.shop.till() / 100);
            while (emeralds > 0) {
                int n = Math.min(64, emeralds);
                Block.popResource(level, pos, new ItemStack(Items.EMERALD, n));
                emeralds -= n;
            }
        }
        world.setDirty();
    }

    // ---- finding things

    /** The shop whose counter is nearest to this position, within {@link #SHOP_RADIUS}. */
    static Optional<ShopWorld.ShopEntry> shopNear(ShopWorld world, BlockPos pos) {
        ShopWorld.ShopEntry best = null;
        double bestDist = Double.MAX_VALUE;
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            double d = s.counter.distSqr(pos);
            if (d <= (double) SHOP_RADIUS * SHOP_RADIUS && d < bestDist) {
                best = s;
                bestDist = d;
            }
        }
        return Optional.ofNullable(best);
    }

    /** The bell nearest to the counter, within {@link #VILLAGE_RADIUS}. */
    static Optional<BlockPos> bellNear(ServerLevel level, BlockPos pos) {
        return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), pos, VILLAGE_RADIUS,
                PoiManager.Occupancy.ANY);
    }

    /** Joins the shop to the village of the nearest bell, creating that village the first time. */
    private static void attachToVillage(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        if (entry.bell != null || entry.shop == null) return;
        Optional<BlockPos> bell = bellNear(level, entry.counter);
        if (bell.isEmpty()) return;
        ShopWorld.VillageEntry v = world.villages.computeIfAbsent(bell.get().immutable(), b -> {
            ShopWorld.VillageEntry created = new ShopWorld.VillageEntry(b,
                    new Village(b.toShortString(), BusyBusiness.CATALOG, BusyBusiness.TUNING));
            created.lastDay = level.getDayTime() / 24000L;
            return created;
        });
        countVillagers(level, v);
        v.village.addShop(entry.shop);
        entry.bell = v.bell;
        world.setDirty();
    }

    private static boolean ownerOrTell(ShopWorld.ShopEntry entry, ServerPlayer player) {
        if (entry.owner.equals(player.getUUID())) return true;
        player.displayClientMessage(Component.translatable("busybusiness.shop.not_yours", entry.ownerName), true);
        return false;
    }

    private static boolean closeEnough(Player player, BlockPos pos) {
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64;
    }

    // ---- what each block opens

    public static void openCounter(ServerLevel level, BlockPos pos, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = world.shops.get(pos);
        if (entry == null || !ownerOrTell(entry, player)) return;
        List<Component> lines = new ArrayList<>();
        if (entry.shop != null) {
            attachToVillage(level, world, entry);
            ShopWorld.VillageEntry v = entry.bell == null ? null : world.villages.get(entry.bell);
            lines.add(Component.translatable("busybusiness.sector." + entry.shop.sector()));
            if (v == null) {
                lines.add(Component.translatable("busybusiness.counter.no_village", VILLAGE_RADIUS));
            } else {
                lines.add(Component.translatable("busybusiness.counter.village", v.bell.toShortString(),
                        v.village.villagers().size()));
            }
            lines.add(Component.translatable("busybusiness.counter.presence_today",
                    Math.round(Math.min(1.0, entry.presenceTicks / (double) DAYTIME_TICKS) * 100)));
            lines.add(Component.empty());
            if (entry.lastPage == null) lines.add(Component.translatable("busybusiness.counter.no_page"));
            else lines.addAll(entry.lastPage.lines());
        }
        Component title = entry.customName != null ? Component.literal(entry.customName)
                : Component.translatable("busybusiness.shop.name", entry.ownerName);
        PacketDistributor.sendToPlayer(player, new CounterPayload(pos, title, entry.shop == null, lines));
    }

    public static void chooseSector(ServerPlayer player, BlockPos pos, String sector) {
        if (!(player.level() instanceof ServerLevel level) || !closeEnough(player, pos)) return;
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = world.shops.get(pos);
        if (entry == null || entry.shop != null || !ownerOrTell(entry, player)) return;
        if (startShop(level, pos, sector)) openCounter(level, pos, player);
    }

    public static void openTill(ServerLevel level, BlockPos pos, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.ShopEntry> entry = shopNear(world, pos);
        if (entry.isEmpty() || entry.get().shop == null) {
            player.displayClientMessage(Component.translatable("busybusiness.shop.none_near", SHOP_RADIUS), true);
            return;
        }
        if (!ownerOrTell(entry.get(), player)) return;
        PacketDistributor.sendToPlayer(player, new TillPayload(pos, entry.get().shop.till()));
    }

    public static void takeFromTill(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level) || !closeEnough(player, pos)) return;
        if (!level.getBlockState(pos).is(ModContent.TILL.get())) return;
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.ShopEntry> entry = shopNear(world, pos);
        if (entry.isEmpty() || entry.get().shop == null || !ownerOrTell(entry.get(), player)) return;
        Shop shop = entry.get().shop;
        int emeralds = (int) (shop.till() / 100);
        if (emeralds > 0 && shop.takeFromTill(emeralds * 100L)) {
            while (emeralds > 0) {
                int n = Math.min(64, emeralds);
                ItemStack stack = new ItemStack(Items.EMERALD, n);
                if (!player.getInventory().add(stack)) player.drop(stack, false);
                emeralds -= n;
            }
            world.setDirty();
        }
        PacketDistributor.sendToPlayer(player, new TillPayload(pos, shop.till()));
    }

    public static void openBoard(ServerLevel level, BlockPos pos, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.ShopEntry> entry = shopNear(world, pos);
        if (entry.isEmpty() || entry.get().shop == null) {
            player.displayClientMessage(Component.translatable("busybusiness.shop.none_near", SHOP_RADIUS), true);
            return;
        }
        if (!ownerOrTell(entry.get(), player)) return;
        Shop shop = entry.get().shop;
        attachToVillage(level, world, entry.get());
        ShopWorld.VillageEntry v = entry.get().bell == null ? null : world.villages.get(entry.get().bell);
        Map<String, Integer> stock = countStorerooms(level, world, entry.get());
        List<BoardPayload.Row> rows = new ArrayList<>();
        for (Good g : BusyBusiness.CATALOG.goods()) {
            if (!shop.covers(g.sector())) continue;
            long lonja = v == null ? g.baseValue() : v.village.lonja().price(g.id());
            rows.add(new BoardPayload.Row(g.id(), shop.prices().getOrDefault(g.id(), 0L), lonja,
                    stock.getOrDefault(g.id(), 0)));
        }
        PacketDistributor.sendToPlayer(player, new BoardPayload(pos, rows));
    }

    /** Prices in cents per good; 0 rubs the good off the board. */
    public static void setPrices(ServerPlayer player, BlockPos pos, Map<String, Long> prices) {
        if (!(player.level() instanceof ServerLevel level) || !closeEnough(player, pos)) return;
        if (!level.getBlockState(pos).is(ModContent.PRICE_BOARD.get())) return;
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.ShopEntry> entry = shopNear(world, pos);
        if (entry.isEmpty() || entry.get().shop == null || !ownerOrTell(entry.get(), player)) return;
        Shop shop = entry.get().shop;
        for (var e : prices.entrySet()) {
            Good good = BusyBusiness.CATALOG.goods().stream().filter(g -> g.id().equals(e.getKey())).findFirst()
                    .orElse(null);
            if (good == null || !shop.covers(good.sector())) continue;
            long cents = e.getValue();
            if (cents <= 0) shop.removePrice(good.id());
            else shop.setPrice(good.id(), Math.min(cents, Money.emeralds(1000)));
        }
        world.setDirty();
        player.displayClientMessage(Component.translatable("busybusiness.board.saved"), true);
    }

    public static boolean mayOpenStoreroom(ServerLevel level, BlockPos pos, ServerPlayer player) {
        Optional<ShopWorld.ShopEntry> entry = shopNear(ShopWorld.get(level), pos);
        return entry.isEmpty() || ownerOrTell(entry.get(), player);
    }

    // ---- storerooms

    private static String goodId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static boolean isGood(String id) {
        return BusyBusiness.CATALOG.goods().stream().anyMatch(g -> g.id().equals(id));
    }

    /** The storerooms that belong to this shop: within reach of its counter and nearer to it than to any other. */
    private static List<StoreroomBlockEntity> storerooms(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        List<StoreroomBlockEntity> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(entry.counter.offset(-SHOP_RADIUS, -SHOP_RADIUS, -SHOP_RADIUS),
                entry.counter.offset(SHOP_RADIUS, SHOP_RADIUS, SHOP_RADIUS))) {
            if (!level.isLoaded(p)) continue;
            if (level.getBlockEntity(p) instanceof StoreroomBlockEntity s
                    && shopNear(world, p).map(n -> n == entry).orElse(false)) {
                out.add(s);
            }
        }
        return out;
    }

    private static Map<String, Integer> countStorerooms(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        Map<String, Integer> count = new HashMap<>();
        for (StoreroomBlockEntity s : storerooms(level, world, entry)) {
            for (int i = 0; i < s.getContainerSize(); i++) {
                ItemStack stack = s.getItem(i);
                if (stack.isEmpty()) continue;
                String id = goodId(stack);
                if (isGood(id)) count.merge(id, stack.getCount(), Integer::sum);
            }
        }
        return count;
    }

    /** Morning: what the player put in or took out since yesterday goes into the shop's books. */
    private static void readStorerooms(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        Map<String, Integer> physical = countStorerooms(level, world, entry);
        Set<String> goods = new HashSet<>(physical.keySet());
        goods.addAll(entry.shop.storedGoods());
        for (String g : goods) {
            int diff = physical.getOrDefault(g, 0) - entry.shop.stockOf(g);
            if (diff > 0) entry.shop.stock(g, diff);
            else if (diff < 0) entry.shop.remove(g, -diff);
        }
    }

    /** Evening: what was sold or went bad leaves the storerooms. */
    private static void writeStorerooms(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        List<StoreroomBlockEntity> rooms = storerooms(level, world, entry);
        Map<String, Integer> physical = countStorerooms(level, world, entry);
        for (var e : physical.entrySet()) {
            int excess = e.getValue() - entry.shop.stockOf(e.getKey());
            for (StoreroomBlockEntity s : rooms) {
                for (int i = 0; i < s.getContainerSize() && excess > 0; i++) {
                    ItemStack stack = s.getItem(i);
                    if (stack.isEmpty() || !goodId(stack).equals(e.getKey())) continue;
                    int take = Math.min(excess, stack.getCount());
                    s.removeItem(i, take);
                    excess -= take;
                }
                s.setChanged();
            }
        }
    }

    // ---- villagers

    /** Counts the village's villagers: new ones join, trades are updated, the long unseen are forgotten. */
    static void countVillagers(ServerLevel level, ShopWorld.VillageEntry v) {
        AABB area = new AABB(v.bell).inflate(VILLAGE_RADIUS);
        Map<UUID, String> seen = new LinkedHashMap<>();
        for (var mc : level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, area,
                e -> !e.isBaby() && e.isAlive())) {
            Optional<GlobalPos> meeting = mc.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
            if (meeting.isPresent() && !meeting.get().pos().equals(v.bell)) continue; // another village's
            String trade = BuiltInRegistries.VILLAGER_PROFESSION.getKey(mc.getVillagerData().getProfession()).toString();
            // Trades the economy does not know yet count as jobless for now (provisional).
            if (BusyBusiness.CATALOG.profession(trade).isEmpty()) trade = Village.JOBLESS;
            seen.put(mc.getUUID(), trade);
        }
        Random random = new Random(level.getSeed() ^ v.bell.asLong());
        for (var e : seen.entrySet()) {
            v.unseen.remove(e.getKey());
            Optional<Villager> known = v.village.villager(e.getKey());
            var profession = BusyBusiness.CATALOG.profession(e.getValue()).orElseThrow();
            if (known.isEmpty()) {
                v.village.addVillager(new Villager(e.getKey(), profession, Money.emeralds(5), random));
            } else if (!known.get().profession().id().equals(e.getValue())) {
                Villager changed = Villager.restore(known.get().snapshot(), profession);
                v.village.removeVillager(e.getKey());
                v.village.addVillager(changed);
            }
        }
        for (Villager known : List.copyOf(v.village.villagers())) {
            if (seen.containsKey(known.id())) continue;
            int n = v.unseen.merge(known.id(), 1, Integer::sum);
            if (n >= UNSEEN_DAYS_TO_FORGET) {
                v.village.removeVillager(known.id());
                v.unseen.remove(known.id());
            }
        }
    }

    // ---- the day

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % CHECK_EVERY_TICKS != 0) return;
        ShopWorld world = ShopWorld.get(level);
        if (world.shops.isEmpty()) return;
        boolean daytime = level.getDayTime() % 24000L < DAYTIME_TICKS;
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (!daytime || s.shop == null || !level.isLoaded(s.counter)) continue;
            Player owner = level.getPlayerByUUID(s.owner);
            if (owner != null && !owner.isSpectator() && closeEnough(owner, s.counter)) {
                s.presenceTicks = Math.min(DAYTIME_TICKS, s.presenceTicks + CHECK_EVERY_TICKS);
                world.setDirty();
            }
        }
        long today = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.lastDay < 0 || today < v.lastDay) { // first time, or the time was set back
                v.lastDay = today;
                world.setDirty();
                continue;
            }
            if (today == v.lastDay || !anyCounterLoaded(level, world, v)) continue;
            liveDays(level, world, v, (int) Math.min(MAX_CATCH_UP_DAYS, today - v.lastDay), null);
            v.lastDay = today;
        }
    }

    private static boolean anyCounterLoaded(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        return world.shops.values().stream().anyMatch(s -> v.bell.equals(s.bell) && level.isLoaded(s.counter));
    }

    /**
     * Lives {@code days} days of a village. The first uses the presence measured at each counter; the rest (days
     * the player was away) nobody was at the counter. {@code forcedPresence} overrides that (debug command).
     */
    public static void liveDays(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, int days,
                                Double forcedPresence) {
        List<ShopWorld.ShopEntry> shops = world.shops.values().stream()
                .filter(s -> v.bell.equals(s.bell) && s.shop != null).toList();
        countVillagers(level, v);
        for (ShopWorld.ShopEntry s : shops) {
            if (level.isLoaded(s.counter)) readStorerooms(level, world, s);
        }
        for (int d = 0; d < days; d++) {
            for (ShopWorld.ShopEntry s : shops) {
                boolean loaded = level.isLoaded(s.counter);
                double presence = forcedPresence != null ? forcedPresence
                        : d == 0 ? Math.min(1.0, s.presenceTicks / (double) DAYTIME_TICKS) : 0;
                s.shop.setPlayerPresence(loaded ? presence : 0);
            }
            v.village.simulateDay(new Random(level.getSeed() ^ v.bell.asLong() * 31 ^ v.village.day()));
            for (ShopWorld.ShopEntry s : shops) {
                double presence = s.shop.attendance();
                ShopDayLedger page = s.shop.closeDay();
                s.lastPage = PageData.of(v.village.day(), page, presence, v.village.reputationOf(s.shop.id()));
            }
        }
        for (ShopWorld.ShopEntry s : shops) {
            s.presenceTicks = 0;
            if (level.isLoaded(s.counter)) writeStorerooms(level, world, s);
        }
        world.setDirty();
    }

    /** Debug: lives one day in every village of this dimension, as if the owners had minded their counters. */
    public static int liveOneDayEverywhere(ServerLevel level) {
        ShopWorld world = ShopWorld.get(level);
        for (ShopWorld.ShopEntry s : world.shops.values()) attachToVillage(level, world, s);
        for (ShopWorld.VillageEntry v : world.villages.values()) liveDays(level, world, v, 1, 1.0);
        return world.villages.size();
    }

    /** The village nearest to a position, for the debug command. */
    public static Optional<ShopWorld.VillageEntry> villageNear(ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        return world.villages.values().stream().min((a, b) -> Double.compare(a.bell.distSqr(pos), b.bell.distSqr(pos)));
    }

    static Item item(String goodId) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(goodId));
    }
}
