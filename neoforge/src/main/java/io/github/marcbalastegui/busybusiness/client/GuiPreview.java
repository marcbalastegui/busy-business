package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.AgencyPayload;
import io.github.marcbalastegui.busybusiness.network.BankPayload;
import io.github.marcbalastegui.busybusiness.network.CashBookPayload;
import io.github.marcbalastegui.busybusiness.network.CounterPayload;
import io.github.marcbalastegui.busybusiness.network.StaffPayload;
import io.github.marcbalastegui.busybusiness.network.SupplyPayload;
import io.github.marcbalastegui.busybusiness.network.TownHallPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Development only (run "guiPreview", system property busybusiness.preview): opens every office screen with
 * sample data, in each language and GUI scale, takes a screenshot of each into run-preview/screenshots/ and
 * closes the game. This is how the screens are looked at without a world.
 */
public final class GuiPreview {
    private GuiPreview() {}

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private static final String[] LANGUAGES = {"es_es", "ca_es", "en_us"};
    private static final int[] SCALES = {2, 3, 4};
    private static final int SETTLE_TICKS = 4;

    private record Shot(String name, Supplier<Screen> screen) {}

    private static boolean started;
    private static final List<Runnable> steps = new ArrayList<>();
    private static int step;
    private static int wait;
    private static CompletableFuture<Void> reloading;

