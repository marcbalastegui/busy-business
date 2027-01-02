package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs a handful of scenarios and prints a readable report.
 * Run it with: gradlew :core:simulate
 */
public final class Simulator {
    private Simulator() {}

    /** Price factors tried by the price sweep. */
    public static final double[] SWEEP_FACTORS = {0.8, 1.0, 1.1, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0};
    /** Seeds and days used by the price sweep (several seeds so one lucky run does not decide). */
    public static final long[] SWEEP_SEEDS = {42, 7, 1234, 99, 2026};
    public static final int SWEEP_DAYS = 60;

    /** One row of the price sweep: average over the seeds. */
    public record SweepRow(double priceFactor, double sold, double profit, double reputation, double hungry) {}

    public static List<Scenario> standardScenarios() {
        return List.of(
                new Scenario("1. Precio de lonja, 14 panes al día"),
                new Scenario("2. Caro (x2.5)").priceFactor(2.5),
                new Scenario("3. Inundar el mercado (200 al día, x0.8)").dailyDelivery(200).priceFactor(0.8),
                new Scenario("4. Sin tienda").noShop(),
                new Scenario("5. Vacaciones del día 10 al 16").closedOnDay(d -> d >= 10 && d <= 16));
    }

    /** Same bakery at different prices, SWEEP_DAYS days, averaged over SWEEP_SEEDS. */
    public static List<SweepRow> priceSweep(Catalog catalog, Tuning tuning) {
        List<SweepRow> rows = new ArrayList<>();
        for (double factor : SWEEP_FACTORS) {
            double sold = 0, profit = 0, reputation = 0, hungry = 0;
            for (long seed : SWEEP_SEEDS) {
                Scenario.Result r = new Scenario("x" + factor).priceFactor(factor).seed(seed).days(SWEEP_DAYS)
                        .run(catalog, tuning);
                sold += r.totalSold();
                profit += r.profit();
                reputation += r.last().reputation();
                hungry += r.days().stream().mapToInt(Scenario.DayResult::hungry).average().orElse(0);
            }
            int n = SWEEP_SEEDS.length;
            rows.add(new SweepRow(factor, sold / n, profit / n, reputation / n, hungry / n));
        }
        return rows;
    }

    public static void main(String[] args) {
        Catalog catalog = DefaultCatalog.create();
        Tuning tuning = Tuning.defaults();
        if (args.length > 0 && args[0].equals("region")) { // just this table, to balance it
            printRegion(catalog, tuning);
            return;
        }
        if (args.length > 0 && args[0].equals("fish")) {
            printFish(catalog, tuning);
            return;
        }
        if (args.length > 0 && args[0].equals("rich")) {
            RichScenario.print();
            return;
        }
        if (args.length > 0 && args[0].equals("auction")) {
            AuctionScenario.print();
            return;
        }
        if (args.length > 0 && args[0].equals("cards")) {
            CardsScenario.print();
            return;
        }
        if (args.length > 0 && args[0].equals("tribe")) {
            TribeScenario.print();
            return;
        }
        if (args.length > 0 && args[0].equals("companions")) {
            CompanionScenario.print();
            return;
        }
        if (args.length > 0 && args[0].equals("school")) {
            EducationScenario.print(args.length > 1 ? args[1] : null);
            return;
        }
        if (args.length > 0 && args[0].equals("pole")) {
            PoleScenario.print();
            return;
        }
        if (args.length > 0 && args[0].equals("hospital")) {
            printHospital(catalog, tuning);
            return;
        }
        System.out.println("BUSY BUSINESS: simulador de economía (cifras provisionales)");
        System.out.println("Aldea de 16 aldeanos (5 granjeros comen su propio pan), una panadería, 30 días.\n");
        for (Scenario scenario : standardScenarios()) {
            print(scenario.run(catalog, tuning));
        }
        printSweep(priceSweep(catalog, tuning));
        printPurseStability(catalog, tuning);
        for (BankScenario scenario : bankScenarios()) {
            printBank(scenario.run(catalog, tuning, BankTuning.defaults()));
        }
        printCashBookWeek(catalog, tuning);
        printStaff(catalog, tuning);
        printLand(catalog, tuning);
        printAgency(catalog, tuning);
        printTrades(catalog, tuning);
        printProducers(catalog, tuning);
        printLife(catalog, tuning);
        printNeighbour(catalog, tuning);
        printTownHall(catalog, tuning);
    }

