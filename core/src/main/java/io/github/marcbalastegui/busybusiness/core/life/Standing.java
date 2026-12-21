package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.save.StandingState;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * What the people of one village think of each player (DESIGN.md 6, "El jugador como vecino"): an opinion per
 * villager, the fame that comes out of them, the letter that makes a player a neighbour, the rumours of what they did
 * and the short errands the keepers give. Players are told apart by their id; a village knows nothing of the others.
 */
public final class Standing {
    /** What a player is in this village. */
    public enum Level { STRANGER, NEIGHBOUR, HONOURED }

    /** Bring goods to a keeper, or carry a parcel of theirs to a neighbour. */
    public enum ErrandKind { BRING, DELIVER }

    /** Something that happened between the village and a player, for the Minecraft layer to tell. */
    public record Note(int day, Kind kind, UUID player, UUID person, UUID errand) {
        public enum Kind { ERRAND_DONE, ERRAND_FAILED, LETTER_GIVEN, LETTER_TAKEN_BACK }
    }

    /**
     * A short errand a keeper offers.
     *
     * @param good      what to bring, or null for a parcel
     * @param recipient who gets the parcel, or null
     * @param pay       what the keeper pays when it is done
     */
    public static final class Errand {
        final UUID id;
        final UUID store;
        final UUID keeper;
        final ErrandKind kind;
        final String good;
        final int units;
        final UUID recipient;
        final long pay;
        final int offeredDay;
        /** The neighbour village the recipient lives in, or null if here. */
        final String place;
        final String recipientName;
        /** Days on the road to that village. */
        final int days;
        UUID player;
        int dueDay = -1;
        /** What the keeper set aside from the till for it when it was taken: the player is paid that, whatever comes. */
        long held;

        Errand(UUID id, UUID store, UUID keeper, ErrandKind kind, String good, int units, UUID recipient, long pay,
               int offeredDay) {
            this(id, store, keeper, kind, good, units, recipient, pay, offeredDay, null, null, 0);
        }

        Errand(UUID id, UUID store, UUID keeper, ErrandKind kind, String good, int units, UUID recipient, long pay,
               int offeredDay, String place, String recipientName, int days) {
            this.place = place;
            this.recipientName = recipientName;
            this.days = days;
            this.id = id;
            this.store = store;
            this.keeper = keeper;
            this.kind = kind;
            this.good = good;
            this.units = units;
            this.recipient = recipient;
            this.pay = pay;
            this.offeredDay = offeredDay;
        }

        public UUID id() { return id; }
        public UUID store() { return store; }
        public UUID keeper() { return keeper; }
        public ErrandKind kind() { return kind; }
        public String good() { return good; }
        public int units() { return units; }
        public UUID recipient() { return recipient; }
        /** The neighbour village the parcel goes to, or null if it stays here (DESIGN.md 6, "Entre aldeas"). */
        public String place() { return place; }
        /** The recipient's name, when they live in another village. */
        public String recipientName() { return recipientName; }
        public long pay() { return pay; }
        /** Who took it, or null while it is on offer. */
        public UUID player() { return player; }
        /** The last day to do it, or -1 while it is on offer. */
        public int dueDay() { return dueDay; }
    }

    /** How many errands a keeper gives in one day (Marc, 18 Dec: more than one; three is a proposal). */
    public static final int ERRANDS_A_DAY = 3;

    /** The errands of one store taken on a day. */
    private record Taken(int day, int count) {}

    /** Each store's last day errands of theirs were taken, and how many (the same one is not offered again). */
    private final Map<UUID, Taken> taken = new HashMap<>();

    private int takenToday(UUID store, int day) {
        Taken t = taken.get(store);
        return t == null || t.day() != day ? 0 : t.count();
    }

    /** What somebody saw a player do: those who know tell it on, and it changes what the others think. */
    static final class Rumour {
        final UUID player;
        final double change;
        final int day;
        final Set<UUID> knowers = new HashSet<>();

        Rumour(UUID player, double change, int day) {
            this.player = player;
            this.change = change;
            this.day = day;
        }
    }

