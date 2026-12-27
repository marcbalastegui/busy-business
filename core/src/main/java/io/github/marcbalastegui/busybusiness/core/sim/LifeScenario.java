package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.TownTuning;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** A village without a player for hundreds of days (DESIGN.md 6): does it stand on its own? */
public final class LifeScenario {
    /**
     * @param hungry    average of villagers without food a day
     * @param hungryEnd the same over the last 30 days
     * @param served    share of what villagers wanted that somebody sold them
     * @param visitors  what people from other villages spent on market days, in cents
     * @param graves    graves in the cemetery
     * @param chronicle lines in the chronicle, and how many of them are hard times
     */
    public record Result(String name, int adults, int lowest, long children, double hungry, double hungryEnd,
                         double served, double purse, int stores, Map<LifeEvent.Kind, Integer> events,
                         long visitors, int graves, int chronicle, int hardTimes,
                         int thefts, long stolen, int caught,
                         int elections, int mayors, Map<io.github.marcbalastegui.busybusiness.core.life.Government.Law, Integer> lawDays,
                         long treasury) {
        public int count(LifeEvent.Kind kind) { return events.getOrDefault(kind, 0); }
    }

    private final String name;
    private final Map<String, Integer> trades;
    private int days = 365;
    private int spareBeds = 4;
    private int droughtFrom = -1;
    private int droughtDays;
    private boolean roadsCut;
    private boolean playerNear;
    private long seed = 42;
    private TownTuning town = TownTuning.defaults();
    private io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning crime =
            io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning.defaults();

    public LifeScenario(String name, Map<String, Integer> trades) {
        this.name = name;
        this.trades = trades;
    }

    public LifeScenario days(int days) { this.days = days; return this; }
    public LifeScenario spareBeds(int beds) { this.spareBeds = beds; return this; }
    public LifeScenario drought(int from, int days) { this.droughtFrom = from; this.droughtDays = days; return this; }
    /** Nothing comes from outside during the drought either. */
    public LifeScenario roadsCut() { this.roadsCut = true; return this; }
    public LifeScenario playerNear() { this.playerNear = true; return this; }
    public LifeScenario seed(long seed) { this.seed = seed; return this; }
    /** Without market days or holidays: the village as it was before its own town hall. */
    public LifeScenario withoutTownHall() {
        TownTuning d = TownTuning.defaults();
        this.town = new TownTuning(0, 1, 1, 0, 0, 0, d.campfire(), d.campfireCap(), 0, 1, 1, d.hardTimes(), d.hardTimesOver(),
                d.chronicleSize());
        return this;
    }

    /** Nobody steals: the village as it was before step 5. */
    public LifeScenario withoutThieves() { this.crime = crime.withoutThieves(); return this; }

    private boolean hospital;
    private int hurtEvery;
    /** With a hospital from day 60, and three people of the village in it. */
    public LifeScenario withHospital() { this.hospital = true; return this; }
    /** Somebody gets a bad wound each so many days (a week in bed). */
    public LifeScenario hurt(int every) { this.hurtEvery = every; return this; }
    private boolean remedies;
    /** A player's shop, always full and staffed, sells remedies at the fair price. */
    public LifeScenario withRemedies() { this.remedies = true; return this; }

    /** What came of it: days somebody spent wounded, meals given, days of bed and what the shop took in, in cents. */
    public record Care(int woundedDays, int meals, int bedDays, long remedies, long supplied) {}
    private Care care = new Care(0, 0, 0, 0, 0);
    public Care care() { return care; }

    private static void staff(Village village) {
        for (String trade : io.github.marcbalastegui.busybusiness.core.life.Hospital.STAFF) {
            if (village.villagers().stream().anyMatch(v -> v.profession().id().equals(trade))) continue;
            village.villagers().stream().filter(v -> v.employer() == null
                            && (v.profession().id().equals(Village.JOBLESS) || v.profession().id().equals("minecraft:nitwit")))
                    .findFirst().ifPresent(v -> village.changeTrade(v.id(), trade));
        }
    }

    private boolean elections = true;
    private List<io.github.marcbalastegui.busybusiness.core.life.Government.Law> laws = List.of();
    /** Nobody votes: the village as it was before step 6, or living under these laws all along. */
    public LifeScenario withoutElections(io.github.marcbalastegui.busybusiness.core.life.Government.Law... laws) {
        this.elections = false;
        this.laws = List.of(laws);
        return this;
    }

    /** A village of this many adults: a farmer for every six, and the other trades in turn. */
    public static Map<String, Integer> villageOf(int adults) {
        String[] others = {"nitwit", "fisherman", "librarian", "toolsmith", "butcher", "cleric", "none", "mason",
                "fletcher", "shepherd", "cartographer", "weaponsmith"};
        Map<String, Integer> out = new HashMap<>();
        int farmers = Math.max(1, Math.round(adults / 6f));
        out.put("minecraft:farmer", farmers);
        for (int i = 0; i < adults - farmers; i++) out.merge("minecraft:" + others[i % others.length], 1, Integer::sum);
        return out;
    }

    /** In the game a workstation decides this: here they farm if there are few farmers, or take any other trade. */
    private static void takeTrade(Village village, java.util.UUID who, Random random) {
        long farmers = village.villagers().stream().filter(v -> v.profession().id().equals("minecraft:farmer")).count();
        String[] others = {"fisherman", "librarian", "cleric", "mason", "fletcher", "shepherd", "none"};
        village.changeTrade(who, "minecraft:" + (farmers * 6 < village.villagers().size() ? "farmer"
                : others[random.nextInt(others.length)]));
    }

