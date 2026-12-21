package io.github.marcbalastegui.busybusiness.core.cashbook;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.Notice;
import io.github.marcbalastegui.busybusiness.core.bank.PassbookEntry;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.staff.StaffNotice;
import io.github.marcbalastegui.busybusiness.core.land.TownHallNotice;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything the cash book needs to write one page. Use {@link #collect} at dusk, after the shops have
 * closed their day and the takings have gone to the bank.
 *
 * @param day           game day
 * @param shops         one entry per shop of the company
 * @param passbookToday today's lines of the company's bank passbook
 * @param tillCash      money left in the tills tonight
 * @param bankBalance   bank balance tonight
 * @param bankNotices   what the bank said today
 * @param supplyNotices what happened with the supply contracts today (only the company's)
 * @param staffNotices  what happened with the company's employees today
 * @param townNotices   what the town hall did about the company's land today
 * @param otherNotices  other warnings already worded for the book (the agency's, for example)
 */
public record DayInputs(int day, List<ShopDay> shops, List<PassbookEntry> passbookToday, long tillCash,
                        long bankBalance, List<Notice> bankNotices, List<SupplyNotice> supplyNotices,
                        List<StaffNotice> staffNotices, List<TownHallNotice> townNotices,
                        List<Concept> otherNotices) {

    /**
     * One shop's day.
     *
     * @param shop        the shop
     * @param page        its closed ledger page for today
     * @param reputation  its reputation tonight
     * @param lonjaPrices reference price per good tonight
     * @param unitCosts   what one unit costs from the suppliers today, per good (to value what went bad)
     * @param received    deliveries and missed deliveries today
     */
    public record ShopDay(Shop shop, ShopDayLedger page, double reputation, Map<String, Long> lonjaPrices,
                          Map<String, Long> unitCosts, List<ShopSection.Received> received) {}

    /**
     * Gathers a page's inputs from the core objects.
     *
     * @param pages     today's closed ledger page of each of the company's shops
     * @param suppliers    may be null if the village has no supply contracts yet
     * @param staffNotices the company's employee notices of the day (empty if it has none)
     */
    public static DayInputs collect(int day, Village village, Map<Shop, ShopDayLedger> pages, Bank bank, UUID company,
                                    Suppliers suppliers, List<Notice> bankNotices, List<SupplyNotice> supplyNotices,
                                    List<StaffNotice> staffNotices, List<TownHallNotice> townNotices,
                                    List<Concept> otherNotices) {
        List<SupplyNotice> mine = new ArrayList<>();
        for (SupplyNotice n : supplyNotices) {
            if (n.contract() == null || suppliers == null) continue;
            suppliers.contract(n.contract()).filter(c -> c.buyer().equals(company)).ifPresent(c -> mine.add(n));
        }

        List<ShopDay> shops = new ArrayList<>();
        long till = 0;
        for (var entry : pages.entrySet()) {
            Shop shop = entry.getKey();
            till += shop.till();
            Map<String, Long> lonja = new LinkedHashMap<>();
            Map<String, Long> costs = new LinkedHashMap<>();
            for (String good : goodsOf(entry.getValue())) {
                lonja.put(good, village.lonja().price(good));
                costs.put(good, suppliers == null ? 0 : suppliers.wholesalePrice(good));
            }
            shops.add(new ShopDay(shop, entry.getValue(), village.reputationOf(shop.id()), lonja, costs,
                    received(shop, mine, suppliers)));
        }

        var account = bank.account(company).orElseThrow(() -> new IllegalArgumentException("No bank account"));
        List<PassbookEntry> today = account.passbook().stream().filter(e -> e.day() == day).toList();
        List<Notice> bankMine = bankNotices.stream().filter(n -> n.client().equals(company)).toList();
        return new DayInputs(day, shops, today, till, account.balance(), bankMine, mine, List.copyOf(staffNotices),
                townNotices.stream().filter(n -> company.equals(n.company())).toList(), List.copyOf(otherNotices));
    }

    /** Goods that appear anywhere on the page (sold, left over, spoiled or asked for). */
    private static List<String> goodsOf(ShopDayLedger page) {
        var goods = new java.util.LinkedHashSet<String>();
        goods.addAll(page.unitsSold().keySet());
        goods.addAll(page.leftover().keySet());
        goods.addAll(page.spoiled().keySet());
        goods.addAll(page.missed().keySet());
        page.reactions().keySet().forEach(k -> goods.add(k.goodId()));
        return List.copyOf(goods);
    }

    private static List<ShopSection.Received> received(Shop shop, List<SupplyNotice> notices, Suppliers suppliers) {
        Map<String, int[]> units = new LinkedHashMap<>();
        Map<String, Double> missed = new LinkedHashMap<>();
        for (SupplyNotice n : notices) {
            Optional<SupplyContract> c = suppliers.contract(n.contract());
            if (c.isEmpty() || c.get().shop() != shop) continue;
            String good = c.get().goodId();
            if (n.kind() == SupplyNotice.Kind.DELIVERED) {
                units.computeIfAbsent(good, g -> new int[1])[0] += (int) n.amount();
            } else if (n.kind() == SupplyNotice.Kind.DELIVERY_MISSED) {
                units.computeIfAbsent(good, g -> new int[1]);
                missed.merge(good, c.get().dailyUnits(), Double::sum);
            } else if (n.kind() == SupplyNotice.Kind.DELIVERY_SHORT) {
                units.computeIfAbsent(good, g -> new int[1]);
                missed.merge(good, (double) n.amount(), Double::sum);
            }
        }
        List<ShopSection.Received> out = new ArrayList<>();
        units.forEach((good, u) -> out.add(new ShopSection.Received(good, u[0], missed.getOrDefault(good, 0.0))));
        return out;
    }
}