    private final StandingTuning tuning;
    private final Map<UUID, Person> people;
    private final Village village;
    private final Catalog catalog;
    private final Stores stores;
    /** Player, then villager: from -100 to 100. */
    private final Map<UUID, Map<UUID, Double>> opinions = new LinkedHashMap<>();
    private final Map<UUID, Level> letters = new HashMap<>();
    /** Those who had land here before a letter was needed: they stay neighbours (decided by Marc on 17 Dec). */
    private final Set<UUID> landedBefore = new HashSet<>();
    private final List<Rumour> rumours = new ArrayList<>();
    private final List<Errand> errands = new ArrayList<>();
    private final List<Note> notes = new ArrayList<>();
    private final Chronicle chronicle;
    /** The calendar date of a day of the village, for the chronicle. */
    java.util.function.IntUnaryOperator date = d -> d;
    /** The last night each player sat by the fire: once a night counts. Not saved (at worst, twice after a restart). */
    private final Map<UUID, Integer> campfire = new HashMap<>();
    /** Someone who lives in a neighbour village, to send a parcel to. */
    public record Abroad(String place, UUID person, String name, int days) {}
    /** Somebody of a neighbour village the player has been to, if any (the region says). */
    java.util.function.Function<RandomGenerator, Optional<Abroad>> abroad = r -> Optional.empty();

    Standing(StandingTuning tuning, Map<UUID, Person> people, Village village, Catalog catalog, Stores stores,
             Chronicle chronicle) {
        this.chronicle = chronicle;
        this.tuning = tuning;
        this.people = people;
        this.village = village;
        this.catalog = catalog;
        this.stores = stores;
    }

    // ---------------------------------------------------------------- opinion and fame

    /** What this villager thinks of the player, from -100 to 100; 0 if they do not know them. */
    public double opinion(UUID player, UUID person) {
        return opinions.getOrDefault(player, Map.of()).getOrDefault(person, 0.0);
    }

    /** The fame of the player here: what the grown-ups think of them on average, counting 0 for who does not know them. */
    public double fame(UUID player) {
        List<Person> adults = people.values().stream().filter(p -> !p.isChild()).toList();
        if (adults.isEmpty()) return 0;
        return adults.stream().mapToDouble(p -> opinion(player, p.id())).sum() / adults.size();
    }

    /** The players this village has an opinion of. */
    public Set<UUID> players() { return Collections.unmodifiableSet(opinions.keySet()); }

    /** Who here thinks best (or worst) of the player. */
    public List<UUID> byOpinion(UUID player, boolean best, int limit) {
        Comparator<Map.Entry<UUID, Double>> order = Map.Entry.comparingByValue();
        return opinions.getOrDefault(player, Map.of()).entrySet().stream()
                .filter(e -> best ? e.getValue() > 0 : e.getValue() < 0)
                .sorted(best ? order.reversed() : order).limit(limit).map(Map.Entry::getKey).toList();
    }

    /** How fast they take to a stranger who does them good (the village's traditions). */
    private double welcome = 1;

    void setWelcome(double welcome) { this.welcome = Math.max(0, welcome); }

    /** Something that only this villager feels (a purchase, a job well paid): nobody else hears about it. */
    public void touch(UUID player, UUID person, double change) {
        if (!people.containsKey(person)) return;
        if (change > 0 && level(player) == Level.STRANGER) change *= welcome;
        opinions.computeIfAbsent(player, k -> new LinkedHashMap<>())
                .merge(person, change, (a, b) -> clamp(a + b));
    }

    /**
     * Something the player did that these villagers saw: it changes what they think and, from tonight, they tell it.
     * The Minecraft layer says who saw it (DESIGN.md 6: within 16 blocks).
     */
    public void deed(int day, UUID player, Iterable<UUID> witnesses, double change) {
        Rumour r = new Rumour(player, change, day);
        for (UUID w : witnesses) {
            if (!people.containsKey(w) || people.get(w).isChild()) continue;
            touch(player, w, change);
            r.knowers.add(w);
        }
        if (!r.knowers.isEmpty()) rumours.add(r);
    }

    /** Something that reaches the neighbour villages whole, not halved (DESIGN.md 6: a grave crime). */
    public record News(UUID player, double change) {}

    private final List<News> wholeNews = new ArrayList<>();

    public void travelsWhole(UUID player, double change) { wholeNews.add(new News(player, change)); }

    /** The news that go whole to the neighbour villages tonight; taken by the region. */
    public List<News> takeWholeNews() {
        List<News> out = List.copyOf(wholeNews);
        wholeNews.clear();
        return out;
    }

