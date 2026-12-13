package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import io.github.marcbalastegui.busybusiness.network.SupplyActionPayload;
import io.github.marcbalastegui.busybusiness.network.SupplyPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Suppliers in the world (DESIGN.md 4.8): contracts with the village's producers are signed at the agency (or the
 * town hall where there is no clerk), for one of the company's counters. Goods arrive in that shop's storerooms at
 * dawn. Server side only.
 */
public final class SupplyService {
    private SupplyService() {}

    private static final int MAX_WEEKS = 52;
    private static final CompanyTuning COMPANY = CompanyTuning.defaults();

    private record Desk(ShopWorld world, ShopWorld.VillageEntry v, Agency agency, Company company) {
        int today() { return ShopService.today(v); }
        Suppliers suppliers() { return v.suppliers; }
    }

    /** The agency (or town hall) of this office and the player's company there, or why not. */
    private static Object desk(ServerLevel level, net.minecraft.world.entity.npc.Villager office, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.VillageEntry> village = AgencyService.villageOf(level, world, office);
        if (village.isEmpty()) return Component.translatable("busybusiness.agency.no_village", ShopService.VILLAGE_RADIUS);
        ShopWorld.VillageEntry v = village.get();
        Agency agency = AgencyService.agencyFor(world, v, office);
        if (agency == null) return Component.translatable("busybusiness.agency.error.has_clerk");
        Optional<Company> company = agency.companyOf(player.getUUID());
        if (company.isEmpty()) return Component.translatable("busybusiness.bank.register_first");
        return new Desk(world, v, agency, company.get());
    }

