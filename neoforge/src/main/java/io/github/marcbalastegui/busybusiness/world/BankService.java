package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.bank.Account;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Collateral;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.bank.LoanOffer;
import io.github.marcbalastegui.busybusiness.core.bank.PassbookEntry;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.item.PaperItem;
import io.github.marcbalastegui.busybusiness.network.BankActionPayload;
import io.github.marcbalastegui.busybusiness.network.BankPayload;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The bank in the world (DESIGN.md 4.5): talking to a banker opens it. The account is the company's: opening it
 * pays in the grant and starts the licence fees. Deposits and withdrawals in whole emeralds, unsecured loans (the
 * mortgage comes with the land) and the bankbook. Server side only.
 */
public final class BankService {
    private BankService() {}

    /** A new bankbook if the old one was lost. PROVISIONAL figure (proposed by Claude, approved by Marc 13 Dec). */
    public static final long NEW_BANKBOOK_FEE = Money.emeralds(0.5);
    /** Passbook lines on the bank's screen; the bankbook shows more. */
    private static final int SCREEN_PASSBOOK_LINES = 8;
    private static final int BANKBOOK_LINES = 120;
    private static final CompanyTuning COMPANY = CompanyTuning.defaults();

    public record Result(boolean ok, Component message) {}

    public static boolean isBanker(Villager v) {
        return !v.isBaby() && v.getVillagerData().getProfession() == ModContent.BANKER.get();
    }

    /** The banker's village and the player's company in it (if any). */
    private record Desk(ShopWorld world, ShopWorld.VillageEntry v, Optional<Company> company) {
        int today() { return ShopService.today(v); }
    }

    private static Optional<Desk> desk(ServerLevel level, Villager banker, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        return AgencyService.villageOf(level, world, banker).map(v -> new Desk(world, v,
                v.agency == null ? Optional.empty() : v.agency.companyOf(player.getUUID())));
    }