    /**
     * What travellers tell of the player, from another village (DESIGN.md 6, "Entre aldeas"): every grown-up here
     * hears it, up to {@link StandingTuning#hearsayCap} unless it comes whole.
     *
     * @return how much the fame here moved
     */
    public double hearFromAfar(UUID player, double change, boolean whole) {
        double before = fame(player);
        for (Person p : List.copyOf(people.values())) {
            if (p.isChild()) continue;
            if (whole) touch(player, p.id(), change);
            else hear(player, p.id(), change);
        }
        return fame(player) - before;
    }

    /** What somebody heard moves their opinion, but only up to {@link StandingTuning#hearsayCap}. */
    private void hear(UUID player, UUID person, double change) { upTo(player, person, change, tuning.hearsayCap()); }

    /** Moves an opinion, but not beyond {@code cap} either way (nor back, if it is beyond already). */
    private void upTo(UUID player, UUID person, double change, double cap) {
        double now = opinion(player, person);
        double next = change > 0 ? Math.min(now + change, Math.max(now, cap)) : Math.max(now + change, Math.min(now, -cap));
        touch(player, person, next - now);
    }

    /**
     * Each night, for a shop the player keeps in this village: each customer thinks of the player a little more as
     * they think of the shop (DESIGN.md 6: abusing prices lowers the fame, a fair shop raises it).
     */
    public void shopKept(UUID player, UUID shop) {
        for (var v : village.villagers()) {
            Double o = v.opinions().get(shop);
            if (o == null) continue;
            touch(player, v.id(), o * tuning.shopShare()); // with what is forgotten each night, it settles at o
        }
    }

    /**
     * The player sits by the campfire at night (DESIGN.md 6): each grown-up there thinks a little better of them, up
     * to {@code cap}. Once a night.
     *
     * @return whether it counted (not if they had already been tonight)
     */
    boolean campfire(int night, UUID player, Iterable<UUID> present, double each, double cap) {
        if (campfire.getOrDefault(player, Integer.MIN_VALUE) >= night) return false;
        campfire.put(player, night);
        for (UUID p : present) {
            if (people.containsKey(p) && !people.get(p).isChild()) upTo(player, p, each, cap);
        }
        return true;
    }

    /** The player bought from a keeper of the village. */
    public void bought(UUID player, UUID keeper) { touch(player, keeper, tuning.purchase()); }

    private static double clamp(double x) { return Math.max(-100, Math.min(100, x)); }

    // ---------------------------------------------------------------- the letter

    /** What the player is here: their letter, or a stranger without one. */
    public Level level(UUID player) {
        Level l = letters.getOrDefault(player, Level.STRANGER);
        return landedBefore.contains(player) && l == Level.STRANGER ? Level.NEIGHBOUR : l;
    }

    /** The fame the next letter needs, or empty if they have the best one. */
    public Optional<Double> nextAt(UUID player) {
        return switch (level(player)) {
            case STRANGER -> Optional.of(tuning.neighbourAt());
            case NEIGHBOUR -> Optional.of(tuning.honouredAt());
            case HONOURED -> Optional.empty();
        };
    }

    /**
     * The player asks the mayor (or the clerk, until there is a town hall) for their letter: with fame enough, they
     * go up one level.
     */
    public Optional<Level> askForLetter(int day, UUID player) {
        Optional<Double> needed = nextAt(player);
        if (needed.isEmpty() || fame(player) < needed.get()) return Optional.empty();
        Level next = Level.values()[level(player).ordinal() + 1];
        letters.put(player, next);
        notes.add(new Note(day, Note.Kind.LETTER_GIVEN, player, null, null));
        chronicle.player(date.applyAsInt(day), next == Level.HONOURED ? Chronicle.Kind.PLAYER_HONOURED : Chronicle.Kind.PLAYER_NEIGHBOUR,
                player);
        return Optional.of(next);
    }

    /**
     * The letter without earning it, for trying things out: everybody comes to think of the player at least as well
     * as the letter asks for (and a little more, so that it is not taken back at the first slip).
     */
    public void grant(int day, UUID player, Level level) {
        if (level == Level.STRANGER) throw new IllegalArgumentException("no letter makes a stranger");
        double needed = Math.min(100, (level == Level.HONOURED ? tuning.honouredAt() : tuning.neighbourAt()) + 5);
        for (Person p : List.copyOf(people.values())) {
            if (!p.isChild() && opinion(player, p.id()) < needed) touch(player, p.id(), needed - opinion(player, p.id()));
        }
        letters.put(player, level);
        chronicle.player(date.applyAsInt(day), level == Level.HONOURED ? Chronicle.Kind.PLAYER_HONOURED : Chronicle.Kind.PLAYER_NEIGHBOUR,
                player);
    }

