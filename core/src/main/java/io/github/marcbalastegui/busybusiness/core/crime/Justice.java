package io.github.marcbalastegui.busybusiness.core.crime;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.Standing;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Crime and punishment in a village (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec).
 * <ul>
 *   <li><b>Players</b>: the Minecraft layer says what they did and who saw it; here it is decided whether it is a
 *   fine or the cells, and who thinks worse of them. Who escapes is wanted until they pay the fine twice over.</li>
 *   <li><b>Villager thieves</b>: at night the hungry, and a few by character, steal from the tills and storerooms of
 *   the shops (the player's and the neighbours'). Some are seen and pay as a player would; the rest keep what they
 *   took until the exclusive magnifier catches them.</li>
 * </ul>
 */
public final class Justice {
    public enum Outcome { UNSEEN, FINE, JAIL }

    /**
     * What follows a crime.
     *
     * @param fine       what is owed (for the cells too: it is what escaping doubles)
     * @param confiscate whether the player's pockets are emptied (a grave crime)
     * @param firm       the cells, and no money mends it
     */
    public record Verdict(Outcome outcome, long fine, boolean confiscate, boolean firm) {
        static final Verdict UNSEEN = new Verdict(Outcome.UNSEEN, 0, false, false);
    }

    /**
     * A theft by a villager.
     *
     * @param good   the good taken, or null if it was money from the till
     * @param cents  the money taken, or the goods' worth at the fair price
     * @param caught whether it has been dealt with (seen at the time, or caught with the magnifier later)
     */
    public record Theft(int day, UUID thief, UUID shop, String good, int units, long cents, boolean caught) {
        Theft solved() { return new Theft(day, thief, shop, good, units, cents, true); }
    }

    /**
     * Fake emeralds somebody was paid with, until they look at them closely.
     *
     * @param due    the night they are found out
     * @param keeper who was paid (null if it was nobody of the village)
     * @param shop   the till they are in (null if none)
     */
    public record Fakes(int due, UUID player, UUID keeper, UUID shop, int units) {}

    /**
     * A delivery signed with a fake seal in the name of somebody's store (DESIGN.md 6, paso 8; Marc, 18 Dec): the
     * producer hands the goods to the player and the store pays, until it is found out.
     *
     * @param due     the night it is found out
     * @param daily   units a day
     * @param paid    what the store has paid so far, in cents
     * @param waiting units the producer keeps for the player
     */
    public record Forged(int due, UUID player, UUID keeper, UUID store, UUID producer, String good, int daily, long paid,
                         int waiting) {}

    /** Days a theft dealt with is remembered (for the shop's books), and an unsolved one whose thief is gone. */
    private static final int KEEP_CAUGHT = 28, KEEP_UNSOLVED = 112;

    private CrimeTuning tuning;
    private final Village village;
    private final Catalog catalog;
    private final Standing standing;
    private final Chronicle chronicle;
    private final Supplier<Map<UUID, Person>> people;
    /** The store a villager keeps, if any: they do not steal from their own. */
    private final Function<UUID, Optional<UUID>> ownStore;
    /** "Alba Trigal's store", or the shop's name, for the chronicle. */
    private final Function<UUID, String> storeName;
    private final IntUnaryOperator date;

    /** Of the times a player has hurt somebody here, one in so many is the cells and not a fine. */
    public static final int ASSAULTS_TO_JAIL = 5;

    private final Map<UUID, Integer> offences = new HashMap<>();
    private final Map<UUID, Integer> assaults = new HashMap<>();
    private final Map<UUID, Long> wanted = new HashMap<>();
    private final List<Theft> thefts = new ArrayList<>();
    /** Villagers in the cells, and the last day they spend there. */
    private final Map<UUID, Integer> jailed = new HashMap<>();
    private final List<Fakes> fakes = new ArrayList<>();
    /** Those found out since the layer last asked (not saved: what is owed is). */
    private final List<Fakes> found = new ArrayList<>();
    private final List<Forged> forged = new ArrayList<>();
    private final List<Forged> foundForged = new ArrayList<>();
    /** No villager steals up to this night (they were woken by the bell). */
    private int quietUntil = -1;
    /** The name of somebody who steals here and is no neighbour (a vagrant), for the chronicle. */
    private Function<UUID, String> strangers = id -> "";