    public static void act(ServerPlayer player, SupplyActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(p.office()) instanceof net.minecraft.world.entity.npc.Villager office)
                || !AgencyService.isOffice(office) || player.distanceToSqr(office) > 64) return;
        Component message = switch (p.action()) {
            case OPEN -> Component.empty();
            case SIGN -> {
                UUID producer;
                try {
                    producer = UUID.fromString(p.producer());
                } catch (IllegalArgumentException e) {
                    yield Component.empty();
                }
                yield sign(level, office, player, producer, p.good(), BlockPos.of(p.counter()),
                        p.hundredths() / 100.0, p.weeks()).message();
            }
            case NOTICE -> giveNotice(level, office, player, p.contract()).message();
        };
        open(level, office, player, message);
    }

    public static void open(ServerLevel level, net.minecraft.world.entity.npc.Villager office, ServerPlayer player,
                            Component message) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) {
            player.displayClientMessage(why, true);
            return;
        }
        Desk d = (Desk) found;
        giveCopies(level, d, player);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("busybusiness.supply.intro", Math.round(COMPANY.contractCommissionRate() * 100)));
        if (d.agency().kind() == Agency.Kind.TOWN_HALL) {
            lines.add(Component.translatable("busybusiness.supply.town_hall", COMPANY.townHallDelayDays()));
        }
        List<SupplyPayload.ContractOption> contracts = new ArrayList<>();
        for (SupplyContract c : d.suppliers().contracts()) {
            if (!c.buyer().equals(d.company().id())) continue;
            if (!c.isRunning() && c.endDay() < d.today() - 14) continue; // old ones drop off the list
            contracts.add(new SupplyPayload.ContractOption(c.id().toString(), c.goodId(), units(c.dailyUnits()),
                    trade(d.v(), c.producer()), c.endDay(), c.status().name().toLowerCase(Locale.ROOT),
                    c.isRunning() && !c.noticeGiven(), contractLine(d.v(), c)));
        }
        List<SupplyPayload.ShopOption> shops = new ArrayList<>();
        List<Shop> companyShops = new ArrayList<>();
        for (ShopWorld.ShopEntry s : d.world().shops.values()) {
            if (s.shop == null || !d.v().bell.equals(s.bell) || !d.company().shops().contains(s.shop)) continue;
            companyShops.add(s.shop);
            shops.add(new SupplyPayload.ShopOption(s.counter.asLong(),
                    Component.translatable("busybusiness.supply.shop", s.counter.toShortString())));
        }
        List<SupplyPayload.Offer> offers = new ArrayList<>();
        for (Villager v : d.v().village.villagers()) {
            for (Good g : BusyBusiness.CATALOG.goods()) {
                if (companyShops.stream().noneMatch(s -> s.covers(g.sector()))) continue;
                double free = d.suppliers().freeCapacity(v.id(), g.id());
                if (free < Suppliers.MIN_DAILY_UNITS - 1e-9) continue;
                long price = d.suppliers().wholesalePrice(g.id());
                offers.add(new SupplyPayload.Offer(v.id().toString(), g.id(), trade(d.v(), v.id()), Component.translatable(
                        "busybusiness.supply.offer", trade(d.v(), v.id()), where(level, v.id()),
                        PageData.goodName(g.id()), units(free), Money.format(price)), free, price));
            }
        }
        if (shops.isEmpty()) lines.add(Component.translatable("busybusiness.supply.no_shop"));
        else if (offers.isEmpty()) lines.add(Component.translatable("busybusiness.supply.no_offers"));
        PacketDistributor.sendToPlayer(player, new SupplyPayload(office.getId(),
                Component.translatable("busybusiness.supply.title", d.company().name()),
                d.agency().kind() == Agency.Kind.TOWN_HALL, lines, offers, shops,
                contracts, message));
    }

    public static TownHallService.Result sign(ServerLevel level, net.minecraft.world.entity.npc.Villager office,
                                              ServerPlayer player, UUID producer, String good, BlockPos counter,
                                              double dailyUnits, int weeks) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) return new TownHallService.Result(false, why);
        Desk d = (Desk) found;
        if (weeks < 1 || weeks > MAX_WEEKS) return fail("busybusiness.supply.error.weeks", MAX_WEEKS);
        if (dailyUnits < Suppliers.MIN_DAILY_UNITS - 1e-9) return fail("busybusiness.supply.error.units");
        if (d.v().village.villager(producer).isEmpty()) return fail("busybusiness.supply.error.producer");
        ShopWorld.ShopEntry s = d.world().shops.get(counter);
        if (s == null || s.shop == null || !d.v().bell.equals(s.bell) || !d.company().shops().contains(s.shop)) {
            return fail("busybusiness.town_hall.error.not_your_counter");
        }
        TownHallService.Result r = TownHallService.paperResult(
                d.agency().signContract(d.company(), s.shop, producer, good, dailyUnits, weeks, d.today()));
        giveCopies(level, d, player);
        d.world().setDirty();
        return r;
    }

    public static TownHallService.Result giveNotice(ServerLevel level, net.minecraft.world.entity.npc.Villager office,
                                                    ServerPlayer player, String contractId) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) return new TownHallService.Result(false, why);
        Desk d = (Desk) found;
        Optional<SupplyContract> c;
        try {
            c = d.suppliers().contract(UUID.fromString(contractId)).filter(k -> k.buyer().equals(d.company().id()));
        } catch (IllegalArgumentException e) {
            c = Optional.empty();
        }
        if (c.isEmpty() || !c.get().isRunning()) return fail("busybusiness.supply.error.no_contract");
        d.suppliers().giveNotice(c.get(), d.today());
        d.world().setDirty();
        return new TownHallService.Result(true, Component.translatable("busybusiness.supply.notice_given",
                c.get().endDay()));
    }

    /** The paper copy of each contract the player has not got yet (DESIGN.md 4.8: a contract on sealed paper). */
    private static void giveCopies(ServerLevel level, Desk d, ServerPlayer player) {
        for (SupplyContract c : d.suppliers().contracts()) {
            if (!c.buyer().equals(d.company().id()) || !d.world().handedContracts.add(c.id())) continue;
            ItemStack copy = ModContent.SUPPLY_CONTRACT.get().forCompany(d.company().id(), d.company().name(), tag -> {
                tag.putUUID("contract", c.id());
                tag.putString("good", c.goodId());
                tag.putString("units", units(c.dailyUnits()));
                tag.putInt("from", c.startDay() + 1);
                tag.putInt("to", c.endDay());
                tag.putString("trade", tradeKey(d.v(), c.producer()));
            });
            if (!player.getInventory().add(copy)) player.drop(copy, false);
            d.world().setDirty();
        }
    }

    /** The day's notes of each shop's suppliers, for the counter's page. */
    static void notes(ShopWorld.VillageEntry v, Map<Shop, ShopWorld.ShopEntry> byShop, List<SupplyNotice> notices) {
        for (SupplyNotice n : notices) {
            if (n.contract() == null || n.kind() == SupplyNotice.Kind.PAID) continue;
            Optional<SupplyContract> c = v.suppliers.contract(n.contract());
            if (c.isEmpty()) continue;
            ShopWorld.ShopEntry s = byShop.get(c.get().shop());
            if (s == null) continue;
            Object amount = n.kind() == SupplyNotice.Kind.BILLED ? Money.format(n.amount()) : n.amount();
            String kind = n.kind().name().toLowerCase(Locale.ROOT);
            Component full = Component.translatable("busybusiness.supply.note." + kind,
                    n.day(), amount, PageData.goodName(c.get().goodId()), trade(v, c.get().producer()));
            s.supplyNotes.add(full);
            s.supplyCards.add(new io.github.marcbalastegui.busybusiness.network.CounterPayload.Note(c.get().goodId(),
                    trade(v, c.get().producer()), kind, String.valueOf(amount), full));
        }
    }

    private static Component contractLine(ShopWorld.VillageEntry v, SupplyContract c) {
        return Component.translatable("busybusiness.supply.contract", units(c.dailyUnits()),
                PageData.goodName(c.goodId()), trade(v, c.producer()), c.endDay(), c.delivered(),
                Component.translatable("busybusiness.supply.status." + c.status().name().toLowerCase(Locale.ROOT)),
                c.noticeGiven() ? Component.translatable("busybusiness.supply.with_notice") : Component.empty());
    }

    /** The producer's trade as Minecraft names it ("Granjero"), or "someone who left" if gone. */
    static Component trade(ShopWorld.VillageEntry v, UUID producer) {
        String key = tradeKey(v, producer);
        return key.isEmpty() ? Component.translatable("busybusiness.supply.gone") : Component.translatable(key);
    }

    private static String tradeKey(ShopWorld.VillageEntry v, UUID producer) {
        return v.village.villager(producer).map(x -> {
            ResourceLocation id = ResourceLocation.parse(x.profession().id());
            return "entity.minecraft.villager." + ("minecraft".equals(id.getNamespace()) ? id.getPath()
                    : id.getNamespace() + "." + id.getPath());
        }).orElse("");
    }

    /** Where the producer is now, if loaded ("x, z"), so two of the same trade can be told apart. */
    private static Component where(ServerLevel level, UUID producer) {
        var e = level.getEntity(producer);
        return e == null ? Component.translatable("busybusiness.supply.away")
                : Component.literal(e.blockPosition().getX() + ", " + e.blockPosition().getZ());
    }

    static String units(double u) {
        return Math.abs(u - Math.rint(u)) < 1e-9 ? Long.toString(Math.round(u))
                : String.format(Locale.ROOT, "%.2f", u).replaceAll("0$", "");
    }

    private static TownHallService.Result fail(String key, Object... args) {
        return new TownHallService.Result(false, Component.translatable(key, args));
    }
}
