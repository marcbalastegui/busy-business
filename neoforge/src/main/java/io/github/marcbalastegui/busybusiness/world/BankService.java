package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.bank.Account;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Collateral;
import io.github.marcbalastegui.busybusiness.core.bank.CreditRating;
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
import io.github.marcbalastegui.busybusiness.network.BankbookPayload;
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
import java.util.UUID;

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
    private static final int SCREEN_PASSBOOK_ENTRIES = 36;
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
        Screen s = new Screen(banker, player, message);
        s.title = Component.translatable("busybusiness.bank.title", d.v().bell.toShortString());
        if (d.company().isEmpty()) {
            s.hints.add(Component.translatable("busybusiness.bank.register_first"));
            s.send(BankPayload.Stage.NO_COMPANY);
            return;
        }
        Company c = d.company().get();
        Optional<Account> account = d.v().bank.account(c.id());
        if (account.isEmpty()) {
            s.hints.add(Component.translatable("busybusiness.bank.intro", c.name()));
            if (c.grant() > 0) s.hints.add(Component.translatable("busybusiness.bank.grant_waiting", Money.format(c.grant())));
            s.hints.add(Component.translatable(letterIn(player, c).isPresent() ? "busybusiness.bank.letter_yes"
                    : c.hasLetter() ? "busybusiness.bank.letter_no" : "busybusiness.bank.letter_none",
                    COMPANY.strangerWeeks()));
            s.send(BankPayload.Stage.NO_ACCOUNT);
            return;
        }
        Account a = account.get();
        int today = d.today();
        s.balance = a.balance();
        CreditRating rating = d.v().bank.rating(c.id(), today);
        s.rating = switch (rating) {
            case GOOD -> 5;
            case NORMAL -> 3;
            case BAD -> 1;
            case DEFAULTER -> 0;
        };
        s.ratingName = Component.translatable("busybusiness.rating." + rating.name().toLowerCase(Locale.ROOT));
        d.v().bank.offer(c.id(), d.v().village.villagers().size(), null, today).ifPresent(o -> {
            s.offerMax = o.maxAmount();
            s.offerWeeks = o.maxWeeks();
            s.offerRate = o.rate();
        });
        Optional<Loan> loan = activeLoan(d, c);
        loan.ifPresent(l -> s.repayCost = d.v().bank.earlyRepaymentCost(l, today));
        for (Loan l : d.v().bank.loans()) {
            if (!l.borrower().equals(c.id()) || l.status() != Loan.Status.ACTIVE) continue;
            List<Bill> open = l.installments().stream().filter(Bill::isOpen).toList();
            if (l.isSecured()) {
                s.pledged.add(Component.translatable("busybusiness.bank.pledged_line",
                        Money.format(open.stream().mapToLong(Bill::amountDue).sum()), open.size()));
            } else {
                s.loanLeft = open.stream().mapToLong(Bill::amountDue).sum();
                s.loanWeeks = open.size();
            }
        }
        for (Bill b : d.v().bank.openBills(c.id())) {
            s.openBills.add(Component.translatable(
                    b.status() == Bill.Status.OVERDUE ? "busybusiness.bank.bill_overdue" : "busybusiness.bank.bill",
                    concept(b.concept()), Money.format(b.amountDue()), b.dueDay()));
        }
        // Mortgages: each plot the company owns that backs no loan yet (DESIGN.md 4.7).
        for (Plot p : d.v().townHall.heldBy(c.id())) {
            if (p.kind() != Plot.Kind.PLOT || d.v().bank.isPledged(p.id())) continue;
            d.v().bank.offer(c.id(), d.v().village.villagers().size(), d.v().townHall.collateral(p), today)
                    .ifPresent(o -> s.mortgages.add(new BankPayload.Mortgage(p.id(), Component.translatable(
                            "busybusiness.bank.mortgage_plot", p.x1() + ", " + p.z1(), p.width(), p.depth()),
                            o.maxAmount(), o.maxWeeks(), o.rate())));
        }
        List<PassbookEntry> all = a.passbook();
        for (PassbookEntry e : all.subList(Math.max(0, all.size() - SCREEN_PASSBOOK_ENTRIES), all.size())) {
            s.entries.add(new BankPayload.Entry(shortConcept(e.concept()), Component.translatable(
                    "busybusiness.passbook.full", e.day(), concept(e.concept()), Money.format(e.balance())),
                    e.amount(), e.day()));
        }
        s.send(BankPayload.Stage.ACCOUNT);
    }

    /** What the bank screen needs, filled in step by step. */
    private static final class Screen {
        final Villager banker;
        final ServerPlayer player;
        final Component message;
        Component title = Component.empty();
        final List<Component> hints = new ArrayList<>();
        long balance;
        long loanLeft;
        int loanWeeks;
        final List<Component> pledged = new ArrayList<>();
        int rating = -1;
        Component ratingName = Component.empty();
        final List<Component> openBills = new ArrayList<>();
        final List<BankPayload.Entry> entries = new ArrayList<>();
        long offerMax;
        int offerWeeks;
        double offerRate;
        long repayCost;
        final List<BankPayload.Mortgage> mortgages = new ArrayList<>();

        Screen(Villager banker, ServerPlayer player, Component message) {
            this.banker = banker;
            this.player = player;
            this.message = message;
        }

        void send(BankPayload.Stage stage) {
            int carried = player.getInventory().countItem(Items.EMERALD);
            PacketDistributor.sendToPlayer(player, new BankPayload(banker.getId(), title, stage, hints, balance,
                    loanLeft, loanWeeks, pledged, rating, ratingName, openBills, entries, carried, offerMax,
                    offerWeeks, offerRate, repayCost, mortgages, NEW_BANKBOOK_FEE, message));
        }
    }

    /** A passbook concept in a word or two ("Cuota", "Pan"), for the passbook's narrow page. */
    static Component shortConcept(Concept c) {
        if (c.key().equals("supply.entry.bill") && !c.args().isEmpty()) return PageData.goodName(c.args().get(0));
        if (c.key().startsWith("bank.notice.")) return Component.translatable("busybusiness.concept.short.notice");
        return Component.translatable("busybusiness.concept.short." + c.key());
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
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages().get(bell);
        UUID companyId = tag.getUUID("company");
        Optional<Account> account = v == null ? Optional.empty() : v.bank.account(companyId);
        if (account.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.bankbook.closed"), true);
            return;
        }
        Account a = account.get();
        long loanLeft = 0, loanWeekly = 0;
        int loanWeeks = 0;
        List<Component> pledged = new ArrayList<>();
        for (Loan l : v.bank.loans()) {
            if (!l.borrower().equals(companyId) || l.status() != Loan.Status.ACTIVE) continue;
            List<Bill> open = l.installments().stream().filter(Bill::isOpen).toList();
            long left = open.stream().mapToLong(Bill::amountDue).sum();
            if (l.isSecured()) {
                pledged.add(Component.translatable("busybusiness.bank.pledged_line", Money.format(left), open.size()));
            } else {
                loanLeft = left;
                loanWeeks = open.size();
                loanWeekly = open.isEmpty() ? 0 : open.get(0).amountDue();
            }
        }
        List<Component> openBills = new ArrayList<>();
        for (Bill b : v.bank.openBills(companyId)) {
            openBills.add(Component.translatable(
                    b.status() == Bill.Status.OVERDUE ? "busybusiness.bank.bill_overdue" : "busybusiness.bank.bill",
                    concept(b.concept()), Money.format(b.amountDue()), b.dueDay()));
        }
        List<BankbookPayload.Entry> entries = new ArrayList<>();
        for (PassbookEntry e : a.passbook()) {
            entries.add(new BankbookPayload.Entry(e.day(), shortConcept(e.concept()), Component.translatable(
                    "busybusiness.passbook.full", e.day(), concept(e.concept()), Money.format(e.balance())), e.amount()));
        }
        boolean voided = tag.getInt("serial") < world.bankbooks.getOrDefault(companyId, 0);
        PacketDistributor.sendToPlayer(player, new BankbookPayload(Component.literal(tag.getString("companyName")),
                bell.toShortString(), a.balance(), loanLeft, loanWeeks, loanWeekly, pledged, debits(v, companyId),
                openBills, entries, voided));
    }

    /**
     * What the account pays by direct debit, and to whom: suppliers, licences, the stall or plots, wages. An item
     * stands for each (DESIGN.md 4.5: receipts only from the account).
     */
    static List<BankbookPayload.Debit> debits(ShopWorld.VillageEntry v, UUID company) {
        List<BankbookPayload.Debit> out = new ArrayList<>();
        for (var c : v.suppliers.contracts()) {
            if (c.buyer().equals(company) && c.isRunning()) {
                out.add(new BankbookPayload.Debit(c.goodId(), SupplyService.trade(v, c.producer())));
            }
        }
        if (v.agency != null) {
            v.agency.companies().stream().filter(c -> c.id().equals(company)).findFirst().ifPresent(c -> {
                if (!c.licences().isEmpty()) {
                    out.add(new BankbookPayload.Debit("busybusiness:introduction_letter",
                            Component.translatable("busybusiness.bankbook.debit.licence")));
                }
            });
        }
        for (Plot p : v.townHall.heldBy(company)) {
            out.add(new BankbookPayload.Debit(p.kind() == Plot.Kind.STALL ? "busybusiness:counter"
                    : "busybusiness:boundary_stone", Component.translatable(p.kind() == Plot.Kind.STALL
                    ? "busybusiness.counter.stall" : "busybusiness.counter.plot")));
        }
        for (var e : v.staff.activeEmployees(company)) {
            out.add(new BankbookPayload.Debit("minecraft:name_tag", StaffService.roleName(e.role())));
        }
        return out;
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
        for (var role : io.github.marcbalastegui.busybusiness.core.staff.Role.values()) {
            if (role.key().equals(arg)) return StaffService.roleName(role); // a wage: "Sueldo: dependiente"
        }
        if (arg.matches("[a-z_]+")) return Component.translatable("busybusiness.paper." + arg);
        return arg;
    }

    private static ItemStack bankbook(ShopWorld.VillageEntry v, Company c, ServerLevel level) {
        // Each new bankbook gets the next number: the older ones are void (docs/GUI_TIENDA_Y_PAPELES.md).
        ShopWorld world = ShopWorld.get(level);
        int serial = world.bankbooks.merge(c.id(), 1, Integer::sum);
        world.setDirty();
        return ModContent.BANKBOOK.get().forCompany(c.id(), c.name(), tag -> {
            tag.putInt("serial", serial);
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