    public Justice(CrimeTuning tuning, Village village, Catalog catalog, Standing standing, Chronicle chronicle,
                   Supplier<Map<UUID, Person>> people, Function<UUID, Optional<UUID>> ownStore,
                   Function<UUID, String> storeName, IntUnaryOperator date) {
        this.tuning = tuning;
        this.village = village;
        this.catalog = catalog;
        this.standing = standing;
        this.chronicle = chronicle;
        this.people = people;
        this.ownStore = ownStore;
        this.storeName = storeName;
        this.date = date;
    }

    public CrimeTuning tuning() { return tuning; }

    public void setTuning(CrimeTuning tuning) { this.tuning = tuning; }

    // ---------------------------------------------------------------- players

    /**
     * A player did something. Unseen, nothing happens. Seen, those who saw it think worse of them (and tell it), and
     * it is a fine the first time; the cells if it happens again or is grave. Hurting villagers goes by itself: a fine
     * each time, and the fifth the cells, pay or not (Marc, 25 Dec).
     *
     * @param stolen     the worth of what was taken, in cents (0 for what is not a theft)
     * @param witnesses  the villagers who saw it (the layer: awake grown-ups within sight)
     * @param golem      whether an iron golem saw it
     */
    public Verdict report(int day, UUID player, Crime crime, long stolen, Collection<UUID> witnesses, boolean golem) {
        if (witnesses.isEmpty() && !golem) return Verdict.UNSEEN;
        if (crime.isMinor()) {
            standing.deed(day, player, witnesses, tuning.witnessOpinion() / 5);
            return new Verdict(Outcome.FINE, tuning.fineBase() / 5, false, false);
        }
        standing.deed(day, player, witnesses, tuning.witnessOpinion());
        if (crime.isGrave()) standing.travelsWhole(player, tuning.witnessOpinion());
        caught.accept(day, player);
        int times = offences.merge(player, 1, Integer::sum);
        long fine = tuning.fine(stolen);
        boolean firm = crime.isGrave();
        if (crime == Crime.ASSAULT) { // blows have their own count: each is fined, and one in so many is the cells
            firm = assaults.merge(player, 1, Integer::sum) % ASSAULTS_TO_JAIL == 0;
            if (!firm) return new Verdict(Outcome.FINE, fine, false, false);
        }
        if (firm || times > 1) {
            chronicle.player(date.applyAsInt(day), Chronicle.Kind.PLAYER_JAILED, player);
            return new Verdict(Outcome.JAIL, fine, crime.isGrave(), firm);
        }
        return new Verdict(Outcome.FINE, fine, false, false);
    }

    /** How many times the player has been caught here. */
    public int offences(UUID player) { return offences.getOrDefault(player, 0); }

    /** The fine paid goes to the village's treasury. */
    public void finePaid(long cents) { if (cents > 0) village.addToTreasury(cents); }

    /** What it costs to get out of the cells at once. */
    public long bail() { return tuning.bail(); }

    /** No debt goes over this: whatever goes wrong, it never grows without end. */
    public static final long MOST_OWED = io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(1000);

    /** The player cannot pay, or it is grave: they owe the fine, and the golems come for them. */
    public void charge(UUID player, long fine) {
        wanted.merge(player, Math.min(MOST_OWED, Math.max(fine, tuning.fineBase())), (a, b) -> Math.min(MOST_OWED, a + b));
    }

    /** No longer wanted, without paying: they are in the cells, or died. Returns what they owed (nobody was paid). */
    public long dropped(UUID player) {
        Long owed = wanted.remove(player);
        return owed == null ? 0 : owed;
    }

    /** As if they had never done anything here. */
    public void pardon(UUID player) {
        wanted.remove(player);
        offences.remove(player);
        assaults.remove(player);
    }

    /** The player broke out of the cells: wanted here until they pay the fine twice over. */
    public void escaped(int day, UUID player, long fine) {
        wanted.put(player, Math.min(MOST_OWED, Math.round(Math.max(fine, tuning.fineBase()) * tuning.wantedFactor())));
        chronicle.player(date.applyAsInt(day), Chronicle.Kind.PLAYER_ESCAPED, player);
    }

    public boolean isWanted(UUID player) { return wanted.containsKey(player); }

    /** What the player owes to stop being wanted. */
    public Optional<Long> owed(UUID player) { return Optional.ofNullable(wanted.get(player)); }

    /** They paid at the town hall: no longer wanted. */
    public void settled(UUID player) {
        Long owed = wanted.remove(player);
        if (owed != null) village.addToTreasury(owed);
    }

    /** The player paid with fake emeralds; in some days they are found out (DESIGN.md 6, paso 8). */
    public void passFakes(int day, UUID player, UUID keeper, UUID shop, int units, int days) {
        if (units > 0) fakes.add(new Fakes(day + Math.max(1, days), player, keeper, shop, units));
    }

