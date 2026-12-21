package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.Notice;
import io.github.marcbalastegui.busybusiness.core.cashbook.BookLine;
import io.github.marcbalastegui.busybusiness.core.cashbook.CashBook;
import io.github.marcbalastegui.busybusiness.core.cashbook.DayInputs;
import io.github.marcbalastegui.busybusiness.core.cashbook.DayPage;
import io.github.marcbalastegui.busybusiness.core.cashbook.ShopSection;
import io.github.marcbalastegui.busybusiness.core.cashbook.WeekSummary;
import io.github.marcbalastegui.busybusiness.core.company.AgencyNotice;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.land.TownHallNotice;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.staff.StaffNotice;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.item.PaperItem;
import io.github.marcbalastegui.busybusiness.network.CashBookPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The cash book in the world (DESIGN.md 4.9): one per company, written at dusk with the day's pages of its shops,
 * the bank, the suppliers, the town hall, the agency and the employees. The item only opens it: the book is kept
 * on the server. Server side only.
 */
public final class CashBookService {
    private CashBookService() {}

    /**
     * Writes today's page of every company with shops in this village and a bank account. The book is made at the
     * company's first dusk.
     */
    static void writeBooks(ShopWorld world, ShopWorld.VillageEntry v, int today, Map<Shop, ShopDayLedger> pages,
                           List<Notice> bankNotices, List<SupplyNotice> supplyNotices, List<StaffNotice> staffNotices,
                           List<TownHallNotice> townNotices, List<AgencyNotice> agencyNotices) {
        if (v.agency == null) return;
        for (Company c : v.agency.companies()) {
            if (v.bank.account(c.id()).isEmpty()) continue;
            Map<Shop, ShopDayLedger> mine = new LinkedHashMap<>();
            pages.forEach((shop, page) -> {
                if (c.shops().contains(shop)) mine.put(shop, page);
            });
            if (mine.isEmpty()) continue;
            CashBook book = world.books.computeIfAbsent(c.id(), id -> new CashBook(id, today));
            v.staff.registerBook(book);
            List<io.github.marcbalastegui.busybusiness.core.bank.Concept> agency = agencyNotices.stream()
                    .filter(n -> c.id().equals(n.company()) && n.worthNoting()).map(AgencyNotice::toConcept).toList();
            book.writeDay(DayInputs.collect(today, v.village, mine, v.bank, c.id(), v.suppliers, bankNotices,
                    supplyNotices, StaffService.noticesOf(v, c.id(), staffNotices), townNotices, agency));
        }
    }

    /** The book of the player's company in this village, as an item. */
    static ItemStack bookItem(Company company) {
        return ModContent.CASH_BOOK.get().forCompany(company.id(), company.name(), tag -> { });
    }

    /**
     * Gives the owner the company's book if they do not carry it (proposal: the counter keeps it, and hands it
     * over when the owner opens the counter).
     */
    static void handOver(ServerPlayer player, Company company) {
        boolean carries = player.getInventory().items.stream().anyMatch(st -> st.is(ModContent.CASH_BOOK.get())
                && PaperItem.company(st).map(company.id()::equals).orElse(false));
        if (carries) return;
        ItemStack book = bookItem(company);
        if (!player.getInventory().add(book)) player.drop(book, false);
        player.displayClientMessage(Component.translatable("busybusiness.book.handed"), true);
    }

