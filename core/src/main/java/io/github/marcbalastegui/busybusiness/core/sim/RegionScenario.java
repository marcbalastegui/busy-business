package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.region.Fishery;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.region.Region;
import io.github.marcbalastegui.busybusiness.core.region.RegionTuning;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A region of villages without a player for years (DESIGN.md 6, "Entre aldeas"): do the neighbours take in who
 * leaves and feed who is short, without one village draining another?
 */
public final class RegionScenario {
    /**
     * @param hungry     villagers without food a day, all villages together
     * @param hungryHit  the same, in the village that has the drought
     * @param adults     grown-ups at the end, all villages together; {@code hitAdults} in the one with the drought
     * @param smallest   the fewest grown-ups any village had at the end
     * @param left       grown-ups who left a village (to a neighbour or lost)
     * @param moved      people (children too) who moved to a neighbour village
     * @param exodus     times a whole village left
     * @param traded     what was paid for the neighbours' food, in cents
     */
    public record Result(double hungry, double hungryHit, int adults, int hitAdults, int smallest, int left, int moved,
                         int exodus, long traded, int broke, double fish, double farmers, double others, double fishers,
                         double lost) {}

    private static final int[] SIZES = {12, 8, 20, 14, 26};
    private int days = 224;
    private boolean region = true;
    private int droughtFrom = -1;
    private int droughtDays;
    private boolean roadsCut;
    private long seed = 42;

    public RegionScenario days(int days) { this.days = days; return this; }
    /** Each village on its own, as before step 7. */
    public RegionScenario alone() { this.region = false; return this; }
    /** The first village has a drought. */
    public RegionScenario drought(int from, int days) { this.droughtFrom = from; this.droughtDays = days; return this; }
    /** ...and nothing reaches it from outside meanwhile, not even from its neighbours. */
    public RegionScenario roadsCut() { this.roadsCut = true; return this; }
    /** With fisheries on the coast, next to the line of villages. */
    public RegionScenario fisheries(Fishery.Size... sizes) { this.fisheries = List.of(sizes); return this; }
    private List<Fishery.Size> fisheries = List.of();
    public RegionScenario seed(long seed) { this.seed = seed; return this; }

    public Result run(Catalog catalog, Tuning tuning, LifeTuning lifeTuning) {
        Random random = new Random(seed);
        Region r = new Region(RegionTuning.defaults());
        List<Village> villages = new ArrayList<>();
        List<VillageLife> lives = new ArrayList<>();
        for (int i = 0; i < SIZES.length; i++) {
            Village v = Scenario.buildVillage(catalog, tuning, random, LifeScenario.villageOf(SIZES[i]));
            VillageLife life = new VillageLife(v, catalog, lifeTuning, Names.PLAINS, null, (id, good) -> 0);
            life.setBeds(v.villagers().size() + 6);
            life.setMarketSeed(seed + i);
            villages.add(v);
            lives.add(life);
            // On a line, 700 blocks apart: each has two to four neighbours.
            if (region) r.join("v" + i, "Aldea " + i, i * 700, 0, life);
        }
        List<Fishery> coast = new ArrayList<>();
        for (int i = 0; i < fisheries.size(); i++) {
            coast.add(Fishery.found(
                    Fishery.Tuning.defaults(), "fishery:" + i, fisheries.get(i),
                    700 + 1600 * i, 400, Names.PLAINS, seed + i, 0));
        }
        long fish = 0, eaten = 0, lost = 0;
        double farmers = 0, others = 0, fishers = 0;
        double hungry = 0, hungryHit = 0;
        int left = 0, exodus = 0, broke = 0;
        for (int d = 1; d <= days; d++) {
            boolean drought = d >= droughtFrom && d < droughtFrom + droughtDays;
            for (var f : coast) {
                f.liveUntil(r, catalog, lives.get(0).calendarDay(d));
                fishers += f.hands() / (double) days;
            }
            for (int i = 0; i < villages.size(); i++) {
                Village village = villages.get(i);
                VillageLife life = lives.get(i);
                life.setHarvest(drought && i == 0 ? 0 : 1);
                life.setRoads(drought && i == 0 && roadsCut ? 0 : 1);
                List<LifeEvent> events = new ArrayList<>(r.beforeMorning("v" + i, d));
                events.addAll(life.morning(d, random));
                var report = village.simulateDay(random);
                for (var s : village.shops()) {
                    var page = s.today();
                    for (var f : catalog.foods()) {
                        double meals = page.unitsSold().getOrDefault(f.id(), 0) * f.meals();
                        eaten += Math.round(meals * 100);
                        if (DefaultCatalog.isFish(f.id())) {
                            fish += Math.round(meals * 100);
                            lost += page.spoiledCount(f.id());
                        }
                    }
                }
                events.addAll(life.evening(d, report, false, random));
                r.afterEvening("v" + i, d);
                for (LifeEvent e : events) {
                    switch (e.kind()) {
                        case GREW_UP, CAME_TO_LIVE -> takeTrade(village, e.who(), random);
                        case LEFT -> left++;
                        case EXODUS -> exodus++;
                        case STORE_BROKE -> broke++;
                        default -> { }
                    }
                }
                hungry += report.hungry();
                if (i == 0) hungryHit += report.hungry();
            }
        }
        for (Village v : villages) {
            farmers += v.villagers().stream().filter(x -> x.profession().id().equals("minecraft:farmer")).mapToLong(x -> x.purse()).average().orElse(0) / villages.size();
            others += v.villagers().stream().filter(x -> !x.profession().id().equals("minecraft:farmer")).mapToLong(x -> x.purse()).average().orElse(0) / villages.size();
        }
        int adults = villages.stream().mapToInt(v -> v.villagers().size()).sum();
        int smallest = villages.stream().mapToInt(v -> v.villagers().size()).min().orElse(0);
        return new Result(hungry / days, hungryHit / days, adults, villages.get(0).villagers().size(), smallest, left,
                r.movers(), exodus, r.traded(), broke, fish / (double) Math.max(1, eaten), farmers, others, fishers,
                lost / (double) days);
    }

    private static void takeTrade(Village village, java.util.UUID who, Random random) {
        long farmers = village.villagers().stream().filter(v -> v.profession().id().equals("minecraft:farmer")).count();
        String[] others = {"fisherman", "librarian", "cleric", "mason", "fletcher", "shepherd", "none"};
        village.changeTrade(who, "minecraft:" + (farmers * 6 < village.villagers().size() ? "farmer"
                : others[random.nextInt(others.length)]));
    }
}