    public static boolean enabled() {
        return System.getProperty("busybusiness.preview") != null;
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            // The first launch shows the accessibility screen instead of the title screen: any screen will do,
            // once the loading overlay is gone.
            if (mc.screen == null || mc.getOverlay() != null) return;
            started = true;
            mc.options.onboardAccessibility = false;
            LOGGER.info("GUI preview: starting");
            plan();
        }
        if (reloading != null && !reloading.isDone() || mc.getOverlay() != null) return;
        reloading = null;
        if (wait > 0) {
            wait--;
            return;
        }
        if (step >= steps.size()) {
            LOGGER.info("GUI preview: done");
            mc.stop();
            return;
        }
        steps.get(step++).run();
    }

    private static void plan() {
        Minecraft mc = Minecraft.getInstance();
        for (String lang : LANGUAGES) {
            steps.add(() -> {
                mc.getLanguageManager().setSelected(lang);
                mc.options.languageCode = lang;
                reloading = mc.reloadResourcePacks();
            });
            for (int scale : SCALES) {
                steps.add(() -> {
                    mc.options.guiScale().set(scale);
                    mc.resizeDisplay();
                });
                for (Shot shot : shots()) {
                    String only = System.getProperty("busybusiness.preview"); // "true", or the names wanted
                    if (!only.equals("true") && java.util.Arrays.stream(only.split(",")).noneMatch(shot.name()::matches)) {
                        continue;
                    }
                    steps.add(() -> {
                        mc.setScreen(shot.screen().get());
                        wait = SETTLE_TICKS;
                    });
                    steps.add(() -> LOGGER.info("GUI preview: {} x{} {}", lang, scale, shot.name()));
                    steps.add(() -> Screenshot.grab(mc.gameDirectory, lang + "_x" + scale + "_" + shot.name() + ".png",
                            mc.getMainRenderTarget(), message -> {}));
                }
            }
        }
    }

    // ---------------------------------------------------------------- sample data

    private static Component t(String key, Object... args) {
        return Component.translatable(key, args);
    }

    /**
     * A counter in this state. {@code notes}: how many supplier notes (4 shows "more notes"); 1 also leaves out
     * yesterday's page (no day has passed yet).
     */
    private static CounterPayload counter(CounterPayload.State state, int notes) {
        boolean open = state != CounterPayload.State.REGISTER_FIRST;
        boolean page = open && notes != 1;
        Component farmer = t("entity.minecraft.villager.farmer");
        List<CounterPayload.Note> allNotes = List.of(
                new CounterPayload.Note("minecraft:wheat", farmer, "delivered", "14",
                        t("busybusiness.supply.note.delivered", 14, 14, t("item.minecraft.wheat"), farmer)),
                new CounterPayload.Note("minecraft:bread", t("entity.minecraft.villager.farmer"), "billed", "3.00",
                        t("busybusiness.supply.note.billed", 14, "3.00", t("item.minecraft.bread"), farmer)),
                new CounterPayload.Note("minecraft:cod", t("entity.minecraft.villager.fisherman"), "delivery_missed", "",
                        t("busybusiness.supply.note.delivery_missed", 14, 0, t("item.minecraft.cod"),
                                t("entity.minecraft.villager.fisherman"))),
                new CounterPayload.Note("minecraft:egg", farmer, "no_room", "5",
                        t("busybusiness.supply.note.no_room", 14, 5, t("item.minecraft.egg"), farmer)));
        List<Component> lines = open ? List.of(t("busybusiness.counter.village", "100, 64, 200", 16))
                : List.of(t("busybusiness.counter.village", "100, 64, 200", 16), t("busybusiness.counter.register_first"));
        boolean premises = state == CounterPayload.State.OPEN;
        return new CounterPayload(net.minecraft.core.BlockPos.ZERO, Component.literal("Panadería Sol"), lines, state,
                page ? 14 : -1, page ? 23 : 0,
                page ? List.of(new CounterPayload.Sale("minecraft:bread", 31, 1860),
                        new CounterPayload.Sale("minecraft:cookie", 12, 480),
                        new CounterPayload.Sale("minecraft:pumpkin_pie", 3, 330)) : List.of(),
                page ? List.of(new CounterPayload.Comment("dear_deal", "minecraft:bread", "minecraft:farmer", 3),
                        new CounterPayload.Comment("fair_deal", "minecraft:cookie", "", 5),
                        new CounterPayload.Comment("out_of_stock", "minecraft:pumpkin_pie", "minecraft:librarian", 1))
                        : List.of(),
                premises ? "stall" : "", premises ? t("busybusiness.zone.centre") : Component.empty(), premises ? 100 : 0,
                60, open ? List.of("food") : List.of(), allNotes.subList(0, notes), open,
                premises ? t("busybusiness.counter.on_stall", t("busybusiness.zone.centre"), 100)
                        : t("busybusiness.counter.no_premises"),
                t("busybusiness.counter.presence_today", 60), t("busybusiness.counter.sells", t("busybusiness.sector.food")),
                page ? List.of(t("busybusiness.page.day", 14), t("busybusiness.page.total", "26.70")) : List.of());
    }

    /**
     * The storeroom with bread of several ages, cookies, wheat and a pie. A container screen needs a player to tick,
     * and the preview has no world: it is drawn inside a plain screen that only passes the drawing on.
     */
    private static Screen storeroom() {
        var room = new net.minecraft.world.SimpleContainer(27);
        String[] goods = {"minecraft:bread", "minecraft:bread", "minecraft:bread", "minecraft:bread", "",
                "", "", "", "", "minecraft:cookie", "minecraft:wheat", "minecraft:wheat", "", "", "", "", "", "",
                "minecraft:pumpkin_pie"};
        int[] counts = {64, 64, 30, 12, 0, 0, 0, 0, 0, 40, 64, 22, 0, 0, 0, 0, 0, 0, 3};
        for (int i = 0; i < goods.length; i++) {
            if (!goods[i].isEmpty()) room.setItem(i, OfficeUi.goodItem(goods[i]).copyWithCount(counts[i]));
        }
        // Bread keeps 4 days: in the books, oldest first, 12 go bad tonight, 30 tomorrow and the rest is fresh. The
        // first slots are sold first, so the oldest lie there: a slot's dot is its oldest unit's.
        java.util.Map<String, io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh> fresh = new java.util.LinkedHashMap<>();
        fresh.put("minecraft:bread", new io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh(4, 0,
                List.of(new int[]{12, 0}, new int[]{30, 1}, new int[]{128, 3})));
        fresh.put("minecraft:cookie", new io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh(6, 0,
                List.of(new int[]{40, 5})));
        fresh.put("minecraft:pumpkin_pie", new io.github.marcbalastegui.busybusiness.block.StoreroomMenu.Fresh(3, 0,
                List.of(new int[]{3, 1})));
        var menu = new io.github.marcbalastegui.busybusiness.block.StoreroomMenu(0,
                new net.minecraft.world.entity.player.Inventory(null), room, fresh);
        Screen inner = new StoreroomScreen(menu, new net.minecraft.world.entity.player.Inventory(null),
                Component.translatable("block.busybusiness.storeroom"));
        return new Screen(inner.getTitle()) {
            @Override
            protected void init() { inner.init(minecraft, width, height); }

            @Override
            public void render(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                inner.render(g, mouseX, mouseY, partialTick);
            }

            @Override
            public void renderBackground(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float pt) { }
        };
    }

    /** The government: at the board in a campaign, or at the desk of a player mayor. */
    private static io.github.marcbalastegui.busybusiness.network.GovPayload gov(boolean desk) {
        var cands = List.of(
                new io.github.marcbalastegui.busybusiness.network.GovPayload.Candidate("Dario Pajar", false, false, List.of("TAX_LOW", "MORE_HOLIDAYS")),
                new io.github.marcbalastegui.busybusiness.network.GovPayload.Candidate("Iria Roble", false, false, List.of("POOR_RELIEF", "FOOD_CAP")),
                new io.github.marcbalastegui.busybusiness.network.GovPayload.Candidate("Marc", true, true, List.of("CURFEW")));
        List<Component> last = List.of(Component.translatable("busybusiness.gov.last.winner", "Dario Pajar", 9),
                Component.translatable("busybusiness.gov.last.row", "Iria Roble", 5),
                Component.translatable("busybusiness.gov.last.row", "Elma Retama", 2));
        return desk
                ? new io.github.marcbalastegui.busybusiness.network.GovPayload(true, -1, "Marc", true, "Dario Pajar",
                        List.of("TAX_LOW", "CURFEW"), 6240, -1, false, 12, List.of(), -1, Component.empty(), true, null,
                        true, last, Component.translatable("busybusiness.gov.msg.laws_set"))
                : new io.github.marcbalastegui.busybusiness.network.GovPayload(false, 0, "Dario Pajar", false, "",
                        List.of("TAX_LOW", "MORE_HOLIDAYS"), 6240, 2, false, 2, cands, 2, Component.empty(), false,
                        List.of("CURFEW"), false, List.of(), Component.empty());
    }

    /** The lined sash with an emerald and a diamond in its pockets, and the sash in the hotbar. */
    private static Screen sash() {
        var inv = new net.minecraft.world.entity.player.Inventory(null);
        inv.setItem(0, new net.minecraft.world.item.ItemStack(io.github.marcbalastegui.busybusiness.ModContent.LINED_SASH.get()));
        var menu = io.github.marcbalastegui.busybusiness.item.LinedSashItem.Menu.client(0, inv);
        menu.getSlot(0).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 12));
        menu.getSlot(1).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
        Screen inner = new SashScreen(menu, inv, Component.translatable("item.busybusiness.lined_sash"));
        return new Screen(inner.getTitle()) {
            @Override
            protected void init() { inner.init(minecraft, width, height); }

            @Override
            public void render(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                inner.render(g, mouseX, mouseY, partialTick);
            }

            @Override
            public void renderBackground(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float pt) { }
        };
    }

    /** A price board with the first {@code n} sample goods. */
    private static io.github.marcbalastegui.busybusiness.network.BoardPayload board(int n) {
        List<io.github.marcbalastegui.busybusiness.network.BoardPayload.Row> rows = List.of(
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:bread", 60, 48, 34),
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:cookie", 30, 35, 12),
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:pumpkin_pie", 110, 95, 3),
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:wheat", 0, 20, 0),
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:baked_potato", 25, 22, 40),
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:cooked_cod", 0, 55, 6),
                new io.github.marcbalastegui.busybusiness.network.BoardPayload.Row("minecraft:mushroom_stew", 90, 70, 1));
        return new io.github.marcbalastegui.busybusiness.network.BoardPayload(net.minecraft.core.BlockPos.ZERO,
                rows.subList(0, n));
    }

    private static io.github.marcbalastegui.busybusiness.network.ContractPayload contract(String status) {
        return new io.github.marcbalastegui.busybusiness.network.ContractPayload("Panadería Marc", "minecraft:bread",
                "14", status.equals("gone") ? "" : "minecraft:farmer", "",
                t(status.equals("gone") ? "busybusiness.supply.gone" : "entity.minecraft.villager.farmer"),
                10, 40, 560, status);
    }

    private static io.github.marcbalastegui.busybusiness.network.BankbookPayload bankbook(boolean voided) {
        List<io.github.marcbalastegui.busybusiness.network.BankbookPayload.Entry> entries = new ArrayList<>();
        Object[][] rows = {{11, "busybusiness.concept.short.company.entry.grant", 2000}, {12, "busybusiness.concept.short.company.entry.licence", -200},
                {12, "busybusiness.concept.short.bank.entry.deposit", 900}, {13, "busybusiness.concept.short.bank.entry.deposit", 1450},
                {13, "busybusiness.concept.short.land.entry.rent", -310}, {14, null, -640},
                {14, "busybusiness.concept.short.bank.entry.deposit", 2000}};
        for (int round = 0; round < 3; round++) {
            for (Object[] r : rows) {
                Component concept = r[1] == null ? Component.translatable("item.minecraft.wheat") : t((String) r[1]);
                int day = (Integer) r[0] - (2 - round) * 4;
                entries.add(new io.github.marcbalastegui.busybusiness.network.BankbookPayload.Entry(day, concept,
                        concept, (Integer) r[2]));
            }
        }
        return new io.github.marcbalastegui.busybusiness.network.BankbookPayload(Component.literal("Panadería Marc"),
                "120, 64, 88", 12850, 4000, 6, 700,
                List.of(t("busybusiness.bank.pledged_line", "35.00", 10)),
                List.of(new io.github.marcbalastegui.busybusiness.network.BankbookPayload.Debit("minecraft:bread",
                                t("entity.minecraft.villager.farmer")),
                        new io.github.marcbalastegui.busybusiness.network.BankbookPayload.Debit(
                                "busybusiness:licence", t("busybusiness.bankbook.debit.licence")),
                        new io.github.marcbalastegui.busybusiness.network.BankbookPayload.Debit("minecraft:name_tag",
                                t("busybusiness.counter.stall"))),
                List.of(t("busybusiness.bank.bill", "Cuota", "7.00", 15)), entries, voided);
    }

    /** The drunken sight over bars that move, and the purple villager's texture. */
    private static Screen drunk() {
        return new Screen(Component.empty()) {
            @Override
            public void render(net.minecraft.client.gui.GuiGraphics g, int x, int y, float partial) {
                g.fill(0, 0, width, height, 0xFF6FA8DC);
                int at = (int) (net.minecraft.Util.getMillis() / 4 % width);
                for (int i = 0; i < 4; i++) g.fill((at + i * width / 4) % width, 20, (at + i * width / 4) % width + 12, height - 20, 0xFF3A5F0B);
                g.blit(Visions.purple(), 10, 30, 0, 0, 64, 64, 64, 64);
                g.flush();
                if (!Drunkenness.draw(0.3f, 0.008f)) throw new IllegalStateException("no drunken sight");
            }
        };
    }

    private static List<Shot> shots() {
        List<Shot> out = new ArrayList<>();
        out.add(new Shot("drunk", GuiPreview::drunk));
        out.add(new Shot("counter", () -> new CounterScreen(counter(CounterPayload.State.OPEN, 4))));
        out.add(new Shot("counter_notes", () -> new CounterScreen(counter(CounterPayload.State.OPEN, 1))));
        out.add(new Shot("counter_no_premises", () -> new CounterScreen(counter(CounterPayload.State.NO_PREMISES, 0))));
        out.add(new Shot("counter_register", () -> new CounterScreen(counter(CounterPayload.State.REGISTER_FIRST, 0))));
        out.add(new Shot("storeroom", GuiPreview::storeroom));
        out.add(new Shot("lined_sash", GuiPreview::sash));
        out.add(new Shot("gov_board", () -> new GovernmentScreen(gov(false))));
        out.add(new Shot("gov_desk", () -> new GovernmentScreen(gov(true))));
        out.add(new Shot("letter", () -> new LetterScreen(new LetterScreen.Data("Panadería Marc", 12, "agency", "120, 64"))));
        out.add(new Shot("letter_town_hall", () -> new LetterScreen(
                new LetterScreen.Data("Compañía General de Panaderías del Norte", 3, "town_hall", "-1204, 388"))));
        out.add(new Shot("guide", GuideScreen::new));
        out.add(new Shot("guide_chapter", () -> new GuideScreen(6)));
        out.add(new Shot("guide_glossary", () -> new GuideScreen(200)));
        out.add(new Shot("licence", () -> new LicenceScreen(new io.github.marcbalastegui.busybusiness.network.LicencePayload(
                "Panadería Marc", "food", 200, "active"))));
        out.add(new Shot("licence_suspended", () -> new LicenceScreen(
                new io.github.marcbalastegui.busybusiness.network.LicencePayload(
                        "Compañía General de Panaderías del Norte", "materials", 200, "suspended"))));
        out.add(new Shot("contract", () -> new ContractScreen(contract("active"))));
        out.add(new Shot("contract_company", () -> new ContractScreen(
                new io.github.marcbalastegui.busybusiness.network.ContractPayload("Panadería Marc", "minecraft:bread",
                        "32", "", "bakery", t("busybusiness.producer.bakery.name.0"), 10, 24, 1094, "active"))));
        out.add(new Shot("contract_gone", () -> new ContractScreen(contract("gone"))));
        out.add(new Shot("bankbook", () -> {
            BankbookScreen.loanTab = false;
            return new BankbookScreen(bankbook(false));
        }));
        out.add(new Shot("bankbook_loan", () -> {
            BankbookScreen.loanTab = true;
            return new BankbookScreen(bankbook(false));
        }));
        out.add(new Shot("bankbook_void", () -> {
            BankbookScreen.loanTab = false;
            return new BankbookScreen(bankbook(true));
        }));
        out.add(new Shot("guide_magnifier", () -> new GuideScreen(58)));
        out.add(new Shot("overview", () -> new OverviewScreen(overview(true))));
        out.add(new Shot("overview_empty", () -> new OverviewScreen(overview(false))));
        out.add(new Shot("diary", () -> new DiaryScreen(diary(12))));
        out.add(new Shot("diary_empty", () -> new DiaryScreen(diary(0))));
        out.add(new Shot("barter", () -> new BarterScreen(barter(0, 0, ""))));
        out.add(new Shot("barter_offer", () -> new BarterScreen(barter(55, 5, "minecraft:iron_ingot"))));
        out.add(new Shot("barter_sick", () -> new BarterScreen(barter(90, 3, "minecraft:coal"))));
        out.add(new Shot("till", () -> new TillScreen(new io.github.marcbalastegui.busybusiness.network.TillPayload(
                net.minecraft.core.BlockPos.ZERO, 12850))));
        out.add(new Shot("till_empty", () -> new TillScreen(new io.github.marcbalastegui.busybusiness.network.TillPayload(
                net.minecraft.core.BlockPos.ZERO, 40))));
        out.add(new Shot("board", () -> new BoardScreen(board(4))));
        out.add(new Shot("board_long", () -> new BoardScreen(board(7))));
        out.add(new Shot("bank_account", () -> {
            BankScreen.lastSection = BankScreen.Section.ACCOUNT;
            return new BankScreen(bank(BankPayload.Stage.ACCOUNT, t("busybusiness.bank.deposited", 12)));
        }));
        out.add(new Shot("bank_loans", () -> {
            BankScreen.lastSection = BankScreen.Section.LOANS;
            return new BankScreen(bank(BankPayload.Stage.ACCOUNT, Component.empty()));
        }));
        out.add(new Shot("bank_mortgages", () -> {
            BankScreen.lastSection = BankScreen.Section.MORTGAGES;
            return new BankScreen(bank(BankPayload.Stage.ACCOUNT, t("busybusiness.bank.error.balance")));
        }));
        out.add(new Shot("bank_closed", () -> new BankScreen(bank(BankPayload.Stage.NO_ACCOUNT, Component.empty()))));
        out.add(new Shot("agency_checklist", () -> new AgencyScreen(agency(true))));
        out.add(new Shot("agency_form", () -> new AgencyScreen(agency(false))));
        out.add(supply("supply", SupplyScreen.Filter.ALL, "bakery", false));
        out.add(supply("supply_farm", SupplyScreen.Filter.ALL, "farm", false));
        out.add(supply("supply_villager", SupplyScreen.Filter.FOOD, "f1", false));
        out.add(supply("supply_sign", SupplyScreen.Filter.COMPANIES, "bakery", true));
        out.add(supply("supply_sign_villager", SupplyScreen.Filter.ALL, "f2", true));
        out.add(supply("supply_contracts", SupplyScreen.Filter.CONTRACTS, "c3", false));
        out.add(new Shot("staff", () -> new StaffScreen(staff(true))));
        out.add(new Shot("staff_town_hall", () -> new StaffScreen(staff(false))));
        out.add(new Shot("book_accountant", () -> new CashBookScreen(book(true))));
        out.add(new Shot("book_plain", () -> new CashBookScreen(book(false))));
        out.add(new Shot("town_hall_land", () -> {
            TownHallScreen.lastSection = TownHallScreen.Section.LAND;
            return new TownHallScreen(townHall());
        }));
        out.add(new Shot("town_hall_stalls", () -> {
            TownHallScreen.lastSection = TownHallScreen.Section.STALLS;
            return new TownHallScreen(townHall());
        }));
        out.add(new Shot("town_hall_mine", () -> {
            TownHallScreen.lastSection = TownHallScreen.Section.MINE;
            return new TownHallScreen(townHall());
        }));
        return out;
    }

    private static BankPayload bank(BankPayload.Stage stage, Component message) {
        List<BankPayload.Entry> entries = List.of(
                entry("busybusiness.concept.short.bank.entry.deposit", 2000),
                entry("busybusiness.concept.short.supply.entry.bill", -640),
                entry("busybusiness.concept.short.bank.entry.installment", -310),
                entry("busybusiness.concept.short.bank.entry.deposit", 1450),
                entry("busybusiness.concept.short.company.entry.grant_return", 900),
                entry("busybusiness.concept.short.company.entry.licence", -200),
                entry("busybusiness.concept.short.land.entry.purchase", -17160));
        List<BankPayload.Mortgage> mortgages = List.of(
                new BankPayload.Mortgage("p1", t("busybusiness.bank.mortgage_plot", "112, 188", 13, 11), 9000, 16, 0.12),
                new BankPayload.Mortgage("p2", t("busybusiness.bank.mortgage_plot", "-40, 230", 6, 5), 3500, 16, 0.12));
        return new BankPayload(-1, t("busybusiness.bank.title", "100, 64, 200"), stage,
                List.of(t("busybusiness.bank.register_first")), 12850, 4000, 6,
                List.of(t("busybusiness.bank.pledged_line", "35,00", 10)), 4, t("busybusiness.rating.good"),
                List.of(), entries, 34, 5000, 8, 0.2, 4400, mortgages, 50, message);
    }

    private static BankPayload.Entry entry(String key, long amount) {
        return new BankPayload.Entry(t(key), t(key), amount, 12);
    }

    private static AgencyPayload agency(boolean company) {
        List<AgencyPayload.Step> steps = List.of(new AgencyPayload.Step("registered", true, false),
                new AgencyPayload.Step("bank_account", true, false), new AgencyPayload.Step("premises", true, false),
                new AgencyPayload.Step("shop_placed", false, false), new AgencyPayload.Step("prices", false, false),
                new AgencyPayload.Step("goods", false, false), new AgencyPayload.Step("staff", false, true));
        List<AgencyPayload.Sector> sectors = new ArrayList<>(List.of(
                new AgencyPayload.Sector("food", company ? AgencyPayload.Licence.ACTIVE : AgencyPayload.Licence.NONE),
                new AgencyPayload.Sector("tools", AgencyPayload.Licence.NONE),
                new AgencyPayload.Sector("materials", company ? AgencyPayload.Licence.SUSPENDED : AgencyPayload.Licence.NONE),
                new AgencyPayload.Sector("remedies", AgencyPayload.Licence.NONE)));
        if (company) sectors.add(new AgencyPayload.Sector("fishery", AgencyPayload.Licence.NONE));
        return new AgencyPayload(-1, t("busybusiness.agency.title", "100, 64, 200"), !company, company,
                company ? "Panadería Sol" : "", List.of(t("busybusiness.agency.name_rule", 3, 32)),
                company ? t("busybusiness.agency.grant_short.running", "20,00", 12, 24)
                        : t("busybusiness.agency.grant_offer", "20,00"),
                company ? steps : List.of(), sectors, 1500, 3, 32, Component.empty());
    }

    private static SupplyPayload supply() {
        var farmer = new SupplyPayload.Who("", "minecraft:farmer", t("entity.minecraft.villager.farmer"));
        var smith = new SupplyPayload.Who("", "minecraft:toolsmith", t("entity.minecraft.villager.toolsmith"));
        var bakery = new SupplyPayload.Who("bakery", "", t("busybusiness.producer.bakery.name.0"));
        var farm = new SupplyPayload.Who("farm", "", t("busybusiness.producer.farm.name.2"));
        var quarry = new SupplyPayload.Who("quarry", "", t("busybusiness.producer.quarry.name.0"));
        return new SupplyPayload(-1, false, List.of(t("busybusiness.supply.intro", 5),
                        t("busybusiness.supply.intro_companies", 15)),
                List.of(contact("bakery", bakery, 0.15, -1, offer("minecraft:bread", "food", 14, 20, 36, 8)),
                        contact("farm", farm, 0.15, 17, offer("minecraft:wheat", "materials", 48, 48, 6, 16),
                                offer("minecraft:carrot", "food", 18, 18, 15, 8),
                                offer("minecraft:potato", "food", 12, 18, 15, 8)),
                        contact("quarry", quarry, 0.15, -1, offer("minecraft:cobblestone", "materials", 96, 96, 3, 64),
                                offer("minecraft:iron_ingot", "materials", 0.2, 3, 60, 1)),
                        contact("f1", farmer, 0.05, -1, offer("minecraft:bread", "food", 4, 7, 36, 0),
                                offer("minecraft:wheat_seeds", "materials", 5, 5, 6, 0)),
                        contact("f2", farmer, 0.05, -1, offer("minecraft:bread", "food", 7, 7, 36, 0)),
                        contact("s1", smith, 0.05, -1, offer("minecraft:iron_hoe", "tools", 0.5, 0.5, 180, 0))),
                List.of(new SupplyPayload.ShopOption(0, Component.literal("-1102, 64, 2198"))),
                List.of(new SupplyPayload.ContractOption("c1", "minecraft:shears", "3.5", smith, 2, 9, "ended", 4, 0, false),
                        new SupplyPayload.ContractOption("c2", "minecraft:wheat_seeds", "17.5", farmer, 10, 31,
                                "suspended", 12, 72, true),
                        new SupplyPayload.ContractOption("c3", "minecraft:bread", "32", bakery, 10, 24, "active", 18, 648,
                                true)),
                t("busybusiness.supply.notice_given", 31));
    }

    private static SupplyPayload.Contact contact(String id, SupplyPayload.Who who, double commission, int breakdown,
                                                 SupplyPayload.Offer... offers) {
        return new SupplyPayload.Contact(id, who, who.isCompany() ? Component.empty() : Component.literal("118, 204"),
                commission, breakdown, List.of(offers));
    }

    private static SupplyPayload.Offer offer(String good, String sector, double free, double offered, long price, int lot) {
        return new SupplyPayload.Offer(good, sector, free, offered, price, Math.max(1, lot), 2 * lot, lot == 0 ? List.of()
                : List.of(new SupplyPayload.Tier(4 * lot, 0.05), new SupplyPayload.Tier(10 * lot, 0.10),
                new SupplyPayload.Tier(16 * lot, 0.15)));
    }

    private static io.github.marcbalastegui.busybusiness.network.BarterPayload barter(int trust, int units, String good) {
        var wants = new ArrayList<io.github.marcbalastegui.busybusiness.network.BarterPayload.Wanted>();
        int[] tired = {0, 50, 0, 100}, carried = {12, 30, 0, 64};
        var all = io.github.marcbalastegui.busybusiness.core.tribe.Wish.defaults();
        for (int i = 0; i < all.size(); i++) wants.add(new io.github.marcbalastegui.busybusiness.network.BarterPayload.Wanted(all.get(i).good(), tired[i], carried[i]));
        var has = new ArrayList<io.github.marcbalastegui.busybusiness.network.BarterPayload.Has>();
        var deals = new ArrayList<io.github.marcbalastegui.busybusiness.core.tribe.Deal>();
        for (var w : io.github.marcbalastegui.busybusiness.core.tribe.Ware.defaults()) {
            has.add(new io.github.marcbalastegui.busybusiness.network.BarterPayload.Has(w.good(), has.size() == 2 ? 0 : w.aWeek()));
            if (units == 5) deals.add(new io.github.marcbalastegui.busybusiness.core.tribe.Deal(good, 5 - deals.size() % 2, w.good(), (int) Math.min(w.aWeek(), 550 / w.worth())));
        }
        return new io.github.marcbalastegui.busybusiness.network.BarterPayload(0, trust, wants, has, good, units, deals,
                units == 5 ? Component.translatable("busybusiness.barter.done") : Component.empty());
    }

    private static Shot supply(String name, SupplyScreen.Filter filter, String chosen, boolean signing) {
        return new Shot(name, () -> {
            SupplyScreen.filter = filter;
            SupplyScreen.chosen = chosen;
            SupplyScreen s = new SupplyScreen(supply());
            s.signing = signing;
            return s;
        });
    }

    private static StaffPayload staff(boolean withStaff) {
        Component none = t("entity.minecraft.villager.none");
        Component nitwit = t("entity.minecraft.villager.nitwit");
        List<StaffPayload.Hired> hired = withStaff ? List.of(
                new StaffPayload.Hired("00000000-0000-0000-0000-00000000000a", "shop_assistant", -1,
                        t("busybusiness.staff.at_counter", "102, 64, 198"), 60, 0, 240),
                new StaffPayload.Hired("00000000-0000-0000-0000-00000000000b", "collector", -1,
                        t("busybusiness.staff.every_days", 3), 20, 3, 40)) : List.of();
        List<StaffPayload.Candidate> candidates = List.of(
                new StaffPayload.Candidate("00000000-0000-0000-0000-000000000011", -1, none, 6),
                new StaffPayload.Candidate("00000000-0000-0000-0000-000000000012", -1, nitwit, 23),
                new StaffPayload.Candidate("00000000-0000-0000-0000-000000000013", -1, none, -1));
        List<StaffPayload.Counter> counters = List.of(
                new StaffPayload.Counter(0, t("busybusiness.supply.shop", "102, 64, 198"), withStaff),
                new StaffPayload.Counter(1, t("busybusiness.supply.shop", "120, 64, 210"), false));
        List<StaffPayload.Job> jobs = List.of(new StaffPayload.Job("shop_assistant", 60, true),
                new StaffPayload.Job("collector", 20, !withStaff), new StaffPayload.Job("accountant", 30, true));
        List<Component> hints = withStaff ? List.of(t("busybusiness.staff.intro"))
                : List.of(t("busybusiness.staff.intro"), t("busybusiness.staff.town_hall", 2),
                t("busybusiness.staff.no_bank_desk"));
        return new StaffPayload(-1, t("busybusiness.staff.title", "Panadería Sol"), !withStaff, hints, hired,
                candidates, counters, jobs, withStaff ? 100 : 150, withStaff ? -1 : 14, 7,
                withStaff ? t("busybusiness.staff.fired", t("busybusiness.staff.role.accountant"), "2.10")
                        : Component.empty());
    }

    private static CashBookPayload book(boolean accountant) {
        Component bread = t("item.minecraft.bread");
        Component wage = t("busybusiness.concept.staff.entry.wage", t("busybusiness.staff.role.shop_assistant"));
        List<CashBookPayload.Page> pages = new ArrayList<>();
        for (int day = 12; day <= 14; day++) {
            List<Component> lines = new ArrayList<>();
            lines.add(t("busybusiness.book.income", "6.50"));
            lines.add(t("busybusiness.book.expense", t("busybusiness.concept.land.entry.rent"), "5.00"));
            if (day == 14) lines.add(t("busybusiness.book.expense", wage, "4.20"));
            lines.add(t("busybusiness.book.result", day == 14 ? "-2.70" : "1.50"));
            if (accountant) {
                lines.add(t("busybusiness.book.cash", "3.50", "41.20"));
                lines.add(Component.empty());
                lines.add(t("busybusiness.book.shop", "102, 64, 198"));
                lines.add(t("busybusiness.book.sale", 13, bread, "6.50", "0.50", "0.45"));
                lines.add(t("busybusiness.book.received_missed", 11, bread, "3"));
                lines.add(t("busybusiness.book.spoiled", 2, bread, "0.54"));
                lines.add(t("busybusiness.page.missed.out_of_stock", 2, bread));
                lines.add(t("busybusiness.page.comment", t("busybusiness.comment.fair_deal", bread), 5));
                lines.add(t("busybusiness.page.comment", t("busybusiness.comment.dear_deal", bread), 2));
                lines.add(t("busybusiness.page.leftover", 9, bread));
                lines.add(t("busybusiness.page.reputation", 34));
                lines.add(Component.empty());
                lines.add(t("busybusiness.book.notice.bank.bill_late", "4.20", ""));
                lines.add(t("busybusiness.book.notice.staff.robbed", "12.00", ""));
            }
            pages.add(new CashBookPayload.Page(t("busybusiness.book.day", day), false, lines));
        }
        List<Component> week = new ArrayList<>(List.of(t("busybusiness.book.income", "44.00"),
                t("busybusiness.book.expenses", "33.40"), t("busybusiness.book.week_result", "10.60"),
                t("busybusiness.book.previous", "7.95")));
        if (accountant) {
            week.add(Component.empty());
            week.add(t("busybusiness.book.week_sold", 88, bread));
            week.add(t("busybusiness.book.best", bread));
            week.add(t("busybusiness.book.week_spoiled", 6));
            week.add(t("busybusiness.book.week_unmet", 11));
            week.add(t("busybusiness.book.week_reputation", 28, 34));
        }
        pages.add(new CashBookPayload.Page(t("busybusiness.book.week", 2, 8, 14), true, week));
        return new CashBookPayload(t("busybusiness.book.title", "Panadería Sol"), accountant, pages);
    }

    private static io.github.marcbalastegui.busybusiness.network.OverviewPayload overview(boolean full) {
        List<io.github.marcbalastegui.busybusiness.network.OverviewPayload.Price> prices = new ArrayList<>();
        int i = 0;
        for (var good : io.github.marcbalastegui.busybusiness.BusyBusiness.CATALOG.goods()) {
            prices.add(new io.github.marcbalastegui.busybusiness.network.OverviewPayload.Price(good.id(),
                    good.baseValue(), full ? i++ % 3 - 1 : 0));
        }
        List<io.github.marcbalastegui.busybusiness.network.OverviewPayload.Amount> spare = new ArrayList<>(), lacks = new ArrayList<>();
        List<io.github.marcbalastegui.busybusiness.network.OverviewPayload.Land> land = new ArrayList<>();
        List<io.github.marcbalastegui.busybusiness.network.OverviewPayload.Home> homes = new ArrayList<>();
        Component farmer = t("entity.minecraft.villager.farmer");
        if (full) {
            for (String g : List.of("wheat", "potato", "cobblestone", "carrot", "flint")) {
                spare.add(new io.github.marcbalastegui.busybusiness.network.OverviewPayload.Amount("minecraft:" + g, 24, farmer));
            }
            for (String g : List.of("bread", "iron_ingot", "leather")) {
                lacks.add(new io.github.marcbalastegui.busybusiness.network.OverviewPayload.Amount("minecraft:" + g, 7, farmer));
            }
            townHall().land().forEach(l -> land.add(new io.github.marcbalastegui.busybusiness.network.OverviewPayload.Land(
                    l.x1(), l.z1(), l.x2(), l.z2(), l.mine(), l.holder())));
            townHall().points().forEach(b -> homes.add(new io.github.marcbalastegui.busybusiness.network.OverviewPayload.Home(
                    new java.util.UUID(0, homes.size()), b.x(), b.z(), farmer, homes.size() == 2)));
        }
        return new io.github.marcbalastegui.busybusiness.network.OverviewPayload(100, 200, 24, 48, 41200, 980, 16, prices,
                spare, lacks, land, homes, full ? farmer : Component.empty(), full,
                Component.translatable("busybusiness.standing.line", t("busybusiness.standing.level.neighbour"),
                        t("busybusiness.standing.fame.liked")));
    }

    private static io.github.marcbalastegui.busybusiness.network.DiaryPayload diary(int n) {
        Component shop = t("busybusiness.magnifier.diary.your_shop"), bread = t("item.minecraft.bread");
        List<io.github.marcbalastegui.busybusiness.network.DiaryPayload.Line> lines = new ArrayList<>();
        Object[][] rows = {
                {430, "minecraft:bread", t("busybusiness.magnifier.diary.too_dear", shop, bread), 0},
                {515, "minecraft:bread", t("busybusiness.magnifier.diary.bought", shop, 2, bread), -90},
                {680, "minecraft:iron_hoe", t("busybusiness.magnifier.diary.sold_out", shop, t("item.minecraft.iron_hoe")), 0},
                {-1, "busybusiness:supply_contract", t("busybusiness.magnifier.diary.delivery"), 560},
                {-1, "minecraft:gold_ingot", t("busybusiness.magnifier.diary.wage"), 140},
                {-1, "minecraft:emerald", t("busybusiness.magnifier.diary.trade"), 240},
                {-1, "minecraft:iron_ingot", t("busybusiness.magnifier.diary.bought", "Compañía General de Panaderías", 3, t("item.minecraft.iron_ingot")), -1200},
                {-1, "minecraft:cake", t("busybusiness.magnifier.diary.extras"), -35}};
        for (int i = 0; i < n; i++) {
            Object[] r = rows[i % rows.length];
            lines.add(new io.github.marcbalastegui.busybusiness.network.DiaryPayload.Line((Integer) r[0], (String) r[1],
                    (Component) r[2], (Integer) r[3]));
        }
        return new io.github.marcbalastegui.busybusiness.network.DiaryPayload(t("entity.minecraft.villager.farmer"), 14, 425,
                620, 310, n > 0, lines, n / 8 + 1, n / 4);
    }

    private static TownHallPayload townHall() {
        Component other = Component.literal("Herrería Roca");
        List<TownHallPayload.Land> land = List.of(
                new TownHallPayload.Land("s1", 95, 190, 97, 192, false, true, other, "centre", 300, 0, 0, false, -1),
                new TownHallPayload.Land("p1", 130, 170, 140, 178, false, false, other, "quarter", 400, 0, 0, false, -1),
                new TownHallPayload.Land("p2", 70, 220, 78, 230, true, false, Component.literal("Panadería Sol"),
                        "quarter", 429, 15000, 0, true, -1),
                new TownHallPayload.Land("p3", 115, 225, 121, 231, true, false, Component.literal("Panadería Sol"),
                        "quarter", 210, 8000, 1, false, -1),
                new TownHallPayload.Land("s2", 104, 203, 106, 205, true, true, Component.literal("Panadería Sol"),
                        "centre", 300, 0, 0, false, 30));
        List<TownHallPayload.Point> points = new ArrayList<>();
        int[][] beds = {{88, 180}, {90, 181}, {112, 186}, {84, 215}, {126, 210}, {95, 240}, {140, 195}, {60, 200}};
        for (int[] b : beds) points.add(new TownHallPayload.Point(b[0], b[1]));
        List<TownHallPayload.Deed> deeds = List.of(
                new TownHallPayload.Deed(118, 196, 130, 206, "quarter", 17160, 429, 343, 16, Component.empty()),
                new TownHallPayload.Deed(80, 175, 92, 186, "quarter", 9000, 225, 180, -1,
                        t("busybusiness.town_hall.why.houses")));
        List<TownHallPayload.Counter> counters = List.of(new TownHallPayload.Counter(0, 98, 205, "centre", 150, -1));
        return new TownHallPayload(-1, t("busybusiness.town_hall.title", "100, 64, 200"), 4820, 100, 200, 24, 48,
                List.of(200L, 120L, 60L), 300, 1, 3, true, true, List.of(t("busybusiness.town_hall.owes")), land,
                points, deeds, counters, t("busybusiness.town_hall.why.taken"));
    }
}
