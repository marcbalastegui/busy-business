package io.github.marcbalastegui.busybusiness.core.producer;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.ProducerType;
import io.github.marcbalastegui.busybusiness.core.save.ProducersState;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToLongFunction;
import java.util.random.RandomGenerator;

/**
 * The producer companies of a village (DESIGN.md 5): at most one of each kind. They sell through the same supply
 * contracts as single villagers; {@code Suppliers} calls in here for what they can make, their breakdowns and their
 * money. What they earn pays their raw material first and is then shared among their workers.
 */
public final class Producers {
    /** Names to choose from for each kind of company. */
    public static final int NAMES = 10;
    /** What the town hall buys for its works. */
    public static final String WORKS_MATERIAL = "minecraft:cobblestone";

    public enum Event { BREAKDOWN_AHEAD, BREAKDOWN, BREAKDOWN_OVER, CLOSED }

    public record Happening(UUID company, Event event) {}

    private final Village village;
    private final Catalog catalog;
    private final ProducerTuning tuning;
    private final List<ProducerCompany> companies = new ArrayList<>();
    /** Set by the suppliers: units a day promised in contracts, and today's price for a business. */
    private ToDoubleBiFunction<UUID, String> promised = (company, good) -> 0;
    private ToLongFunction<String> price;
    private int today;
    private java.util.function.IntPredicate holiday = d -> false;
    private double inputUsedToday;
    private long worksSales;

    public Producers(Village village, Catalog catalog, ProducerTuning tuning) {
        this.village = village;
        this.catalog = catalog;
        this.tuning = tuning;
        this.price = good -> catalog.good(good).baseValue();
        village.setWorksSupplier(this::sellForWorks);
    }

    /** Wires them to the village's contracts; called by {@code Suppliers}. */
    public void connect(ToDoubleBiFunction<UUID, String> promised, ToLongFunction<String> price) {
        this.promised = promised;
        this.price = price;
    }

    public ProducerTuning tuning() { return tuning; }
    public List<ProducerCompany> companies() { return Collections.unmodifiableList(companies); }
    /** What the town hall has spent on stone since the village was loaded, in cents (for the simulator). */
    public long worksSales() { return worksSales; }

