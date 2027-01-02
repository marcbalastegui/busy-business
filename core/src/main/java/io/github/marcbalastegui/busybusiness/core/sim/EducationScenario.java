package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.Education;
import io.github.marcbalastegui.busybusiness.core.life.EducationTuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.region.Estate;
import io.github.marcbalastegui.busybusiness.core.region.Landowners;
import io.github.marcbalastegui.busybusiness.core.region.Region;
import io.github.marcbalastegui.busybusiness.core.region.RegionTuning;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.LongStream;

/** School and library in a region with estates (Marc, 31 Dec): does anybody still work in the fields, and who gets an estate? */
public final class EducationScenario {
    public enum Mode { NOTHING, SCHOOL, BOTH, BOTH_FREE_FIELDS, BOTH_AND_RICH }

    /**
     * @param hungry     villagers without food a day, all villages together; {@code richHungry}, in the rich one
     * @param farmers    share of the grown-ups of the ordinary villages who farm, at the end
     * @param studied    share with the school's studies, and {@code read} with the library's too
     * @param pay        what their trades pay a day, on average
     * @param better     how many changed to a better trade
     * @param firstBuy   day of the first estate bought by a neighbour, or 0
     * @param bought     estates bought by neighbours
     * @param owned      estates in their hands at the end, of four
     * @param saved      the most anybody has put aside at the end
     * @param unpaid     estates their neighbours lost because they did not pay, and {@code heirless} with nobody to leave them to
     * @param rich       share of the people of the rich village who live off what they own
     */
    public record Result(double hungry, double richHungry, int adults, double farmers, double studied, double read, double pay, double purse,
                         int better, int left, int broke, int firstBuy, int bought, int owned, double saved, double rich, int unpaid, int heirless) {}

    private static final int[] SIZES = {18, 12, 20, 24};
    private final Mode mode;
    private final long seed;
    private int days = 730;
    private EducationTuning tuning = EducationTuning.defaults();

    public EducationScenario(Mode mode, long seed) {
        this.mode = mode;
        this.seed = seed;
    }

    public EducationScenario days(int days) { this.days = days; return this; }
    public EducationScenario tuning(EducationTuning tuning) { this.tuning = tuning; return this; }

    public Result run(Catalog catalog) {
        Random random = new Random(seed);
        Region region = new Region(RegionTuning.defaults());
        List<VillageLife> lives = new ArrayList<>();
        List<Village> villages = new ArrayList<>();
        List<Estate> estates = new ArrayList<>();
        for (int i = 0; i < SIZES.length; i++) {
            boolean rich = mode == Mode.BOTH_AND_RICH && i == 2;
            Village v = Scenario.buildVillage(catalog, Tuning.defaults(), random, LifeScenario.villageOf(SIZES[i]));
            VillageLife life = new VillageLife(v, catalog, LifeTuning.defaults(), rich ? "rich" : Names.PLAINS, null, (id, good) -> 0);
            life.setBeds(SIZES[i] + 6);
            life.setMarketSeed(seed + i);
            life.setGentry(rich);
            life.education().setTuning(mode == Mode.BOTH_FREE_FIELDS ? tuning.freeFields() : tuning);
            if (mode != Mode.NOTHING) life.education().openSchool();
            if (mode != Mode.NOTHING && mode != Mode.SCHOOL) life.education().openLibrary();
            region.join("v" + i, "Aldea " + i, i * 700, 0, life);
            villages.add(v);
            lives.add(life);
            estates.add(Estate.found(Estate.Tuning.defaults(), "e" + i, Estate.Kind.values()[i % 3], i * 700, 350, Names.PLAINS, seed * 31 + i, 0));
        }
        double hungry = 0, richHungry = 0;
        int better = 0, left = 0, broke = 0, firstBuy = 0, bought = 0, unpaid = 0, heirless = 0;
        for (int d = 1; d <= days; d++) {
            List<java.util.UUID> before = estates.stream().map(e -> e.neighbour().orElse(null)).toList();
            for (Estate e : estates) {
                boolean had = e.neighbour().isPresent();
                e.liveUntil(region, catalog, d, random);
                if (had && e.forSale()) unpaid++;
            }
            List<Boolean> held = estates.stream().map(e -> e.neighbour().isPresent()).toList();
            Landowners.day(region, estates, d);
            for (int i = 0; i < estates.size(); i++) if (held.get(i) && estates.get(i).forSale()) heirless++;
            for (int i = 0; i < estates.size(); i++) {
                if (before.get(i) != null || estates.get(i).neighbour().isEmpty()) continue;
                bought++;
                if (firstBuy == 0) firstBuy = d;
            }
            for (int i = 0; i < lives.size(); i++) {
                Village village = villages.get(i);
                VillageLife life = lives.get(i);
                if (life.education().hasSchool() && village.villagers().stream().noneMatch(v -> v.profession().id().equals(Education.TEACHER))) {
                    life.education().teacherToBe().ifPresent(id -> village.changeTrade(id, Education.TEACHER));
                }
                List<LifeEvent> events = new ArrayList<>(region.beforeMorning("v" + i, d));
                events.addAll(life.morning(d, random));
                var report = village.simulateDay(random);
                events.addAll(life.evening(d, report, true, random));
                region.afterEvening("v" + i, d);
                hungry += report.hungry();
                if (life.isGentry()) richHungry += report.hungry();
                for (LifeEvent e : events) {
                    switch (e.kind()) {
                        case GREW_UP, CAME_TO_LIVE -> takeTrade(life, village, e.who(), random);
                        case LEFT -> left++;
                        case STORE_BROKE -> broke++;
                        case BETTER_TRADE -> better++;
                        default -> { }
                    }
                }
            }
        }
        var plain = lives.stream().filter(l -> !l.isGentry()).flatMap(l -> villages.get(lives.indexOf(l)).villagers().stream()).toList();
        var folk = lives.stream().filter(l -> !l.isGentry()).flatMap(l -> l.people().stream()).filter(p -> !p.isChild()).toList();
        return new Result(hungry / days, richHungry / days, villages.stream().mapToInt(v -> v.villagers().size()).sum(),
                plain.stream().filter(v -> v.profession().id().equals("minecraft:farmer")).count() / (double) plain.size(),
                folk.stream().filter(p -> p.studies() != Education.Level.NONE).count() / (double) folk.size(),
                folk.stream().filter(p -> p.studies() == Education.Level.LIBRARY).count() / (double) folk.size(),
                plain.stream().mapToLong(v -> v.profession().dailyIncome()).average().orElse(0) / Money.SCALE,
                plain.stream().mapToLong(v -> v.purse()).average().orElse(0) / Money.SCALE, better, left, broke, firstBuy, bought,
                (int) estates.stream().filter(e -> e.neighbour().isPresent()).count(),
                lives.stream().flatMap(l -> l.people().stream()).mapToLong(p -> p.savings()).max().orElse(0) / (double) Money.SCALE,
                mode != Mode.BOTH_AND_RICH ? 0 : villages.get(2).villagers().stream().filter(v -> v.profession().id().equals(DefaultCatalog.PROPRIETOR)).count()
                        / (double) Math.max(1, villages.get(2).villagers().size()), unpaid, heirless);
    }