    /** A player who already had land here when letters came in: a neighbour for good. */
    public void hadLandBefore(UUID player) { landedBefore.add(player); }

    /** Below half the fame it needed, the mayor takes the letter back, one level a night. */
    private void reviewLetters(int day) {
        for (UUID player : List.copyOf(letters.keySet())) {
            Level l = letters.get(player);
            if (l == Level.STRANGER) continue;
            double needed = l == Level.HONOURED ? tuning.honouredAt() : tuning.neighbourAt();
            if (fame(player) >= needed * tuning.keepShare()) continue;
            Level down = Level.values()[l.ordinal() - 1];
            if (down == Level.STRANGER && landedBefore.contains(player)) {
                letters.remove(player);
                continue; // their land keeps them a neighbour
            }
            letters.put(player, down);
            notes.add(new Note(day, Note.Kind.LETTER_TAKEN_BACK, player, null, null));
        }
    }

    // ---------------------------------------------------------------- errands

    public List<Errand> errands() { return Collections.unmodifiableList(errands); }

    /** What the keepers offer today. */
    public List<Errand> offered() { return errands.stream().filter(e -> e.player == null).toList(); }

    public Optional<Errand> errandOf(UUID player) {
        return errands.stream().filter(e -> player.equals(e.player)).findFirst();
    }

    /**
     * What the keeper of this store offers today, when a player asks: a few errands a day, one after another, and none while
     * one of theirs is under way or if there is no money to pay it. Asked again, it is the same until it is taken.
     */
    public Optional<Errand> offerOf(int day, UUID store) {
        errands.removeIf(e -> e.player == null && e.offeredDay < day);
        Optional<Errand> mine = errands.stream().filter(e -> e.store.equals(store)).findFirst();
        if (mine.isPresent()) return mine.filter(e -> e.player == null);
        int before = takenToday(store, day);
        if (before >= ERRANDS_A_DAY) return Optional.empty(); // today's are done
        Optional<LocalStore> s = stores.all().stream().filter(x -> x.id().equals(store)).findFirst();
        if (s.isEmpty() || s.get().isForSale() || people.get(s.get().keeper) == null || people.get(s.get().keeper).ill) {
            return Optional.empty();
        }
        RandomGenerator random = new java.util.Random(store.getMostSignificantBits() ^ store.getLeastSignificantBits() * 31 ^ day * 7919L
                ^ before * 104729L);
        boolean bring = random.nextBoolean();
        Optional<Errand> e = bring ? bringOffer(day, s.get(), random) : deliverOffer(day, s.get(), random);
        if (e.isEmpty()) e = bring ? deliverOffer(day, s.get(), random) : bringOffer(day, s.get(), random);
        e.ifPresent(errands::add);
        return e;
    }

    /** Something the store sells and has little of, worth what the keeper can pay twice over. */
    private Optional<Errand> bringOffer(int day, LocalStore s, RandomGenerator random) {
        Optional<Good> good = catalog.goods().stream().filter(g -> s.shop.sells(g.id()))
                .min(Comparator.comparingInt((Good g) -> s.shop.stockOf(g.id())).thenComparing(Good::id));
        if (good.isEmpty()) return Optional.empty();
        long fair = Math.max(1, village.fairPrice(good.get().id()));
        int units = (int) Math.max(1, Math.min(64, tuning.errandWorth() / fair));
        // In whole emeralds: that is how the player is paid.
        long pay = Math.max(1, Math.round(fair * units * tuning.errandMarkup() / Money.SCALE)) * Money.SCALE;
        if (s.shop.till() < 2 * pay) return Optional.empty();
        return Optional.of(new Errand(new UUID(random.nextLong(), random.nextLong()), s.id(), s.keeper,
                ErrandKind.BRING, good.get().id(), units, null, pay, day));
    }