    public Optional<ProducerCompany> company(UUID id) {
        return companies.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    public Optional<ProducerCompany> ofType(String typeId) {
        return companies.stream().filter(c -> c.type().id().equals(typeId)).findFirst();
    }

    // ---------------------------------------------------------------- founding

    /** Whether the village is big enough, has no such company yet and has people to work in it. */
    public boolean canFound(String typeId) { return canFound(typeId, id -> true); }

    /** Whether one could be founded with those {@code canWork} accepts. */
    public boolean canFound(String typeId, Predicate<UUID> canWork) {
        return catalog.producerType(typeId).isPresent() && ofType(typeId).isEmpty()
                && village.villagers().size() >= tuning.bigVillage() && jobless(canWork).size() >= tuning.minWorkers();
    }

    /**
     * The company the town hall founds today, if the village has grown enough: one it does not have, some time after
     * the last one opened. One that needs raw material waits until the village has who makes it.
     *
     * @param standing types whose building already stands, with or without a company in it
     * @param canWork  who can be taken on, among the villagers without a trade
     */
    public Optional<String> nextToFound(int day, Collection<String> standing, Predicate<UUID> canWork,
                                        RandomGenerator random) {
        if (companies.stream().anyMatch(c -> day - c.foundedDay() < tuning.foundingWait())) return Optional.empty();
        List<String> types = catalog.producerTypes().stream()
                .filter(t -> !standing.contains(t.id()) && canFound(t.id(), canWork))
                .filter(t -> t.input() == null || maker(t.input().goodId()).isPresent())
                .map(ProducerType::id).toList();
        return types.isEmpty() ? Optional.empty() : Optional.of(types.get(random.nextInt(types.size())));
    }

    /**
     * Founds a company with villagers without a trade. It takes between the minimum and the maximum of workers,
     * and beyond the minimum it leaves two jobless villagers for other businesses to hire.
     */
    public ProducerCompany found(String typeId, int day, RandomGenerator random) {
        return found(typeId, day, id -> true, random);
    }

    /** The same, taking on only those {@code canWork} accepts. */
    public ProducerCompany found(String typeId, int day, Predicate<UUID> canWork, RandomGenerator random) {
        if (!canFound(typeId, canWork)) throw new IllegalArgumentException("Cannot found a " + typeId + " here");
        List<UUID> free = jobless(canWork);
        int workers = Math.max(tuning.minWorkers(), Math.min(tuning.maxWorkers(), free.size() - 2));
        ProducerCompany c = open(new UUID(random.nextLong(), random.nextLong()), typeId, random.nextInt(NAMES), day);
        free.subList(0, workers).forEach(id -> village.changeTrade(id, c.type().professionId()));
        return c;
    }

    /** Registers a company whose workers have their trade already (a building generated with its people). */
    public ProducerCompany open(UUID id, String typeId, int nameIndex, int day) {
        ProducerType type = catalog.producerType(typeId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown producer type " + typeId));
        if (ofType(typeId).isPresent()) throw new IllegalArgumentException("The village has a " + typeId + " already");
        ProducerCompany c = new ProducerCompany(id, type, nameIndex, day);
        companies.add(c);
        return c;
    }

    private List<UUID> jobless(Predicate<UUID> canWork) {
        return village.villagers().stream()
                .filter(v -> v.profession().id().equals(Village.JOBLESS) && v.employer() == null)
                .map(Villager::id).filter(canWork).toList();
    }

    // ---------------------------------------------------------------- what they can make

    public List<Villager> workers(ProducerCompany c) {
        return village.villagers().stream()
                .filter(v -> v.profession().id().equals(c.type().professionId()) && !v.worksFullTime())
                .limit(tuning.maxWorkers()).toList();
    }

    /** Which days are holidays: nobody works and the companies make nothing (DESIGN.md 6, Marc 17 Dec). */
    public void setHoliday(java.util.function.IntPredicate holiday) { this.holiday = holiday; }

    /** Whether nobody works today. */
    public boolean isHoliday() { return holiday.test(today); }

    public boolean inBreakdown(ProducerCompany c) {
        return c.breakdownStart >= 0 && today >= c.breakdownStart
                && today < c.breakdownStart + tuning.breakdownDays();
    }

    /** Breaks down today, announced or not, or is mended at once: to try it out. Returns whether it is broken now. */
    public boolean breakDown(ProducerCompany c, boolean broken) {
        c.breakdownStart = broken ? today : -1;
        return inBreakdown(c);
    }

    /** Units a day it makes when all goes well: what it can commit to in contracts. */
    public double capacity(ProducerCompany c, String goodId) { return output(c, goodId, false); }

    /** Units it can make today: nothing in a breakdown, less if its raw material is short. */
    public double outputToday(ProducerCompany c, String goodId) { return output(c, goodId, true); }

    private double output(ProducerCompany c, String goodId, boolean now) {
        if (now && (inBreakdown(c) || holiday.test(today))) return 0;
        double full = c.type().output(goodId).map(o -> o.unitsPerWorker() * workers(c).size()).orElse(0.0);
        ProducerType.Input input = c.type().input();
        if (input == null || full == 0) return full;
        double inside = maker(input.goodId())
                .map(m -> Math.max(0, output(m, input.goodId(), now) - promised.applyAsDouble(m.id(), input.goodId())))
                .orElse(0.0);
        return Math.min(full, inside / input.perUnit() + full * tuning.outsideInput());
    }

    /** Units a day it can still promise to somebody else. */
    public double freeCapacity(ProducerCompany c, String goodId) {
        return Math.max(0, capacity(c, goodId) - promised.applyAsDouble(c.id(), goodId) - reserved(c, goodId));
    }

    /** What the village's other companies need of this good for the contracts they have already signed. */
    private double reserved(ProducerCompany maker, String goodId) {
        double needed = 0;
        for (ProducerCompany c : companies) {
            ProducerType.Input input = c.type().input();
            if (input == null || c == maker || !input.goodId().equals(goodId)) continue;
            for (ProducerType.Output o : c.type().outputs()) {
                double outside = o.unitsPerWorker() * workers(c).size() * tuning.outsideInput();
                needed += Math.max(0, promised.applyAsDouble(c.id(), o.goodId()) - outside) * input.perUnit();
            }
        }
        return needed;
    }

    private Optional<ProducerCompany> maker(String goodId) {
        return companies.stream().filter(c -> c.type().output(goodId).isPresent()).findFirst();
    }

    // ---------------------------------------------------------------- the day

    /** Dawn: breakdowns are announced, start and end; a company nobody works in closes after a while. */
    public List<Happening> morning(int day, RandomGenerator random) {
        today = day;
        inputUsedToday = 0;
        List<Happening> out = new ArrayList<>();
        for (ProducerCompany c : List.copyOf(companies)) {
            c.emptyDays = workers(c).isEmpty() ? c.emptyDays + 1 : 0;
            if (c.emptyDays >= tuning.closeAfterEmptyDays()) {
                companies.remove(c);
                out.add(new Happening(c.id(), Event.CLOSED));
                continue;
            }
            if (c.breakdownStart < 0) {
                if (random.nextDouble() < tuning.breakdownChance()) {
                    c.breakdownStart = today + tuning.breakdownNotice();
                    out.add(new Happening(c.id(), Event.BREAKDOWN_AHEAD));
                }
            } else if (day == c.breakdownStart) {
                out.add(new Happening(c.id(), Event.BREAKDOWN));
            } else if (day >= c.breakdownStart + tuning.breakdownDays()) {
                c.breakdownStart = -1;
                out.add(new Happening(c.id(), Event.BREAKDOWN_OVER));
            }
        }
        return out;
    }

    /** It delivered these units today: the raw material they took is owed to whoever supplied it. */
    public void recordMade(ProducerCompany c, int units) {
        ProducerType.Input input = c.type().input();
        if (input == null || units <= 0) return;
        double needed = units * input.perUnit();
        double inside = maker(input.goodId())
                .map(m -> Math.max(0, outputToday(m, input.goodId())
                        - promised.applyAsDouble(m.id(), input.goodId()) - inputUsedToday))
                .orElse(0.0);
        double fromVillage = Math.min(needed, inside);
        inputUsedToday += fromVillage;
        c.owedInside += Math.round(fromVillage * price.applyAsLong(input.goodId()));
        // From outside it costs the full price, not the one for businesses, and that money leaves the village.
        c.owedOutside += Math.round((needed - fromVillage) * catalog.good(input.goodId()).baseValue());
    }

    /** A customer's money: raw material first, then shared among the workers (taxed like any income). */
    public void receive(ProducerCompany c, long cents) {
        long outside = Math.min(cents, c.owedOutside);
        c.owedOutside -= outside;
        long inside = Math.min(cents - outside, c.owedInside);
        c.owedInside -= inside;
        if (inside > 0) {
            maker(c.type().input().goodId())
                    .ifPresentOrElse(m -> share(m, inside), () -> village.addToTreasury(inside));
        }
        share(c, cents - outside - inside);
    }

    private void share(ProducerCompany c, long cents) {
        List<Villager> workers = workers(c);
        if (workers.isEmpty()) {
            village.addToTreasury(cents);
            return;
        }
        long each = cents / workers.size();
        long left = cents % workers.size();
        for (Villager w : workers) village.payVillager(w.id(), each + (left-- > 0 ? 1 : 0), Diary.Kind.WAGE);
    }

    /** The town hall buys stone for its works: what the quarry has not promised, as far as the money goes. */
    private void sellForWorks(long budget) {
        Optional<ProducerCompany> quarry = maker(WORKS_MATERIAL);
        if (quarry.isEmpty()) return;
        long unit = price.applyAsLong(WORKS_MATERIAL);
        long free = (long) Math.floor(Math.max(0, outputToday(quarry.get(), WORKS_MATERIAL)
                - promised.applyAsDouble(quarry.get().id(), WORKS_MATERIAL)));
        long cost = Math.min(free, budget / unit) * unit;
        if (cost <= 0) return;
        worksSales += cost;
        share(quarry.get(), cost);
    }

    // ---------------------------------------------------------------- saving

    public ProducersState snapshot() {
        return new ProducersState(today, companies.stream().map(ProducerCompany::snapshot).toList());
    }

    /** Replaces the companies with saved ones. A kind the catalogue no longer has is dropped. */
    public void restore(ProducersState s) {
        companies.clear();
        today = s.day();
        for (ProducersState.CompanyState c : s.companies()) {
            catalog.producerType(c.type()).ifPresent(t -> companies.add(ProducerCompany.restore(c, t)));
        }
    }
}
