package io.github.marcbalastegui.busybusiness.core.tribe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Those of the tribe who go with a player who has become one of the village, and fight for them (Marc, 28 Dec).
 * <p>
 * What keeps them from being an army for nothing: they eat, they and the player rest a day for each day out, and when one dies the
 * village mourns and trusts less. Trust is not kept here: it is that of {@link TribeTrade}, given with each question,
 * and what changes it comes back in each {@link Event}, for {@link TribeTrade#befriend}.
 */
public final class Companions {
    /** Why nobody comes; {@code NONE} when they do. */
    public enum Refusal { NONE, NOT_OF_THE_VILLAGE, LITTLE_TRUST, MOURNING, ALREADY_OUT, TOO_MANY, TIRED }

    /** What there is in front of them. They never attack villagers nor golems; nor players, nor their own. */
    public enum Target {
        MONSTER, ANIMAL, VILLAGER, GOLEM, PLAYER, TRIBE;

        public boolean canBeAttacked() { return this == MONSTER || this == ANIMAL; }
    }

    /**
     * Something the player has to know, or the village.
     *
     * @param player null when it is nobody's doing
     * @param who    those it happens to
     * @param trust  what it does to the player's trust
     */
    public record Event(Kind kind, UUID player, List<UUID> who, double trust) {
        public enum Kind { HUNGRY, WENT_HOME_HUNGRY, DIED, NEW_WARRIOR }
    }

    /** What the player carries to eat: takes up to so many meals and says how many there were. */
    @FunctionalInterface
    public interface Larder {
        double take(UUID player, double meals);
    }

    /** What is saved. {@code coming}, the days somebody takes the place of who died, and of which kind. */
    public record State(int day, Set<UUID> kin, List<Warrior> warriors, List<Party> parties, List<Coming> coming, int mourningUntil,
                        Map<UUID, Integer> again) {}

    public record Coming(int day, Warrior.Kind kind) {}

    private final CompanionTuning tuning;
    /** The players who are of the village. */
    private final Set<UUID> kin = new LinkedHashSet<>();
    private final Map<UUID, Warrior> warriors = new LinkedHashMap<>();
    private final Map<UUID, Party> parties = new LinkedHashMap<>();
    private final List<Coming> coming = new ArrayList<>();
    /** The first day each player can ask again: or they would take turns, and there would be somebody always. */
    private final Map<UUID, Integer> again = new HashMap<>();
    private int day;
    /** The first day after the mourning. */
    private int mourningUntil;

    private Companions(CompanionTuning tuning) { this.tuning = tuning; }

    public Companions(CompanionTuning tuning, RandomGenerator random) {
        this(tuning);
        for (int i = 0; i < tuning.lancers(); i++) add(Warrior.Kind.LANCER, random);
        for (int i = 0; i < tuning.pairs(); i++) {
            add(Warrior.Kind.BEARER, random);
            add(Warrior.Kind.THROWER, random);
        }
    }

    public int day() { return day; }
    public List<Warrior> warriors() { return List.copyOf(warriors.values()); }
    public Optional<Party> party(UUID player) { return Optional.ofNullable(parties.get(player)); }
    public boolean isMourning() { return day < mourningUntil; }
    public boolean isKin(UUID player) { return kin.contains(player); }

    // ---------------------------------------------------------------- one of the village

    /** Whether the chief lets them try the greasy pole. */
    public boolean mayTry(UUID player, double trust) { return !isKin(player) && !isMourning() && trust >= tuning.trialTrust(); }

    /** They have reached the top: from now on, they are of the village, for good. */
    public boolean reachedTheTop(UUID player, double trust) { return mayTry(player, trust) && kin.add(player); }

    // ---------------------------------------------------------------- going out

    /** Whether so many lancers and so many pairs would go with them now, and if not, why. */
    public Refusal wouldCome(UUID player, double trust, int lancers, int pairs) {
        if (lancers < 0 || pairs < 0 || lancers + pairs == 0) throw new IllegalArgumentException(lancers + " lancers, " + pairs + " pairs");
        if (!isKin(player)) return Refusal.NOT_OF_THE_VILLAGE;
        if (parties.containsKey(player)) return Refusal.ALREADY_OUT;
        if (isMourning()) return Refusal.MOURNING;
        if (trust < tuning.callTrust()) return Refusal.LITTLE_TRUST;
        if (lancers + 2 * pairs > tuning.most()) return Refusal.TOO_MANY;
        return day < again.getOrDefault(player, 0) || lancers > readyLancers().size() || pairs > readyPairs().size() ? Refusal.TIRED : Refusal.NONE;
    }

    /** Those come, following the player; nobody if {@link #wouldCome} says so. */
    public Optional<Party> call(UUID player, double trust, int lancers, int pairs) {
        if (wouldCome(player, trust, lancers, pairs) != Refusal.NONE) return Optional.empty();
        List<UUID> who = new ArrayList<>();
        readyLancers().stream().limit(lancers).forEach(w -> who.add(w.id()));
        readyPairs().stream().limit(pairs).forEach(w -> {
            who.add(w.id());
            who.add(w.mate());
        });
        Party p = new Party(player, who, day, Party.Order.FOLLOW, null, 0);
        parties.put(player, p);
        return Optional.of(p);
    }

    /** How many lancers could go out now, and how many pairs. */
    public int lancersReady() { return readyLancers().size(); }
    public int pairsReady() { return readyPairs().size(); }

    /** Whoever has lost their mate and has no other yet goes as a lancer would, on foot. */
    private List<Warrior> readyLancers() {
        return warriors.values().stream().filter(w -> w.mate() == null && isReady(w)).toList();
    }

    private List<Warrior> readyPairs() {
        return warriors.values().stream().filter(w -> w.kind() == Warrior.Kind.BEARER && w.mate() != null
                && isReady(w) && isReady(warriors.get(w.mate()))).toList();
    }

    private boolean isReady(Warrior w) { return day >= w.restedOn() && parties.values().stream().noneMatch(p -> p.warriors().contains(w.id())); }

    /** The player tells them to follow, or to wait where they are. */
    public boolean order(UUID player, Party.Order order) {
        if (order == Party.Order.ATTACK) throw new IllegalArgumentException("attack whom?");
        return parties.computeIfPresent(player, (id, p) -> p.told(order, null)) != null;
    }

    /** The player points at somebody. They do as they are told, except against who has done them nothing. */
    public boolean attack(UUID player, UUID target, Target what) {
        if (!what.canBeAttacked()) return false;
        return parties.computeIfPresent(player, (id, p) -> p.told(Party.Order.ATTACK, target)) != null;
    }

    /** Whoever they were attacking is dead or gone: back to following. */
    public void targetGone(UUID target) {
        parties.replaceAll((id, p) -> target.equals(p.target()) ? p.told(Party.Order.FOLLOW, null) : p);
    }

    /** They go home, and rest as many days as they have been out; until then, nobody else goes with that player. Returns who. */
    public List<UUID> home(UUID player) {
        Party p = parties.remove(player);
        if (p == null) return List.of();
        int rested = day + (day - p.since() + 1) + 1;
        for (UUID id : p.warriors()) warriors.computeIfPresent(id, (k, w) -> w.restingUntil(rested));
        again.put(player, rested);
        pairUp();
        return p.warriors();
    }

    /** One of them dies, out there or at home. If it is who carried a small one, that one goes on on foot. */
    public Optional<Event> died(UUID warrior) {
        Warrior w = warriors.remove(warrior);
        if (w == null) return Optional.empty();
        if (w.mate() != null) warriors.computeIfPresent(w.mate(), (k, m) -> m.alone());
        coming.add(new Coming(day + tuning.newOne(), w.kind()));
        mourningUntil = Math.max(mourningUntil, day + tuning.mourning() + 1);
        UUID player = null;
        for (Party p : List.copyOf(parties.values())) {
            if (!p.warriors().contains(warrior)) continue;
            player = p.player();
            Party left = p.without(warrior);
            parties.put(player, left);
            if (left.warriors().isEmpty()) home(player);
        }
        pairUp();
        return Optional.of(new Event(Event.Kind.DIED, player, List.of(warrior), player == null ? 0 : tuning.death()));
    }

    // ---------------------------------------------------------------- each day

    /** A new day. Those who are out have eaten of what their player carries; if there was not enough, they do not stay for long. */
    public List<Event> nextDay(Larder larder, RandomGenerator random) {
        List<Event> out = new ArrayList<>();
        for (Party p : List.copyOf(parties.values())) {
            double need = p.warriors().size() * tuning.mealsADay();
            if (larder.take(p.player(), need) >= need - 1e-9) {
                parties.put(p.player(), p.hungryFor(0));
                continue;
            }
            parties.put(p.player(), p.hungryFor(p.hungry() + 1));
            boolean enough = p.hungry() + 1 > tuning.patience();
            if (enough) home(p.player());
            out.add(new Event(enough ? Event.Kind.WENT_HOME_HUNGRY : Event.Kind.HUNGRY, p.player(), p.warriors(), enough ? tuning.deserted() : tuning.hungry()));
        }
        day++;
        again.values().removeIf(d -> d <= day);
        for (Coming c : List.copyOf(coming)) {
            if (c.day() > day) continue;
            coming.remove(c);
            out.add(new Event(Event.Kind.NEW_WARRIOR, null, List.of(add(c.kind(), random)), 0));
        }
        return out;
    }

    private UUID add(Warrior.Kind kind, RandomGenerator random) {
        UUID id = new UUID(random.nextLong(), random.nextLong());
        warriors.put(id, new Warrior(id, kind, null, day));
        pairUp();
        return id;
    }

    /** Whoever carries, or is carried, and is alone at home finds another. */
    private void pairUp() {
        while (true) {
            Optional<Warrior> under = alone(Warrior.Kind.BEARER), over = alone(Warrior.Kind.THROWER);
            if (under.isEmpty() || over.isEmpty()) return;
            warriors.put(under.get().id(), under.get().with(over.get().id()));
            warriors.put(over.get().id(), over.get().with(under.get().id()));
        }
    }

    private Optional<Warrior> alone(Warrior.Kind kind) {
        return warriors.values().stream().filter(w -> w.kind() == kind && w.mate() == null
                && parties.values().stream().noneMatch(p -> p.warriors().contains(w.id()))).findFirst();
    }

    // ---------------------------------------------------------------- saving

    public State snapshot() {
        return new State(day, Set.copyOf(kin), List.copyOf(warriors.values()), List.copyOf(parties.values()), List.copyOf(coming), mourningUntil,
                Map.copyOf(again));
    }

    public static Companions restore(CompanionTuning tuning, State s) {
        Companions c = new Companions(tuning);
        c.day = s.day();
        c.kin.addAll(s.kin());
        s.warriors().forEach(w -> c.warriors.put(w.id(), w));
        s.parties().forEach(p -> c.parties.put(p.player(), p));
        c.coming.addAll(s.coming());
        c.mourningUntil = s.mourningUntil();
        c.again.putAll(s.again());
        return c;
    }
}