    public static void open(ServerLevel level, Villager banker, ServerPlayer player, Component message) {
        Optional<Desk> found = desk(level, banker, player);
        if (found.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.bank.no_village",
                    ShopService.VILLAGE_RADIUS), true);
            return;
        }
        Desk d = found.get();
        Component title = Component.translatable("busybusiness.bank.title", d.v().bell.toShortString());
        List<Component> lines = new ArrayList<>();
        if (d.company().isEmpty()) {
            lines.add(Component.translatable("busybusiness.bank.register_first"));
            send(player, banker, title, BankPayload.Stage.NO_COMPANY, lines, null, 0, message, List.of(), List.of());
            return;
        }
        Company c = d.company().get();
        Optional<Account> account = d.v().bank.account(c.id());
        if (account.isEmpty()) {
            lines.add(Component.translatable("busybusiness.bank.intro", c.name()));
            if (c.grant() > 0) lines.add(Component.translatable("busybusiness.bank.grant_waiting", Money.format(c.grant())));
            lines.add(Component.translatable(letterIn(player, c).isPresent() ? "busybusiness.bank.letter_yes"
                    : c.hasLetter() ? "busybusiness.bank.letter_no" : "busybusiness.bank.letter_none",
                    COMPANY.strangerWeeks()));
            send(player, banker, title, BankPayload.Stage.NO_ACCOUNT, lines, null, 0, message, List.of(), List.of());
            return;
        }
        Account a = account.get();
        int today = d.today();
        lines.add(Component.translatable("busybusiness.bank.company", c.name()));
        lines.add(Component.translatable("busybusiness.bank.balance", Money.format(a.balance())));
        lines.add(Component.translatable("busybusiness.bank.rating", Component.translatable(
                "busybusiness.rating." + d.v().bank.rating(c.id(), today).name().toLowerCase(Locale.ROOT))));
        Optional<LoanOffer> offer = d.v().bank.offer(c.id(), d.v().village.villagers().size(), null, today);
        lines.add(offer.map(o -> (Component) Component.translatable("busybusiness.bank.offer", Money.format(o.maxAmount()),
                        percent(o.rate()), o.maxWeeks()))
                .orElse(Component.translatable("busybusiness.bank.no_offer")));
        Optional<Loan> loan = activeLoan(d, c);
        loan.ifPresent(l -> lines.add(Component.translatable("busybusiness.bank.loan", Money.format(l.principal()),
                percent(l.rate()), l.installments().stream().filter(b -> b.status() == Bill.Status.PAID).count(),
                l.weeks(), Money.format(d.v().bank.earlyRepaymentCost(l, today)))));
        List<Bill> open = d.v().bank.openBills(c.id());
        if (!open.isEmpty()) {
            lines.add(Component.empty());
            lines.add(Component.translatable("busybusiness.bank.bills"));
            open.stream().limit(6).forEach(b -> lines.add(Component.translatable(
                    b.status() == Bill.Status.OVERDUE ? "busybusiness.bank.bill_overdue" : "busybusiness.bank.bill",
                    concept(b.concept()), Money.format(b.amountDue()), b.dueDay())));
        }
        // Mortgages: each plot the company owns that backs no loan yet (DESIGN.md 4.7).
        List<String> mortgagePlots = new ArrayList<>();
        List<Component> mortgageLabels = new ArrayList<>();
        for (Plot p : d.v().townHall.heldBy(c.id())) {
            if (p.kind() != Plot.Kind.PLOT || d.v().bank.isPledged(p.id())) continue;
            d.v().bank.offer(c.id(), d.v().village.villagers().size(), d.v().townHall.collateral(p), today)
                    .ifPresent(o -> {
                        mortgagePlots.add(p.id());
                        mortgageLabels.add(Component.translatable("busybusiness.bank.mortgage", p.x1() + ", " + p.z1(),
                                Money.format(o.maxAmount()), percent(o.rate()), o.maxWeeks()));
                    });
        }
        lines.add(Component.empty());
        lines.add(Component.translatable("busybusiness.bank.recent"));
        lines.addAll(passbook(a, SCREEN_PASSBOOK_LINES));
        send(player, banker, title, BankPayload.Stage.ACCOUNT, lines, offer.orElse(null),
                loan.map(l -> d.v().bank.earlyRepaymentCost(l, today)).orElse(0L), message, mortgagePlots,
                mortgageLabels);
    }

    private static void send(ServerPlayer player, Villager banker, Component title, BankPayload.Stage stage,
                             List<Component> lines, LoanOffer offer, long repayCost, Component message,
                             List<String> mortgagePlots, List<Component> mortgageLabels) {
        PacketDistributor.sendToPlayer(player, new BankPayload(banker.getId(), title, stage, lines,
                offer == null ? 0 : offer.maxAmount(), offer == null ? 0 : offer.maxWeeks(), repayCost, message,
                mortgagePlots, mortgageLabels));
    }

    /** The loan the repay button pays off: the unsecured one first, then the oldest mortgage. */
    private static Optional<Loan> activeLoan(Desk d, Company c) {
        return d.v().bank.loans().stream()
                .filter(l -> l.borrower().equals(c.id()) && l.status() == Loan.Status.ACTIVE)
                .min(java.util.Comparator.comparing(Loan::isSecured));
    }

    private static String percent(double rate) {
        return Long.toString(Math.round(rate * 100));
    }

    /** What the player asked for on the bank's screen. Everything is checked again here. */
    public static void act(ServerPlayer player, BankActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(p.banker()) instanceof Villager banker) || !isBanker(banker)
                || player.distanceToSqr(banker) > 64) return;
        Result r = switch (p.action()) {
            case OPEN_ACCOUNT -> openAccount(level, banker, player);
            case DEPOSIT -> deposit(level, banker, player, (int) (p.amount() / 100));
            case WITHDRAW -> withdraw(level, banker, player, (int) (p.amount() / 100));
            case LOAN -> loan(level, banker, player, p.amount(), p.weeks(), p.plot());
            case REPAY -> repay(level, banker, player);
            case NEW_BANKBOOK -> newBankbook(level, banker, player);
        };
        open(level, banker, player, r.message());
    }

    /** The account's company, or why the player cannot use it here. */
    private static Result withAccount(ServerLevel level, Villager banker, ServerPlayer player,
                                      java.util.function.BiFunction<Desk, Company, Result> action) {
        Optional<Desk> found = desk(level, banker, player);
        if (found.isEmpty()) return fail("busybusiness.bank.no_village", ShopService.VILLAGE_RADIUS);
        Desk d = found.get();
        if (d.company().isEmpty()) return fail("busybusiness.bank.register_first");
        if (d.v().bank.account(d.company().get().id()).isEmpty()) return fail("busybusiness.bank.error.no_account");
        Result r = action.apply(d, d.company().get());
        if (r.ok()) d.world().setDirty();
        return r;
    }

    /**
     * Opens the company's account. The letter of introduction is handed over if the player carries it; without it,
     * the bank lends less for the first weeks (DESIGN.md 3). The grant is paid in at once and a bankbook given.
     */
    public static Result openAccount(ServerLevel level, Villager banker, ServerPlayer player) {
        Optional<Desk> found = desk(level, banker, player);
        if (found.isEmpty()) return fail("busybusiness.bank.no_village", ShopService.VILLAGE_RADIUS);
        Desk d = found.get();
        if (d.company().isEmpty()) return fail("busybusiness.bank.register_first");
        Company c = d.company().get();
        if (d.v().bank.account(c.id()).isPresent()) return fail("busybusiness.bank.error.already");
        int today = d.today();
        d.v().bank.openAccount(c.id());
        Optional<ItemStack> letter = letterIn(player, c);
        String key;
        if (letter.isPresent()) {
            letter.get().shrink(1);
            key = "busybusiness.bank.opened_with_letter";
        } else if (c.hasLetter()) {
            d.v().bank.treatAsStranger(c.id(), c.foundedDay() + COMPANY.strangerWeeks() * 7,
                    COMPANY.strangerLimitFactor());
            key = "busybusiness.bank.opened_without_letter";
        } else {
            key = "busybusiness.bank.opened"; // registered at the town hall: no letter, already a stranger
        }
        d.v().agency.accountOpened(c, today);
        give(player, bankbook(d.v(), c, level));
        d.world().setDirty();
        return new Result(true, Component.translatable(key, COMPANY.strangerWeeks()));
    }

    public static Result deposit(ServerLevel level, Villager banker, ServerPlayer player, int emeralds) {
        return withAccount(level, banker, player, (d, c) -> {
            if (emeralds <= 0) return fail("busybusiness.bank.error.amount");
            int have = player.getInventory().countItem(Items.EMERALD);
            if (have == 0) return fail("busybusiness.bank.error.no_emeralds");
            int taken = takeEmeralds(player, Math.min(emeralds, have));
            d.v().bank.deposit(c.id(), d.today(), Money.emeralds(taken));
            return new Result(true, Component.translatable("busybusiness.bank.deposited", taken));
        });
    }

    public static Result withdraw(ServerLevel level, Villager banker, ServerPlayer player, int emeralds) {
        return withAccount(level, banker, player, (d, c) -> {
            if (emeralds <= 0) return fail("busybusiness.bank.error.amount");
            if (!d.v().bank.withdraw(c.id(), d.today(), Money.emeralds(emeralds))) {
                return fail("busybusiness.bank.error.balance");
            }
            give(player, new ItemStack(Items.EMERALD, emeralds));
            return new Result(true, Component.translatable("busybusiness.bank.withdrawn", emeralds));
        });
    }

    /** A loan: unsecured if {@code plotId} is empty, else a mortgage on that plot of the company. */
    public static Result loan(ServerLevel level, Villager banker, ServerPlayer player, long amount, int weeks,
                              String plotId) {
        return withAccount(level, banker, player, (d, c) -> {
            try {
                Collateral collateral = null;
                if (plotId != null && !plotId.isEmpty()) {
                    Optional<Plot> plot = d.v().townHall.plot(plotId)
                            .filter(p -> c.id().equals(p.holder()) && p.kind() == Plot.Kind.PLOT);
                    if (plot.isEmpty()) return fail("busybusiness.town_hall.error.not_yours");
                    collateral = d.v().townHall.collateral(plot.get());
                }
                Loan l = d.v().bank.takeLoan(c.id(), amount, weeks, d.v().village.villagers().size(), collateral,
                        d.today());
                return new Result(true, Component.translatable("busybusiness.bank.loan_granted",
                        Money.format(l.principal()), weeks, Money.format(l.totalToRepay() / weeks)));
            } catch (IllegalArgumentException e) {
                return fail("busybusiness.bank.error.loan");
            }
        });
    }

    public static Result repay(ServerLevel level, Villager banker, ServerPlayer player) {
        return withAccount(level, banker, player, (d, c) -> {
            Optional<Loan> l = activeLoan(d, c);
            if (l.isEmpty()) return fail("busybusiness.bank.error.no_loan");
            long cost = d.v().bank.earlyRepaymentCost(l.get(), d.today());
            if (!d.v().bank.repayEarly(l.get(), d.today())) return fail("busybusiness.bank.error.balance");
            return new Result(true, Component.translatable("busybusiness.bank.repaid", Money.format(cost)));
        });
    }

    public static Result newBankbook(ServerLevel level, Villager banker, ServerPlayer player) {
        return withAccount(level, banker, player, (d, c) -> {
            if (!d.v().bank.pay(c.id(), d.today(), Concept.of("bank.entry.new_bankbook"), NEW_BANKBOOK_FEE)) {
                return fail("busybusiness.bank.error.balance");
            }
            give(player, bankbook(d.v(), c, level));
            return new Result(true, Component.translatable("busybusiness.bank.new_bankbook_given",
                    Money.format(NEW_BANKBOOK_FEE)));
        });
    }

    /** The bankbook shows the whole passbook, wherever the player is (in the bank's dimension). */
    public static void showBankbook(ServerLevel level, ServerPlayer player, ItemStack stack) {
        CompoundTag tag = PaperItem.data(stack);
        if (!tag.hasUUID("company") || !tag.contains("bell")) {
            // A blank bankbook (from /give or the creative menu): it belongs to no account.
            player.displayClientMessage(Component.translatable("busybusiness.bankbook.blank"), true);
            return;
        }
        if (!level.dimension().location().toString().equals(tag.getString("dimension"))) {
            player.displayClientMessage(Component.translatable("busybusiness.bankbook.other_dimension"), true);
            return;
        }
        BlockPos bell = BlockPos.of(tag.getLong("bell"));
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages().get(bell);
        Optional<Account> account = v == null ? Optional.empty() : v.bank.account(tag.getUUID("company"));
        if (account.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.bankbook.closed"), true);
            return;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("busybusiness.bank.balance", Money.format(account.get().balance())));
        lines.add(Component.empty());
        lines.addAll(passbook(account.get(), BANKBOOK_LINES));
        PacketDistributor.sendToPlayer(player, new CounterPayload(BlockPos.ZERO,
                Component.translatable("busybusiness.bankbook.title", tag.getString("companyName"),
                        bell.toShortString()), lines));
    }

    /** The last {@code max} lines of the passbook, oldest first. */
    static List<Component> passbook(Account a, int max) {
        List<PassbookEntry> all = a.passbook();
        List<Component> out = new ArrayList<>();
        if (all.isEmpty()) out.add(Component.translatable("busybusiness.passbook.empty"));
        for (PassbookEntry e : all.subList(Math.max(0, all.size() - max), all.size())) {
            out.add(e.amount() == 0
                    ? Component.translatable("busybusiness.passbook.note", e.day(), concept(e.concept()))
                    : Component.translatable("busybusiness.passbook.line", e.day(), concept(e.concept()),
                    (e.amount() > 0 ? "+" : "") + Money.format(e.amount()), Money.format(e.balance())));
        }
        return out;
    }

    /**
     * A passbook concept in the player's language. Its arguments are other concepts (by key), sectors, paper kinds
     * or plain numbers.
     */
    static Component concept(Concept c) {
        Object[] args = c.args().stream().map(BankService::conceptArg).toArray();
        return Component.translatable("busybusiness.concept." + c.key(), args);
    }

    private static Object conceptArg(String arg) {
        if (arg.contains(":")) return PageData.goodName(arg); // a good, as in "supplier: bread"
        if (arg.contains(".")) return Component.translatable("busybusiness.concept.name." + arg);
        if (BusyBusiness.CATALOG.goods().stream().map(Good::sector).anyMatch(arg::equals)) {
            return Component.translatable("busybusiness.sector." + arg);
        }
        if (arg.matches("[a-z_]+")) return Component.translatable("busybusiness.paper." + arg);
        return arg;
    }

    private static ItemStack bankbook(ShopWorld.VillageEntry v, Company c, ServerLevel level) {
        return ModContent.BANKBOOK.get().forCompany(c.id(), c.name(), tag -> {
            tag.putLong("bell", v.bell.asLong());
            tag.putString("dimension", level.dimension().location().toString());
        });
    }

    static Optional<ItemStack> letterIn(ServerPlayer player, Company c) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(ModContent.INTRODUCTION_LETTER.get()) && PaperItem.company(s).filter(c.id()::equals).isPresent()) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    private static int takeEmeralds(ServerPlayer player, int n) {
        var inv = player.getInventory();
        int left = n;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(Items.EMERALD)) continue;
            int take = Math.min(left, s.getCount());
            s.shrink(take);
            left -= take;
        }
        inv.setChanged();
        return n - left;
    }

    static void give(ServerPlayer player, ItemStack stack) {
        while (!stack.isEmpty()) {
            ItemStack part = stack.split(stack.getMaxStackSize());
            if (!player.getInventory().add(part)) player.drop(part, false);
        }
    }

    private static Result fail(String key, Object... args) {
        return new Result(false, Component.translatable(key, args));
    }
}