    /**
     * A parcel for a grown-up neighbour, who is not the keeper's own household; one time in three, for somebody in a
     * neighbour village, paid an emerald for each day on the road and one more.
     */
    private Optional<Errand> deliverOffer(int day, LocalStore s, RandomGenerator random) {
        if (random.nextInt(3) == 0) {
            Optional<Abroad> far = abroad.apply(random);
            if (far.isPresent()) {
                long pay = Money.emeralds(1 + far.get().days());
                if (s.shop.till() >= 2 * pay) {
                    return Optional.of(new Errand(new UUID(random.nextLong(), random.nextLong()), s.id(), s.keeper,
                            ErrandKind.DELIVER, null, 0, far.get().person(), pay, day, far.get().place(),
                            far.get().name(), far.get().days()));
                }
            }
        }
        if (s.shop.till() < 2 * tuning.deliveryTip()) return Optional.empty();
        Person keeper = people.get(s.keeper);
        List<Person> others = people.values().stream().filter(p -> !p.isChild() && !p.id().equals(s.keeper)
                && !p.id().equals(keeper.partner)).toList();
        if (others.isEmpty()) return Optional.empty();
        Person to = others.get(random.nextInt(others.size()));
        return Optional.of(new Errand(new UUID(random.nextLong(), random.nextLong()), s.id(), s.keeper,
                ErrandKind.DELIVER, null, 0, to.id(), tuning.deliveryTip(), day));
    }

    /** The player takes an errand on offer: one at a time, with {@link StandingTuning#errandDays} to do it. */
    public boolean take(int day, UUID player, UUID errand) {
        if (errandOf(player).isPresent()) return false;
        Optional<Errand> e = errands.stream().filter(x -> x.id.equals(errand) && x.player == null).findFirst();
        if (e.isEmpty()) return false;
        e.get().player = player;
        e.get().dueDay = day + tuning.errandDays() - 1 + 2 * e.get().days; // there and back
        taken.put(e.get().store, new Taken(day, takenToday(e.get().store, day) + 1));
        // The keeper sets the money aside now: what the till does meanwhile does not leave the player unpaid.
        storeOf(e.get().store).ifPresent(s -> {
            e.get().held = Math.min(e.get().pay, s.shop.till());
            s.shop.takeFromTill(e.get().held);
        });
        return true;
    }

    /**
     * The player has done their errand (the Minecraft layer has checked the goods or the parcel): the goods go to the
     * store, the keeper pays from the till and thinks better of them, and so does whoever got the parcel.
     *
     * @return what they are paid, or empty if they had no such errand
     */
    public Optional<Long> done(int day, UUID player) {
        Optional<Errand> found = errandOf(player);
        if (found.isEmpty()) return Optional.empty();
        Errand e = found.get();
        errands.remove(e);
        Optional<LocalStore> store = storeOf(e.store);
        long paid = e.held;
        if (store.isPresent()) {
            if (e.kind == ErrandKind.BRING) store.get().shop.stock(e.good, e.units);
            long more = Math.min(e.pay - paid, store.get().shop.till()); // only if it could not all be set aside
            store.get().shop.takeFromTill(more);
            paid += more;
        }
        // The keeper, and whoever got the parcel, tell it on.
        deed(day, player, List.of(e.keeper), tuning.errandDone());
        if (e.recipient != null && e.place == null) deed(day, player, List.of(e.recipient), tuning.parcelReceived());
        notes.add(new Note(day, Note.Kind.ERRAND_DONE, player, e.keeper, e.id));
        return Optional.of(paid);
    }

    /** The player gives up their errand: as if it had not been done in time. */
    public void giveUp(int day, UUID player) { errandOf(player).ifPresent(e -> fail(day, e)); }

    private Optional<LocalStore> storeOf(UUID store) {
        return stores.all().stream().filter(s -> s.id().equals(store)).findFirst();
    }

    /** An errand that will not be done: what was set aside goes back to the till. */
    private void drop(Errand e) {
        errands.remove(e);
        if (e.held > 0) storeOf(e.store).ifPresent(s -> s.shop.addToTill(e.held));
        e.held = 0;
    }

    private void fail(int day, Errand e) {
        drop(e);
        deed(day, e.player, List.of(e.keeper), tuning.errandFailed());
        notes.add(new Note(day, Note.Kind.ERRAND_FAILED, e.player, e.keeper, e.id));
    }

    // ---------------------------------------------------------------- the night