    /** The hospital (Marc, 27 Dec): the same towns with and without it. In a famine it must buy time and no more. */
    static void printHospital(Catalog catalog, Tuning tuning) {
        System.out.println("\n== EL HOSPITAL: 365 días, media de 40 semillas, abre el día 60 ==");
        System.out.printf("%-44s %7s %7s %7s %7s %7s %7s %8s %7s %7s %7s %8s %8s%n", "escenario", "hambre", "adultos", "menor", "mueren",
                "se van", "quiebra", "tesoro", "heridos", "comidas", "camas", "botica", "contrato");
        List<java.util.function.Supplier<LifeScenario>> bases = List.of(
                () -> new LifeScenario("Tranquila, 20", LifeScenario.villageOf(20)),
                () -> new LifeScenario("Un herido cada 5 días, 20", LifeScenario.villageOf(20)).hurt(5),
                () -> new LifeScenario("Sequía 40 días, 20", LifeScenario.villageOf(20)).drought(100, 40).playerNear(),
                () -> new LifeScenario("Sequía 20 y aislada, 20", LifeScenario.villageOf(20)).drought(100, 20).roadsCut().playerNear(),
                () -> new LifeScenario("Sequía 40 y aislada, 20", LifeScenario.villageOf(20)).drought(100, 40).roadsCut().playerNear(),
                () -> new LifeScenario("Sequía 40 y aislada, 32", LifeScenario.villageOf(32)).drought(100, 40).roadsCut().playerNear());
        for (var base : bases) {
            for (int how = 0; how < 3; how++) {
                int mode = how;
                List<LifeScenario> each = java.util.stream.LongStream.rangeClosed(1, 40).mapToObj(seed -> {
                    LifeScenario s = base.get().seed(seed);
                    if (mode > 0) s.withHospital();
                    if (mode > 1) s.withRemedies();
                    return s;
                }).toList();
                // Each run has a random of its own: at the same time or one by one, the result is the same.
                List<LifeScenario.Result> runs = each.parallelStream().map(s -> s.run(catalog, tuning, LifeTuning.defaults())).toList();
                List<LifeScenario.Care> cares = each.stream().map(LifeScenario::care).toList();
                double n = cares.size();
                System.out.printf("%-44s %7.2f %7.1f %7.1f %7.1f %7.1f %7.1f %8.1f %7.0f %7.0f %7.0f %8.1f %8.1f%n",
                        new String[]{"  sin: ", "  con: ", "  con y jugador: "}[how] + runs.get(0).name(), avg(runs, r -> r.hungry()),
                        avg(runs, r -> r.adults()), avg(runs, r -> r.lowest()), avg(runs, r -> r.count(LifeEvent.Kind.DIED)),
                        avg(runs, r -> r.count(LifeEvent.Kind.LEFT)), avg(runs, r -> r.count(LifeEvent.Kind.STORE_BROKE)),
                        avg(runs, r -> r.treasury() / (double) Money.SCALE),
                        cares.stream().mapToInt(LifeScenario.Care::woundedDays).sum() / n, cares.stream().mapToInt(LifeScenario.Care::meals).sum() / n,
                        cares.stream().mapToInt(LifeScenario.Care::bedDays).sum() / n,
                        cares.stream().mapToLong(LifeScenario.Care::remedies).sum() / n / Money.SCALE,
                        cares.stream().mapToLong(LifeScenario.Care::supplied).sum() / n / Money.SCALE);
            }
        }
        System.out.println("(heridos: días de alguien herido; camas: días de cama; botica: lo que vende la tienda en el año, con el contrato dentro)");
    }

    /** Villager thieves (DESIGN.md 6, paso 5): the same villages with and without them. */
    static void printThieves(Catalog catalog, Tuning tuning) {
        System.out.println("\n== LOS LADRONES: 365 días sin jugador, media de 20 semillas, sin y con ladrones ==");
        System.out.printf("%-32s %7s %7s %7s %7s %7s %8s %8s%n", "escenario", "hambre", "servido", "bolsa", "quiebra",
                "robos", "robado", "pillados");
        List<java.util.function.Supplier<LifeScenario>> bases = List.of(
                () -> new LifeScenario("Pequeña, 7 adultos", LifeScenario.villageOf(7)),
                () -> new LifeScenario("Normal, 12 adultos", LifeScenario.villageOf(12)),
                () -> new LifeScenario("Grande, 28 adultos", LifeScenario.villageOf(28)),
                () -> new LifeScenario("Sequía y aislada, con jugador", LifeScenario.villageOf(12)).drought(100, 40)
                        .roadsCut().playerNear());
        for (var base : bases) {
            for (boolean thieves : new boolean[]{false, true}) {
                List<LifeScenario.Result> runs = new ArrayList<>();
                for (long seed = 1; seed <= 20; seed++) {
                    LifeScenario s = base.get().seed(seed);
                    if (!thieves) s.withoutThieves();
                    runs.add(s.run(catalog, tuning, LifeTuning.defaults()));
                }
                System.out.printf("%-32s %7.2f %6.0f%% %7.2f %7.1f %7.1f %8.1f %7.0f%%%n",
                        (thieves ? "  con: " : "  sin: ") + runs.get(0).name(), avg(runs, r -> r.hungry()),
                        avg(runs, r -> r.served() * 100), avg(runs, r -> r.purse() / Money.SCALE),
                        avg(runs, r -> r.count(LifeEvent.Kind.STORE_BROKE)), avg(runs, r -> r.thefts()),
                        avg(runs, r -> r.stolen() / (double) Money.SCALE),
                        100.0 * runs.stream().mapToInt(r -> r.caught()).sum()
                                / Math.max(1, runs.stream().mapToInt(r -> r.thefts()).sum()));
            }
        }
        System.out.println("(robos al año; robado: esmeraldas de valor; pillados: los que vio alguien en el momento)");
    }

