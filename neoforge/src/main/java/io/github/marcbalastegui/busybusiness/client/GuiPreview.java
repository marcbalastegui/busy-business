package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.AgencyPayload;
import io.github.marcbalastegui.busybusiness.network.BankPayload;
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
 * closes the game. Claude cannot play: this is how the screens are looked at without a world.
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

    private static List<Shot> shots() {
        List<Shot> out = new ArrayList<>();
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
        out.add(new Shot("supply", () -> new SupplyScreen(supply())));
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
        List<AgencyPayload.Sector> sectors = List.of(
                new AgencyPayload.Sector("food", company ? AgencyPayload.Licence.ACTIVE : AgencyPayload.Licence.NONE),
                new AgencyPayload.Sector("tools", AgencyPayload.Licence.NONE),
                new AgencyPayload.Sector("materials", company ? AgencyPayload.Licence.SUSPENDED : AgencyPayload.Licence.NONE));
        return new AgencyPayload(-1, t("busybusiness.agency.title", "100, 64, 200"), !company, company,
                company ? "Panadería Sol" : "", List.of(t("busybusiness.agency.name_rule", 3, 32)),
                company ? t("busybusiness.agency.grant_short.running", "20,00", 12, 24)
                        : t("busybusiness.agency.grant_offer", "20,00"),
                company ? steps : List.of(), sectors, 1500, 3, 32, Component.empty());
    }

    private static SupplyPayload supply() {
        Component farmer = t("entity.minecraft.villager.farmer");
        Component smith = t("entity.minecraft.villager.toolsmith");
        return new SupplyPayload(-1, t("busybusiness.supply.title", "Panadería Sol"), false,
                List.of(t("busybusiness.supply.intro", 5)),
                List.of(new SupplyPayload.Offer("00000000-0000-0000-0000-000000000001", "minecraft:bread", farmer,
                                farmer, 4, 30),
                        new SupplyPayload.Offer("00000000-0000-0000-0000-000000000002", "minecraft:iron_hoe", smith,
                                smith, 0.5, 180)),
                List.of(new SupplyPayload.ShopOption(0, t("busybusiness.supply.shop", "102, 64, 198"))),
                List.of(new SupplyPayload.ContractOption("a", "minecraft:bread", "3", farmer, 24, "active", true, farmer),
                        new SupplyPayload.ContractOption("b", "minecraft:wheat_seeds", "2,5", farmer, 31, "suspended", true, farmer),
                        new SupplyPayload.ContractOption("c", "minecraft:shears", "0,5", smith, 9, "ended", false, smith)),
                t("busybusiness.supply.notice_given", 31));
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