    /**
     * The fakes found out tonight: they are worth nothing, so they leave the till; who was paid thinks worse of the
     * player (and tells it), and the player owes the fine for that theft until they pay it.
     */
    private void findFakes(int day) {
        for (Fakes f : List.copyOf(fakes)) {
            if (f.due() > day) continue;
            fakes.remove(f);
            long worth = f.units() * io.github.marcbalastegui.busybusiness.core.econ.Money.SCALE;
            if (f.shop() != null) village.shops().stream().filter(s -> s.id().equals(f.shop())).findFirst()
                    .ifPresent(s -> s.takeFromTill(Math.min(worth, s.till())));
            if (f.keeper() != null) standing.deed(day, f.player(), List.of(f.keeper()), tuning.witnessOpinion());
            caught.accept(day, f.player());
            offences.merge(f.player(), 1, Integer::sum);
            wanted.merge(f.player(), tuning.fine(worth), Long::sum);
            found.add(f);
        }
    }

    /** The fakes found out since last asked, to tell who paid with them. */
    public List<Fakes> takeFound() {
        List<Fakes> out = List.copyOf(found);
        found.clear();
        return out;
    }

    /** The player signs with a fake seal: {@code daily} units every night from now, found out in {@code days}. */
    public void forge(int day, UUID player, UUID keeper, UUID store, UUID producer, String good, int daily, int days) {
        if (daily > 0) forged.add(new Forged(day + Math.max(1, days), player, keeper, store, producer, good, daily, 0, 0));
    }

    /** The orders signed with a fake seal that nobody has found out yet. */
    public List<Forged> forged() { return List.copyOf(forged); }

    /** Units a day this producer gives away under a fake seal: it cannot promise them to anybody else. */
    public double pledged(UUID producer, String good) {
        return forged.stream().filter(f -> f.producer().equals(producer) && f.good().equals(good)).mapToInt(Forged::daily).sum();
    }

    /** The player takes up to {@code units} of what waits for them in this order. Returns what they took. */
    public int takeForged(Forged order, int units) {
        int i = forged.indexOf(order);
        if (i < 0) return 0;
        int n = Math.max(0, Math.min(units, order.waiting()));
        forged.set(i, new Forged(order.due(), order.player(), order.keeper(), order.store(), order.producer(), order.good(),
                order.daily(), order.paid(), order.waiting() - n));
        return n;
    }

    /** Each night: what the store can pay is delivered, or the fraud comes to light. */
    private void forgedNight(int day) {
        for (Forged f : List.copyOf(forged)) {
            Optional<Shop> store = village.shops().stream().filter(s -> s.id().equals(f.store())).findFirst();
            if (f.due() <= day || store.isEmpty() || village.villager(f.producer()).isEmpty()) {
                forged.remove(f);
                if (f.paid() > 0) {
                    if (f.keeper() != null) standing.deed(day, f.player(), List.of(f.keeper()), tuning.witnessOpinion());
                    caught.accept(day, f.player());
                    offences.merge(f.player(), 1, Integer::sum);
                    wanted.merge(f.player(), tuning.fine(f.paid()), Long::sum);
                }
                foundForged.add(f);
                continue;
            }
            long each = Math.max(1, village.fairPrice(f.good()));
            int units = (int) Math.min(f.daily(), store.get().till() / each);
            if (units <= 0 || !store.get().takeFromTill(units * each)) continue;
            village.pocket(f.producer(), units * each);
            forged.set(forged.indexOf(f), new Forged(f.due(), f.player(), f.keeper(), f.store(), f.producer(), f.good(),
                    f.daily(), f.paid() + units * each, f.waiting() + units));
        }
    }

    /** The false orders that ended since last asked: {@code paid} 0 if the store never paid (nobody found out). */
    public List<Forged> takeFoundForged() {
        List<Forged> out = List.copyOf(foundForged);
        foundForged.clear();
        return out;
    }

    // ---------------------------------------------------------------- villager thieves

    /** Nobody here steals up to this night. */
    public void quiet(int untilDay) { quietUntil = Math.max(quietUntil, untilDay); }

    public void setStrangers(Function<UUID, String> strangers) { this.strangers = strangers; }

