package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.Standing;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * A player who comes to live in a village (DESIGN.md 6, "El jugador como vecino"): how long until they are a
 * neighbour, and an honoured one, doing errands more or less often?
 */
public final class NeighbourScenario {
    /** @param neighbourDay day they got the letter of a neighbour, or -1; honouredDay the same for the honour */
    public record Result(String name, int neighbourDay, int honouredDay, double fame60, double fameEnd, int errands,
                         int failed, long earned) {}

    private final String name;
    private final Map<String, Integer> trades;
    private int days = 120;
    /** An errand every this many days; 0 for none. */
    private int errandEvery = 1;
    /** One errand of every this many is left undone; 0 for none. */
    private int failEvery;
    private boolean buys = true;
    /** Share of the grown-ups by the campfire on the nights the player goes; 0 if they never go. */
    private double campfire;
    private long seed = 42;

    public NeighbourScenario(String name, Map<String, Integer> trades) {
        this.name = name;
        this.trades = trades;
    }

    public NeighbourScenario days(int days) { this.days = days; return this; }
    public NeighbourScenario errandEvery(int every) { this.errandEvery = every; return this; }
    public NeighbourScenario failEvery(int every) { this.failEvery = every; return this; }
    public NeighbourScenario noShopping() { this.buys = false; return this; }
    /** The player sits by the fire every night with this share of the village (DESIGN.md 6). */
    public NeighbourScenario campfire(double share) { this.campfire = share; return this; }
    public NeighbourScenario seed(long seed) { this.seed = seed; return this; }

    public Result run(Catalog catalog, Tuning tuning, LifeTuning lifeTuning) {
        Random random = new Random(seed);
        Village village = Scenario.buildVillage(catalog, tuning, random, trades);
        VillageLife life = new VillageLife(village, catalog, lifeTuning, Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(village.villagers().size() + 4);
        Standing standing = life.standing();
        UUID player = new UUID(seed, 7);
        int neighbour = -1, honoured = -1, errands = 0, failed = 0;
        long earned = 0;
        double fame60 = 0;
        for (int d = 1; d <= days; d++) {
            life.morning(d, random);
            List<LocalStore> stores = new ArrayList<>(life.stores().all());
            if (buys && !stores.isEmpty()) {
                LocalStore s = stores.get(random.nextInt(stores.size()));
                if (!s.isForSale()) standing.bought(player, s.keeper());
            }
            if (errandEvery > 0 && d % errandEvery == 0 && standing.errandOf(player).isEmpty()) {
                for (LocalStore s : stores) {
                    Optional<Standing.Errand> e = standing.offerOf(d, s.id());
                    if (e.isEmpty() || !standing.take(d, player, e.get().id())) continue;
                    errands++;
                    if (failEvery > 0 && errands % failEvery == 0) {
                        failed++; // left to run out of time
                    } else {
                        earned += standing.done(d, player).orElse(0L);
                    }
                    break;
                }
            }
            life.evening(d, village.simulateDay(random), true, random);
            if (campfire > 0) {
                List<UUID> all = new ArrayList<>(village.villagers().stream().map(v -> v.id()).toList());
                java.util.Collections.shuffle(all, random);
                life.campfire(d, player, all.subList(0, (int) Math.round(all.size() * campfire)));
            }
            if (standing.askForLetter(d, player).isPresent()) {
                if (standing.level(player) == Standing.Level.NEIGHBOUR) neighbour = d;
                if (standing.level(player) == Standing.Level.HONOURED) honoured = d;
            }
            if (d == 60) fame60 = standing.fame(player);
        }
        return new Result(name, neighbour, honoured, fame60, standing.fame(player), errands, failed, earned);
    }
}