    public Result run(Catalog catalog, Tuning tuning, LifeTuning lifeTuning) {
        Random random = new Random(seed);
        Village village = Scenario.buildVillage(catalog, tuning, random, trades);
        VillageLife life = new VillageLife(village, catalog, lifeTuning, Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(village.villagers().size() + spareBeds);
        life.setTownTuning(town);
        life.justice().setTuning(crime);
        var gov = life.government();
        gov.setElections(elections);
        if (!laws.isEmpty()) {
            gov.impose(laws);
        }
        int elected = 0;
        java.util.Set<java.util.UUID> mayors = new java.util.HashSet<>();
        Map<io.github.marcbalastegui.busybusiness.core.life.Government.Law, Integer> lawDays =
                new EnumMap<>(io.github.marcbalastegui.busybusiness.core.life.Government.Law.class);
        Object lastVote = null;
        int thefts = 0, caught = 0;
        long stolen = 0;
        java.util.Set<io.github.marcbalastegui.busybusiness.core.crime.Justice.Theft> seen = new java.util.HashSet<>();
        life.setMarketSeed(seed);
        Map<LifeEvent.Kind, Integer> events = new EnumMap<>(LifeEvent.Kind.class);
        double hungry = 0, hungryEnd = 0, wanted = 0, unserved = 0;
        int lowest = village.villagers().size();
        io.github.marcbalastegui.busybusiness.core.shop.Shop chemist = null;
        java.util.UUID player = new java.util.UUID(9, 9);
        int woundedDays = 0;
        long sales = 0, supplied = 0;
        if (remedies) {
            chemist = new io.github.marcbalastegui.busybusiness.core.shop.Shop(new java.util.UUID(8, 8), "Botica",
                    io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.REMEDIES);
            chemist.setStaffed(true);
            village.addShop(chemist);
            for (var g : catalog.goods()) if (chemist.covers(g.sector())) chemist.setPrice(g.id(), g.baseValue());
        }
        for (int d = 1; d <= days; d++) {
            boolean drought = d >= droughtFrom && d < droughtFrom + droughtDays;
            life.setHarvest(drought ? 0 : 1);
            life.setRoads(drought && roadsCut ? 0 : 1);
            if (hospital && d >= 60) {
                life.hospital().open();
                staff(village);
            }
            if (chemist != null) {
                for (String g : chemist.prices().keySet()) chemist.stock(g, Math.max(0, 30 - chemist.stockOf(g)));
                if (hospital) for (var o : life.hospital().offers(chemist)) life.hospital().sign(d, player, chemist, o.good());
            }
            if (hurtEvery > 0 && d % hurtEvery == 0) {
                life.wound(village.villagers().get(d / hurtEvery % village.villagers().size()).id(), 8);
            }
            life.morning(d, random).forEach(e -> events.merge(e.kind(), 1, Integer::sum));
            var report = village.simulateDay(random);
            for (LifeEvent e : life.evening(d, report, playerNear, random)) {
                events.merge(e.kind(), 1, Integer::sum);
                if (e.kind() == LifeEvent.Kind.GREW_UP || e.kind() == LifeEvent.Kind.CAME_TO_LIVE) takeTrade(village, e.who(), random);
            }
            hungry += report.hungry();
            woundedDays += (int) life.people().stream().filter(io.github.marcbalastegui.busybusiness.core.life.Person::isWounded).count();
            for (var n : life.hospital().takeNotices()) supplied += n.cents();
            if (chemist != null) sales += chemist.closeDay().totalRevenue();
            if (d > days - 30) hungryEnd += report.hungry();
            wanted += report.wanted().values().stream().mapToDouble(x -> x).sum();
            unserved += report.unserved().values().stream().mapToDouble(x -> x).sum();
            lowest = Math.min(lowest, village.villagers().size());
            for (var law : gov.laws()) lawDays.merge(law, 1, Integer::sum);
            if (gov.lastResult().isPresent() && gov.lastResult().get() != lastVote) {
                lastVote = gov.lastResult().get();
                elected++;
                mayors.add(gov.mayor());
            }
            for (var t : life.justice().thefts()) {
                var key = new io.github.marcbalastegui.busybusiness.core.crime.Justice.Theft(t.day(), t.thief(), t.shop(),
                        t.good(), t.units(), t.cents(), false);
                if (!seen.add(key)) {
                    continue;
                }
                thefts++;
                stolen += t.cents();
                if (t.caught()) caught++;
            }
        }
        care = new Care(woundedDays, life.hospital().mealsGiven(), life.hospital().bedDays(), sales, supplied);
        return new Result(name, village.villagers().size(), lowest, life.children(), hungry / days,
                hungryEnd / Math.min(30, days), wanted == 0 ? 1 : 1 - unserved / wanted,
                village.villagers().stream().mapToLong(v -> v.purse()).average().orElse(0), life.stores().all().size(),
                events, village.visitorsSpent(), life.graves().size(), life.chronicle().entries().size(),
                (int) life.chronicle().entries().stream().filter(e -> e.kind() == Chronicle.Kind.HARD_TIMES).count(),
                thefts, stolen, caught, elected, mayors.size(), lawDays, village.treasury());
    }
}