    /** Elections and laws (DESIGN.md 6, paso 6): without votes, with them, and each law alone for two years. */
    static void printElections(Catalog catalog, Tuning tuning) {
        var Law = io.github.marcbalastegui.busybusiness.core.life.Government.Law.class;
        System.out.println("\n== LAS ELECCIONES: 2 años sin jugador, media de 20 semillas ==");
        System.out.printf("%-34s %7s %7s %7s %7s %7s %8s %6s %7s%n", "escenario", "hambre", "servido", "bolsa",
                "quiebra", "se van", "tesoro", "votac.", "alcald.");
        List<java.util.function.Supplier<LifeScenario>> bases = List.of(
                () -> new LifeScenario("Pequeña, 7 adultos", LifeScenario.villageOf(7)).days(224),
                () -> new LifeScenario("Normal, 12 adultos", LifeScenario.villageOf(12)).days(224),
                () -> new LifeScenario("Grande, 28 adultos", LifeScenario.villageOf(28)).days(224),
                () -> new LifeScenario("Sequía y aislada, con jugador", LifeScenario.villageOf(12)).days(224)
                        .drought(100, 40).roadsCut().playerNear());
        java.util.Map<io.github.marcbalastegui.busybusiness.core.life.Government.Law, Integer> lawDays =
                new java.util.EnumMap<>(Law);
        for (var base : bases) {
            for (boolean votes : new boolean[]{false, true}) {
                List<LifeScenario.Result> runs = new ArrayList<>();
                for (long seed = 1; seed <= 20; seed++) {
                    LifeScenario sc = base.get().seed(seed);
                    if (!votes) sc.withoutElections();
                    LifeScenario.Result r = sc.run(catalog, tuning, LifeTuning.defaults());
                    runs.add(r);
                    if (votes) r.lawDays().forEach((l, n) -> lawDays.merge(l, n, Integer::sum));
                }
                electionRow((votes ? "  con: " : "  sin: ") + runs.get(0).name(), runs);
            }
        }
        System.out.println("Cada ley sola, todo el tiempo (Normal, 12 adultos):");
        for (var law : io.github.marcbalastegui.busybusiness.core.life.Government.Law.values()) {
            List<LifeScenario.Result> runs = new ArrayList<>();
            for (long seed = 1; seed <= 20; seed++) {
                runs.add(new LifeScenario("Normal, 12 adultos", LifeScenario.villageOf(12)).days(224).seed(seed)
                        .withoutElections(law).run(catalog, tuning, LifeTuning.defaults()));
            }
            electionRow("  " + law.name(), runs);
        }
        System.out.println("En la sequía, aislada y con jugador:");
        for (var law : List.of(io.github.marcbalastegui.busybusiness.core.life.Government.Law.POOR_RELIEF,
                io.github.marcbalastegui.busybusiness.core.life.Government.Law.FOOD_CAP,
                io.github.marcbalastegui.busybusiness.core.life.Government.Law.TAX_HIGH)) {
            List<LifeScenario.Result> runs = new ArrayList<>();
            for (long seed = 1; seed <= 20; seed++) {
                runs.add(new LifeScenario("Sequía", LifeScenario.villageOf(12)).days(224).drought(100, 40).roadsCut()
                        .playerNear().seed(seed).withoutElections(law).run(catalog, tuning, LifeTuning.defaults()));
            }
            electionRow("  " + law.name(), runs);
        }
        long total = lawDays.values().stream().mapToLong(Integer::longValue).sum();
        System.out.print("Leyes más votadas (parte de los días con ley): ");
        lawDays.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .forEach(e -> System.out.printf("%s %.0f%%  ", e.getKey(), 100.0 * e.getValue() / Math.max(1, total)));
        System.out.println("\n(tesoro: esmeraldas al final; votac.: votaciones en 2 años; alcald.: alcaldes distintos)");
    }

    /** Between villages (DESIGN.md 6, paso 7): five villages on their own, and the same five as neighbours. */
    static void printRegion(Catalog catalog, Tuning tuning) {
        System.out.println("\n== ENTRE ALDEAS: 5 aldeas (12, 8, 20, 14 y 26 adultos) en fila a 700 bloques, 2 años sin jugador, media de 20 semillas ==");
        System.out.printf("%-34s %7s %7s %7s %7s %7s %7s %7s %7s %8s %7s%n", "escenario", "hambre", "h.sequía", "adultos",
                "a.sequía", "menor", "se van", "mudados", "éxodos", "comercio", "quiebra");
        List<java.util.function.Supplier<RegionScenario>> bases = List.of(
                () -> new RegionScenario(),
                () -> new RegionScenario().drought(100, 40),
                () -> new RegionScenario().drought(100, 40).roadsCut(),
                () -> new RegionScenario().drought(100, 80).roadsCut());
        String[] names = {"Sin sequía", "Sequía 40 días en la 1", "Sequía 40 días y aislada", "Sequía 80 días y aislada"};
        for (int i = 0; i < bases.size(); i++) {
            for (boolean together : new boolean[]{false, true}) {
                List<RegionScenario.Result> runs = new ArrayList<>();
                for (long seed = 1; seed <= 20; seed++) {
                    RegionScenario sc = bases.get(i).get().seed(seed);
                    if (!together) sc.alone();
                    runs.add(sc.run(catalog, tuning, LifeTuning.defaults()));
                }
                System.out.printf("%-34s %7.2f %7.2f %7.1f %7.1f %7.1f %7.1f %7.1f %7.2f %8.1f %7.1f%n",
                        (together ? "  vecinas: " : "  solas:   ") + names[i], avgR(runs, r -> r.hungry()),
                        avgR(runs, r -> r.hungryHit()), avgR(runs, r -> r.adults()), avgR(runs, r -> r.hitAdults()),
                        avgR(runs, r -> r.smallest()), avgR(runs, r -> r.left()), avgR(runs, r -> r.moved()),
                        avgR(runs, r -> r.exodus()), avgR(runs, r -> r.traded() / (double) Money.SCALE),
                        avgR(runs, r -> r.broke()));
            }
        }
        System.out.println("(adultos: al final, las 5 juntas; a.sequía: los de la 1; menor: la aldea más pequeña al final; comercio: esmeraldas pagadas por comida de las vecinas)");
    }

    /** The fish of the coast (Marc, 31 Dec): what it does to the bread, the farmers and the hunger. */
    static void printFish(Catalog catalog, Tuning tuning) {
        System.out.println("\n== EL PESCADO: las mismas 5 aldeas, 2 años sin jugador, media de 20 semillas ==");
        System.out.printf("%-34s %7s %7s %7s %7s %7s %8s %9s %7s %8s %8s %7s%n", "escenario", "hambre", "adultos", "menor", "se van",
                "quiebra", "comercio", "pescado", "marinos", "labrador", "otros", "podrido");
        var small = io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.SMALL;
        var large = io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.LARGE;
        var coasts = new io.github.marcbalastegui.busybusiness.core.region.Fishery.Size[][]{{}, {small}, {large}, {small, large}};
        String[] names = {"Sin costa", "Una pequeña", "Una grande", "Una pequeña y una grande"};
        for (boolean drought : new boolean[]{false, true}) {
            for (int i = 0; i < coasts.length; i++) {
                var coast = coasts[i];
                List<RegionScenario.Result> runs = java.util.stream.LongStream.rangeClosed(1, 20).parallel().mapToObj(seed -> {
                    RegionScenario sc = new RegionScenario().seed(seed).fisheries(coast);
                    if (drought) sc.drought(100, 40);
                    return sc.run(catalog, tuning, LifeTuning.defaults());
                }).toList();
                System.out.printf("%-34s %7.2f %7.1f %7.1f %7.1f %7.1f %8.1f %8.1f%% %7.1f %8.2f %8.2f %7.2f%n",
                        names[i] + (drought ? ", con sequía" : ""), avgR(runs, r -> r.hungry()), avgR(runs, r -> r.adults()),
                        avgR(runs, r -> r.smallest()), avgR(runs, r -> r.left()), avgR(runs, r -> r.broke()),
                        avgR(runs, r -> r.traded() / (double) Money.SCALE), avgR(runs, r -> r.fish() * 100), avgR(runs, r -> r.fishers()),
                        avgR(runs, r -> r.farmers() / Money.SCALE), avgR(runs, r -> r.others() / Money.SCALE), avgR(runs, r -> r.lost()));
            }
        }
        System.out.println("(pescado: parte de las comidas vendidas; marinos: pescadores con trabajo; labrador y otros: ahorros medios al final; podrido: al día)");
    }

