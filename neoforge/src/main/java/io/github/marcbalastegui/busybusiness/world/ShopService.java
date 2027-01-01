package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.staff.StaffNotice;
import io.github.marcbalastegui.busybusiness.core.company.AgencyNotice;
import io.github.marcbalastegui.busybusiness.core.land.TownHallNotice;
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

import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.bank.Notice;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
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
    /**
     * The most days lived in one go when a village comes back into view. Every missed day is lived (rent and
     * wages too), a batch per second, so a long trip neither freezes the game nor skips the fixed costs.
     */
    public static final int CATCH_UP_BATCH_DAYS = 28;
    /** A villager not seen this many days in a row is taken as dead or gone. */
    public static final int UNSEEN_DAYS_TO_FORGET = 3;
    /** Daytime ticks of a Minecraft day: the share of them spent at the counter is the presence. */
    private static final int DAYTIME_TICKS = 12000;
    private static final int CHECK_EVERY_TICKS = 20;

    /** Whether a position is loaded. Only the game tests change it, to pretend a counter is far away. */
    public static java.util.function.BiPredicate<ServerLevel, BlockPos> loadedCheck = ServerLevel::isLoaded;

    static boolean loaded(ServerLevel level, BlockPos pos) {
        return loadedCheck.test(level, pos);
    }

    // ---- placing and breaking the counter

    public static void counterPlaced(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        Component custom = stack.get(DataComponents.CUSTOM_NAME);
        registerCounter(level, pos, player.getUUID(), player.getGameProfile().getName(),
                custom == null ? null : custom.getString());
        player.sendSystemMessage(Component.translatable("busybusiness.counter.placed"));
    }

    /** A counter now stands here: it joins the nearest village and, if its owner has a company there, opens. */
    public static void registerCounter(ServerLevel level, BlockPos pos, UUID owner, String ownerName, String customName) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = new ShopWorld.ShopEntry(pos.immutable(), owner, ownerName, customName);
        world.shops.put(entry.counter, entry);
        refreshShop(level, world, entry);
        world.setDirty();
    }

    public static void counterRemoved(ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = world.shops.remove(pos);
        if (entry == null) return;
        if (entry.shop != null) {
            if (entry.bell != null && world.villages.containsKey(entry.bell)) {
                world.villages.get(entry.bell).village.removeShop(entry.shop.id());
                world.villages.get(entry.bell).townHall.removeShop(entry.shop);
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

    /** How far from its bell this village reaches: further than {@link #VILLAGE_RADIUS} if it was laid out in blocks. */
    public static int radius(ShopWorld.VillageEntry v) { return v.town.radius > 0 ? v.town.radius : VILLAGE_RADIUS; }

    static int radius(ServerLevel level, BlockPos bell) {
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(bell);
        return v == null ? VILLAGE_RADIUS : radius(v);
    }

    /** The bell nearest to the counter, within the village's reach. */
    static Optional<BlockPos> bellNear(ServerLevel level, BlockPos pos) {
        Optional<BlockPos> planned = ShopWorld.get(level).plannedBell(pos);
        if (planned.isPresent()) return planned;
        return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), pos, VILLAGE_RADIUS,
                PoiManager.Occupancy.ANY).map(b -> Bells.of(ShopWorld.get(level), b));
    }

    /** The village around this bell, created (and its villagers counted) the first time. */
    static ShopWorld.VillageEntry villageAt(ServerLevel level, ShopWorld world, BlockPos bell) {
        bell = Bells.of(world, bell); // a second bell of a village that is already known
        ShopWorld.VillageEntry v = world.villages.get(bell);
        if (v != null) return v;
        v = world.newVillage(bell.immutable());
        v.lastDay = level.getDayTime() / 24000L;
        world.villages.put(v.bell, v);
        countVillagers(level, v);
        world.setDirty();
        return v;
    }

    /**
     * Joins the counter to the village of the nearest bell and, if its owner has a company there, makes it one of
     * the company's shops: it sells what the company's licences cover (DESIGN.md 3). A shop from before the agency
     * (sector chosen at the counter) keeps selling until its owner registers a company in that village.
     */
    static void refreshShop(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        if (entry.bell == null) {
            Optional<BlockPos> bell = bellNear(level, entry.counter);
            if (bell.isEmpty()) return;
            ShopWorld.VillageEntry v = villageAt(level, world, bell.get());
            entry.bell = v.bell;
            if (entry.shop != null) v.village.addShop(entry.shop);
            world.setDirty();
        }
        ShopWorld.VillageEntry v = world.villages.get(entry.bell);
        Optional<Company> company = v == null || v.agency == null ? Optional.empty() : v.agency.companyOf(entry.owner);
        if (company.isEmpty()) {
            // An old shop from before the agency: without a company it has no land, so it does not sell.
            if (entry.shop != null && entry.shop.hasPremises()) entry.shop.setPremises(false);
            return;
        }
        if (entry.shop == null) {
            String sector = company.get().licences().keySet().iterator().next();
            entry.shop = new Shop(UUID.randomUUID(), company.get().name(), sector);
            v.village.addShop(entry.shop);
            v.agency.registerShop(company.get(), entry.shop);
            world.setDirty();
        } else if (!company.get().shops().contains(entry.shop)) {
            v.agency.registerShop(company.get(), entry.shop);
            world.setDirty();
        }
        refreshPremises(v, entry, company.get());
    }

    /**
     * A counter only sells on land its company rents or owns (DESIGN.md 4.7): the stall or plot under it becomes
     * the shop's premises, and the zone sets how many customers come by.
     */
    static void refreshPremises(ShopWorld.VillageEntry v, ShopWorld.ShopEntry entry, Company company) {
        if (entry.shop == null) return;
        Optional<Plot> plot = v.townHall.heldAt(company.id(), entry.counter.getX(), entry.counter.getZ());
        if (plot.isPresent() && plot.get().shop() == entry.shop) return;
        if (plot.isPresent() && plot.get().shop() == null) {
            v.townHall.placeShop(company.id(), entry.shop, plot.get());
        } else if (entry.shop.hasPremises() || plot.isPresent()) {
            v.townHall.removeShop(entry.shop); // off its land, or another counter already stands on that land
        }
    }

    /** The shops of a village, refreshed: they join their company and find their premises. */
    static void refreshVillageShops(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        world.shops.values().stream().filter(s -> v.bell.equals(s.bell)).toList()
                .forEach(s -> refreshShop(level, world, s));
        Market.dress(level, v);
    }

    /** The company that owns this shop, if it has one. */
    static Optional<Company> companyOf(ShopWorld world, ShopWorld.ShopEntry entry) {
        ShopWorld.VillageEntry v = entry.bell == null ? null : world.villages.get(entry.bell);
        if (v == null || v.agency == null || entry.shop == null) return Optional.empty();
        return v.agency.companyOf(entry.owner).filter(c -> c.shops().contains(entry.shop));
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
        refreshShop(level, world, entry);
        ShopWorld.VillageEntry v = entry.bell == null ? null : world.villages.get(entry.bell);
        List<Component> lines = new ArrayList<>();
        if (v == null) {
            lines.add(Component.translatable("busybusiness.counter.no_village", VILLAGE_RADIUS));
        } else {
            lines.add(Component.translatable("busybusiness.counter.village", v.bell.toShortString(),
                    v.village.villagers().size()));
        }
        if (entry.shop == null) {
            if (v != null) lines.add(Component.translatable("busybusiness.counter.register_first"));
        } else {
            lines.add(sectorList(entry.shop.sectors()));
            lines.add(premisesLine(v, entry));
            lines.add(Component.translatable("busybusiness.counter.presence_today",
                    Math.round(Math.min(1.0, entry.presenceTicks / (double) DAYTIME_TICKS) * 100)));
            lines.add(Component.empty());
            if (entry.lastPage == null) lines.add(Component.translatable("busybusiness.counter.no_page"));
            else lines.addAll(entry.lastPage.lines());
            if (!entry.supplyNotes.isEmpty()) {
                lines.add(Component.empty());
                lines.add(Component.translatable("busybusiness.supply.notes_title"));
                lines.addAll(entry.supplyNotes);
            }
        }
        Optional<Company> company = companyOf(world, entry);
        Component title = entry.customName != null ? Component.literal(entry.customName)
                : company.isPresent() ? Component.literal(company.get().name())
                : Component.translatable("busybusiness.shop.name", entry.ownerName);
        // The cash book is kept at the counter: its owner gets it here if they do not carry it (proposal, 13 Dec).
        if (company.isPresent() && player.getUUID().equals(entry.owner) && world.books.containsKey(company.get().id())) {
            CashBookService.handOver(player, company.get());
        }
        PacketDistributor.sendToPlayer(player, counterData(v, entry, pos, title, lines, company.isPresent()
                && world.books.containsKey(company.get().id())));
    }

    /** The counter's page and cards as data (docs/GUI_TIENDA_Y_PAPELES.md); the text lines go along for tooltips. */
    static CounterPayload counterData(ShopWorld.VillageEntry v, ShopWorld.ShopEntry entry, BlockPos pos,
                                      Component title, List<Component> lines, boolean hasBook) {
        CounterPayload.State state = v == null ? CounterPayload.State.NO_VILLAGE
                : entry.shop == null ? CounterPayload.State.REGISTER_FIRST
                : !entry.shop.hasPremises() ? CounterPayload.State.NO_PREMISES : CounterPayload.State.OPEN;
        List<CounterPayload.Sale> sales = new ArrayList<>();
        List<CounterPayload.Comment> comments = new ArrayList<>();
        int day = -1;
        if (entry.lastPage != null) {
            PageData p = entry.lastPage;
            day = p.day();
            p.sold().forEach((good, units) -> sales.add(new CounterPayload.Sale(good, units,
                    p.revenue().getOrDefault(good, 0L))));
            for (PageData.Comment c : p.comments()) {
                comments.add(new CounterPayload.Comment(c.reaction().toLowerCase(java.util.Locale.ROOT), c.goodId(),
                        c.professionId(), c.count()));
            }
        }
        String premises = "";
        Component zone = Component.empty();
        int reach = 0;
        if (v != null && entry.shop != null && entry.shop.hasPremises()) {
            Optional<Plot> plot = v.townHall.plots().stream().filter(p -> p.shop() == entry.shop).findFirst();
            if (plot.isPresent()) {
                premises = plot.get().kind() == Plot.Kind.STALL ? "stall" : "plot";
                zone = Component.translatable("busybusiness.zone." + v.townHall.zoneOf(plot.get()).name()
                        .toLowerCase(java.util.Locale.ROOT));
                reach = (int) Math.round(entry.shop.reach() * 100);
            }
        }
        int presence = presencePercent(entry);
        boolean open = entry.shop != null;
        return new CounterPayload(pos, title, lines, state, day,
                entry.lastPage == null ? 0 : entry.lastPage.customers(), sales, comments, premises, zone, reach, presence,
                open ? List.copyOf(entry.shop.sectors()) : List.of(), List.copyOf(entry.supplyCards), hasBook,
                open && v != null ? premisesLine(v, entry) : Component.empty(),
                Component.translatable("busybusiness.counter.presence_today", presence),
                open ? sectorList(entry.shop.sectors()) : Component.empty(),
                entry.lastPage == null ? List.of() : entry.lastPage.lines());
    }

    /** How much of today the owner has been at the counter, in percent. */
    static int presencePercent(ShopWorld.ShopEntry entry) {
        return (int) Math.round(Math.min(1.0, entry.presenceTicks / (double) DAYTIME_TICKS) * 100);
    }

    /** The counter's "Cash book" button: hands the book over if the owner does not carry it, and opens it. */
    public static void openBook(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level) || !closeEnough(player, pos)) return;
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry entry = world.shops.get(pos);
        if (entry == null || !ownerOrTell(entry, player)) return;
        Optional<Company> company = companyOf(world, entry);
        if (company.isEmpty() || !world.books.containsKey(company.get().id())) return;
        CashBookService.handOver(player, company.get());
        CashBookService.show(level, player, CashBookService.bookItem(company.get()));
    }

    /** "Sells: Food, Tools", in the player's language. */
    /** Where the shop stands: its stall or plot and zone, or why it does not sell. */
    static Component premisesLine(ShopWorld.VillageEntry v, ShopWorld.ShopEntry entry) {
        if (!entry.shop.hasPremises()) return Component.translatable("busybusiness.counter.no_premises");
        Optional<Plot> plot = v.townHall.plots().stream().filter(p -> p.shop() == entry.shop).findFirst();
        if (plot.isEmpty()) return Component.translatable("busybusiness.counter.no_premises");
        return Component.translatable(plot.get().kind() == Plot.Kind.STALL ? "busybusiness.counter.on_stall"
                        : "busybusiness.counter.on_plot",
                Component.translatable("busybusiness.zone." + v.townHall.zoneOf(plot.get()).name().toLowerCase(java.util.Locale.ROOT)),
                Math.round(entry.shop.reach() * 100));
    }

    static Component sectorList(java.util.Collection<String> sectors) {
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        boolean first = true;
        for (String sector : sectors) {
            if (!first) list.append(", ");
            list.append(Component.translatable("busybusiness.sector." + sector));
            first = false;
        }
        if (first) list.append(Component.translatable("busybusiness.sector.none"));
        return Component.translatable("busybusiness.counter.sells", list);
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
        refreshShop(level, world, entry.get());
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
        // The price cap of the village's laws (DESIGN.md 6, "Elecciones y leyes"): no food dearer than that.
        ShopWorld.VillageEntry village = entry.get().bell == null ? null : world.villages.get(entry.get().bell);
        boolean capped = false;
        for (var e : prices.entrySet()) {
            Good good = BusyBusiness.CATALOG.goods().stream().filter(g -> g.id().equals(e.getKey())).findFirst()
                    .orElse(null);
            if (good == null || !shop.covers(good.sector())) continue;
            long cents = e.getValue();
            if (village != null && village.life != null
                    && village.life.government().has(io.github.marcbalastegui.busybusiness.core.life.Government.Law.FOOD_CAP)
                    && BusyBusiness.CATALOG.foods().stream().anyMatch(f -> f.id().equals(good.id()))) {
                long cap = Math.round(village.village.fairPrice(good.id()) * village.life.government().tuning().foodCap());
                if (cents > cap) {
                    cents = cap;
                    capped = true;
                }
            }
            if (cents <= 0) shop.removePrice(good.id());
            else shop.setPrice(good.id(), Math.min(cents, Money.emeralds(1000)));
        }
        world.setDirty();
        player.displayClientMessage(Component.translatable(capped ? "busybusiness.gov.capped" : "busybusiness.board.saved"), true);
    }

    public static boolean mayOpenStoreroom(ServerLevel level, BlockPos pos, ServerPlayer player) {
        Optional<ShopWorld.ShopEntry> entry = shopNear(ShopWorld.get(level), pos);
        return entry.isEmpty() || ownerOrTell(entry.get(), player);
    }

    // ---- storerooms

    /**
     * How fresh each good of this storeroom is, for its screen: the shop's batches and how many units of the good
     * lie in the storerooms the counter empties before this one. Empty if the storeroom belongs to no shop.
     */
    public static Map<String, io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh> freshness(
            ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.ShopEntry> entry = shopNear(world, pos);
        if (entry.isEmpty() || entry.get().shop == null) return Map.of();
        layOut(level, world, entry.get()); // the player may have moved things about since: by age again
        Map<String, Integer> before = new HashMap<>();
        Map<String, io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh> out = new LinkedHashMap<>();
        for (StoreroomBlockEntity s : storerooms(level, world, entry.get())) {
            boolean here = s.getBlockPos().equals(pos);
            for (int i = 0; i < s.getContainerSize(); i++) {
                ItemStack stack = s.getItem(i);
                if (stack.isEmpty() || !isGood(goodId(stack))) continue;
                String good = goodId(stack);
                if (here && !out.containsKey(good)) {
                    int life = BusyBusiness.CATALOG.shelfLife(good);
                    List<int[]> batches = new ArrayList<>();
                    for (var b : entry.get().shop.batchesOf(good, life)) batches.add(new int[]{b.units(), b.daysLeft()});
                    out.put(good, new io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh(life,
                            before.getOrDefault(good, 0), batches));
                }
                if (!here) before.merge(good, stack.getCount(), Integer::sum);
            }
            if (here) break;
        }
        return out;
    }

    static String goodId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    static boolean isGood(String id) {
        return BusyBusiness.CATALOG.goods().stream().anyMatch(g -> g.id().equals(id));
    }

    /** The storerooms that belong to this shop: within reach of its counter and nearer to it than to any other. */
    /** The storerooms of a shop (the carter needs one to unload at). */
    static List<StoreroomBlockEntity> storeroomsOf(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        return storerooms(level, world, entry);
    }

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
        // The highest first: what goes off is kept off the floor, away from a flood ({@link Downpours}).
        out.sort(java.util.Comparator.comparingInt((StoreroomBlockEntity x) -> -x.getBlockPos().getY()));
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
    static void readStorerooms(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        Map<String, Integer> physical = countStorerooms(level, world, entry);
        // What is still on the carter's mule is the shop's too: it is not missing from the storerooms.
        trimCart(entry);
        entry.onCart.forEach((g, n) -> physical.merge(g, n, Integer::sum));
        Set<String> goods = new HashSet<>(physical.keySet());
        goods.addAll(entry.shop.storedGoods());
        for (String g : goods) {
            int diff = physical.getOrDefault(g, 0) - entry.shop.stockOf(g);
            if (diff > 0) entry.shop.stock(g, diff);
            else if (diff < 0) entry.shop.remove(g, -diff);
        }
    }

    /** Counts the storerooms' slots, and those holding things that are not goods, for the days the counter is away. */
    private static void measureRoom(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        int slots = 0;
        int junk = 0;
        for (StoreroomBlockEntity s : storerooms(level, world, entry)) {
            for (int i = 0; i < s.getContainerSize(); i++) {
                slots++;
                ItemStack stack = s.getItem(i);
                if (!stack.isEmpty() && !isGood(goodId(stack))) junk++;
            }
        }
        entry.roomSlots = slots;
        entry.junkSlots = junk;
        ShopWorld.VillageEntry v = entry.bell == null ? null : world.villages.get(entry.bell);
        if (v != null) Downpours.measure(level, world, v, entry);
    }

    /**
     * The storerooms as the books say they are today: the goods in full stacks, then empty slots, leaving out the
     * slots taken by other things. Null if they were never seen (nothing is delivered).
     */
    private static List<ItemStack> virtualRoom(ShopWorld.ShopEntry entry) {
        if (entry.roomSlots < 0) return null;
        int free = entry.roomSlots - entry.junkSlots;
        List<ItemStack> slots = new ArrayList<>();
        for (String g : entry.shop.storedGoods()) {
            int n = entry.shop.stockOf(g);
            ItemStack like = new ItemStack(item(g));
            while (n > 0) {
                int put = Math.min(n, like.getMaxStackSize());
                slots.add(like.copyWithCount(put));
                n -= put;
            }
        }
        while (slots.size() < free) slots.add(ItemStack.EMPTY);
        return slots;
    }

    /**
     * Goods from outside the village's suppliers (an estate's weekly delivery) go into a shop's storerooms: what
     * does not fit is not delivered.
     *
     * @return how many went in
     */
    static int deliverFromOutside(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry, String good, int units) {
        if (entry.shop == null || units <= 0) return 0;
        List<ItemStack> slots = virtualRoom(entry);
        int in = slots == null ? 0 : fit(slots, new ItemStack(item(good)), units);
        if (in <= 0) return 0;
        entry.shop.stock(good, in);
        if (loaded(level, entry.counter)) writeStorerooms(level, world, entry);
        else entry.storeroomsBehind = true;
        world.setDirty();
        return in;
    }

    /** Puts up to {@code units} of {@code like} into these slots (a copy of the storerooms): returns how many fit. */
    static int fit(List<ItemStack> slots, ItemStack like, int units) {
        int left = units;
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < slots.size() && left > 0; i++) {
                ItemStack slot = slots.get(i);
                if (pass == 0 && !slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, like)) {
                    int add = Math.min(left, slot.getMaxStackSize() - slot.getCount());
                    if (add > 0) {
                        slot.grow(add);
                        left -= add;
                    }
                } else if (pass == 1 && slot.isEmpty()) {
                    int add = Math.min(left, like.getMaxStackSize());
                    slots.set(i, like.copyWithCount(add));
                    left -= add;
                }
            }
        }
        return units - left;
    }

    /** Evening: what was sold or went bad leaves the storerooms. */
    private static void writeStorerooms(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        List<StoreroomBlockEntity> rooms = storerooms(level, world, entry);
        Map<String, Integer> physical = countStorerooms(level, world, entry);
        trimCart(entry); // what is on the mule stays there until the carter unloads it
        for (var e : physical.entrySet()) {
            int excess = e.getValue() - inStorerooms(entry, e.getKey());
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
        // What the suppliers delivered comes in (the books say more than the storerooms hold).
        Set<String> goods = new HashSet<>(entry.shop.storedGoods());
        for (String g : goods) {
            int missing = inStorerooms(entry, g) - physical.getOrDefault(g, 0);
            if (missing <= 0) continue;
            ItemStack like = new ItemStack(item(g));
            missing -= putAway(rooms, like, missing);
            if (missing > 0) {
                // The room was worked out in full stacks: half stacks in the storerooms may take the space.
                compact(rooms);
                missing -= putAway(rooms, like, missing);
            }
            if (missing > 0) entry.shop.remove(g, missing); // should not happen: the room was counted at dawn
        }
        layOut(level, world, entry);
    }

    /** What the books say should be in the storerooms: the stock, less what is still on the carter's mule. */
    private static int inStorerooms(ShopWorld.ShopEntry entry, String good) {
        return entry.shop.stockOf(good) - entry.onCart.getOrDefault(good, 0);
    }

    /** What was sold or went bad comes off the mule first: the cart never holds more than the books. */
    private static void trimCart(ShopWorld.ShopEntry entry) {
        entry.onCart.replaceAll((g, n) -> Math.min(n, entry.shop.stockOf(g)));
        entry.onCart.values().removeIf(n -> n <= 0);
    }

    /** The carter unloads (or there is no carter to wait for): the goods on the cart go into the storerooms. */
    static void unloadCart(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        if (entry.onCart.isEmpty()) return;
        entry.onCart.clear();
        if (entry.shop != null && loaded(level, entry.counter)) writeStorerooms(level, world, entry);
        else entry.storeroomsBehind = true;
        world.setDirty();
    }

    /**
     * Lays each good out in the storerooms by age: every batch of the books in stacks of its own, oldest first in
     * the order the counter empties them. The items carry no date, so the storeroom's screen tells each stack's age
     * by its place; a delivery topped up onto a stack about to go off made the whole stack look old (Marc, 15 Dec).
     * Units the books do not know yet (put in by the player since dawn) go last, as the newest.
     */
    static void layOut(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry entry) {
        if (entry.shop == null) return;
        List<StoreroomBlockEntity> rooms = storerooms(level, world, entry);
        Map<String, Integer> physical = countStorerooms(level, world, entry);
        for (var e : physical.entrySet()) {
            String g = e.getKey();
            int life = BusyBusiness.CATALOG.shelfLife(g);
            if (life <= 0) continue; // does not go off: its order does not matter
            // The batches that are in the storerooms: the books, less the newest units still on the cart.
            List<Integer> groups = new ArrayList<>();
            int inRooms = Math.max(0, entry.shop.stockOf(g) - entry.onCart.getOrDefault(g, 0));
            int counted = 0;
            for (var b : entry.shop.batchesOf(g, life)) {
                int take = Math.min(b.units(), inRooms - counted);
                if (take <= 0) break;
                groups.add(take);
                counted += take;
            }
            int units = e.getValue();
            if (units > counted) groups.add(units - counted); // new to the books
            // Free the good's slots, then fill them and the empty ones in order.
            List<int[]> free = new ArrayList<>(); // room index, slot
            for (int r = 0; r < rooms.size(); r++) {
                StoreroomBlockEntity room = rooms.get(r);
                for (int i = 0; i < room.getContainerSize(); i++) {
                    ItemStack stack = room.getItem(i);
                    if (!stack.isEmpty() && goodId(stack).equals(g)) room.setItem(i, ItemStack.EMPTY);
                    if (room.getItem(i).isEmpty()) free.add(new int[]{r, i});
                }
            }
            ItemStack like = new ItemStack(item(g));
            int next = 0;
            int left = units;
            for (int group : groups) {
                int n = Math.min(group, left);
                left -= n;
                while (n > 0 && next < free.size()) {
                    int[] at = free.get(next++);
                    int put = Math.min(n, like.getMaxStackSize());
                    rooms.get(at[0]).setItem(at[1], like.copyWithCount(put));
                    n -= put;
                }
                left += n; // no slot left for it: goes in below, sharing stacks
            }
            if (left > 0) putAway(rooms, like, left);
            rooms.forEach(StoreroomBlockEntity::setChanged);
        }
    }

    /** Puts up to {@code units} of {@code like} into the storerooms: returns how many went in. */
    private static int putAway(List<StoreroomBlockEntity> rooms, ItemStack like, int units) {
        int left = units;
        for (StoreroomBlockEntity s : rooms) {
            List<ItemStack> slots = new ArrayList<>();
            for (int i = 0; i < s.getContainerSize(); i++) slots.add(s.getItem(i).copy());
            int put = fit(slots, like, left);
            if (put == 0) continue;
            for (int i = 0; i < s.getContainerSize(); i++) s.setItem(i, slots.get(i));
            s.setChanged();
            left -= put;
            if (left == 0) break;
        }
        return units - left;
    }

    /** Gathers the goods of the storerooms into full stacks; other things stay where they are. */
    private static void compact(List<StoreroomBlockEntity> rooms) {
        Map<String, Integer> goods = new LinkedHashMap<>();
        for (StoreroomBlockEntity s : rooms) {
            for (int i = 0; i < s.getContainerSize(); i++) {
                ItemStack stack = s.getItem(i);
                if (stack.isEmpty() || !isGood(goodId(stack))) continue;
                goods.merge(goodId(stack), stack.getCount(), Integer::sum);
                s.setItem(i, ItemStack.EMPTY);
            }
        }
        goods.forEach((g, n) -> putAway(rooms, new ItemStack(item(g)), n));
    }

    // ---- villagers

    /** The beerman, the priest and the dealer: put there by the mod, they are not neighbours nor in the books. */
    static boolean isExtra(net.minecraft.world.entity.Entity e) {
        var data = e.getPersistentData();
        return data.contains(Tavern.BEERMAN) || data.contains(Temple.PRIEST) || data.contains(Dealer.DEALER)
                || data.contains(Oddfolk.TAG) || data.contains(Feasts.MINSTREL) || data.contains(HorseRace.JUDGE)
                || data.contains(Travellers.TAG) || data.contains(Windkeepers.TAG);
    }

    /**
     * The adult villagers of this village that are loaded now, with their Minecraft trade as it is (a trade from
     * another mod included). Those whose meeting point is another village's bell are left out.
     */
    public static Map<UUID, String> villagersInView(ServerLevel level, BlockPos bell) {
        AABB area = new AABB(bell).inflate(radius(level, bell));
        // A village with several bells reaches further: those who meet at the others are its people too.
        AABB wide = Bells.several(level, bell) ? area.inflate(Bells.SAME_VILLAGE / 2.0) : area;
        ShopWorld world = ShopWorld.get(level);
        Map<UUID, String> seen = new LinkedHashMap<>();
        for (var mc : level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, wide,
                e -> !e.isBaby() && e.isAlive() && !isExtra(e))) {
            Optional<GlobalPos> meeting = mc.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
            if (meeting.isPresent() && !Bells.of(world, meeting.get().pos()).equals(bell)) continue; // another village's
            if (meeting.isEmpty() && !area.intersects(mc.getBoundingBox())) continue;
            seen.put(mc.getUUID(),
                    BuiltInRegistries.VILLAGER_PROFESSION.getKey(mc.getVillagerData().getProfession()).toString());
        }
        return seen;
    }

    /**
     * A villager the village's books do not know yet joins them now, as the next count would do (a customer seen
     * near a counter before the village's first dawn). Someone who already belongs elsewhere is left out.
     */
    static void meetVillager(ServerLevel level, ShopWorld.VillageEntry v, net.minecraft.world.entity.npc.Villager mc) {
        if (v.village.villager(mc.getUUID()).isPresent() || mc.isBaby() || isExtra(mc) || Lives.isGoing(v, mc.getUUID())) return;
        Optional<GlobalPos> meeting = mc.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
        if (meeting.isPresent() && !Bells.of(ShopWorld.get(level), meeting.get().pos()).equals(v.bell)) return;
        String trade = BuiltInRegistries.VILLAGER_PROFESSION.getKey(mc.getVillagerData().getProfession()).toString();
        var profession = BusyBusiness.CATALOG.profession(trade)
                .or(() -> BusyBusiness.CATALOG.profession(Village.JOBLESS)).orElseThrow();
        v.village.addVillager(new Villager(mc.getUUID(), profession, Money.emeralds(5),
                new Random(level.getSeed() ^ v.bell.asLong() ^ mc.getUUID().hashCode())));
    }

    /** Counts the village's villagers: new ones join, trades are updated, the long unseen are forgotten. */
    static void countVillagers(ServerLevel level, ShopWorld.VillageEntry v) {
        Map<UUID, String> seen = new LinkedHashMap<>();
        // Trades the economy does not know (from other mods) count as jobless.
        villagersInView(level, v.bell).forEach((id, trade) ->
                seen.put(id, BusyBusiness.CATALOG.profession(trade).isPresent() ? trade : Village.JOBLESS));
        Random random = new Random(level.getSeed() ^ v.bell.asLong());
        seen.keySet().removeIf(id -> Lives.isGoing(v, id)); // still in the world, but no longer in the village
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
        // Seen from afar, half the village may be out of view: nobody is missed then.
        if (v.life != null && !Neighbours.inView(level, v.bell,
                v.town.radius == 0 && Bells.several(level, v.bell) ? VILLAGE_RADIUS + Bells.SAME_VILLAGE / 2 : radius(v))) return;
        for (Villager known : List.copyOf(v.village.villagers())) {
            if (seen.containsKey(known.id()) || Lives.isComing(v, known.id())) continue;
            int n = v.unseen.merge(known.id(), 1, Integer::sum);
            if (n >= UNSEEN_DAYS_TO_FORGET) {
                v.village.removeVillager(known.id());
                v.unseen.remove(known.id());
            }
        }
    }

    // ---- the day

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Rounds.steer(level, ShopWorld.get(level)); // whoever is about their own errands
        Ambience.steer(level); // the voices of the square
        OfficeLife.steer(level, ShopWorld.get(level)); // the clerk, the mayor and the banker, in their office
        Firefighters.steer(level, ShopWorld.get(level));
        Windkeepers.steer(level);
        Workers.steer(level, ShopWorld.get(level)); // the producers' people, in their building
        Infirmary.steer(level, ShopWorld.get(level)); // and the hospital's
        Farrier.steer(level, ShopWorld.get(level));
        Caravans.steer(level, ShopWorld.get(level));
        Dealer.steer(level, ShopWorld.get(level)); // whoever buys from him at night
        Hazards.steer(level); // whoever runs from the lava
        Downpours.steer(level, ShopWorld.get(level)); // or from the rain, and the water in the streets
        Diners.steer(level, ShopWorld.get(level)); // whoever eats out
        TavernLife.steer(level, ShopWorld.get(level)); // the regulars and the minstrel
        Children.steer(level, ShopWorld.get(level)); // tag, and the line behind somebody famous
        Travellers.steer(level, ShopWorld.get(level)); // whoever comes by the road and sleeps there
        Barkeep.steer(level, ShopWorld.get(level)); // the beerman, up to serve
        TavernGames.steer(level, ShopWorld.get(level));
        Brawl.steer(level, ShopWorld.get(level)); // the beerman, after whoever hit him
        BeermanHome.steer(level, ShopWorld.get(level)); // or home to bed, or from a storm
        ArmWrestle.steer(level, ShopWorld.get(level));
        CardGame.steer(level, ShopWorld.get(level)); // the cards of the saloon
        CustomerVisits.steer(level); // every tick: customers keep to their place in the queue
        Carters.steer(level); // and the carts roll behind their mules
        Lives.steer(level); // who leaves or comes walks on, whatever the hour
        Neighbours.steer(level); // keepers stay behind their counters
        Tribe.steer(level); // and the trader of the tribe, at the post
        StaffService.steer(level); // and the assistants behind theirs
        Sweepers.steer(level, ShopWorld.get(level)); // the morning after a sandstorm, all of them with a broom
        Town.steer(level, ShopWorld.get(level)); // at dusk, the villagers round the fire
        Parade.steer(level, ShopWorld.get(level)); // before it, the minstrels through the village
        Feasts.steer(level, ShopWorld.get(level)); // and on a feast, the dance and the music
        CreepyMan.steer(level, ShopWorld.get(level)); // which the creepy man cannot stand
        Muleteers.steer(level);
        Fishermen.steer(level);
        Nomads.steer(level, ShopWorld.get(level));
        HorseRace.steer(level, ShopWorld.get(level));
        Rites.steer(level, ShopWorld.get(level)); // a burial, a procession, a sermon
        Auctions.steer(level, ShopWorld.get(level)); // the lords in the stalls of the theatre
        Poles.steer(level, ShopWorld.get(level)); // whoever is up the greasy pole, and its feast
        Temple.steer(level, ShopWorld.get(level)); // where they are devout, the evening prayer
        Elbows.steer(level); // nobody walks into anybody
        Tumbles.steer(level); // the drunk, on the ground and up again
        Gestures.steer(level); // whoever hammers stands before the anvil
        Labels.tick(level);
        Ways.steer(level);
        if (level.getGameTime() % CHECK_EVERY_TICKS != 0) return;
        ShopWorld world = ShopWorld.get(level);
        TownStructure.tick();
        Bells.tick(level, world);
        Neighbours.tick(level, world);
        Tribe.tick(level, world);
        Poles.tick(level, world);
        Premises.tick(level, world);
        Diners.tick(level, world);
        Ways.tick(level, world);
        Workers.tick(level, world);
        Infirmary.tick(level, world);
        Lives.tick(level, world);
        WayHome.tick(level, world);
        Bedtime.tick(level, world);
        Market.tick(level, world);
        Town.tick(level, world);
        Vendors.steer(level);
        Vendors.tick(level, world);
        Crimes.tick(level, world);
        Elections.tick(level, world);
        FarVillages.tick(level, world);
        Hikers.tick(level, world);
        Estates.tick(level, world);
        Fisheries.tick(level, world);
        Pillagers.tick(level, world);
        Guardians.tick(level, world);
        Assaults.tick(level, world);
        Temple.tick(level, world);
        Rites.tick(level, world);
        Parade.tick(level, world);
        Tavern.tick(level, world);
        Travellers.tick(level, world);
        Children.tick(level, world);
        TavernLife.tick(level, world);
        HorseRace.tick(level, world);
        Auctions.tick(level, world);
        Gestures.tick(level, world);
        Rounds.tick(level, world);
        Rescue.tick(level, world);
        Hazards.tick(level, world);
        Windkeepers.tick(level, world);
        Firefighters.tick(level, world);
        Downpours.tick(level, world);
        Sweepers.tick(level, world);
        Refuge.tick(level, world);
        OfficeLife.tick(level, world);
        Ambience.tick(level, world);
        Dealer.tick(level, world);
        Oddfolk.tick(level, world);
        Contraband.tick(level);
        Drinks.tick(level);
        StaffService.tick(level, world);
        boolean daytime = level.getDayTime() % 24000L < DAYTIME_TICKS;
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (!daytime || s.shop == null || !loaded(level, s.counter)) continue;
            Player owner = level.getPlayerByUUID(s.owner);
            if (owner != null && !owner.isSpectator() && closeEnough(owner, s.counter)) {
                s.presenceTicks = Math.min(DAYTIME_TICKS, s.presenceTicks + CHECK_EVERY_TICKS);
                world.setDirty();
            }
        }
        CustomerVisits.tick(level, world, daytime);
        Carters.tick(level, world, daytime);
        long today = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) catchUp(level, world, v, today);
    }

    /**
     * Lives the days a village missed, up to {@link #CATCH_UP_BATCH_DAYS} at a time (the rest at the next check).
     * What happens in an unloaded village is worked out when it comes back into view: a village lives
     * once one of its counters is loaded or, for a company without a counter (an account, a loan), its bell.
     *
     * @return the days lived
     */
    public static int catchUp(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, long today) {
        if (v.lastDay < 0 || today < v.lastDay) { // first time, or the time was set back
            v.lastDay = today;
            world.setDirty();
            return 0;
        }
        if (today == v.lastDay || !awake(level, world, v)) return 0;
        int days = (int) Math.min(CATCH_UP_BATCH_DAYS, today - v.lastDay);
        liveDays(level, world, v, days, null);
        v.lastDay += days;
        return days;
    }

    private static boolean awake(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        if (v.life != null && loaded(level, v.bell)) return true; // it lives on its own (DESIGN.md 6)
        if (world.shops.values().stream().anyMatch(s -> v.bell.equals(s.bell) && loaded(level, s.counter))) return true;
        return v.agency != null && !v.agency.companies().isEmpty() && loaded(level, v.bell);
    }

    /**
     * A villager buys at a counter while the player is there (DESIGN.md 4.3). The storerooms are read first (what
     * the player put in counts) and written after (what was sold leaves them), so the books and the blocks agree.
     */
    static io.github.marcbalastegui.busybusiness.core.village.Village.CounterVisit sellAtCounter(ServerLevel level,
            ShopWorld world, ShopWorld.ShopEntry s, UUID villager) {
        ShopWorld.VillageEntry v = s.bell == null ? null : world.villages.get(s.bell);
        if (v == null || s.shop == null) {
            return new io.github.marcbalastegui.busybusiness.core.village.Village.CounterVisit(Map.of(), false);
        }
        readStorerooms(level, world, s);
        var visit = v.village.visitCounter(villager, s.shop, new Random(level.getGameTime() ^ villager.hashCode()),
                Analyst.clock(level));
        writeStorerooms(level, world, s);
        world.setDirty();
        return visit;
    }

    /** The same at a neighbour's store, which has no storerooms: its books are all there is. */
    static io.github.marcbalastegui.busybusiness.core.village.Village.CounterVisit sellAtStore(ServerLevel level,
            ShopWorld world, BlockPos bell, Shop store, UUID villager) {
        world.setDirty();
        return world.villages.get(bell).village.visitCounter(villager, store,
                new Random(level.getGameTime() ^ villager.hashCode()), Analyst.clock(level));
    }

    /**
     * Lives {@code days} days of a village. The first uses the presence measured at each counter; the rest (days
     * the player was away) nobody was at the counter. {@code forcedPresence} overrides that (debug command).
     */
    public static void liveDays(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v, int days,
                                Double forcedPresence) {
        List<ShopWorld.ShopEntry> shops = world.shops.values().stream()
                .filter(s -> v.bell.equals(s.bell) && s.shop != null).toList();
        // Villagers are only counted when their village is in view: far away, nobody would be seen, and after a
        // few days everyone would be taken for dead.
        if (loaded(level, v.bell)) {
            countVillagers(level, v);
            ProducerBuildings.openCompanies(level, v, today(v));
            ProducerBuildings.foundIfGrown(level, v, today(v));
            Market.growIfNeeded(level, v);
        }
        for (ShopWorld.ShopEntry s : shops) {
            if (loaded(level, s.counter)) {
                if (s.storeroomsBehind) writeStorerooms(level, world, s); // the books are ahead: they go in
                else readStorerooms(level, world, s); // what the player put in or took out goes into the books
                s.storeroomsBehind = false;
                measureRoom(level, world, s);
            }
            s.supplyNotes.clear();
            s.supplyCards.clear();
        }
        // Deliveries go into the storerooms: what does not fit is not delivered (DESIGN.md 4.8, 13 Dec). Each day
        // the room is worked out from the shop's books on a copy, and the goods are put away at the end.
        Map<Shop, ShopWorld.ShopEntry> byShop = new HashMap<>();
        Map<ShopWorld.ShopEntry, List<ItemStack>> room = new HashMap<>();
        for (ShopWorld.ShopEntry s : shops) byShop.put(s.shop, s);
        v.suppliers.setDock((contract, units) -> {
            ShopWorld.ShopEntry s = byShop.get(contract.shop());
            List<ItemStack> slots = s == null ? null : room.get(s);
            return slots == null ? 0 : fit(slots, new ItemStack(item(contract.goodId())), units);
        });
        Town.sync(level, v); // the calendar, the market day and the holidays go by the world's days
        for (int d = 0; d < days; d++) {
            int today = today(v);
            room.clear();
            for (ShopWorld.ShopEntry s : shops) {
                List<ItemStack> slots = virtualRoom(s);
                if (slots != null) room.put(s, slots);
            }
            // The employees first (DESIGN.md 4.10): who lost the job overnight, then the collector, who reaches the
            // bank before it charges the bills. Without a banker's desk the collector does not go.
            List<StaffNotice> staffNotices = new ArrayList<>(v.staffNotes);
            v.staffNotes.clear();
            if (d == 0) staffNotices.addAll(v.staff.villagersGone(today));
            StaffService.syncShops(level, world, v);
            staffNotices.addAll(v.staffNotes);
            v.staffNotes.clear();
            if (StaffService.bankDesk(level, v.bell).isPresent()) {
                staffNotices.addAll(v.staff.collectorRounds(today,
                        new Random(level.getSeed() ^ v.bell.asLong() * 13 ^ today * 7919L)));
            }
            for (ShopWorld.ShopEntry s : shops) {
                boolean loaded = loaded(level, s.counter);
                double presence = forcedPresence != null ? forcedPresence
                        : d == 0 ? Math.min(1.0, s.presenceTicks / (double) DAYTIME_TICKS) : 0;
                s.shop.setPlayerPresence(loaded ? presence : 0);
            }
            // Dawn, in the core's order: the bank charges the bills, then the agency (grant, licences) and the
            // town hall (what was paid goes to the treasury).
            List<Notice> bankNotices = v.bank.startDay(today);
            seizures(v, bankNotices, today);
            List<AgencyNotice> agencyNotices = v.agency != null ? v.agency.morning(today) : List.of();
            List<TownHallNotice> townNotices = v.townHall.morning(today);
            refreshVillageShops(level, world, v); // papers done and land lost overnight
            List<SupplyNotice> supply = new ArrayList<>(v.lateSupply);
            v.lateSupply.clear();
            supply.addAll(v.suppliers.morning(today,
                    new Random(level.getSeed() ^ v.bell.asLong() * 17 ^ today * 101L)));
            SupplyService.notes(v, byShop, supply);
            // With someone watching the shop this morning, the day's deliveries come on the carter's mule
            // (DESIGN.md 4.8, hybrid): they are the shop's now, and reach the storerooms when he unloads.
            if (d == days - 1) {
                for (SupplyNotice n : supply) {
                    if (n.kind() != SupplyNotice.Kind.DELIVERED || n.amount() <= 0) continue;
                    v.suppliers.contract(n.contract()).ifPresent(c -> {
                        ShopWorld.ShopEntry s = byShop.get(c.shop());
                        if (s != null && loaded(level, s.counter) && Carters.watched(level, s)) {
                            if (s.onCart.isEmpty()) s.cartCompany = "";
                            v.producers.company(c.producer()).ifPresent(p -> s.cartCompany = p.type().id());
                            s.onCart.merge(c.goodId(), (int) n.amount(), Integer::sum);
                        }
                    });
                }
            }
            staffNotices.addAll(v.staff.settle(today));
            Random lifeLuck = new Random(level.getSeed() ^ v.bell.asLong() * 37 ^ today * 5081L);
            if (v.life != null) {
                Neighbours.prepare(level, v);
                Regions.morning(level, v, today);
                v.life.morning(today, lifeLuck); // already lived, unless days were missed
            }
            if (v.life != null) Downpours.live(level, world, v, shops, (int) v.lastDay + d, v.life.calendarDay(today));
            var report = v.village.simulateDay(new Random(level.getSeed() ^ v.bell.asLong() * 31 ^ v.village.day()));
            if (v.life != null) {
                // Only the day lived now can have had the player there: the missed ones were lived without them.
                // What the customers think of a player's shop is, little by little, what they think of the player.
                Reputation.settle(v);
                for (ShopWorld.ShopEntry s : shops) v.life.standing().shopKept(s.owner, s.shop.id());
                boolean near = d == days - 1 && Lives.playerNear(level, v.bell);
                Lives.record(v, v.life.evening(today, report, near, lifeLuck), today);
                Regions.evening(level, v, today);
                Tribe.nextDay(v);
                Reputation.tell(level, v);
                Infirmary.tell(level, v, shops);
            }
            Analyst.dayClosed(level, v);
            Map<Shop, ShopDayLedger> pages = new LinkedHashMap<>();
            for (ShopWorld.ShopEntry s : shops) {
                double presence = s.shop.attendance();
                ShopDayLedger page = s.shop.closeDay();
                pages.put(s.shop, page);
                s.lastPage = PageData.of(v.village.day(), page, presence, v.village.reputationOf(s.shop.id()));
            }
            // Dusk: each company's cash book gets its page (DESIGN.md 4.9).
            CashBookService.writeBooks(world, v, today, pages, bankNotices, supply, staffNotices, townNotices,
                    agencyNotices);
        }
        for (ShopWorld.ShopEntry s : shops) {
            s.presenceTicks = 0;
            if (loaded(level, s.counter)) writeStorerooms(level, world, s);
            else if (days > 0) s.storeroomsBehind = true;
        }
        if (v.life != null) Neighbours.dawn(level, v);
        world.setDirty();
    }

    /**
     * The bank seized a loan (DESIGN.md 4.7): a mortgage takes its plot back to the town hall; an unsecured loan
     * takes the premises, that is, the land the company's shops stand on.
     */
    private static void seizures(ShopWorld.VillageEntry v, List<Notice> notices, int today) {
        for (Notice n : notices) {
            if (n.kind() != Notice.Kind.SEIZURE) continue;
            Optional<Loan> loan = v.bank.loans().stream().filter(l -> l.id().equals(n.refId())).findFirst();
            if (loan.isEmpty()) continue;
            if (v.townHall.onSeizure(loan.get(), today, new ArrayList<>()).isEmpty()) {
                v.townHall.heldBy(loan.get().borrower()).stream().filter(p -> p.shop() != null).toList()
                        .forEach(p -> v.townHall.evict(p, today));
            }
        }
    }

    /**
     * The day being lived in a village: the one after the last day it lived. What the player does at the bank or
     * the agency is dated on it, and the next dawn closes it.
     */
    public static int today(ShopWorld.VillageEntry v) {
        return v.village.day() + 1;
    }

    /** Debug: lives one day in every village of this dimension, as if the owners had minded their counters. */
    public static int liveOneDayEverywhere(ServerLevel level) {
        ShopWorld world = ShopWorld.get(level);
        for (ShopWorld.ShopEntry s : world.shops.values()) refreshShop(level, world, s);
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