    /** In the game a workstation decides this; with a school, only those they know enough for. */
    private void takeTrade(VillageLife life, Village village, java.util.UUID who, Random random) {
        long farmers = village.villagers().stream().filter(v -> v.profession().id().equals("minecraft:farmer")).count();
        var person = life.person(who);
        List<String> can = java.util.stream.Stream.of("fisherman", "librarian", "cleric", "mason", "fletcher", "shepherd", "none").map(t -> "minecraft:" + t)
                .filter(t -> mode == Mode.NOTHING || person.isPresent() && Education.asks(t).compareTo(person.get().studies()) <= 0).toList();
        if (person.isPresent()) village.changeTrade(who, farmers * 6 < village.villagers().size() ? "minecraft:farmer" : can.get(random.nextInt(can.size())));
    }

    static List<Result> runs(Mode mode, int seeds, int days) {
        Catalog catalog = DefaultCatalog.create();
        return LongStream.rangeClosed(1, seeds).parallel().mapToObj(s -> new EducationScenario(mode, s).days(days).run(catalog)).toList();
    }

    private static double avg(List<Result> runs, java.util.function.ToDoubleFunction<Result> of) { return runs.stream().mapToDouble(of).average().orElse(0); }

    /** Each mode is on its own, so that they can be run at the same time. */
    static void print(String only) {
        System.out.println("\n== ESCUELA Y BIBLIOTECA: 4 aldeas y 4 fincas, 730 días, media de 16 semillas ==");
        System.out.printf("%-26s %7s %7s %7s %8s %7s %7s %7s %7s %7s %7s %7s %8s %8s %7s %7s %7s %7s %7s%n", "", "hambre", "h.rica", "adultos", "campo", "escuela",
                "bibl.", "sueldo", "bolsa", "mejoran", "se van", "quiebra", "1.finca", "compran", "suyas", "hucha", "propiet", "impago", "sin her.");
        String[] names = {"sin nada", "escuela", "escuela y biblioteca", "  sin proteger el campo", "  con una villa rica"};
        for (Mode m : Mode.values()) {
            if (only != null && !m.name().equals(only)) continue;
            List<Result> r = runs(m, 16, 730);
            System.out.printf("%-26s %7.2f %7.2f %7.1f %7.0f%% %6.0f%% %6.0f%% %7.2f %7.1f %7.1f %7.1f %7.1f %8.0f %8.1f %7.1f %7.0f %6.0f%% %7.1f %7.1f%n", names[m.ordinal()],
                    avg(r, Result::hungry), avg(r, Result::richHungry), avg(r, Result::adults), 100 * avg(r, Result::farmers), 100 * avg(r, Result::studied),
                    100 * avg(r, Result::read), avg(r, Result::pay), avg(r, Result::purse), avg(r, Result::better), avg(r, Result::left), avg(r, Result::broke),
                    r.stream().filter(x -> x.firstBuy() > 0).mapToInt(Result::firstBuy).average().orElse(0), avg(r, Result::bought), avg(r, Result::owned),
                    avg(r, Result::saved), 100 * avg(r, Result::rich), avg(r, Result::unpaid), avg(r, Result::heirless));
        }
        System.out.println("(campo: granjeros; 1.finca: día de la primera compra; suyas: fincas de vecinos al final, de 4; hucha: la mayor)");
    }
}