    /** Somebody who is no neighbour takes food from a store in the night. */
    public Optional<Theft> takeFood(int day, UUID who, RandomGenerator random) {
        if (day <= quietUntil) return Optional.empty();
        List<Shop> shops = village.shops().stream()
                .filter(s -> catalog.foods().stream().anyMatch(f -> s.stockOf(f.id()) > 0)).toList();
        if (shops.isEmpty()) return Optional.empty();
        Shop shop = shops.get(random.nextInt(shops.size()));
        String good = catalog.foods().stream().map(f -> f.id()).filter(g -> shop.stockOf(g) > 0).findFirst().orElseThrow();
        int units = shop.remove(good, Math.min(3, shop.stockOf(good)));
        Theft t = new Theft(day, who, shop.id(), good, units, units * village.fairPrice(good), false);
        thefts.add(t);
        return Optional.of(t);
    }

    /** Whether this villager steals by character, not only from hunger (fixed for each one). */
    public boolean thiefByCharacter(UUID villager) {
        long h = villager.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ villager.getLeastSignificantBits();
        return Math.floorMod(h, 10_000) < tuning.thiefShare() * 10_000;
    }

    /** Whether the villager is in the cells today (they do not work). */
    public boolean isJailed(UUID villager, int day) {
        Integer until = jailed.get(villager);
        return until != null && day <= until;
    }

    /** Somebody was caught (the government hears of it: a mayor caught means an early vote). */
    private java.util.function.BiConsumer<Integer, UUID> caught = (d, who) -> { };
    /** How much the villager thieves go out: less under the curfew. */
    private double curfew = 1;

    public void onCaught(java.util.function.BiConsumer<Integer, UUID> caught) { this.caught = caught; }
    public void setCurfew(double factor) { this.curfew = Math.max(0, factor); }

    /** At night: who steals, from where, and whether somebody saw it. */
    public void night(int day, RandomGenerator random) {
        jailed.values().removeIf(until -> until < day);
        findFakes(day);
        forgedNight(day);
        if (day <= quietUntil) return;
        for (Person p : List.copyOf(people.get().values())) {
            if (p.isChild() || isJailed(p.id(), day) || village.villager(p.id()).isEmpty()) continue;
            boolean hungry = p.hunger() >= tuning.hungerToSteal();
            boolean byCharacter = thiefByCharacter(p.id());
            double chance = (hungry ? tuning.hungryChance() : byCharacter ? tuning.thiefChance() : 0) * curfew;
            if (chance <= 0 || random.nextDouble() >= chance) continue;
            steal(day, p, hungry, random).ifPresent(t -> {
                if (random.nextDouble() < tuning.caughtChance()) seen(day, t);
            });
        }
        int today = day;
        thefts.removeIf(t -> t.caught() ? today - t.day() > KEEP_CAUGHT
                : today - t.day() > KEEP_UNSOLVED && village.villager(t.thief()).isEmpty());
    }

    private Optional<Theft> steal(int day, Person p, boolean hungry, RandomGenerator random) {
        Optional<UUID> own = ownStore.apply(p.id());
        List<Shop> shops = village.shops().stream()
                .filter(s -> own.map(o -> !o.equals(s.id())).orElse(true))
                .filter(s -> s.till() > 0 || !s.storedGoods().isEmpty())
                .toList();
        if (shops.isEmpty()) return Optional.empty();
        Shop shop = shops.get(random.nextInt(shops.size()));
        // The hungry take food if there is any; the rest, money.
        Optional<String> food = catalog.foods().stream().map(f -> f.id()).filter(g -> shop.stockOf(g) > 0).findFirst();
        Theft t;
        if (hungry && food.isPresent() || shop.till() <= 0) {
            String good = food.orElseGet(() -> shop.storedGoods().stream().filter(g -> shop.stockOf(g) > 0)
                    .findFirst().orElse(null));
            if (good == null) return Optional.empty();
            int units = shop.remove(good, Math.min(tuning.goodsCap(), shop.stockOf(good)));
            if (units <= 0) return Optional.empty();
            village.carryHome(p.id(), good, units);
            t = new Theft(day, p.id(), shop.id(), good, units, units * village.fairPrice(good), false);
        } else {
            long cents = Math.min(tuning.tillCap(), Math.max(1, Math.round(shop.till() * tuning.tillShare())));
            cents = Math.min(cents, shop.till());
            if (cents <= 0 || !shop.takeFromTill(cents)) return Optional.empty();
            village.pocket(p.id(), cents);
            t = new Theft(day, p.id(), shop.id(), null, 0, cents, false);
        }
        thefts.add(t);
        return Optional.of(t);
    }