    /** Errands out of time, rumours that go round, opinions that fade and letters taken back. */
    void night(int day, RandomGenerator random) {
        for (Errand e : List.copyOf(errands)) {
            boolean gone = !people.containsKey(e.keeper)
                    || e.recipient != null && e.place == null && !people.containsKey(e.recipient);
            if (e.player != null && day >= e.dueDay && !gone) fail(day, e);
            else if (gone) drop(e); // nobody to blame: it is let go of
        }
        spread(day, random);
        for (Map<UUID, Double> of : opinions.values()) {
            of.keySet().retainAll(people.keySet());
            of.replaceAll((who, x) -> x * (1 - tuning.forget()));
            of.values().removeIf(x -> Math.abs(x) < 0.05);
        }
        reviewLetters(day);
    }

    /** Each one who knows tells a few others, family first; who hears it thinks a part of what the witness did. */
    private void spread(int day, RandomGenerator random) {
        rumours.removeIf(r -> day - r.day >= tuning.rumourDays());
        for (Rumour r : rumours) {
            r.knowers.retainAll(people.keySet());
            Set<UUID> heard = new HashSet<>();
            for (UUID k : List.copyOf(r.knowers)) {
                Person teller = people.get(k);
                List<Person> listeners = new ArrayList<>(people.values().stream().filter(p -> !p.isChild()
                        && !r.knowers.contains(p.id()) && !heard.contains(p.id())).toList());
                Collections.shuffle(listeners, new java.util.Random(random.nextLong()));
                listeners.sort(Comparator.comparing((Person p) -> !(p.id().equals(teller.partner)
                        || teller.isCloseFamilyOf(p))));
                for (Person p : listeners.subList(0, Math.min(tuning.tellEach(), listeners.size()))) {
                    hear(r.player, p.id(), r.change * tuning.heard());
                    heard.add(p.id());
                }
            }
            r.knowers.addAll(heard);
        }
    }

    /** What happened since the last call, for the Minecraft layer to tell; then it is forgotten. */
    public List<Note> takeNotes() {
        List<Note> out = List.copyOf(notes);
        notes.clear();
        return out;
    }

    // ---------------------------------------------------------------- saving

    StandingState snapshot() {
        List<StandingState.OpinionState> o = new ArrayList<>();
        opinions.forEach((player, of) -> of.forEach((person, x) -> o.add(new StandingState.OpinionState(player, person, x))));
        List<StandingState.LetterState> l = new ArrayList<>();
        letters.forEach((k, v) -> l.add(new StandingState.LetterState(k, v.name())));
        return new StandingState(o, l, List.copyOf(landedBefore),
                rumours.stream().map(r -> new StandingState.RumourState(r.player, r.change, r.day, List.copyOf(r.knowers))).toList(),
                errands.stream().map(e -> new StandingState.ErrandState(e.id, e.store, e.keeper, e.kind.name(), e.good,
                        e.units, e.recipient, e.place, e.recipientName, e.days, e.pay, e.offeredDay, e.player,
                        e.dueDay, e.held)).toList(),
                taken.entrySet().stream().map(t -> new StandingState.TakenState(t.getKey(), t.getValue().day(),
                        t.getValue().count())).toList());
    }

    void restore(StandingState s) {
        if (s == null) return; // a world from before the player was a neighbour
        if (s.opinions() != null) {
            for (var o : s.opinions()) opinions.computeIfAbsent(o.player(), k -> new LinkedHashMap<>()).put(o.person(), o.value());
        }
        if (s.letters() != null) s.letters().forEach(x -> letters.put(x.player(), Level.valueOf(x.level())));
        if (s.landedBefore() != null) landedBefore.addAll(s.landedBefore());
        if (s.rumours() != null) {
            for (var r : s.rumours()) {
                Rumour x = new Rumour(r.player(), r.change(), r.day());
                x.knowers.addAll(r.knowers());
                rumours.add(x);
            }
        }
        if (s.errands() != null) {
            for (var e : s.errands()) {
                Errand x = new Errand(e.id(), e.store(), e.keeper(), ErrandKind.valueOf(e.kind()), e.good(), e.units(),
                        e.recipient(), e.pay(), e.offeredDay(), e.place(), e.recipientName(), e.days());
                x.player = e.player();
                x.dueDay = e.dueDay();
                x.held = e.held();
                errands.add(x);
            }
        }
        if (s.taken() != null) s.taken().forEach(t -> taken.put(t.store(), new Taken(t.day(), Math.max(1, t.count()))));
    }
}