    private static double avgR(List<RegionScenario.Result> runs, java.util.function.ToDoubleFunction<RegionScenario.Result> f) {
        return runs.stream().mapToDouble(f).average().orElse(0);
    }

    private static void electionRow(String name, List<LifeScenario.Result> runs) {
        System.out.printf("%-34s %7.2f %6.0f%% %7.2f %7.1f %7.1f %8.1f %6.1f %7.1f%n", name, avg(runs, r -> r.hungry()),
                avg(runs, r -> r.served() * 100), avg(runs, r -> r.purse() / Money.SCALE),
                avg(runs, r -> r.count(LifeEvent.Kind.STORE_BROKE)), avg(runs, r -> r.count(LifeEvent.Kind.LEFT)),
                avg(runs, r -> r.treasury() / (double) Money.SCALE), avg(runs, r -> r.elections()),
                avg(runs, r -> r.mayors()));
    }

    /** The village's own town hall (DESIGN.md 6, paso 4): the same villages with and without market days and holidays. */
    static void printTownHall(Catalog catalog, Tuning tuning) {
        System.out.println("\n== EL AYUNTAMIENTO PROPIO: 365 días sin jugador, media de 20 semillas, sin y con mercado y festivos ==");
        System.out.printf("%-32s %7s %7s %7s %7s %7s %9s %7s %7s %7s%n", "escenario", "hambre", "servido", "bolsa",
                "quiebra", "se van", "visitas", "tumbas", "crónica", "malos");
        List<java.util.function.Supplier<LifeScenario>> bases = List.of(
                () -> new LifeScenario("Pequeña, 7 adultos", LifeScenario.villageOf(7)),
                () -> new LifeScenario("Normal, 12 adultos", LifeScenario.villageOf(12)),
                () -> new LifeScenario("Grande, 28 adultos", LifeScenario.villageOf(28)),
                () -> new LifeScenario("Sequía y aislada, con jugador", LifeScenario.villageOf(12)).drought(100, 40)
                        .roadsCut().playerNear());
        for (var base : bases) {
            for (boolean hall : new boolean[]{false, true}) {
                List<LifeScenario.Result> runs = new ArrayList<>();
                for (long seed = 1; seed <= 20; seed++) {
                    LifeScenario s = base.get().seed(seed);
                    if (!hall) s.withoutTownHall();
                    runs.add(s.run(catalog, tuning, LifeTuning.defaults()));
                }
                System.out.printf("%-32s %7.2f %6.0f%% %7.2f %7.1f %7.1f %9.1f %7.1f %7.1f %7.1f%n",
                        (hall ? "  con: " : "  sin: ") + runs.get(0).name(), avg(runs, r -> r.hungry()),
                        avg(runs, r -> r.served() * 100), avg(runs, r -> r.purse() / Money.SCALE),
                        avg(runs, r -> r.count(LifeEvent.Kind.STORE_BROKE)), avg(runs, r -> r.count(LifeEvent.Kind.LEFT)),
                        avg(runs, r -> r.visitors() / (double) Money.SCALE), avg(runs, r -> r.graves()),
                        avg(runs, r -> r.chronicle()), avg(runs, r -> r.hardTimes()));
            }
        }
        System.out.println("(visitas: esmeraldas que gastan al año los de otras aldeas; crónica: líneas escritas; malos: épocas de hambre apuntadas)");
        printThieves(catalog, tuning);
        printElections(catalog, tuning);
        printRegion(catalog, tuning);
        System.out.println("\n== LA FOGATA: 120 días, solo ir a la fogata cada noche (sin comprar ni encargos) ==");
        System.out.printf("%-32s %8s %8s %8s %8s%n", "escenario", "vecino", "sin vec.", "fama 60", "fama fin");
        for (double share : new double[]{0.25, 0.5, 1.0}) {
            List<NeighbourScenario.Result> runs = new ArrayList<>();
            for (long seed = 1; seed <= 20; seed++) {
                runs.add(new NeighbourScenario("Normal, con " + Math.round(share * 100) + "% del pueblo",
                        LifeScenario.villageOf(12)).errandEvery(0).noShopping().campfire(share).seed(seed)
                        .run(catalog, tuning, LifeTuning.defaults()));
            }
            System.out.printf("%-32s %8s %8d %8.1f %8.1f%n", runs.get(0).name(),
                    dayOf(runs, NeighbourScenario.Result::neighbourDay), runs.stream().filter(r -> r.neighbourDay() < 0).count(),
                    runs.stream().mapToDouble(NeighbourScenario.Result::fame60).average().orElse(0),
                    runs.stream().mapToDouble(NeighbourScenario.Result::fameEnd).average().orElse(0));
        }
    }