    /** Somebody saw the thief: what was taken goes back, and the thief pays the fine or goes to the cells. */
    private void seen(int day, Theft t) {
        recover(t);
        long fine = tuning.fine(t.cents());
        long paid = village.takeFromPurse(t.thief(), fine);
        village.addToTreasury(paid);
        if (paid < fine) jailed.put(t.thief(), day + tuning.jailDays());
        mark(t, day);
    }

    /** Gives back what was taken. Whatever the thief no longer has, the village makes good (Marc: it is recovered). */
    private void recover(Theft t) {
        Optional<Shop> shop = village.shops().stream().filter(s -> s.id().equals(t.shop())).findFirst();
        if (shop.isEmpty()) return;
        if (t.good() == null) {
            long back = village.takeFromPurse(t.thief(), t.cents());
            if (back < t.cents()) village.takeFromTreasury(Math.min(village.treasury(), t.cents() - back));
            shop.get().addToTill(t.cents());
        } else {
            shop.get().stock(t.good(), t.units());
        }
    }

    private void mark(Theft t, int day) {
        thefts.replaceAll(x -> x == t ? t.solved() : x);
        Person thief = people.get().get(t.thief());
        chronicle.write(date.applyAsInt(day), Chronicle.Kind.THIEF_CAUGHT, t.thief(), thief == null ? strangers.apply(t.thief()) : thief.name(),
                storeName.apply(t.shop()), "");
    }

    /** Thefts nobody has dealt with yet, by this villager: the exclusive magnifier marks them. */
    public List<Theft> unsolved(UUID thief) {
        return thefts.stream().filter(t -> !t.caught() && t.thief().equals(thief)).toList();
    }

    /** Whether the exclusive magnifier marks this villager as a thief. */
    public boolean isThief(UUID villager) { return !unsolved(villager).isEmpty(); }

    /**
     * The player caught a thief with the exclusive magnifier: everything they took goes back to its shops. No fine
     * (being found out in front of the village is enough). Returns what went back.
     */
    public List<Theft> catchThief(int day, UUID thief) {
        List<Theft> found = unsolved(thief);
        for (Theft t : found) {
            recover(t);
            mark(t, day);
        }
        return found;
    }

    /** The thefts from one shop since this day (for its books). */
    public List<Theft> theftsFrom(UUID shop, int sinceDay) {
        return thefts.stream().filter(t -> t.shop().equals(shop) && t.day() >= sinceDay).toList();
    }

    public List<Theft> thefts() { return Collections.unmodifiableList(thefts); }

    // ---------------------------------------------------------------- saving

    public JusticeState snapshot() {
        Map<String, Integer> o = new HashMap<>();
        offences.forEach((k, v) -> o.put(k.toString(), v));
        Map<String, Integer> a = new HashMap<>();
        assaults.forEach((k, v) -> a.put(k.toString(), v));
        Map<String, Long> w = new HashMap<>();
        wanted.forEach((k, v) -> w.put(k.toString(), v));
        Map<String, Integer> j = new HashMap<>();
        jailed.forEach((k, v) -> j.put(k.toString(), v));
        return new JusticeState(o, w, List.copyOf(thefts), j, List.copyOf(fakes), List.copyOf(forged), quietUntil, a);
    }

    public void restore(JusticeState s) {
        offences.clear();
        assaults.clear();
        wanted.clear();
        thefts.clear();
        jailed.clear();
        fakes.clear();
        found.clear();
        forged.clear();
        foundForged.clear();
        quietUntil = -1;
        if (s == null) return;
        if (s.offences() != null) s.offences().forEach((k, v) -> offences.put(UUID.fromString(k), v));
        if (s.assaults() != null) s.assaults().forEach((k, v) -> assaults.put(UUID.fromString(k), v));
        if (s.wanted() != null) s.wanted().forEach((k, v) -> wanted.put(UUID.fromString(k), v));
        if (s.thefts() != null) thefts.addAll(s.thefts());
        if (s.fakes() != null) fakes.addAll(s.fakes());
        if (s.forged() != null) forged.addAll(s.forged());
        if (s.quietUntil() != null) quietUntil = s.quietUntil();
        if (s.jailed() != null) s.jailed().forEach((k, v) -> jailed.put(UUID.fromString(k), v));
    }

    /** What is saved of a village's justice (a world from before has none). */
    public record JusticeState(Map<String, Integer> offences, Map<String, Long> wanted, List<Theft> thefts,
                               Map<String, Integer> jailed, List<Fakes> fakes, List<Forged> forged,
                               Integer quietUntil, Map<String, Integer> assaults) {}
}
