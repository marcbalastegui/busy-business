package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Grave;
import io.github.marcbalastegui.busybusiness.core.town.TownTuning;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.VillageDayReport;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * A village that lives on its own (DESIGN.md 6): its people have names and families, some of them keep stores, and
 * hunger has consequences. It sits on top of {@link Village}, which still runs the economy of each day: call
 * {@link #morning} before {@link Village#simulateDay} and {@link #evening} after it.
 */
public final class VillageLife {
    static final String FARMER = "minecraft:farmer";

    private final Village village;
    private final LifeTuning tuning;
    private final String culture;
    private final Catalog catalog;
    private final Stores stores;
    private final Standing standing;
    /** Crime and punishment: the players' and the villager thieves' (DESIGN.md 6, "Delitos"). */
    private final io.github.marcbalastegui.busybusiness.core.crime.Justice justice;
    /** Mayor, elections and laws (DESIGN.md 6, "Elecciones y leyes"). */
    private final Government government;
    /** The town's hospital, which may not be there yet (Marc, 27 Dec). */
    private final Hospital hospital;
    /** Its school and its library, which may not be there yet (Marc, 31 Dec). */
    private final Education education;
    private final Map<UUID, Person> people = new LinkedHashMap<>();
    private final List<LifeEvent> events = new ArrayList<>();
    private boolean started;
    /** The last day whose morning was lived: stores open once a day. */
    private int lastMorning = -1;
    /** Whether people come, go, are born and die. */
    private boolean peopleChange = true;
    private int beds = Integer.MAX_VALUE;
    private double harvest = 1;
    /** Days in a row with too few farmers. */
    private int emptyFields;
    /** Who may leave their trade for a store; the Minecraft layer rules out some (the mayor, the banker...). */
    private Predicate<UUID> canKeep = id -> true;
    /** Who keeps the village's offices running: they do not age, leave or die of hunger (yet). */
    private Predicate<UUID> steady = id -> false;

    // The village's own town hall (DESIGN.md 6, "El ayuntamiento propio").
    private TownTuning town = TownTuning.defaults();
    private final Chronicle chronicle;
    private final List<Grave> graves = new ArrayList<>();
    /** 0..6, or -1 until it is known: then the culture decides, so that it is never left without one. */
    private int marketWeekday = -1;
    private int freeStalls = Integer.MAX_VALUE;
    /** The day being lived: the one of the last morning. */
    private int today;
    /** The world's day minus the village's: the calendar goes by the world, so all villages share the date. */
    private int calendarOffset;
    private boolean calendarKnown;
    private boolean hardTimes;

    // Between villages (DESIGN.md 6, "Entre aldeas").
    /** Those who lost their home and sleep rough: no neighbours while they do. */
    private final Vagrants vagrants = new Vagrants();

    public Vagrants vagrants() { return vagrants; }

    /** Where a family that leaves goes: the region finds them a neighbour village, or nowhere (they are lost). */
    public interface Emigration {
        /** @return the name of the village they go to, if any */
        Optional<String> place(List<Emigrant> family);
    }

    private MoveTuning moves = MoveTuning.defaults();
    private Emigration emigration = family -> Optional.empty();
    /** Grown-ups who left lately: {day, how many}. */
    private final java.util.ArrayDeque<int[]> leftLately = new java.util.ArrayDeque<>();
    private int lastExodus = Integer.MIN_VALUE / 2;

    public VillageLife(Village village, Catalog catalog, LifeTuning tuning, String culture, Producers producers,
                       ToDoubleBiFunction<UUID, String> promised) {
        this.village = village;
        this.tuning = tuning;
        this.culture = culture;
        this.catalog = catalog;
        this.stores = new Stores(village, catalog, tuning, producers, promised);
        this.chronicle = new Chronicle(town.chronicleSize());
        this.standing = new Standing(StandingTuning.defaults(), people, village, catalog, stores, chronicle);
        standing.date = this::calendarDay;
        this.justice = new io.github.marcbalastegui.busybusiness.core.crime.Justice(
                io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning.defaults(), village, catalog, standing,
                chronicle, () -> people, id -> stores.of(id).map(LocalStore::id), this::storeName, this::calendarDay);
        justice.setStrangers(id -> vagrants.get(id).map(Vagrants.Vagrant::name).orElse(""));
        this.government = new Government(GovTuning.defaults(), village, people, standing, stores, justice, chronicle,
                this::calendarDay, this::isElder);
        government.setCanStand(id -> canKeep.test(id));
        government.setLeaveStore(this::leaveStore);
        government.onLawsChanged(this::applyLaws);
        this.hospital = new Hospital(village, catalog, standing, people);
        this.education = new Education(village, catalog, standing, people, this::isFree, this::isElder);
        government.setElections(!isTribe());
        setCanKeep(id -> true);
        justice.onCaught(government::caught);
        village.setWorkFactor(this::workOf);
        if (producers != null) producers.setHoliday(this::isHoliday);
    }

    // ---------------------------------------------------------------- the tribe (Marc, 27 Dec)

    /** The village of the trees: it has no stores, no money of its own nor elections, and eats what it grows and fishes. */
    public static final String TRIBE = "tribe";
    /** Of what they eat, what their garden and their fishing give in a good year; and the days of it they keep, today's too (a proposal). */
    private static final double TRIBE_MAKES = 1.3, TRIBE_KEEPS = 8;

    public boolean isTribe() { return culture.equals(TRIBE); }

    /** What was grown and fished goes round, a bite at a time: first to whoever has the fewest days of it at home. */
    private void eatTogether() {
        double made = village.villagers().stream().mapToDouble(VillageLife::eats).sum() * TRIBE_MAKES * harvest;
        for (; made > 0; made -= BITE) {
            Villager v = village.villagers().stream().min(Comparator.comparingDouble(VillageLife::daysOfFood)).orElseThrow();
            if (daysOfFood(v) >= TRIBE_KEEPS) return;
            village.carryHome(v.id(), Village.FOOD, Math.min(BITE, made));
        }
    }

    private static final double BITE = 0.25;

    /** Meals a day, with those of their children. */
    private static double eats(Villager v) {
        return v.needs().stream().filter(n -> n.goodId().equals(Village.FOOD)).mapToDouble(Need::unitsPerDay).sum();
    }

    private static double daysOfFood(Villager v) { return v.atHome(Village.FOOD) / Math.max(BITE, eats(v)); }

    /** Food somebody has brought them: a meal at a time, to whoever has least at home. */
    public void shareOut(int meals) {
        for (int i = 0; i < meals; i++) {
            village.villagers().stream().min(Comparator.comparingDouble(v -> v.atHome(Village.FOOD)))
                    .ifPresent(v -> village.carryHome(v.id(), Village.FOOD, 1));
        }
    }

    // ---------------------------------------------------------------- traditions and feasts (DESIGN.md 6, paso 8)

    private List<io.github.marcbalastegui.busybusiness.core.town.Tradition> traditions = List.of();
    /** The ones saved, until the layer says what they are ({@link #setTraditions}). */
    private List<String> traditionIds;

    public List<io.github.marcbalastegui.busybusiness.core.town.Tradition> traditions() { return traditions; }

    /** Whether its traditions were drawn already (a village from before has none until the next dawn). */
    public boolean traditionsDrawn() { return traditionIds != null; }

    /**
     * What traditions there are in this world: the village keeps those it had, and a new one draws its own from
     * {@code seed}. Any that no longer exists is forgotten.
     */
    public void setTraditions(List<io.github.marcbalastegui.busybusiness.core.town.Tradition> known, long seed) {
        if (traditionIds == null) {
            traditions = io.github.marcbalastegui.busybusiness.core.town.Tradition.draw(known, seed);
            traditionIds = traditions.stream().map(io.github.marcbalastegui.busybusiness.core.town.Tradition::id).toList();
        } else {
            traditions = known.stream().filter(t -> traditionIds.contains(t.id())).toList();
        }
        standing.setWelcome(trait(io.github.marcbalastegui.busybusiness.core.town.Tradition::welcome));
        applyLaws();
    }

    private double trait(ToDoubleFunction<io.github.marcbalastegui.busybusiness.core.town.Tradition> of) {
        double x = 1;
        for (var t : traditions) x *= of.applyAsDouble(t);
        return x;
    }

    /** Hours earlier the stores open and close here. */
    public int opensEarlier() {
        return traditions.stream().mapToInt(io.github.marcbalastegui.busybusiness.core.town.Tradition::early).sum();
    }

    /** Whether they go to the temple every evening. */
    public boolean devout() {
        return traditions.stream().anyMatch(io.github.marcbalastegui.busybusiness.core.town.Tradition::temple);
    }

    /** Whether it is the great feast of the season: its holiday, unless the laws took it away or the village is not its own. */
    public boolean isFeast(int day) {
        return !occupied && !government.has(Government.Law.FEWER_HOLIDAYS) && Calendar.isHoliday(calendarDay(day), town);
    }

    /** "desert.summer": which feast it is, in the translation keys. */
    public String feastName(int day) { return Calendar.feast(culture, calendarDay(day)); }

    /** What is spent on extras that day: less when afraid, more at a feast, and as the village is. */
    private double treats(int day) {
        if (afraid(day)) return raidTuning.fearThrift();
        double x = trait(io.github.marcbalastegui.busybusiness.core.town.Tradition::treats);
        return isFeast(day) ? x * town.feastTreats() * trait(io.github.marcbalastegui.busybusiness.core.town.Tradition::feast) : x;
    }

    /**
     * The player by the fire on the night of a feast: as {@link #campfire}, and it counts more.
     */
    public boolean feastNight(int night, UUID player, Iterable<UUID> present) {
        return standing.campfire(night, player, present, town.campfire() * town.feastFire(), town.campfireCap());
    }

    // ---------------------------------------------------------------- the town hall

    public void setTownTuning(TownTuning town) { this.town = town; }
    public void setMoveTuning(MoveTuning moves) { this.moves = moves; }
    /** The village's culture: plains, desert, savanna, snowy or taiga. */
    public String culture() { return culture; }
    public void setEmigration(Emigration emigration) { this.emigration = emigration; }
    /** The day being lived, as the village counts it. */
    public int today() { return today; }
    /** Whether the village is in hard times (DESIGN.md 6: a third hungry). */
    public boolean hardTimes() { return hardTimes; }
    /**
     * How many it can take in: the beds nobody sleeps in, and a few more lodged with others while they find one
     * (the young fill every free bed, so without lodging nobody could ever move in). Unknown beds: a family or two.
     */
    public int room() {
        if (beds == Integer.MAX_VALUE) return 4;
        int lodging = Math.max(2, (int) Math.round(beds * 0.15));
        return Math.max(0, beds + lodging - sleepers());
    }
    /** Who needs a bed of their own: the children sleep with their parents (Marc, 21 Dec). */
    public int sleepers() { return (int) people.values().stream().filter(p -> !p.isChild()).count(); }
    /** Meals at home per grown-up, on average. */
    public double foodPerHead() {
        return village.villagers().stream().mapToDouble(v -> v.atHome(Village.FOOD)).average().orElse(0);
    }

    // ---------------------------------------------------------------- trade with the neighbours

    /** Who in a neighbour village a parcel can go to (the region says). */
    public void setAbroad(java.util.function.Function<java.util.random.RandomGenerator, Optional<Standing.Abroad>> abroad) {
        standing.abroad = abroad;
    }

    /** Where the market's sellers come from: the neighbour villages' names (the region says). */
    public void setVendorsFrom(List<String> villages) { stores.vendorsFrom = List.copyOf(villages); }

    /** Meals the neighbour villages have to spare for this one tomorrow (the region says). */
    public void setNeighbourFood(double meals) { stores.nearFood = Math.max(0, meals); }
    /** The muleteers who came from the coast today, or null. */
    public void setFishCart(io.github.marcbalastegui.busybusiness.core.region.FishCart cart) { stores.fishCart = cart; }
    /** How much of the usual food from outside still comes from far away: less, with neighbours to buy from. */
    public void setFarFood(double share) { stores.farShare = Math.max(0, share); }
    /** Meals the village's producers made today and nobody here bought: what it can sell to its neighbours. */
    public double foodLeft() { return stores.foodLeft; }

    /** Grown-ups who left in the last {@link MoveTuning#exodusDays} days. */
    public int leftLately() { return leftLately.stream().mapToInt(x -> x[1]).sum(); }
    /** What the keepers paid today for the neighbours' food, in cents; it is the neighbours' now. */
    public long takeNeighbourBill() {
        long c = stores.nearCents;
        stores.nearCents = 0;
        return c;
    }

    /** Money for food sold to a neighbour village: the ones who make food share it. */
    public void sellAbroad(long cents) {
        if (cents <= 0) return;
        List<Villager> makers = village.villagers().stream()
                .filter(v -> catalog.foods().stream().anyMatch(f -> catalog.production(v.profession().id(), f.id()) > 0))
                .toList();
        if (makers.isEmpty()) makers = List.copyOf(village.villagers());
        if (makers.isEmpty()) return;
        long each = cents / makers.size();
        long rest = cents - each * makers.size();
        for (int i = 0; i < makers.size(); i++) {
            village.payVillager(makers.get(i).id(), each + (i == 0 ? rest : 0), io.github.marcbalastegui.busybusiness.core.village.Diary.Kind.DELIVERY);
        }
    }

    /**
     * A family from another village comes to live here (DESIGN.md 6, "Entre aldeas"): with their names, their ties and
     * their savings. The Minecraft layer brings the grown-ups walking (CAME_TO_LIVE).
     */
    public List<LifeEvent> welcome(int day, List<Emigrant> family, String from) {
        List<LifeEvent> out = new ArrayList<>();
        List<Person> came = new ArrayList<>();
        for (Emigrant e : family) {
            if (people.containsKey(e.person().id())) continue;
            Person x = fromState(e.person());
            x.hunger = 0;
            x.ill = false;
            x.wounded = 0;
            x.calmDays = 0;
            people.put(x.id(), x);
            came.add(x);
            if (x.isChild()) continue;
            village.addVillager(new Villager(x.id(), village.jobless(), e.purse()));
            out.add(new LifeEvent(day, LifeEvent.Kind.CAME_TO_LIVE, x.id(), x.name(), null, null));
            chronicle.write(calendarDay(day), Chronicle.Kind.MOVED_IN, x.id(), x.name(), from, "");
        }
        for (Person x : came) if (x.partner != null && !people.containsKey(x.partner)) x.partner = null;
        feedChildren();
        return out;
    }

    /**
     * The people of {@code other} turn out to live here too: two bells of one village (Marc, 18 Dec: the mayor changed
     * name). Those known in both stay as they are here; the rest come with their names, ties and savings.
     */
    public void join(VillageLife other) {
        for (Person p : other.people.values()) {
            if (people.containsKey(p.id())) continue;
            Optional<Villager> v = other.village.villager(p.id());
            if (!p.isChild() && v.isEmpty()) continue;
            people.put(p.id(), fromState(stateOf(p)));
            if (!p.isChild() && village.villager(p.id()).isEmpty()) {
                village.addVillager(Villager.restore(v.get().snapshot(), v.get().profession()));
            }
        }
        for (Person x : people.values()) {
            Person partner = x.partner == null ? null : people.get(x.partner);
            if (partner == null || !x.id().equals(partner.partner)) x.partner = null;
        }
        for (UUID player : other.standing.players()) {
            for (Person p : people.values()) {
                double there = other.standing.opinion(player, p.id()), here = standing.opinion(player, p.id());
                if (Math.abs(there) > Math.abs(here)) standing.touch(player, p.id(), there - here);
            }
        }
        feedChildren();
    }

    /**
     * Everybody who can leaves today, together (DESIGN.md 6, "Entre aldeas": the column with packs and bags). The
     * ones who hold out stay: those who keep the offices first, then the best stocked.
     *
     * @param cause why, for the chronicle: HUNGER, RAID...
     */
    public List<LifeEvent> exodus(int day, String cause) {
        events.clear();
        empty(day, cause);
        return List.copyOf(events);
    }

    private void empty(int day, String cause) {
        if (!peopleChange) return;
        lastExodus = day;
        int before = village.villagers().size();
        Set<UUID> stay = new HashSet<>();
        List<Person> adults = people.values().stream().filter(p -> !p.isChild() && village.villager(p.id()).isPresent())
                .sorted(Comparator.comparing((Person p) -> !steady.test(p.id()))
                        .thenComparing(p -> -village.villager(p.id()).map(v -> v.atHome(Village.FOOD)).orElse(0.0)))
                .toList();
        for (Person p : adults) {
            if (stay.stream().filter(id -> people.containsKey(id) && !people.get(id).isChild()).count() >= tuning.holdOut()
                    && !steady.test(p.id())) break;
            stay.add(p.id());
            if (p.partner != null) stay.add(p.partner);
            for (Person c : people.values()) if (c.isChild() && c.isChildOf(p.id())) stay.add(c.id());
        }
        events.add(new LifeEvent(day, LifeEvent.Kind.EXODUS, null, cause, null, null));
        for (Person p : adults) {
            if (stay.contains(p.id()) || !people.containsKey(p.id())) continue;
            List<Person> family = familyOf(p);
            family.removeIf(x -> stay.contains(x.id()));
            goAway(day, family, p);
        }
        chronicle.write(calendarDay(day), Chronicle.Kind.EXODUS, null, "", "", cause + ":" + (before - village.villagers().size()));
    }

    /** A third of the grown-ups gone in a week: the rest give up and go too. */
    private void checkExodus(int day) {
        while (!leftLately.isEmpty() && leftLately.peekFirst()[0] <= day - moves.exodusDays()) leftLately.pollFirst();
        int left = leftLately.stream().mapToInt(x -> x[1]).sum();
        int adults = village.villagers().size();
        if (left == 0 || adults + left < moves.exodusAdults() || adults <= tuning.holdOut()) return;
        if (left < moves.exodusShare() * (adults + left) || day - lastExodus < moves.exodusEvery()) return;
        empty(day, "HUNGER");
    }
    public TownTuning townTuning() { return town; }
    public Chronicle chronicle() { return chronicle; }

    /** The water got into the neighbours' stores too: this share of what it ruins is thrown away. */
    public void flooded(double share) { flooded(share, io.github.marcbalastegui.busybusiness.core.town.Storms::spoils); }

    /** The same, for a storm that spoils other things. */
    public void flooded(double share, java.util.function.Predicate<String> spoils) {
        for (LocalStore s : stores.all()) {
            for (String good : List.copyOf(s.shop().storedGoods())) {
                if (spoils.test(good)) s.shop().spoil(good, (int) Math.round(s.shop().stockOf(good) * share));
            }
        }
    }
    /** The cemetery, in the order they were buried. */
    public List<Grave> graves() { return Collections.unmodifiableList(graves); }

    /** The weekday of this village's market, from a number of its own (DESIGN.md 6: each village has its own). */
    public void setMarketSeed(long seed) { marketWeekday = Calendar.marketWeekday(seed); }
    /** Whether the market day has been set (a world from before the town hall has none until it is). */
    public boolean marketKnown() { return marketWeekday >= 0; }
    public int marketWeekday() { return marketWeekday >= 0 ? marketWeekday : Calendar.marketWeekday(culture.hashCode()); }

    /**
     * The village counts its own days (from the first it lived); the calendar goes by the world's. The Minecraft layer
     * says how far apart they are, before each morning.
     */
    public void setCalendarOffset(int worldMinusVillage) {
        this.calendarOffset = worldMinusVillage;
        this.calendarKnown = true;
    }
    /** Whether the layer has said how the village's days stand to the world's (it never changes after that). */
    public boolean calendarKnown() { return calendarKnown; }
    /** The date, in the world's days, of a day of the village: what {@link Calendar} takes. */
    public int calendarDay(int day) { return day + calendarOffset; }
    public boolean isMarketDay(int day) { return !isTribe() && Calendar.weekday(calendarDay(day)) == marketWeekday(); }
    public boolean isHoliday(int day) {
        // The laws: no holidays at all, or one more each week (on the weekday furthest from the market).
        if (government.has(Government.Law.FEWER_HOLIDAYS)) return false;
        if (government.has(Government.Law.MORE_HOLIDAYS)
                && Calendar.weekday(calendarDay(day)) == (marketWeekday() + 3) % Calendar.WEEK) return true;
        return Calendar.isHoliday(calendarDay(day), town);
    }

    /** Rent, land and licences cost this much more for a player who is not a neighbour here (the laws). */
    public double outsiderFactor(UUID player) {
        return government.has(Government.Law.DEAR_LICENCES) && standing.level(player) == Standing.Level.STRANGER
                ? government.tuning().licences() : 1;
    }

    /** Stalls of the market nobody uses: sellers from outside come to as many as there are, up to the tuning. */
    public void setFreeStalls(int stalls) { this.freeStalls = Math.max(0, stalls); }

    /**
     * The player by the campfire at night (DESIGN.md 6): who is there thinks a little better of them, once a night.
     *
     * @param present the villagers around the fire, as the Minecraft layer sees them
     * @return whether it counted
     */
    public boolean campfire(int night, UUID player, Iterable<UUID> present) {
        return standing.campfire(night, player, present, town.campfire(), town.campfireCap());
    }

    /** What is told by the fire: what the chronicle wrote today and yesterday (a day of the village). */
    public List<Chronicle.Entry> news(int day) {
        int date = calendarDay(day);
        return chronicle.entries().stream().filter(e -> e.day() >= date - 1 && e.day() <= date).toList();
    }

    public Stores stores() { return stores; }

    /** The village has a house to eat at, and somebody opens it. @param first the first time, as with the first stores */
    public Optional<LocalStore> openEatery(int day, boolean first, RandomGenerator random) {
        Optional<LocalStore> s = stores.openEatery(day, first, canKeep, random);
        s.ifPresent(x -> note(day, LifeEvent.Kind.STORE_OPENED, people.get(x.keeper), null, x.id()));
        return s;
    }
    /** What the village thinks of each player, its rumours and its errands. */
    public Standing standing() { return standing; }
    public io.github.marcbalastegui.busybusiness.core.crime.Justice justice() { return justice; }
    public Government government() { return government; }
    public Hospital hospital() { return hospital; }
    public Education education() { return education; }

    /** Who can go to another trade: nobody's employee, no teenager, and with no store nor office. */
    private boolean isFree(Person p) {
        return !isTeen(p) && !steady.test(p.id()) && canKeep.test(p.id()) && stores.of(p.id()).isEmpty()
                && village.villager(p.id()).filter(v -> v.employer() == null).isPresent();
    }

    // ---------------------------------------------------------------- rich villages (Marc, 2 Jan)

    private boolean gentry;

    /** A rich village: most of its people own things and live off them, and nobody has a humble trade. Its food is bought outside. */
    public void setGentry(boolean gentry) {
        this.gentry = gentry;
        stores.allBought = gentry;
    }

    public boolean isGentry() { return gentry; }

    /** Whether somebody of a rich village can have this trade: one of letters, or an office. */
    public static boolean suitsGentry(String trade) {
        return Education.asks(trade) == Education.Level.LIBRARY || trade.startsWith("busybusiness:");
    }

    /** Grown-ups of a rich village for each one in service: butlers, cooks and gardeners (Marc, 2 Jan). */
    private static final int PER_SERVANT = 5;

    private long howMany(String trade) { return village.villagers().stream().filter(v -> v.profession().id().equals(trade)).count(); }

    /** The humble trades are left: one sees to each of those of letters that are missing, a few serve, and the rest live off their rents. */
    private void liveOffRents() {
        for (Villager v : List.copyOf(village.villagers())) {
            if (v.employer() != null || suitsGentry(v.profession().id())) continue;
            String trade = List.of(Education.LIBRARIAN, "minecraft:cleric").stream().filter(t -> howMany(t) == 0).findFirst().orElse(null);
            if (trade == null && DefaultCatalog.SERVANTS.stream().mapToLong(this::howMany).sum() * PER_SERVANT < village.villagers().size()) {
                village.changeTrade(v.id(), DefaultCatalog.SERVANTS.stream().min(Comparator.comparingLong(this::howMany)).orElseThrow());
                continue;
            }
            village.changeTrade(v.id(), trade == null ? DefaultCatalog.PROPRIETOR : trade);
            people.get(v.id()).studies = Education.Level.LIBRARY; // brought up with tutors at home
        }
    }

    // ---------------------------------------------------------------- land (Marc, 31 Dec; region.Landowners)

    /** Theirs and their partner's. */
    private long savingsAtHome(Person p) { return p.savings + (p.partner == null || !people.containsKey(p.partner) ? 0 : people.get(p.partner).savings); }

    /** Whoever has saved the most, if it is enough for an estate at this price and they have none yet. */
    public Optional<UUID> landBuyer(long price, Predicate<UUID> hasOne) {
        return people.values().stream().filter(p -> !p.isChild() && !hasOne.test(p.id()) && !isElder(p) && p.savings > 0 && savingsAtHome(p) >= price)
                .max(Comparator.comparingLong(this::savingsAtHome)).map(Person::id);
    }

    /** They pay for it, with their partner's savings too if it takes them. Returns their name. */
    public String buyLand(UUID id, long price, String estate) {
        Person p = people.get(id);
        long own = Math.min(p.savings, price);
        p.savings -= own;
        if (own < price) people.get(p.partner).savings -= price - own;
        chronicle.write(calendarDay(today), Chronicle.Kind.BOUGHT_LAND, id, p.name(), "", estate);
        return p.name();
    }

    /** What their estate has earned. */
    public void landPays(UUID id, long cents) {
        if (cents > 0) village.payVillager(id, cents, io.github.marcbalastegui.busybusiness.core.village.Diary.Kind.DELIVERY);
    }

    /** Who would be left what this one has. */
    public Optional<UUID> heir(UUID id) { return person(id).flatMap(this::heirOf).map(Person::id); }

    /**
     * Somebody was hurt: they work less until they have rested so many days, or fewer in the hospital, where they are taken
     * if there is a bed. The worst wound counts: two do not add up.
     */
    public void wound(UUID id, int days) {
        Person p = people.get(id);
        if (p == null || days <= p.wounded) return;
        p.wounded = days;
        hospital.takeIn(id);
    }

    /** "Alba Trigal" for a neighbour's store, or the shop's own name, for the chronicle. */
    private String storeName(UUID shop) {
        Optional<LocalStore> s = stores.all().stream().filter(x -> x.id().equals(shop)).findFirst();
        if (s.isPresent()) return s.get().keeper() == null || !people.containsKey(s.get().keeper()) ? ""
                : people.get(s.get().keeper()).name();
        return village.shops().stream().filter(x -> x.id().equals(shop)).findFirst().map(x -> x.name()).orElse("");
    }
    public Collection<Person> people() { return Collections.unmodifiableCollection(people.values()); }
    public Optional<Person> person(UUID id) { return Optional.ofNullable(people.get(id)); }
    public long children() { return people.values().stream().filter(Person::isChild).count(); }

    /** Beds in the village, counted by the Minecraft layer. Without one, they sleep badly; without a spare one, no child is born. */
    public void setBeds(int beds) { this.beds = beds; }
    /** The beds counted, or a huge number if nobody has counted them. */
    public int beds() { return beds; }
    /** How the fields do: 1 as always, 0 nothing (a drought). */
    public void setHarvest(double harvest) {
        this.harvest = Math.max(0, Math.min(1, harvest));
        village.setFieldsFeed(this.harvest >= tuning.failedHarvest());
    }

    /** How much food comes from outside: 1 as always, 0 none (the roads are cut). */
    public void setRoads(double open) { stores.roads = Math.max(0, Math.min(1, open)); }
    public void setCanKeep(Predicate<UUID> canKeep) {
        // Whoever is at the town hall's desk keeps no store, and nobody of the tribe does.
        this.canKeep = id -> !isTribe() && canKeep.test(id) && !hospital.isStaff(id) && !id.equals(government.atTheDesk()) && !government.isMayor(id);
    }
    /**
     * Those the Minecraft layer cannot do without (the clerk, the banker, the mayor...): until somebody can take
     * their place, they neither age nor leave nor die of hunger.
     */
    public void setSteady(Predicate<UUID> steady) { this.steady = steady; }

    /**
     * Somebody of the village has been killed, whoever did it: they get their line in the chronicle and their grave
     * (proposal), as those who die of age or hunger. Before the village lets go of them, for their trade.
     */
    public void killed(int day, UUID id) {
        Person p = people.get(id);
        if (p == null || graves.stream().anyMatch(g -> id.equals(g.who()))) return;
        int date = calendarDay(day);
        String trade = village.villager(id).map(v -> v.profession().id()).orElse(Village.JOBLESS);
        int born = p.isChild() ? date - (tuning.childDays() - p.childDays) : date - p.age - tuning.childDays();
        graves.add(new Grave(id, p.name(), born, date, trade, false, true));
        chronicle.write(date, Chronicle.Kind.KILLED, id, p.name(), "", "");
    }

    /** A child who is no longer in the world (killed, say): they are let go of, as a grown-up is by the count. */
    public void forgetChild(UUID id) {
        Person p = people.get(id);
        if (p == null || !p.isChild()) return;
        people.remove(id);
        feedChildren();
    }

    /**
     * A child who was in the village before anybody counted its people (Marc, 18 Dec: babies without a name): they get
     * a name, and a couple to be the child of; without couples, a grown-up takes them in.
     */
    public Optional<Person> takeInChild(UUID id, RandomGenerator random) {
        if (people.containsKey(id)) return Optional.empty();
        List<Person> grown = people.values().stream().filter(p -> !p.isChild() && village.villager(p.id()).isPresent())
                .sorted(Comparator.comparing((Person p) -> p.partner == null)
                        .thenComparing(p -> people.values().stream().filter(c -> c.isChild() && c.isChildOf(p.id())).count())
                        .thenComparing(Person::id)).toList();
        if (grown.isEmpty()) return Optional.empty();
        Person parent = grown.get(0);
        Person child = new Person(id, freshName(random), parent.surname(), parent.id(), parent.partner, tuning.childDays());
        child.lifespan = lifespan(random);
        people.put(id, child);
        feedChildren();
        return Optional.of(child);
    }

    /**
     * Without it nobody is born, ages, dies of hunger, leaves or changes trade: the village keeps the people it has,
     * with their names and stores. For a world that cannot show those changes (yet).
     */
    public void setPeopleChange(boolean peopleChange) { this.peopleChange = peopleChange; }

    /** How much of their usual work this villager does today: 1 in good health, more where they rise early. */
    public double workOf(Villager v) {
        int hunger = person(v.id()).map(Person::hunger).orElse(0);
        boolean wounded = person(v.id()).filter(Person::isWounded).isPresent();
        double work = hunger >= tuning.sickAt() ? tuning.sickWork() : hunger >= tuning.weakAt() ? tuning.weakWork() : 1;
        if (wounded) work = Math.min(work, hospital.tuning().woundedWork());
        work *= trait(io.github.marcbalastegui.busybusiness.core.town.Tradition::work);
        return hasBed(v.id()) ? work : work * tuning.tiredWork();
    }

    /**
     * How much this villager makes today for the stores, 0..1. On a holiday nobody works (DESIGN.md 6), but fields
     * and animals do not rest: food still comes. The day is paid as any other (a proposal: without it, the
     * simulator saw hunger and stores going broke).
     */
    private double makesToday(Villager v) {
        if (justice.isJailed(v.id(), today)) return 0; // in the cells
        if (isHoliday(today) && catalog.foods().stream().noneMatch(f -> catalog.makes(v.profession().id(), f.id()))) return 0;
        return workOf(v);
    }

    /** Beds go to whoever has been in the village longest; the children are in their parents'. */
    public boolean hasBed(UUID id) {
        Person me = people.get(id);
        return me == null || me.isChild() || sleepers() <= beds
                || people.values().stream().filter(p -> !p.isChild()).limit(beds).anyMatch(p -> p == me);
    }

    // ---------------------------------------------------------------- the day

    /** Before the village's day: everybody has a name, and the keepers fill their shelves. Once a day. */
    // ---------------------------------------------------------------- raids (DESIGN.md 6, "Entre aldeas", point 7)

    public enum RaidOutcome { REPELLED, LOST }

    /**
     * What a raid did.
     *
     * @param stolen   units taken from the storerooms
     * @param treasury cents taken from the treasury
     * @param occupied the pillagers kept the village
     * @param events   who left in the exodus after it, if anybody
     */
    public record RaidResult(int stolen, long treasury, boolean occupied, List<LifeEvent> events) {}

    private RaidTuning raidTuning = RaidTuning.defaults();
    private int fearUntil = -1;
    private boolean occupied;

    public void setRaidTuning(RaidTuning tuning) { this.raidTuning = tuning; }

    /** Whether the pillagers hold the village: nobody trades, votes or comes. */
    public boolean occupied() { return occupied; }

    /** Whether the village is still afraid after a raid, on {@code day}. */
    public boolean afraid(int day) { return day <= fearUntil; }

    /**
     * A pillager raid is over. They took part of every storeroom (more if it was not repelled, and half the treasury
     * too), and the village is afraid for some days. Whoever fought for it and won is honoured by all. Lost: a big
     * raid with people left keeps the village for the pillagers; otherwise, everybody who can leaves.
     *
     * @param big    a big raid (the Minecraft layer says which)
     * @param heroes the players who fought for the village
     */
    public RaidResult raid(int day, RaidOutcome outcome, boolean big, java.util.Collection<UUID> heroes) {
        boolean lost = outcome == RaidOutcome.LOST;
        int stolen = steal(lost ? raidTuning.stolenLost() : raidTuning.stolenRepelled());
        long treasury = 0;
        if (lost) {
            treasury = Math.round(village.treasury() * raidTuning.treasuryLost());
            village.takeFromTreasury(treasury);
        }
        fearUntil = Math.max(fearUntil, day + (lost ? raidTuning.fearLost() : raidTuning.fearRepelled()));
        village.setThrift(raidTuning.fearThrift());
        int date = calendarDay(day);
        if (!lost) {
            for (UUID h : heroes) standing.hearFromAfar(h, raidTuning.heroFame(), true);
            chronicle.write(date, Chronicle.Kind.RAID_REPELLED, null, "", heroes.stream().map(h -> "@" + h)
                    .collect(java.util.stream.Collectors.joining(", ")), "");
            return new RaidResult(stolen, 0, false, List.of());
        }
        chronicle.write(date, Chronicle.Kind.RAID_LOST, null, "", "", "");
        boolean grownUps = people.values().stream().anyMatch(p -> !p.isChild());
        if (big && grownUps) {
            occupied = true;
            chronicle.write(date, Chronicle.Kind.OCCUPIED, null, "", "", "");
            return new RaidResult(stolen, treasury, true, List.of());
        }
        return new RaidResult(stolen, treasury, false, grownUps ? exodus(day, "RAID") : List.of());
    }

    /** Takes this part of every storeroom; returns the units taken. */
    private int steal(double share) {
        int stolen = 0;
        for (LocalStore s : stores.all()) {
            for (String g : List.copyOf(s.shop.storedGoods())) {
                int n = (int) Math.floor(s.shop.stockOf(g) * share);
                if (n > 0) stolen += s.shop.remove(g, n);
            }
        }
        return stolen;
    }

    // ---------------------------------------------------------------- assaults (Marc, 17 Dec)

    /**
     * A band of pillagers on its way, with no omen: it comes on {@code day}, from {@code from} (0 north, 1 east,
     * 2 south, 3 west). Known the day before, so that the good pillager can warn.
     */
    public record Assault(int day, int from) {}

    /** How often they come while they are grateful, over the usual. A proposal. */
    public static final double GRATEFUL = 0.25;

    private int assaultDay = -1;
    private int assaultFrom;

    public Optional<Assault> assaultPlanned() {
        return assaultDay < 0 ? Optional.empty() : Optional.of(new Assault(assaultDay, assaultFrom));
    }

    /**
     * Once a day: whether a band sets out for the village. They come the next day. More often to a village with no
     * golems ({@code guarded} false) or a rich treasury; never to one the pillagers already hold. Seldom, while they are
     * grateful to somebody there ({@code grateful}): their own were let out of a cellar (Marc, 31 Dec).
     */
    public Optional<Assault> planAssault(int day, boolean guarded, boolean grateful, RandomGenerator random) {
        if (assaultDay >= 0 || occupied) return Optional.empty();
        double chance = 1.0 / raidTuning.assaultEvery();
        if (!guarded) chance *= raidTuning.assaultUnguarded();
        if (village.treasury() >= raidTuning.richTreasury()) chance *= raidTuning.assaultRich();
        if (grateful) chance *= GRATEFUL;
        if (random.nextDouble() >= chance) return Optional.empty();
        return planAssaultFor(day + 1, random.nextInt(4));
    }

    /** A band comes on that day from there. Public for the tests and the debug command. */
    public Optional<Assault> planAssaultFor(int day, int from) {
        assaultDay = day;
        assaultFrom = Math.floorMod(from, 4);
        return assaultPlanned();
    }

    /**
     * The band is gone: killed to the last ({@code REPELLED}) or off with what it took. Less than a raid: a part of
     * the storerooms and some fear, never the treasury, a house or the village.
     */
    public RaidResult assault(int day, RaidOutcome outcome, java.util.Collection<UUID> heroes) {
        assaultDay = -1;
        boolean lost = outcome == RaidOutcome.LOST;
        int stolen = steal(lost ? raidTuning.assaultLost() : raidTuning.assaultRepelled());
        fearUntil = Math.max(fearUntil, day + (lost ? raidTuning.assaultFear() : 1));
        village.setThrift(raidTuning.fearThrift());
        int date = calendarDay(day);
        if (lost) {
            chronicle.write(date, Chronicle.Kind.ASSAULT_LOST, null, "", "", "");
        } else {
            for (UUID h : heroes) standing.hearFromAfar(h, raidTuning.heroFame() / 2, true);
            chronicle.write(date, Chronicle.Kind.ASSAULT_REPELLED, null, "", heroes.stream().map(h -> "@" + h)
                    .collect(java.util.stream.Collectors.joining(", ")), "");
        }
        return new RaidResult(stolen, 0, false, List.of());
    }

    /** The player drove the pillagers out: the village lives again with whoever stayed. */
    public void liberate(int day, UUID player) {
        if (!occupied) return;
        occupied = false;
        chronicle.write(calendarDay(day), Chronicle.Kind.LIBERATED, player, "", "", "");
        if (player != null) standing.hearFromAfar(player, raidTuning.heroFame() * 2, true);
    }

    // ---------------------------------------------------------------- size (DESIGN.md 6, paso 8, point 2)

    /** Village, town or city, by grown-ups: up to 15, 16 to 39, 40 or more. */
    public enum Size {
        VILLAGE, TOWN, CITY;

        public static Size of(int adults) { return adults >= 40 ? CITY : adults >= 16 ? TOWN : VILLAGE; }
    }

    private Size size;

    /** The grown-ups who live here. */
    public int adults() {
        return (int) people.values().stream().filter(p -> !p.isChild() && village.villager(p.id()).isPresent()).count();
    }

    /** What the village is now (the chronicle says when it changes, in the morning). */
    public Size size() { return Size.of(adults()); }

    private void measure(int day) {
        Size now = Size.of(adults());
        if (size != null && now != size) {
            chronicle.write(calendarDay(day), now.ordinal() > size.ordinal() ? Chronicle.Kind.GREW : Chronicle.Kind.SHRANK,
                    null, "", "", now.name());
        }
        size = now;
    }

    // ---------------------------------------------------------------- the player's wedding (Marc, 17 Dec)

    /** From what opinion of the player a villager would marry them. */
    public static final double MARRY_AT = 70;

    /** Whom each player married here (the villager). */
    private final Map<UUID, UUID> spouses = new LinkedHashMap<>();

    /** The villager this player married here, if any. */
    public Optional<UUID> spouseOf(UUID player) { return Optional.ofNullable(spouses.get(player)); }

    /** Whether this villager is married to a player. */
    public boolean marriedToAPlayer(UUID person) { return spouses.containsValue(person); }

    /** Who here would marry the player: grown-ups with no partner who think very well of them. */
    public List<UUID> suitors(UUID player) {
        if (spouses.containsKey(player)) return List.of();
        return people.values().stream()
                .filter(p -> !p.isChild() && !isTeen(p) && p.partner == null && !isElder(p) && !marriedToAPlayer(p.id())
                        && village.villager(p.id()).isPresent() && standing.opinion(player, p.id()) >= MARRY_AT)
                .sorted(java.util.Comparator.comparingDouble((Person p) -> -standing.opinion(player, p.id())))
                .map(Person::id).toList();
    }

    /**
     * The priest marries them: the villager is the player's from now on (no other partner for them), and everyone
     * in the village hears of it. False if the villager would not.
     */
    public boolean marry(int day, UUID player, UUID person) {
        if (!suitors(player).contains(person)) return false;
        spouses.put(player, person);
        Person p = people.get(person);
        chronicle.write(calendarDay(day), Chronicle.Kind.PLAYER_WEDDING, player, p.name(), "", "");
        standing.touch(player, person, 100);
        return true;
    }

    public List<LifeEvent> morning(int day, RandomGenerator random) {
        measure(day);
        village.setRemedies(hospital.isOpen(), hospital.tuning().remedyDays(), hospital.tuning().remedyPurse());
        village.setThrift(treats(day));
        events.clear();
        if (day <= lastMorning) return List.of();
        lastMorning = day;
        today = day;
        meetEverybody(day, random);
        if (gentry) liveOffRents();
        education.morning();
        if (isTribe()) eatTogether();
        if (!started) {
            chronicle.write(calendarDay(day), Chronicle.Kind.FOUNDED, null, "", "", "");
            started = true;
            firstCouples(random);
            stores.openFirst(day, canKeep, random);
        }
        for (LocalStore s : stores.all()) {
            if (s.isForSale()) continue;
            // An ill keeper opens now and then: closing would leave the village, and themselves, without food.
            boolean ill = people.get(s.keeper).ill;
            s.shop.setStaffed(!ill);
            s.shop.setPlayerPresence(ill ? tuning.sickWork() : 1);
        }
        int date = calendarDay(day);
        if (Calendar.seasonStarts(date)) {
            chronicle.write(date, Chronicle.Kind.SEASON, null, "", "", Calendar.season(date).name() + ":" + Calendar.year(date));
        }
        if (isFeast(day)) chronicle.write(date, Chronicle.Kind.FEAST, null, "", "", feastName(day));
        applyLaws();
        boolean market = isMarketDay(day);
        // On a feast the keepers stock up as for the market (and leave the till for the next purchases), at their usual prices.
        stores.morning(day, harvest, this::makesToday, market || isFeast(day) ? town.marketStock() : 1,
                market ? town.marketDiscount() : 0);
        if (government.has(Government.Law.FOOD_CAP)) village.capFoodPrices(government.tuning().foodCap());
        if (isFeast(day)) { // people come from nearby for the feast, as on a market day, but nobody lowers prices
            int adults = village.villagers().size();
            village.setMarketDay(town.stockUp(), Math.max(1, (int) Math.round(adults * town.visitorsPerAdult())),
                    town.visitorPurse());
        }
        if (market) {
            stores.vendorsCome(Math.min(town.vendors(), freeStalls), random);
            int adults = village.villagers().size();
            village.setMarketDay(town.stockUp(), Math.max(1, (int) Math.round(adults * town.visitorsPerAdult())),
                    town.visitorPurse());
        }
        return List.copyOf(events);
    }

    /**
     * After the village's day.
     *
     * @param playerNear whether the player was around: far from them, nobody dies
     */
    public List<LifeEvent> evening(int day, VillageDayReport report, boolean playerNear, RandomGenerator random) {
        events.clear();
        stores.vendorsGo();
        meetEverybody(day, random); // who turned up, or was missed, since the morning
        List<UUID> broke = new ArrayList<>();
        for (LocalStore s : stores.evening(day, report)) {
            broke.add(s.keeper);
            note(day, LifeEvent.Kind.STORE_BROKE, people.get(s.keeper), null, s.id());
            stores.close(s);
        }
        hunger(day, playerNear);
        if (peopleChange) checkExodus(day);
        shareFood();
        if (government.has(Government.Law.POOR_RELIEF)) {
            for (Villager v : List.copyOf(village.villagers())) {
                if (v.daysWithoutFood() > 0 && v.atHome(Village.FOOD) < 1) village.relieve(v.id());
            }
        }
        hospital.evening(day);
        if (peopleChange && !isTribe()) {
            for (Education.Step s : education.evening(!occupied && !isHoliday(day), !gentry, random)) note(day, s.kind(), s.who(), null, null);
        }
        if (playerNear && peopleChange) growOld(day);
        if (peopleChange && !gentry) fields(day);
        auctions(day, random);
        stores.fillGap(day, canKeep, random)
                .ifPresent(s -> note(day, LifeEvent.Kind.STORE_OPENED, people.get(s.keeper), null, s.id()));
        if (peopleChange) hardLuck(day, broke, random);
        if (peopleChange) families(day, random);
        standing.night(day, random);
        justice.night(day, random);
        hardTimes(day, report);
        government.evening(day, report.hungry());
        return List.copyOf(events);
    }

    private void note(int day, LifeEvent.Kind kind, Person who, UUID other, UUID store) {
        events.add(new LifeEvent(day, kind, who == null ? null : who.id(), who == null ? "" : who.name(), other, store));
        Chronicle.Kind line = switch (kind) {
            case FELL_ILL, TOOK_TO_THE_FIELDS, GRADUATED, BETTER_TRADE, EXODUS -> null; // too everyday, or written apart
            default -> Chronicle.Kind.valueOf(kind.name());
        };
        String otherName = other == null || !people.containsKey(other) ? "" : people.get(other).name();
        if (line != null) chronicle.write(calendarDay(day), line, who == null ? null : who.id(), who == null ? "" : who.name(), otherName, "");
        if (who != null && (kind == LifeEvent.Kind.DIED || kind == LifeEvent.Kind.DIED_OF_OLD_AGE)) {
            String trade = village.villager(who.id()).map(v -> v.profession().id()).orElse(Village.JOBLESS);
            graves.add(new Grave(who.id(), who.name(), calendarDay(day) - who.age - tuning.childDays(), calendarDay(day), trade,
                    kind == LifeEvent.Kind.DIED_OF_OLD_AGE));
        }
    }

    /** What the laws in force change in the village's day. */
    private void applyLaws() {
        GovTuning g = government.tuning();
        village.setTaxFactor(government.has(Government.Law.TAX_HIGH) ? g.taxHigh()
                : government.has(Government.Law.TAX_LOW) ? g.taxLow() : 1);
        justice.setCurfew((government.has(Government.Law.CURFEW) ? g.curfewThieves() : 1)
                * trait(io.github.marcbalastegui.busybusiness.core.town.Tradition::thieves));
    }

    /** Somebody goes to the town hall's desk: their store goes to their family, or is sold, as when somebody dies. */
    private void leaveStore(int day, UUID id) {
        Optional<LocalStore> store = stores.of(id);
        if (store.isEmpty()) return;
        Person p = people.get(id);
        Optional<Person> heir = p == null ? Optional.empty() : heirOf(p).filter(h -> stores.of(h.id()).isEmpty()
                && !government.isMayor(h.id()) && village.villager(h.id()).map(v -> v.employer() == null).orElse(false));
        if (heir.isPresent()) {
            stores.passTo(store.get(), heir.get().id());
            note(day, LifeEvent.Kind.STORE_INHERITED, heir.get(), id, store.get().id());
        } else {
            stores.putUpForSale(store.get(), day);
            note(day, LifeEvent.Kind.STORE_FOR_SALE, p, null, store.get().id());
        }
    }

    /**
     * Somebody who lives alone and has gone broke, or has had no bed for days, ends up sleeping rough (DESIGN.md 6,
     * paso 8): they have a name and a past. They are no neighbours until somebody helps them.
     */
    private void hardLuck(int day, List<UUID> broke, RandomGenerator random) {
        vagrants.night(day, id -> justice.takeFood(day, id, random), random);
        people.keySet().forEach(id -> vagrants.bed(id, hasBed(id)));
        if (vagrants.all().size() >= Vagrants.MOST + size().ordinal() || village.villagers().size() <= tuning.holdOut()) return;
        for (Person p : List.copyOf(people.values())) {
            double chance = broke.contains(p.id()) ? Vagrants.BROKE_CHANCE
                    : vagrants.nightsWithoutBed(p.id()) >= Vagrants.BEDLESS_NIGHTS ? Vagrants.BEDLESS_CHANCE : 0;
            if (chance <= 0 || p.isChild() || p.partner != null || familyOf(p).size() > 1 || steady.test(p.id())
                    || marriedToAPlayer(p.id()) || government.isMayor(p.id()) || stores.of(p.id()).isPresent()
                    || village.villager(p.id()).map(v -> v.employer() != null).orElse(true)
                    || random.nextDouble() >= chance) continue;
            fall(day, p.id(), broke.contains(p.id()) ? Vagrants.Cause.BROKE : Vagrants.Cause.NO_BED);
            return;
        }
    }

    /** This neighbour is one no more: they sleep rough. Public for the tests and the debug command. */
    public Vagrants.Vagrant fall(int day, UUID id, Vagrants.Cause cause) {
        Person p = people.get(id);
        long purse = village.villager(id).map(Villager::purse).orElse(0L);
        Vagrants.Vagrant x = vagrants.add(stateOf(p), purse, cause, day);
        note(day, LifeEvent.Kind.HOMELESS, p, null, null);
        depart(day, p, null);
        return x;
    }

    /**
     * Somebody who slept rough in the woods and comes with a player: one more vagrant here, with the meals the player
     * has already given them.
     */
    public Vagrants.Vagrant takeIn(int day, UUID id, String given, String surname, int meals, boolean fedToday, RandomGenerator random) {
        Person p = new Person(id, given, surname, null, null, 0);
        p.lifespan = lifespan(random);
        p.age = p.lifespan / 3;
        return vagrants.takeIn(stateOf(p), meals, day, fedToday);
    }

    /** Whether there is a bed for one more. */
    public boolean freeBed() { return sleepers() < beds; }

    /** A vagrant who lets themselves be helped, with a bed for them: a neighbour again, without a trade. */
    public boolean house(int day, UUID id) {
        Optional<Vagrants.Vagrant> x = vagrants.get(id);
        if (x.isEmpty() || !x.get().trusts() || !freeBed()) return false;
        vagrants.remove(id);
        Person p = fromState(x.get().person());
        p.hunger = 0;
        people.put(id, p);
        village.addVillager(new Villager(id, village.jobless(), x.get().purse()));
        note(day, LifeEvent.Kind.HOUSED, p, null, null);
        return true;
    }

    /** The last one the chronicle gives for dead of hunger or gone nobody knows where, who is not back. */
    public Optional<String> writtenOff() {
        List<Chronicle.Entry> all = chronicle.entries();
        for (int i = all.size() - 1; i >= 0; i--) {
            Chronicle.Entry e = all.get(i);
            if ((e.kind() == Chronicle.Kind.DIED || e.kind() == Chronicle.Kind.LEFT) && e.name().contains(" ")
                    && all.stream().noneMatch(o -> o.kind() == Chronicle.Kind.RETURNED && o.name().equals(e.name()))) {
                return Optional.of(e.name());
            }
        }
        return Optional.empty();
    }

    /** Somebody the chronicle had written off turns out to be alive, and lives here again. Returns who they are. */
    public UUID comesBack(int day, String name, RandomGenerator random) {
        int space = name.indexOf(' ');
        Person p = new Person(new UUID(random.nextLong(), random.nextLong()), space < 0 ? name : name.substring(0, space),
                space < 0 ? "" : name.substring(space + 1), null, null, 0);
        p.lifespan = lifespan(random);
        p.age = p.lifespan / 3;
        people.put(p.id(), p);
        village.addVillager(new Villager(p.id(), village.jobless(), 0));
        chronicle.write(calendarDay(day), Chronicle.Kind.RETURNED, p.id(), name, "", "");
        return p.id();
    }

    /** When many go hungry the chronicle notes hard times, and when it is over, that too. */
    private void hardTimes(int day, VillageDayReport report) {
        int adults = village.villagers().size();
        if (adults == 0) return;
        double share = report.hungry() / (double) adults;
        if (!hardTimes && share >= town.hardTimes()) {
            hardTimes = true;
            chronicle.write(calendarDay(day), Chronicle.Kind.HARD_TIMES, null, "", "", "");
        } else if (hardTimes && share < town.hardTimesOver()) {
            hardTimes = false;
            chronicle.write(calendarDay(day), Chronicle.Kind.HARD_TIMES_OVER, null, "", "", "");
        }
    }

    /** Villagers who turned up get a name; those who are no longer there are let go of. */
    private void meetEverybody(int day, RandomGenerator random) {
        for (Villager v : village.villagers()) {
            if (people.containsKey(v.id())) continue;
            Person p = new Person(v.id(), freshName(random), Names.surname(culture, random), null, null, 0);
            p.lifespan = lifespan(random);
            // Of any age, but nobody about to die the day the player meets them.
            p.age = random.nextInt(Math.max(1, p.lifespan - tuning.greyDays()));
            // One in three of those without a trade is a teenager.
            if (v.profession().id().equals(Village.JOBLESS) && Math.floorMod(p.id().hashCode(), 3) == 0) p.age %= TEEN_DAYS;
            p.studies = Education.asks(v.profession().id());
            people.put(p.id(), p);
        }
        for (Person p : List.copyOf(people.values())) {
            if (!p.isChild() && village.villager(p.id()).isEmpty()) depart(day, p, heirOf(p).orElse(null));
        }
        feedChildren();
    }

    private int lifespan(RandomGenerator random) {
        return random.nextInt(tuning.minLifespan(), tuning.maxLifespan() + 1);
    }

    /** Days after growing up in which one is still a teenager, if they have no trade (a proposal). */
    public static final int TEEN_DAYS = 20;

    /**
     * A teenager (Marc, 26 Dec): grown up not long ago and still without a trade. They walk about, look and buy, but they
     * do not marry, nor stand for mayor; and the Minecraft layer finds them no work, no beer and no dealer.
     */
    public boolean isTeen(Person p) {
        return !p.isChild() && p.age < TEEN_DAYS
                && village.villager(p.id()).filter(v -> v.employer() == null && v.profession().id().equals(Village.JOBLESS)).isPresent();
    }

    public boolean isElder(Person p) { return p.isElder(tuning.greyDays()); }

    /** Old age (DESIGN.md 6). Nobody ages while the player is away, so nobody is found dead on coming back. */
    private void growOld(int day) {
        for (Person p : List.copyOf(people.values())) {
            if (p.isChild() || steady.test(p.id()) || ++p.age < p.lifespan) continue;
            note(day, LifeEvent.Kind.DIED_OF_OLD_AGE, p, p.partner, null);
            depart(day, p, heirOf(p).orElse(null));
        }
        feedChildren();
    }

    /** A first name nobody in the village has, if there is one left. */
    private String freshName(RandomGenerator random) {
        String name = Names.given(culture, random);
        for (int i = 0; i < 40 && isTaken(name); i++) name = Names.given(culture, random);
        return name;
    }

    private boolean isTaken(String given) { return people.values().stream().anyMatch(p -> p.given().equals(given)); }

    // ---------------------------------------------------------------- hunger

    private void hunger(int day, boolean playerNear) {
        boolean someoneLeft = false;
        for (Villager v : List.copyOf(village.villagers())) {
            Person p = people.get(v.id());
            if (p == null) continue; // left with their partner a moment ago
            boolean ate = v.daysWithoutFood() == 0;
            p.hunger = ate ? Math.max(0, p.hunger - 1) : p.hunger + 1;
            p.calmDays = ate ? p.calmDays + 1 : 0;
            int days = p.hunger;
            if (days >= tuning.sickAt() && !p.ill) note(day, LifeEvent.Kind.FELL_ILL, p, null, null);
            p.ill = days >= tuning.sickAt();
            if (!peopleChange || steady.test(p.id())) {
                p.hunger = Math.min(p.hunger, tuning.leaveAt());
            } else if (days >= tuning.dieAt() && playerNear) {
                note(day, LifeEvent.Kind.DIED, p, p.partner, null);
                depart(day, p, heirOf(p).orElse(null));
            } else if (days >= tuning.leaveAt() && !ate) {
                // One family a night: the others wait to see whether there is enough for them now.
                if (!someoneLeft) someoneLeft = leave(day, p);
                // Far from the player the crisis stops here, so there is always time to do something.
                if (!playerNear) p.hunger = Math.min(p.hunger, tuning.leaveAt());
            }
        }
        feedChildren();
    }

    /** With hardly anybody farming, the one who earns least leaves their trade for the fields. */
    private void fields(int day) {
        long farmers = village.villagers().stream()
                .filter(v -> v.profession().id().equals(FARMER) && !v.worksFullTime()).count();
        boolean few = farmers * tuning.fieldHands() < village.villagers().size();
        emptyFields = few && harvest >= tuning.failedHarvest() ? emptyFields + 1 : 0;
        if (emptyFields < tuning.fieldDays()) return;
        village.villagers().stream()
                .filter(v -> v.employer() == null && !v.profession().id().equals(FARMER) && canKeep.test(v.id()))
                .min(Comparator.comparingLong(v -> v.profession().dailyIncome())).map(Villager::id).ifPresent(id -> {
                    village.changeTrade(id, FARMER);
                    note(day, LifeEvent.Kind.TOOK_TO_THE_FIELDS, people.get(id), null, null);
                    emptyFields = 0;
                });
    }

    /** Mutual aid (DESIGN.md 6): whoever has food to spare gives a meal to somebody who went without, family first. */
    private void shareFood() {
        Set<UUID> gave = new HashSet<>();
        for (Villager h : village.villagers().stream().filter(v -> v.daysWithoutFood() > 0)
                .sorted(Comparator.comparingInt((Villager v) -> people.get(v.id()).hunger).reversed()).toList()) {
            Person me = people.get(h.id());
            village.villagers().stream()
                    .filter(g -> !gave.contains(g.id()) && g.daysWithoutFood() == 0 && g.atHome(Village.FOOD) >= 2)
                    .max(Comparator.comparing((Villager g) -> isFamily(me, g.id()))
                            .thenComparingDouble(g -> g.atHome(Village.FOOD)))
                    .ifPresent(g -> {
                        if (village.shareFood(g.id(), h.id(), 1)) gave.add(g.id());
                    });
        }
    }

    private boolean isFamily(Person me, UUID other) {
        return other.equals(me.partner) || me.isCloseFamilyOf(people.get(other));
    }

    /** They leave with their partner and children, unless only the ones who hold out are left. */
    private boolean leave(int day, Person p) {
        List<Person> family = familyOf(p);
        long adults = family.stream().filter(x -> !x.isChild()).count();
        if (village.villagers().size() - adults < tuning.holdOut()) return false;
        if (family.stream().anyMatch(x -> steady.test(x.id()))) return false; // not without the one who must stay
        goAway(day, family, p);
        return true;
    }

    /** Somebody, their partner and their children. */
    private List<Person> familyOf(Person p) {
        List<Person> family = new ArrayList<>(List.of(p));
        if (p.partner != null && people.containsKey(p.partner)) family.add(people.get(p.partner));
        for (Person child : people.values()) {
            if (child.isChild() && family.stream().anyMatch(x -> !x.isChild() && child.isChildOf(x.id()))) family.add(child);
        }
        return family;
    }

    /** A family leaves the village: to a neighbour village if the region finds them one, or to nowhere. */
    private void goAway(int day, List<Person> family, Person head) {
        List<Emigrant> road = family.stream().map(x -> new Emigrant(stateOf(x),
                x.isChild() ? 0 : village.villager(x.id()).map(Villager::purse).orElse(0L))).toList();
        Optional<String> to = emigration.place(road);
        for (Person x : family) if (x.isChild()) people.remove(x.id());
        List<Person> adults = family.stream().filter(x -> !x.isChild()).toList();
        for (Person x : adults) x.partner = null;
        for (Person x : adults) {
            if (to.isPresent()) {
                events.add(new LifeEvent(day, LifeEvent.Kind.LEFT, x.id(), x.name(), head.id(), null));
                chronicle.write(calendarDay(day), Chronicle.Kind.MOVED_OUT, x.id(), x.name(), to.get(), "");
            } else {
                note(day, LifeEvent.Kind.LEFT, x, head.id(), null);
            }
            depart(day, x, null);
        }
        if (!adults.isEmpty()) leftLately.addLast(new int[]{day, adults.size()});
    }

    private Optional<Person> heirOf(Person p) {
        if (p.partner != null && village.villager(p.partner).isPresent()) return Optional.of(people.get(p.partner));
        return people.values().stream().filter(c -> !c.isChild() && c.isChildOf(p.id())
                && village.villager(c.id()).isPresent()).findFirst();
    }

    /** Takes somebody out of the village. Without an heir, their savings go with them and their store is sold. */
    private void depart(int day, Person p, Person heir) {
        Optional<LocalStore> store = stores.of(p.id());
        if (heir != null && village.villager(p.id()).isPresent()) village.give(p.id(), heir.id(), Long.MAX_VALUE);
        if (heir != null) heir.savings += p.savings;
        if (p.partner != null && people.containsKey(p.partner)) people.get(p.partner).partner = null;
        people.remove(p.id());
        village.removeVillager(p.id());
        store.ifPresent(s -> {
            boolean free = heir != null && village.villager(heir.id()).map(v -> v.employer() == null).orElse(false);
            if (free) {
                stores.passTo(s, heir.id());
                note(day, LifeEvent.Kind.STORE_INHERITED, heir, p.id(), s.id());
            } else {
                stores.putUpForSale(s, day);
                note(day, LifeEvent.Kind.STORE_FOR_SALE, p, null, s.id());
            }
        });
    }

    private void auctions(int day, RandomGenerator random) {
        for (LocalStore s : List.copyOf(stores.all())) {
            if (!s.isForSale() || day < s.auctionEnds) continue;
            Optional<UUID> buyer = stores.auction(s, canKeep, random);
            if (buyer.isPresent()) {
                note(day, LifeEvent.Kind.STORE_SOLD, people.get(buyer.get()), null, s.id());
            } else {
                stores.close(s);
                note(day, LifeEvent.Kind.STORE_GONE, null, null, s.id());
            }
        }
    }

    // ---------------------------------------------------------------- families

    private List<Person> singles(RandomGenerator random) {
        List<Person> out = new ArrayList<>(people.values().stream()
                .filter(p -> !p.isChild() && !isTeen(p) && p.partner == null && !marriedToAPlayer(p.id())).toList());
        Collections.shuffle(out, new java.util.Random(random.nextLong()));
        return out;
    }

    private void firstCouples(RandomGenerator random) {
        List<Person> singles = singles(random);
        int couples = (int) Math.round(singles.size() * tuning.startingCouples() / 2);
        for (int i = 0; i < couples; i++) join(singles.get(2 * i), singles.get(2 * i + 1));
    }

    private void join(Person a, Person b) {
        a.partner = b.id();
        b.partner = a.id();
    }

    /** Where no bed is to spare: one child at a time for each so many grown-ups, and born this much less often. */
    private static final int CROWDED_PER_CHILD = 6;
    private static final double CROWDED_BIRTHS = 0.5;

    private void families(int day, RandomGenerator random) {
        for (Person child : List.copyOf(people.values())) {
            if (!child.isChild() || --child.childDays > 0) continue;
            // A child who has grown up starts without a trade and without money.
            village.addVillager(new Villager(child.id(), village.jobless(), 0));
            note(day, LifeEvent.Kind.GREW_UP, child, null, null);
            // Now they need a bed of their own: without one, they go and look for it in another village.
            if (sleepers() > beds && leave(day, child)) leftLately.removeLast(); // no sign that the village is emptying
        }
        findPartners(day, random);
        for (Person a : List.copyOf(people.values())) {
            if (a.partner == null || a.id().compareTo(a.partner) > 0) continue; // each couple once
            Person b = people.get(a.partner);
            long raising = people.values().stream().filter(c -> c.isChild() && c.isChildOf(a.id())).count();
            if (Math.min(a.calmDays, b.calmDays) < tuning.calmDays() || raising >= tuning.maxChildren()
                    || isElder(a) || isElder(b)) continue;
            // With no beds for when they grow up there are fewer children: most of them would have to leave.
            boolean crowded = people.size() >= beds;
            if (crowded && children() >= Math.max(1, sleepers() / CROWDED_PER_CHILD)) continue;
            if (random.nextDouble() >= tuning.birthChance() * (crowded ? CROWDED_BIRTHS : 1)) continue;
            Person child = new Person(new UUID(random.nextLong(), random.nextLong()), freshName(random),
                    (random.nextBoolean() ? a : b).surname(), a.id(), b.id(), tuning.childDays());
            child.lifespan = lifespan(random);
            people.put(child.id(), child);
            note(day, LifeEvent.Kind.BORN, child, a.id(), null);
        }
        feedChildren();
    }

    private void findPartners(int day, RandomGenerator random) {
        List<Person> singles = singles(random);
        for (Person a : singles) {
            if (a.partner != null || isElder(a) || a.ill || random.nextDouble() >= tuning.coupleChance()) continue;
            Optional<Person> here = singles.stream().filter(b -> b != a && b.partner == null && !isElder(b)
                    && !a.isCloseFamilyOf(b)).findFirst();
            if (here.isEmpty() && (!freeBed() || a.calmDays < tuning.calmDays())) continue;
            Person b = here.orElseGet(() -> newcomer(day, random));
            join(a, b);
            note(day, LifeEvent.Kind.COUPLE, a, b.id(), null);
        }
    }

    /** Somebody from another village, with a little money and no trade yet; the Minecraft layer brings them. */
    private Person newcomer(int day, RandomGenerator random) {
        Person p = new Person(new UUID(random.nextLong(), random.nextLong()), freshName(random),
                Names.surname(culture, random), null, null, 0);
        p.lifespan = lifespan(random);
        p.age = random.nextInt(p.lifespan / 4);
        people.put(p.id(), p);
        village.addVillager(new Villager(p.id(), village.jobless(), tuning.newcomerPurse()));
        note(day, LifeEvent.Kind.CAME_TO_LIVE, p, null, null);
        return p;
    }

    /** Each child eats at their parents' table, or at the best stocked one if they have nobody left. */
    private void feedChildren() {
        Map<UUID, Double> meals = new LinkedHashMap<>();
        for (Person c : people.values()) {
            if (!c.isChild()) continue;
            List<UUID> table = village.villagers().stream().map(Villager::id).filter(c::isChildOf).toList();
            if (table.isEmpty()) {
                table = village.villagers().stream().max(Comparator.comparingDouble(v -> v.atHome(Village.FOOD)))
                        .map(Villager::id).stream().toList();
            }
            for (UUID parent : table) meals.merge(parent, tuning.childMeals() / table.size(), Double::sum);
        }
        for (Villager v : village.villagers()) village.setChildrenMeals(v.id(), meals.getOrDefault(v.id(), 0.0));
    }

    // ---------------------------------------------------------------- saving

    static LifeState.PersonState stateOf(Person p) {
        return new LifeState.PersonState(p.id(), p.given(), p.surname(), p.parentA, p.parentB, p.partner, p.childDays,
                p.age, p.lifespan, p.hunger, p.calmDays, p.ill, p.wounded, p.studies.name(), p.lessons, p.savings);
    }

    static Person fromState(LifeState.PersonState p) {
        Person x = new Person(p.id(), p.given(), p.surname(), p.parentA(), p.parentB(), p.childDays());
        x.partner = p.partner();
        x.age = p.age();
        x.lifespan = p.lifespan();
        x.hunger = p.hunger();
        x.calmDays = p.calmDays();
        x.ill = p.ill();
        if (p.wounded() != null) x.wounded = p.wounded();
        if (p.studies() != null) x.studies = Education.Level.valueOf(p.studies());
        if (p.lessons() != null) x.lessons = p.lessons();
        if (p.savings() != null) x.savings = p.savings();
        return x;
    }

    public LifeState snapshot() {
        return new LifeState(culture, started, lastMorning, emptyFields,
                people.values().stream().map(VillageLife::stateOf).toList(),
                stores.all().stream().map(s -> new LifeState.StoreState(s.shop.snapshot(), s.openedDay, s.keeper,
                        s.markup, s.badDays, s.unpaidWeeks, s.auctionEnds, Map.copyOf(s.costs))).toList(),
                Map.copyOf(stores.underWay), Map.copyOf(stores.gaps), standing.snapshot(),
                marketWeekday, hardTimes, List.copyOf(graves), List.copyOf(chronicle.entries()), calendarOffset,
                justice.snapshot(), government.snapshot(), fearUntil, occupied, assaultDay, assaultFrom,
                size == null ? null : size.name(),
                spouses.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey().toString(),
                        e -> e.getValue().toString(), (a, b) -> a, LinkedHashMap::new)), vagrants.all(), traditionIds, hospital.snapshot(), education.snapshot());
    }

    /** Puts back what was saved, on a village just restored (its villagers remember who they work for). */
    public void restore(LifeState s) {
        started = s.started();
        lastMorning = s.lastMorning();
        emptyFields = s.emptyFields();
        for (var p : s.people()) {
            Person x = fromState(p);
            if (p.studies() == null) village.villager(p.id()).ifPresent(v -> x.studies = Education.asks(v.profession().id()));
            people.put(x.id(), x);
        }
        for (var t : s.stores()) {
            LocalStore x = new LocalStore(Shop.restore(t.shop()), t.openedDay(), t.keeper(), t.markup());
            x.badDays = t.badDays();
            x.unpaidWeeks = t.unpaidWeeks();
            x.auctionEnds = t.auctionEnds();
            x.costs.putAll(t.costs());
            stores.restore(x);
        }
        stores.underWay.putAll(s.underWay());
        stores.gaps.putAll(s.gaps());
        standing.restore(s.standing());
        if (s.marketWeekday() != null && s.marketWeekday() >= 0) marketWeekday = s.marketWeekday();
        hardTimes = s.hardTimes();
        if (s.calendarOffset() != null) setCalendarOffset(s.calendarOffset());
        justice.restore(s.justice());
        government.restore(s.government());
        if (s.fearUntil() != null) fearUntil = s.fearUntil();
        occupied = Boolean.TRUE.equals(s.occupied());
        if (s.assaultDay() != null) assaultDay = s.assaultDay();
        if (s.assaultFrom() != null) assaultFrom = s.assaultFrom();
        if (s.size() != null) size = Size.valueOf(s.size());
        if (s.spouses() != null) s.spouses().forEach((k, x) -> spouses.put(UUID.fromString(k), UUID.fromString(x)));
        if (s.vagrants() != null) vagrants.restore(s.vagrants());
        traditionIds = s.traditions();
        hospital.restore(s.hospital());
        education.restore(s.education());
        applyLaws();
        if (s.graves() != null) graves.addAll(s.graves());
        chronicle.restore(s.chronicle());
        // A world from before the chronicle: it starts today, as if founded now.
        if (started && chronicle.entries().isEmpty()) chronicle.write(calendarDay(lastMorning), Chronicle.Kind.FOUNDED, null, "", "", "");
        feedChildren();
    }
}
