package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.save.EducationState;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * School and library (Marc, 31 Dec): the children go to school in the morning, for nothing, and the grown-ups to the library
 * after work, for a fee. Who knows more gets to the trades that pay best, and with those wages they put money aside for an
 * estate. The figures are a proposal.
 */
public final class Education {
    public enum Level { NONE, SCHOOL, LIBRARY }

    public static final String TEACHER = "busybusiness:teacher", LIBRARIAN = "minecraft:librarian";
    static final String NITWIT = "minecraft:nitwit";

    /** What each trade asks for; those that are not here, nothing. */
    private static final Map<String, Level> ASKS = new LinkedHashMap<>();
    /** The trades people change to by themselves. */
    private static final List<String> BETTER = List.of("minecraft:librarian", "minecraft:cleric", "minecraft:cartographer",
            "minecraft:toolsmith", "minecraft:weaponsmith", "minecraft:mason", "minecraft:fletcher", "minecraft:leatherworker",
            "minecraft:butcher");

    static {
        for (String t : BETTER) ASKS.put(t, Level.SCHOOL);
        for (String t : List.of("minecraft:librarian", "minecraft:cleric", "minecraft:cartographer", TEACHER, Hospital.DOCTOR,
                Hospital.APOTHECARY)) ASKS.put(t, Level.LIBRARY);
        for (String t : List.of(Hospital.NURSE, "busybusiness:clerk", "busybusiness:banker")) ASKS.put(t, Level.SCHOOL);
    }

    public static Level asks(String trade) { return ASKS.getOrDefault(trade, Level.NONE); }

    /** Something that came of it, for the village to note. */
    record Step(LifeEvent.Kind kind, Person who) {}

    private final Village village;
    private final Catalog catalog;
    private final Standing standing;
    private final Map<UUID, Person> people;
    /** Who is free to change trade: no company, no store, no office. */
    private final Predicate<Person> free;
    private final Predicate<Person> elder;
    private EducationTuning tuning = EducationTuning.defaults();
    private boolean school, library;
    /** The player who founded the library, if one did, and what they have to collect: half of its fees (Marc, 2 Jan). */
    private UUID founder;
    private long earned;
    /** What was given for it and the fees of the library: the teacher is paid out of this first. */
    private long fund;
    private final Map<UUID, Long> donors = new LinkedHashMap<>();
    /** Who was in class and who in the library on the last day. Not saved. */
    private final Set<UUID> inClass = new LinkedHashSet<>(), reading = new LinkedHashSet<>();

    Education(Village village, Catalog catalog, Standing standing, Map<UUID, Person> people, Predicate<Person> free, Predicate<Person> elder) {
        this.village = village;
        this.catalog = catalog;
        this.standing = standing;
        this.people = people;
        this.free = free;
        this.elder = elder;
    }

    public void setTuning(EducationTuning tuning) { this.tuning = tuning; }
    public EducationTuning tuning() { return tuning; }
    /** The building is up, whoever paid for it. */
    public void openSchool() { school = true; }
    public void openLibrary() { library = true; }
    /** A player has paid for the library: it is theirs. False if there is one already. */
    public boolean foundLibrary(UUID player) {
        if (library) return false;
        library = true;
        founder = player;
        return true;
    }

    public Optional<UUID> founder() { return Optional.ofNullable(founder); }
    /** What the founder has to collect. */
    public long earned() { return earned; }

    /** They take it. */
    public long collectEarnings() {
        long out = earned;
        earned = 0;
        return out;
    }

    public boolean hasSchool() { return school; }
    public boolean hasLibrary() { return library; }
    public long fund() { return fund; }
    /** What each player has given, in cents. */
    public Map<UUID, Long> donors() { return Map.copyOf(donors); }
    public Set<UUID> inClass() { return Set.copyOf(inClass); }
    public Set<UUID> reading() { return Set.copyOf(reading); }