    /** Villages without a player for a year (DESIGN.md 6). */
    public static List<LifeScenario> lifeScenarios() {
        return List.of(
                new LifeScenario("Pequeña, 7 adultos", LifeScenario.villageOf(7)),
                new LifeScenario("Normal, 12 adultos", LifeScenario.villageOf(12)),
                new LifeScenario("Mediana, 18 adultos", LifeScenario.villageOf(18)),
                new LifeScenario("Grande, 28 adultos", LifeScenario.villageOf(28)),
                new LifeScenario("Normal, con 20 camas libres", LifeScenario.villageOf(12)).spareBeds(20),
                new LifeScenario("Normal, 10 días de sequía", LifeScenario.villageOf(12)).drought(100, 10),
                new LifeScenario("Normal, 40 días de sequía", LifeScenario.villageOf(12)).drought(100, 40),
                new LifeScenario("Sequía y aislada, 40 días", LifeScenario.villageOf(12)).drought(100, 40).roadsCut(),
                new LifeScenario("La misma, con el jugador", LifeScenario.villageOf(12)).drought(100, 40).roadsCut()
                        .playerNear(),
                new LifeScenario("Pequeña, 1500 días contigo", LifeScenario.villageOf(7)).days(1500).playerNear(),
                new LifeScenario("Normal, 1500 días contigo", LifeScenario.villageOf(12)).days(1500).playerNear(),
                new LifeScenario("Grande, 1500 días contigo", LifeScenario.villageOf(28)).days(1500).playerNear());
    }

    static void printLife(Catalog catalog, Tuning tuning) {
        System.out.println("\n== LA ALDEA VIVE SOLA: 365 días sin jugador, media de 20 semillas ==");
        System.out.printf("%-32s %7s %7s %7s %7s %7s %7s %7s %7s %7s %7s %7s %7s %7s %7s %7s%n", "escenario", "adultos",
                "mínimo", "niños", "hambre", "hamb.f", "servido", "bolsa", "tiendas", "quiebra", "abre", "nacen",
                "se van", "mueren", "viejos", "hereda");
        for (int i = 0; i < lifeScenarios().size(); i++) {
            List<LifeScenario.Result> runs = new ArrayList<>();
            for (long seed = 1; seed <= 20; seed++) {
                runs.add(lifeScenarios().get(i).seed(seed).run(catalog, tuning, LifeTuning.defaults()));
            }
            System.out.printf("%-32s %7.1f %7d %7.1f %7.2f %7.2f %6.0f%% %7.2f %7.1f %7.1f %7.1f %7.1f %7.1f %7.1f %7.1f %7.1f%n",
                    runs.get(0).name(), avg(runs, r -> r.adults()),
                    runs.stream().mapToInt(LifeScenario.Result::lowest).min().orElse(0),
                    avg(runs, r -> r.children()), avg(runs, r -> r.hungry()), avg(runs, r -> r.hungryEnd()),
                    avg(runs, r -> r.served() * 100), avg(runs, r -> r.purse() / Money.SCALE),
                    avg(runs, r -> r.stores()), avg(runs, r -> r.count(LifeEvent.Kind.STORE_BROKE)),
                    avg(runs, r -> r.count(LifeEvent.Kind.STORE_OPENED)), avg(runs, r -> r.count(LifeEvent.Kind.BORN)),
                    avg(runs, r -> r.count(LifeEvent.Kind.LEFT)), avg(runs, r -> r.count(LifeEvent.Kind.DIED)),
                    avg(runs, r -> r.count(LifeEvent.Kind.DIED_OF_OLD_AGE)),
                    avg(runs, r -> r.count(LifeEvent.Kind.STORE_SOLD) + r.count(LifeEvent.Kind.STORE_INHERITED)));
        }
        System.out.println("(mínimo: la aldea con menos adultos de todas; hamb.f: hambrientos al día el último mes)");
    }

    /** A player who comes to live in a village (DESIGN.md 6, paso 3). */
    public static List<NeighbourScenario> neighbourScenarios() {
        return List.of(
                new NeighbourScenario("Pequeña, un encargo al día", LifeScenario.villageOf(7)),
                new NeighbourScenario("Normal, un encargo al día", LifeScenario.villageOf(12)),
                new NeighbourScenario("Grande, un encargo al día", LifeScenario.villageOf(28)),
                new NeighbourScenario("Normal, cada 3 días", LifeScenario.villageOf(12)).errandEvery(3),
                new NeighbourScenario("Normal, cada 7 días", LifeScenario.villageOf(12)).errandEvery(7),
                new NeighbourScenario("Normal, falla 1 de cada 3", LifeScenario.villageOf(12)).failEvery(3),
                new NeighbourScenario("Normal, solo compra", LifeScenario.villageOf(12)).errandEvery(0),
                new NeighbourScenario("Normal, ni compra ni encargos", LifeScenario.villageOf(12)).errandEvery(0)
                        .noShopping());
    }

    static void printNeighbour(Catalog catalog, Tuning tuning) {
        System.out.println("\n== EL JUGADOR COMO VECINO: 120 días, media de 20 semillas ==");
        System.out.printf("%-32s %8s %8s %8s %8s %8s %8s %8s %8s%n", "escenario", "vecino", "honor", "sin vec.",
                "sin hon.", "fama 60", "fama fin", "encargos", "cobrado");
        for (NeighbourScenario base : neighbourScenarios()) {
            List<NeighbourScenario.Result> runs = new ArrayList<>();
            for (long seed = 1; seed <= 20; seed++) runs.add(base.seed(seed).run(catalog, tuning, LifeTuning.defaults()));
            System.out.printf("%-32s %8s %8s %8d %8d %8.1f %8.1f %8.1f %8.1f%n", runs.get(0).name(),
                    dayOf(runs, NeighbourScenario.Result::neighbourDay), dayOf(runs, NeighbourScenario.Result::honouredDay),
                    runs.stream().filter(r -> r.neighbourDay() < 0).count(),
                    runs.stream().filter(r -> r.honouredDay() < 0).count(),
                    runs.stream().mapToDouble(NeighbourScenario.Result::fame60).average().orElse(0),
                    runs.stream().mapToDouble(NeighbourScenario.Result::fameEnd).average().orElse(0),
                    runs.stream().mapToDouble(NeighbourScenario.Result::errands).average().orElse(0),
                    runs.stream().mapToDouble(r -> r.earned() / (double) Money.SCALE).average().orElse(0));
        }
        System.out.println("(vecino y honor: día medio en que llega la carta, de las semillas que la consiguen; sin vec. y sin hon.: semillas que no)");
    }