    /** Opens the book an item stands for. */
    public static void show(ServerLevel level, ServerPlayer player, ItemStack stack) {
        CompoundTag tag = PaperItem.data(stack);
        if (!tag.hasUUID("company")) {
            player.displayClientMessage(Component.translatable("busybusiness.book.blank"), true);
            return;
        }
        UUID company = tag.getUUID("company");
        CashBook book = ShopWorld.get(level).books.get(company);
        if (book == null || book.pages().isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.book.empty"), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, new CashBookPayload(
                Component.translatable("busybusiness.book.title", tag.getString("companyName")), book.hasAccountant(),
                pages(book)));
    }

    // ---------------------------------------------------------------- the pages as text

    /** Days and weekly summaries, oldest first: each summary after the last day of its week. */
    static List<CashBookPayload.Page> pages(CashBook book) {
        List<CashBookPayload.Page> out = new ArrayList<>();
        List<DayPage> days = book.pages();
        List<WeekSummary> weeks = book.summaries();
        int w = 0;
        int firstDay = days.isEmpty() ? Integer.MAX_VALUE : days.get(0).day();
        while (w < weeks.size() && weeks.get(w).lastDay() < firstDay) out.add(week(weeks.get(w++)));
        for (DayPage d : days) {
            out.add(day(d));
            while (w < weeks.size() && weeks.get(w).lastDay() <= d.day()) out.add(week(weeks.get(w++)));
        }
        return out;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("busybusiness." + key, args);
    }

    private static String money(long cents) {
        return Money.format(cents);
    }

    static CashBookPayload.Page day(DayPage p) {
        List<Component> lines = new ArrayList<>();
        lines.add(t("book.income", money(p.income())));
        for (BookLine e : p.expenses()) lines.add(t("book.expense", BankService.concept(e.concept()), money(e.amount())));
        lines.add(t("book.result", money(p.result())));
        if (p.detailed()) {
            for (BookLine m : p.otherMovements()) {
                lines.add(t("book.movement", BankService.concept(m.concept()), money(m.amount())));
            }
            lines.add(t("book.cash", money(p.tillCash()), money(p.bankBalance())));
            for (ShopSection s : p.shops()) {
                lines.add(Component.empty());
                lines.add(t("book.shop", s.shopName()));
                if (s.sales().isEmpty()) lines.add(t("page.nothing_sold"));
                for (ShopSection.Sale sale : s.sales()) {
                    lines.add(t("book.sale", sale.units(), PageData.goodName(sale.goodId()), money(sale.revenue()),
                            money(sale.averagePrice()), money(sale.lonjaPrice())));
                }
                for (ShopSection.Received r : s.received()) {
                    lines.add(r.missedUnits() > 0
                            ? t("book.received_missed", r.units(), PageData.goodName(r.goodId()),
                            SupplyService.units(r.missedUnits()))
                            : t("book.received", r.units(), PageData.goodName(r.goodId())));
                }
                for (ShopSection.Spoiled sp : s.spoiled()) {
                    lines.add(t("book.spoiled", sp.units(), PageData.goodName(sp.goodId()), money(sp.valueAtCost())));
                }
                for (ShopSection.Unmet u : s.unmet()) {
                    lines.add(t("page.missed." + u.reason().name().toLowerCase(Locale.ROOT), u.customers(),
                            PageData.goodName(u.goodId())));
                }
                for (ShopSection.Comment c : s.comments()) {
                    lines.add(t("page.comment", t("comment." + c.reaction().name().toLowerCase(Locale.ROOT),
                            PageData.goodName(c.goodId())), c.customers()));
                }
                s.leftover().forEach((good, n) -> {
                    if (n > 0) lines.add(t("page.leftover", n, PageData.goodName(good)));
                });
                lines.add(t("page.reputation", Math.round(s.reputation())));
            }
            if (!p.notices().isEmpty()) {
                lines.add(Component.empty());
                for (Concept n : p.notices()) lines.add(notice(n));
            }
        }
        return new CashBookPayload.Page(t("book.day", p.day()), false, lines);
    }

    /**
     * A warning, from its key ("book.notice.bank.bill_late") and its data: the last number is an amount in cents;
     * an agency's notice also carries a detail (a sector or a paper).
     */
    private static Component notice(Concept n) {
        List<String> args = n.args();
        long amount = 0;
        if (!args.isEmpty()) {
            try {
                amount = Long.parseLong(args.get(args.size() - 1));
            } catch (NumberFormatException ignored) {
                amount = 0;
            }
        }
        Object detail = "";
        if (args.size() >= 2) {
            String d = args.get(0).toLowerCase(Locale.ROOT);
            detail = n.key().contains(".paper_") ? Component.translatable("busybusiness.paper." + d)
                    : n.key().contains("sector") || n.key().contains("licence")
                    ? Component.translatable("busybusiness.sector." + d) : Component.literal(args.get(0));
        }
        // A breakdown's number is days, not money.
        Object shown = n.key().contains(".breakdown") ? amount : money(amount);
        return Component.translatable("busybusiness." + n.key(), shown, detail);
    }

    static CashBookPayload.Page week(WeekSummary w) {
        List<Component> lines = new ArrayList<>();
        lines.add(t("book.income", money(w.income())));
        lines.add(t("book.expenses", money(w.expenses())));
        lines.add(t("book.week_result", money(w.result())));
        if (w.previousResult() != null) lines.add(t("book.previous", money(w.previousResult())));
        if (w.detailed()) {
            lines.add(Component.empty());
            w.unitsSold().forEach((good, n) -> lines.add(t("book.week_sold", n, PageData.goodName(good))));
            if (!w.bestSeller().isEmpty()) lines.add(t("book.best", PageData.goodName(w.bestSeller())));
            if (!w.worstSeller().isEmpty() && !w.worstSeller().equals(w.bestSeller())) {
                lines.add(t("book.worst", PageData.goodName(w.worstSeller())));
            }
            if (w.spoiledUnits() > 0) lines.add(t("book.week_spoiled", w.spoiledUnits()));
            if (w.unmetCustomers() > 0) lines.add(t("book.week_unmet", w.unmetCustomers()));
            lines.add(t("book.week_reputation", Math.round(w.reputationStart()), Math.round(w.reputationEnd())));
        }
        return new CashBookPayload.Page(t("book.week", w.week(), w.firstDay(), w.lastDay()), true, lines);
    }
}