    /** Who would make the best teacher now, of those who are free: nobody, if nobody has studied. */
    public Optional<UUID> teacherToBe() {
        return village.villagers().stream().map(v -> people.get(v.id()))
                .filter(p -> p != null && p.studies != Level.NONE && !elder.test(p) && free.test(p))
                .max(Comparator.comparing((Person p) -> p.studies).thenComparing(p -> -trade(p).dailyIncome())).map(Person::id);
    }

    private io.github.marcbalastegui.busybusiness.core.econ.Profession trade(Person p) { return village.villager(p.id()).orElseThrow().profession(); }

    private boolean isThere(String trade) { return village.villagers().stream().anyMatch(v -> v.profession().id().equals(trade)); }

    /** A player gives money for it, already out of their pocket. The more they have given, the less it is noticed. */
    public void donate(UUID player, long cents) {
        if (cents <= 0) return;
        long before = donors.getOrDefault(player, 0L);
        donors.put(player, before + cents);
        fund += cents;
        standing.hearFromAfar(player, fame(before + cents) - fame(before), true);
    }

    private double fame(long given) { return tuning.donorFame() * given / (given + tuning.donorHalf()); }

    // ---------------------------------------------------------------- savings

    /** Who puts money aside: those who studied all there is. */
    private boolean saves(Person p) { return library && p.studies == Level.LIBRARY && !p.isChild(); }

    /** Before the day: what they have to spare goes to the chest under the bed, and out of it if they went hungry. */
    void morning() {
        for (Villager v : village.villagers()) {
            Person p = people.get(v.id());
            if (p == null) continue;
            if (p.savings > 0 && (!saves(p) || v.daysWithoutFood() > 0)) {
                long out = saves(p) ? Math.min(p.savings, v.profession().dailyIncome()) : p.savings;
                p.savings -= out;
                village.pocket(v.id(), out);
            } else if (p.savings > tuning.enough()) { // left to them, on top of their own: it is not for hoarding
                village.pocket(v.id(), p.savings - tuning.enough());
                p.savings = tuning.enough();
            } else if (saves(p) && p.savings < tuning.enough()) {
                long spare = v.purse() - v.cushion(SPARE_DAYS);
                if (spare > 0) p.savings += village.takeFromPurse(v.id(), Math.min(Math.round(spare * tuning.putAside()), tuning.enough() - p.savings));
            }
        }
    }

    /** Days of their wages they keep in the purse before putting anything aside. */
    private static final double SPARE_DAYS = 3;

    // ---------------------------------------------------------------- the day

    /** After the village's day. @param classes whether it was a day of class: no holiday, and the village its own */
    List<Step> evening(boolean classes, RandomGenerator random) { return evening(classes, true, random); }

    /** @param climb whether people change to better trades: not in a rich village, where each has their place */
    List<Step> evening(boolean classes, boolean climb, RandomGenerator random) {
        List<Step> out = new ArrayList<>();
        inClass.clear();
        reading.clear();
        if (classes && school && isThere(TEACHER) && payTeacher()) teach(out);
        if (classes && library && isThere(LIBRARIAN)) read(out);
        if (climb && (school || library)) better(out, random);
        return out;
    }

    private boolean payTeacher() {
        long given = Math.min(fund, tuning.wage()), rest = tuning.wage() - given;
        if (rest > 0 && (village.treasury() - rest < tuning.keep() || !village.takeFromTreasury(rest))) return false;
        fund -= given;
        village.villagers().stream().filter(v -> v.profession().id().equals(TEACHER)).findFirst()
                .ifPresent(v -> village.payVillager(v.id(), tuning.wage(), Diary.Kind.WAGE));
        return true;
    }

    /** The children who will grow up soonest go first: nobody is left halfway for want of a seat. */
    private void teach(List<Step> out) {
        people.values().stream().filter(p -> p.isChild() && !p.isIll() && p.studies == Level.NONE)
                .sorted(Comparator.comparingInt(Person::childDaysLeft)).limit(tuning.seats()).forEach(p -> {
                    inClass.add(p.id());
                    learn(p, tuning.lessons(), out);
                });
    }