    private static String dayOf(List<NeighbourScenario.Result> runs, java.util.function.ToIntFunction<NeighbourScenario.Result> f) {
        var got = runs.stream().mapToInt(f).filter(x -> x >= 0).summaryStatistics();
        return got.getCount() == 0 ? "nunca" : String.format("%.0f", got.getAverage());
    }

    private static double avg(List<LifeScenario.Result> runs,
                              java.util.function.ToDoubleFunction<LifeScenario.Result> f) {
        return runs.stream().mapToDouble(f).average().orElse(0);
    }

    /** A village like Minecraft's, with all the trades (DESIGN.md 4.1), 60 days. */
    public static List<TradesScenario> tradesScenarios() {
        return List.of(
                new TradesScenario("Solo panadería"),
                new TradesScenario("Panadería y materiales a precio base").materials(1.0),
                new TradesScenario("Panadería y materiales a x1,25").materials(1.25));
    }

    static void printTrades(Catalog catalog, Tuning tuning) {
        System.out.println("\n== OFICIOS: aldea como las de Minecraft (12 aldeanos de 11 oficios), 60 días ==");
        System.out.printf("%-38s %6s %8s %10s %10s %7s %7s %7s %7s %9s%n", "escenario", "pan", "material",
                "benef.pan", "benef.mat", "bolsa1", "bolsa30", "bolsa60", "hambre", "tesorería");
        for (TradesScenario sc : tradesScenarios()) {
            TradesScenario.Result r = sc.run(catalog, tuning);
            System.out.printf("%-38s %6d %8d %10s %10s %7s %7s %7s %7d %9s%n", r.name(), r.breadSold(),
                    r.materialsSold(), Money.format(r.bakeryProfit()), Money.format(r.materialsProfit()),
                    Money.format(r.purseDay1()), Money.format(r.purseDay30()), Money.format(r.purseLast()),
                    r.hungryLast(), Money.format(r.treasury()));
            if (r.materialsSold() > 0) System.out.println("   materiales vendidos: " + r.materialsByGood());
        }
        System.out.println("(ambas tiendas rellenan cada mañana lo que la aldea usa en un día más un 20 %, comprado al 60 %)");
    }

    /** A big village with producer companies (DESIGN.md 5), 120 days: where the shop buys changes. */
    public static List<ProducerScenario> producerScenarios() {
        String bread = "minecraft:bread", carrot = "minecraft:carrot", potato = "minecraft:potato",
                coal = "minecraft:coal", iron = "minecraft:iron_ingot";
        return List.of(
                new ProducerScenario("Sin productoras, pan de los granjeros").withoutCompanies()
                        .fromVillagers(bread, 21),
                new ProducerScenario("Pan de los granjeros").fromVillagers(bread, 18),
                new ProducerScenario("Pan del horno").fromCompany(bread, 18),
                new ProducerScenario("Pan del horno, sin averías").fromCompany(bread, 18).breakdownChance(0),
                new ProducerScenario("Pan: mitad horno, mitad granjeros").fromCompany(bread, 9)
                        .fromVillagers(bread, 9),
                new ProducerScenario("Horno 9, zanahorias 9 y patatas 9").fromCompany(bread, 9)
                        .fromCompany(carrot, 9).fromCompany(potato, 9),
                new ProducerScenario("Pan del horno, carbón y hierro").fromCompany(bread, 18)
                        .fromCompany(coal, 11).fromCompany(iron, 1.6));
    }

    static void printProducers(Catalog catalog, Tuning tuning) {
        System.out.println("\n== PRODUCTORAS: aldea grande (28 aldeanos), 120 días, media de " + SWEEP_SEEDS.length
                + " semillas ==");
        System.out.printf("%-40s %8s %8s %8s %7s %7s %7s %7s %7s %7s %7s %7s %8s %8s%n", "escenario", "ventas",
                "compras", "margen", "tirado", "fallado", "averías", "hambre", "granj.", "peón", "panad.",
                "cantero", "obras", "piedra");
        for (int i = 0; i < producerScenarios().size(); i++) {
            List<ProducerScenario.Result> runs = new ArrayList<>();
            for (long seed : SWEEP_SEEDS) runs.add(producerScenarios().get(i).seed(seed).run(catalog, tuning));
            System.out.printf("%-40s %8s %8s %8s %7.0f %7.0f %7.1f %7.2f %7s %7s %7s %7s %8s %8s%n",
                    runs.get(0).name(), money(runs, r -> r.takings()), money(runs, r -> r.bills()),
                    money(runs, r -> r.profit()), mean(runs, r -> r.spoiled()), mean(runs, r -> r.missed()),
                    mean(runs, r -> r.breakdownDays()), mean(runs, r -> r.hungry()),
                    purse(runs, "minecraft:farmer"), purse(runs, "busybusiness:farm_hand"),
                    purse(runs, "busybusiness:baker"), purse(runs, "busybusiness:quarryman"),
                    money(runs, r -> r.works()), money(runs, r -> r.stone()));
            System.out.println("   vendido (semilla 42): " + runs.get(0).sold());
        }
        System.out.println("(margen = ventas menos compras, sin alquiler ni sueldos; las cuatro últimas bolsas son la media al final)");
    }

    private static double mean(List<ProducerScenario.Result> runs,
                               java.util.function.ToDoubleFunction<ProducerScenario.Result> f) {
        return runs.stream().mapToDouble(f).average().orElse(0);
    }

    private static String money(List<ProducerScenario.Result> runs,
                                java.util.function.ToDoubleFunction<ProducerScenario.Result> f) {
        return Money.format(Math.round(mean(runs, f)));
    }

    private static String purse(List<ProducerScenario.Result> runs, String trade) {
        return runs.get(0).purses().containsKey(trade) ? money(runs, r -> r.purses().get(trade)) : "-";
    }