    /** Those who have begun go first. Nobody goes hungry for it: they pay only with some days' wages in the purse. */
    private void read(List<Step> out) {
        village.villagers().stream().filter(v -> {
            Person p = people.get(v.id());
            return p != null && p.studies != Level.LIBRARY && !p.isIll() && !p.isWounded() && !elder.test(p) && v.daysWithoutFood() == 0
                    && !v.profession().id().equals(NITWIT) && v.purse() >= tuning.fee() + v.cushion(SPARE_DAYS);
        }).sorted(Comparator.comparingInt((Villager v) -> -people.get(v.id()).lessons).thenComparing(Villager::id)).limit(tuning.chairs()).toList().forEach(v -> {
            Person p = people.get(v.id());
            charge(village.takeFromPurse(v.id(), tuning.fee()));
            reading.add(p.id());
            learn(p, p.studies == Level.NONE ? tuning.catchUp() : tuning.evenings(), out);
        });
    }

    /** Half for who founded it; the rest pays the teacher and, once there is enough for that, goes to the treasury. */
    private void charge(long fee) {
        long theirs = founder == null ? 0 : fee / 2;
        earned += theirs;
        if (fund < tuning.fundMost()) fund += fee - theirs;
        else village.addToTreasury(fee - theirs);
    }

    private void learn(Person p, int needed, List<Step> out) {
        if (++p.lessons < needed) return;
        p.lessons = 0;
        p.studies = Level.values()[p.studies.ordinal() + 1];
        out.add(new Step(LifeEvent.Kind.GRADUATED, p));
    }

    /** One a day at most: whoever knows more than their trade asks for goes to the best paid that has a place for them. */
    private void better(List<Step> out, RandomGenerator random) {
        if (random.nextDouble() >= tuning.changeChance()) return;
        int adults = village.villagers().size();
        long farmers = village.villagers().stream().filter(v -> v.profession().id().equals(VillageLife.FARMER) && !v.worksFullTime()).count();
        boolean fieldsFull = (farmers - 1) * (long) tuning.perFarmer() >= adults || tuning.perFarmer() == Integer.MAX_VALUE;
        village.villagers().stream().map(v -> people.get(v.id()))
                .filter(p -> p != null && p.studies != Level.NONE && !elder.test(p) && free.test(p) && !trade(p).id().equals(NITWIT)
                        && !trade(p).id().equals(TEACHER) && (fieldsFull || !trade(p).id().equals(VillageLife.FARMER)))
                .filter(p -> place(p).isPresent())
                .max(Comparator.comparing((Person p) -> p.studies).thenComparing(p -> -trade(p).dailyIncome()).thenComparing(Person::id))
                .ifPresent(p -> {
                    village.changeTrade(p.id(), place(p).orElseThrow());
                    out.add(new Step(LifeEvent.Kind.BETTER_TRADE, p));
                });
    }

    private long pay(String trade) { return catalog.profession(trade).orElseThrow().dailyIncome(); }

    private Optional<String> place(Person p) {
        int places = Math.max(1, village.villagers().size() / tuning.perTrade());
        long now = trade(p).dailyIncome();
        return BETTER.stream().filter(t -> asks(t).compareTo(p.studies) <= 0 && pay(t) > now
                        && village.villagers().stream().filter(v -> v.profession().id().equals(t)).count() < places)
                .max(Comparator.comparingLong(t -> pay(t)));
    }

    // ---------------------------------------------------------------- saving

    EducationState snapshot() { return new EducationState(school, library, fund, Map.copyOf(donors), founder, earned); }

    void restore(EducationState s) {
        if (s == null) return;
        school = s.school();
        library = s.library();
        fund = s.fund();
        founder = s.founder();
        earned = s.earned();
        if (s.donors() != null) donors.putAll(s.donors());
    }
}