    /** The bakery's start through the agency (DESIGN.md 3), 60 days. */
    public static List<BankScenario> agencyScenarios() {
        return List.of(
                new BankScenario("Sin pasar por la gestoría (como Banco 1)"),
                new BankScenario("Por la gestoría").agency(Agency.Kind.AGENCY),
                new BankScenario("Por la gestoría, y deja el puesto el día 15").agency(Agency.Kind.AGENCY)
                        .closesOnDay(15),
                new BankScenario("Aldea sin gestoría: lo hace el ayuntamiento").agency(Agency.Kind.TOWN_HALL),
                new BankScenario("Por la gestoría, pan y también azadas").agency(Agency.Kind.AGENCY).toolsToo());
    }

    static void printAgency(Catalog catalog, Tuning tuning) {
        System.out.println("== GESTORÍA: la panadería de Banco 1 (x1.0), 60 días ==");
        System.out.printf("%-46s %6s %9s %10s %9s %9s %8s %8s%n", "escenario", "vende", "préstamo", "gestoría",
                "subvenc.", "devuelta", "saldo", "neto");
        for (BankScenario s : agencyScenarios()) {
            var r = s.run(catalog, tuning, BankTuning.defaults());
            String grant = r.company() == null ? "20.00" : Money.format(r.company().grant())
                    + (r.company().grantStatus() == Company.GrantStatus.KEPT ? "" : "*");
            System.out.printf("%-46s %6d %9s %10s %9s %9s %8s %8s%n", r.name(), r.totalSold(),
                    Money.format(r.loan().principal()), Money.format(r.agencyCosts()), grant,
                    Money.format(r.grantReturned()), Money.format(r.finalBalance()), Money.format(r.netAtEnd()));
        }
        System.out.println("(gestoría: comisiones, tasas de licencia y altas de sector; * subvención no consolidada;");
        System.out.println(" neto: saldo menos lo que se debe el último día, para comparar recibos que caen en días distintos)");
        System.out.println();
    }

    /** Where the bakery stands, over 120 days (DESIGN.md 4.6 and 4.7). */
    public static List<BankScenario> landScenarios() {
        return List.of(
                new BankScenario("Puesto en la plaza (alquiler 5/semana)").days(DAYS_LAND),
                new BankScenario("Puesto, y compra el centro al contado cuando puede").days(DAYS_LAND)
                        .buyCentreWhenAffordable(Money.emeralds(30)),
                new BankScenario("Parcela 8x8 en las afueras desde el día 0").days(DAYS_LAND)
                        .premises(BankScenario.Premises.OUTSKIRTS),
                new BankScenario("Afueras, 7 panes al día").days(DAYS_LAND)
                        .premises(BankScenario.Premises.OUTSKIRTS).dailyDelivery(7),
                new BankScenario("Afueras, y deja de pagar desde el día 30").days(DAYS_LAND)
                        .premises(BankScenario.Premises.OUTSKIRTS).playerTakesEverythingFrom(30));
    }

    /** Land is a long game: these scenarios run for 180 days. */
    static final int DAYS_LAND = 180;

    static void printLand(Catalog catalog, Tuning tuning) {
        System.out.println("== TERRENO: la panadería de Banco 1 (x1.0), " + DAYS_LAND + " días; 8x8 en el centro: 96, en las afueras: 28.80 ==");
        System.out.printf("%-52s %6s %8s %9s %9s %9s %10s  %s%n", "escenario", "vende", "suelo", "alq+imp",
                "saldo", "parcela", "patrimonio", "local");
        for (BankScenario s : landScenarios()) {
            var r = s.run(catalog, tuning, BankTuning.defaults());
            long plotValue = r.lostPremises() ? 0 : r.landPrice();
            long mortgageOwed = r.mortgage() == null || r.mortgage().status() != Loan.Status.ACTIVE ? 0
                    : r.mortgage().outstandingPrincipal();
            System.out.printf("%-52s %6d %8s %9s %9s %9s %10s  %s%n", r.name(), r.totalSold(),
                    Money.format(r.landPrice()), Money.format(r.landCosts() - r.landPrice()),
                    Money.format(r.finalBalance()), Money.format(plotValue),
                    Money.format(r.finalBalance() + plotValue - mortgageOwed),
                    r.lostPremises() ? "PERDIDO el día " + r.premisesLostDay()
                            : r.boughtDay() > 0 ? "compra el día " + r.boughtDay() : "sigue");
        }
        System.out.println("(patrimonio: saldo más lo que vale la parcela, menos lo que se debe de la hipoteca)");
        System.out.println();
    }

    /** The bakery of "Banco 1" with the player away, with and without employees (DESIGN.md 4.10). */
    public static List<BankScenario> staffScenarios() {
        return List.of(
                new BankScenario("Referencia: tú en el mostrador todo el día, al banco cada tarde"),
                new BankScenario("Medio día en el mostrador, al banco cada 3 días, sin empleados")
                        .playerPresence(0.5).playerDepositsEvery(3),
                new BankScenario("Fuera todo el día, sin empleados").playerPresence(0).playerDepositsEvery(0),
                new BankScenario("Fuera, solo dependiente").playerPresence(0).playerDepositsEvery(0).withAssistant(),
                new BankScenario("Fuera, los tres, banco al lado").playerPresence(0).playerDepositsEvery(0)
                        .withAssistant().withCollector(3).withAccountant(),
                new BankScenario("Fuera, los tres, banco a 600 bloques").playerPresence(0).playerDepositsEvery(0)
                        .withAssistant().withCollector(3).withAccountant().bankDistance(600));
    }

    static void printStaff(Catalog catalog, Tuning tuning) {
        System.out.println("== EMPLEADOS: la panadería de Banco 1 (x1.0, 14 panes al día), 60 días ==");
        System.out.printf("%-66s %6s %8s %8s %7s %9s %8s  %s%n", "escenario", "vende", "sueldos", "asaltos",
                "fallos", "en caja", "saldo", "préstamo");
        for (BankScenario s : staffScenarios()) {
            var r = s.run(catalog, tuning, BankTuning.defaults());
            System.out.printf("%-66s %6d %8s %8s %7d %9s %8s  %s%n", r.name(), r.totalSold(),
                    Money.format(r.wagesPaid()), r.robberies() + " (" + Money.format(r.robbed()) + ")",
                    r.failedBills(), Money.format(r.tillLeft()), Money.format(r.finalBalance()),
                    r.seized() ? "EMBARGO día " + r.seizedDay() : r.loan().status());
        }
        System.out.println("(fallos: recibos que el banco no pudo cobrar; en caja: dinero que nunca llegó al banco)");
        System.out.println();
    }

    /** Week 2 of the fair bakery's cash book, with and without an accountant (DESIGN.md 4.9). */
    static void printCashBookWeek(Catalog catalog, Tuning tuning) {
        System.out.println("== LIBRO DE CAJA: semana 2 de la panadería del escenario Banco 1, con contable ==");
        var withAccountant = new BankScenario("libro").days(14).run(catalog, tuning, BankTuning.defaults()).book();
        withAccountant.pages().stream().filter(p -> p.day() >= 8).forEach(BookPrinter::printPage);
        BookPrinter.printSummary(withAccountant.summaries().get(1));
        System.out.println();
        System.out.println("== El mismo libro sin contable: solo el día 8 y el resumen ==");
        var plain = new BankScenario("libro").days(14).accountant(false).run(catalog, tuning, BankTuning.defaults())
                .book();
        plain.pages().stream().filter(p -> p.day() == 8).forEach(BookPrinter::printPage);
        BookPrinter.printSummary(plain.summaries().get(1));
        System.out.println();
    }

    public static List<BankScenario> bankScenarios() {
        return List.of(
                new BankScenario("Banco 1. Precio justo (x1.0), préstamo 30 a 8 semanas, alquiler 5/semana"),
                new BankScenario("Banco 2. Abusa del precio (x2.5), mismo préstamo y alquiler, 120 días")
                        .priceFactor(2.5).days(120),
                new BankScenario("Banco 3. Compra el doble de lo que vende (28 panes al día), precio justo")
                        .dailyDelivery(28),
                new BankScenario("Banco 4. Granjeros poco fiables (cumplen el 60 % de los días), precio justo")
                        .farmerReliability(0.6));
    }

    static void printBank(BankScenario.Result r) {
        System.out.println("== " + r.name() + " ==");
        System.out.printf("%6s %8s %6s %9s %8s %10s %10s  %s%n", "semana", "recibe", "vende", "ventas", "saldo",
                "impagados", "historial", "avisos (banco y prov:proveedores)");
        for (BankScenario.WeekResult w : r.weeks()) {
            System.out.printf("%6d %8d %6d %9s %8s %10d %10s  %s%n", w.week(), w.received(), w.sold(),
                    Money.format(w.takings()), Money.format(w.balance()), w.overdueBills(), w.rating(), w.events());
        }
        System.out.printf("Préstamo: %s. %s. Recibos fallidos: %d. Entregas fallidas: %d. "
                        + "Saldo final: %s. ¿Le prestaría sin garantía al final? %s%n%n",
                r.loan().status(), r.seized() ? "Embargo el día " + r.seizedDay() : "Sin embargo",
                r.failedBills(), r.missedDeliveries(), Money.format(r.finalBalance()),
                r.canBorrowUnsecured() ? "sí" : "no");
    }

    static void print(Scenario.Result r) {
        System.out.println("== " + r.name() + " ==");
        System.out.printf("%4s %6s %9s %7s %7s %7s %7s %8s %6s %8s %8s%n",
                "día", "vende", "ingresos", "stock", "lonja", "bolsa", "hambre", "agotado", "caro",
                "no_viene", "reput.");
        for (Scenario.DayResult d : r.days()) {
            if (d.day() == 1 || d.day() % 5 == 0 || d.day() == 10 || d.day() == 16) {
                System.out.printf("%4d %6d %9s %7d %7s %7s %7d %8d %6d %8d %8.1f%n",
                        d.day(), d.sold(), Money.format(d.revenue()), d.stockLeft(), Money.format(d.lonjaPrice()),
                        Money.format(d.averagePurse()), d.hungry(), d.missedOutOfStock(), d.missedTooExpensive(),
                        d.missedDistrust(), d.reputation());
            }
        }
        System.out.printf("Total: %d panes, ingresos %s, coste %s, beneficio %s, tesorería %s%n%n",
                r.totalSold(), Money.format(r.totalRevenue()), Money.format(r.totalCost()), Money.format(r.profit()),
                Money.format(r.last().treasury()));
    }

    static void printSweep(List<SweepRow> rows) {
        System.out.printf("== Barrido de precios: %d días, media de %d semillas ==%n", SWEEP_DAYS, SWEEP_SEEDS.length);
        System.out.printf("%7s %8s %11s %8s %13s%n", "precio", "panes", "beneficio", "reput.", "hambre/día");
        SweepRow best = rows.get(0);
        for (SweepRow row : rows) {
            if (row.profit() > best.profit()) best = row;
            System.out.printf("%7s %8.0f %11s %8.1f %13.1f%n", "x" + row.priceFactor(), row.sold(),
                    Money.format(Math.round(row.profit())), row.reputation(), row.hungry());
        }
        System.out.printf("Precio más rentable: x%s%n%n", best.priceFactor());
    }

    static void printPurseStability(Catalog catalog, Tuning tuning) {
        System.out.println("== Bolsa media de los aldeanos en 60 días (esmeraldas) ==");
        System.out.printf("%-42s %8s %8s %8s%n", "escenario", "días 1-30", "31-60", "día 60");
        for (Scenario s : standardScenarios()) {
            Scenario.Result r = s.days(60).run(catalog, tuning);
            System.out.printf("%-42s %8.2f %8.2f %8s%n", r.name(), r.averagePurse(1, 30) / Money.SCALE,
                    r.averagePurse(31, 60) / Money.SCALE, Money.format(r.last().averagePurse()));
        }
        System.out.println();
    }
}
