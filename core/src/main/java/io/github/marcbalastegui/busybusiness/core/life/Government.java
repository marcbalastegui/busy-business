package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.crime.Justice;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/**
 * Who governs the village and with which laws (DESIGN.md 6, "Elecciones y leyes", proposals of Claude approved by
 * Marc on 17 Dec). Once a season, on its last day, the village votes. Three days before, the candidates are posted:
 * the two neighbours with the best name, the mayor (unless they are hated) and any player who signed up. Each brings
 * two laws, and each grown-up votes for whom they like best, adding what the laws would do for them.
 *
 * <p>A player who wins governs from the desk: their two laws, and public works out of the treasury, which is never
 * their pocket. The old mayor stays as their clerk and keeps doing the papers. With a third of the village hungry four
 * days running, or the mayor caught in a crime, the village votes again early.
 */
public final class Government {
    /** The laws, two at a time at most (DESIGN.md 6). */
    public enum Law {
        TAX_HIGH, TAX_LOW, FOOD_CAP, CURFEW, POOR_RELIEF, MORE_HOLIDAYS, FEWER_HOLIDAYS, DEAR_LICENCES;

        /** The law it cannot go with. */
        public Optional<Law> opposite() {
            return switch (this) {
                case TAX_HIGH -> Optional.of(TAX_LOW);
                case TAX_LOW -> Optional.of(TAX_HIGH);
                case MORE_HOLIDAYS -> Optional.of(FEWER_HOLIDAYS);
                case FEWER_HOLIDAYS -> Optional.of(MORE_HOLIDAYS);
                default -> Optional.empty();
            };
        }

        /** Whether these laws may go together: two at most, none against another. */
        public static boolean fit(List<Law> laws) {
            if (laws.size() > 2 || Set.copyOf(laws).size() != laws.size()) return false;
            return laws.stream().noneMatch(l -> l.opposite().map(laws::contains).orElse(false));
        }
    }

    /** Who stands, with the laws they bring. */
    public record Candidate(UUID id, boolean player, List<Law> laws) {}

    /** How a vote went: the candidates in the order of the board, their votes, and who won. */
    public record Result(int date, List<Candidate> candidates, List<Integer> votes, int winner, boolean early) {
        public Candidate elected() { return candidates.get(winner); }
    }

    /** The desk changes hands: the Minecraft layer gives the trade of mayor to {@code takes}. */
    public record Change(UUID leaves, UUID takes) {}

    private final GovTuning tuning;
    private final Village village;
    private final Map<UUID, Person> people;
    private final Standing standing;
    private final Stores stores;
    private final Justice justice;
    private final Chronicle chronicle;
    private final IntUnaryOperator date;
    private final Predicate<Person> elder;
    /** Who may leave their trade for the desk (not the banker, the clerk...): the Minecraft layer says. */
    private Predicate<UUID> canStand = id -> true;
    /** What a villager who goes to the desk does with their store: the village life knows. */
    private java.util.function.BiConsumer<Integer, UUID> leaveStore = (day, id) -> { };

    private UUID mayor;
    private boolean playerMayor;
    /** The old mayor who does the papers for a player mayor; the one at the desk. */
    private UUID clerk;
    private final EnumSet<Law> laws = EnumSet.noneOf(Law.class);
    /** What each grown-up thinks of a villager mayor (a player's is their opinion of the player). */
    private final Map<UUID, Double> approval = new LinkedHashMap<>();
    private final List<Candidate> candidates = new ArrayList<>();
    /** The date of the next vote, or -1 when there is no campaign. */
    private int voteDate = -1;
    private boolean early;
    /** Players who signed up for the next vote, with their laws. */
    private final Map<UUID, List<Law>> signedUp = new LinkedHashMap<>();
    /** Who each player voted for this time. */
    private final Map<UUID, UUID> playerVotes = new LinkedHashMap<>();
    /** Villagers a player paid for their vote, this time. */
    private final Map<UUID, UUID> bribes = new LinkedHashMap<>();
    private int hungryDays;
    /** The season of the last evening, for each neighbour's mood of the season. */
    private int season;
    private Result last;
    private final List<Change> changes = new ArrayList<>();

    Government(GovTuning tuning, Village village, Map<UUID, Person> people, Standing standing, Stores stores,
               Justice justice, Chronicle chronicle, IntUnaryOperator date, Predicate<Person> elder) {
        this.tuning = tuning;
        this.village = village;
        this.people = people;
        this.standing = standing;
        this.stores = stores;
        this.justice = justice;
        this.chronicle = chronicle;
        this.date = date;
        this.elder = elder;
    }

    public GovTuning tuning() { return tuning; }
    void setCanStand(Predicate<UUID> canStand) { this.canStand = canStand; }
    void setLeaveStore(java.util.function.BiConsumer<Integer, UUID> leaveStore) { this.leaveStore = leaveStore; }
    /** The laws changed: the village puts them in force at once. */
    private Runnable lawsChanged = () -> { };
    void onLawsChanged(Runnable lawsChanged) { this.lawsChanged = lawsChanged; }
    /** Without elections the mayor and the laws stay as they are (for the simulator, to compare). */
    private boolean elections = true;
    public void setElections(boolean elections) { this.elections = elections; }

    /** These laws, whoever governs (for the simulator, to see what each one does). */
    public void impose(List<Law> chosen) {
        laws.clear();
        laws.addAll(chosen);
        lawsChanged.run();
    }

    // ---------------------------------------------------------------- who governs

    /** The mayor: a villager, or a player if {@link #isPlayerMayor()}. Null until the first is known. */
    public UUID mayor() { return mayor; }
    public boolean isPlayerMayor() { return playerMayor; }
    public boolean isMayor(UUID id) { return id != null && id.equals(mayor); }
    /** The villager at the desk: the mayor, or the clerk of a player mayor. */
    public UUID atTheDesk() { return playerMayor ? clerk : mayor; }
    public Set<Law> laws() { return Collections.unmodifiableSet(laws); }
    public boolean has(Law law) { return laws.contains(law); }

    /**
     * The Minecraft layer found the village's mayor (the villager with the trade). Taken only while the village has
     * none, or while that one is no longer there.
     */
    public void foundMayor(UUID villager) {
        if (villager == null || isMayor(villager) || villager.equals(clerk)) return;
        if (playerMayor) {
            if (clerk == null || !people.containsKey(clerk)) clerk = villager;
            return;
        }
        if (mayor == null || !people.containsKey(mayor)) {
            mayor = villager;
            approval.clear();
        }
    }

    /** The desk changes since this was last asked; the Minecraft layer moves the trade. */
    public List<Change> takeChanges() {
        List<Change> out = List.copyOf(changes);
        changes.clear();
        return out;
    }

    /** What the mayor's people think of them on average (a player mayor: their fame). */
    public double approval() {
        if (mayor == null) return 0;
        if (playerMayor) return standing.fame(mayor);
        return grownUps().stream().mapToDouble(p -> approval.getOrDefault(p.id(), 0.0)).average().orElse(0);
    }

    // ---------------------------------------------------------------- the campaign

    public boolean campaignOpen() { return voteDate >= 0; }
    /** The date of the vote (in the world's days), or -1. */
    public int voteDate() { return voteDate; }
    public boolean isEarly() { return early; }
    public List<Candidate> candidates() { return Collections.unmodifiableList(candidates); }
    public Optional<Result> lastResult() { return Optional.ofNullable(last); }
    public Optional<List<Law>> signedUp(UUID player) { return Optional.ofNullable(signedUp.get(player)); }
    public Optional<UUID> votedFor(UUID player) { return Optional.ofNullable(playerVotes.get(player)); }

    /**
     * A player stands for mayor (they must be a neighbour of honour). If the campaign is on, they go on the board at
     * once; otherwise at the next one.
     */
    public boolean signUp(UUID player, List<Law> platform) {
        if (standing.level(player) != Standing.Level.HONOURED || !Law.fit(platform)) return false;
        signedUp.put(player, List.copyOf(platform));
        if (campaignOpen()) {
            candidates.removeIf(c -> c.id().equals(player));
            candidates.add(new Candidate(player, true, List.copyOf(platform)));
        }
        return true;
    }

    /** A player takes their name off. */
    public void withdraw(UUID player) {
        signedUp.remove(player);
        candidates.removeIf(c -> c.id().equals(player));
        playerVotes.values().removeIf(player::equals);
    }

    /** A player votes (a neighbour at least): one vote, like everybody. They may change it until the day. */
    public boolean vote(UUID player, UUID candidate) {
        if (!campaignOpen() || standing.level(player) == Standing.Level.STRANGER) return false;
        if (candidates.stream().noneMatch(c -> c.id().equals(candidate))) return false;
        playerVotes.put(player, candidate);
        return true;
    }

    /**
     * A player standing for mayor pays a villager for their vote. It works, but it is a crime: the Minecraft layer
     * reports it if somebody sees.
     */
    public boolean bribe(UUID player, UUID villager) {
        if (!campaignOpen() || candidates.stream().noneMatch(c -> c.id().equals(player))) return false;
        if (!people.containsKey(villager) || people.get(villager).isChild()) return false;
        bribes.put(villager, player);
        return true;
    }

    // ---------------------------------------------------------------- the player at the desk

    /** A player mayor sets their laws. Written in the chronicle. */
    public boolean setLaws(int day, UUID player, List<Law> chosen) {
        if (!playerMayor || !isMayor(player) || !Law.fit(chosen)) return false;
        if (laws.equals(chosen.isEmpty() ? EnumSet.noneOf(Law.class) : EnumSet.copyOf(chosen))) return true;
        laws.clear();
        laws.addAll(chosen);
        lawsChanged.run();
        chronicle.write(date.applyAsInt(day), Chronicle.Kind.LAWS_CHANGED, player, "", "", lawsText(chosen));
        return true;
    }

    /** A player mayor pays for public works out of the treasury. Written in the chronicle. Returns what was spent. */
    public long orderWorks(int day, UUID player, long cents) {
        if (!playerMayor || !isMayor(player)) return 0;
        long spent = village.orderWorks(cents);
        if (spent > 0) chronicle.write(date.applyAsInt(day), Chronicle.Kind.WORKS_ORDERED, player, "", "", Long.toString(spent));
        return spent;
    }

    /** The village votes early, from today (the debug command and the game tests). */
    public void callEarly(int day) {
        if (!campaignOpen()) open(day, true);
    }

    /** The mayor was caught in a crime: the village votes again. */
    public void caught(int day, UUID who) {
        if (isMayor(who) && !campaignOpen()) open(day, true);
    }

    // ---------------------------------------------------------------- each day

    /** After the day: what people think of the mayor, early votes, the campaign and the vote. */
    void evening(int day, int hungry) {
        if (!elections) return;
        int today = date.applyAsInt(day);
        season = Math.floorDiv(today, Calendar.SEASON);
        if (mayor != null && !playerMayor && !people.containsKey(mayor)) {
            mayor = null; // gone: the village votes for another
            approval.clear();
            if (!campaignOpen()) open(day, true);
        }
        if (clerk != null && !people.containsKey(clerk)) clerk = null;
        judgeMayor();
        int adults = grownUps().size();
        hungryDays = adults > 0 && hungry >= adults * tuning.recallShare() ? hungryDays + 1 : 0;
        if (hungryDays >= tuning.recallDays() && mayor != null && !campaignOpen()) {
            hungryDays = 0;
            open(day, true);
        }
        if (!campaignOpen() && Calendar.dayOfSeason(today) == Calendar.SEASON - tuning.campaignDays()) open(day, false);
        if (campaignOpen() && today >= voteDate) count(day);
    }

    /** Each grown-up puts a little of their day on the mayor: hunger, and what the laws do for them. */
    private void judgeMayor() {
        if (mayor == null) return;
        for (Person p : grownUps()) {
            if (p.id().equals(mayor)) continue;
            double change = p.hunger > 0 ? -tuning.approvalHunger() : tuning.approvalFed();
            for (Law law : laws) change += benefit(p, law) * tuning.approvalLaws();
            if (playerMayor) standing.touch(mayor, p.id(), change);
            else approval.merge(p.id(), change, (a, b) -> Math.max(-50, Math.min(50, a + b)));
        }
    }

    /** The candidates go on the board. */
    private void open(int day, boolean early) {
        int today = date.applyAsInt(day);
        this.early = early;
        voteDate = today + tuning.campaignDays();
        candidates.clear();
        playerVotes.clear();
        bribes.clear();
        boolean mayorStands = mayor != null && (playerMayor ? signedUp.containsKey(mayor) || isHonoured(mayor)
                : people.containsKey(mayor) && approval() >= tuning.hated() && !justice.isJailed(mayor, day));
        if (mayorStands) {
            List<Law> platform = playerMayor ? signedUp.getOrDefault(mayor, List.copyOf(laws))
                    : List.copyOf(laws.isEmpty() ? platform(people.get(mayor)) : List.copyOf(laws));
            candidates.add(new Candidate(mayor, playerMayor, platform));
        }
        grownUps().stream()
                .filter(p -> !isMayor(p.id()) && !p.id().equals(clerk) && canStand.test(p.id()) && !p.ill
                        && !justice.isJailed(p.id(), day) && village.villager(p.id()).isPresent())
                // A keeper would lose their store: they stand only if there is nobody else (proposal of Claude).
                .sorted(Comparator.comparing((Person p) -> stores.of(p.id()).isPresent())
                        .thenComparing(Comparator.comparingDouble(this::esteem).reversed())
                        .thenComparing(p -> p.id()))
                .limit(tuning.candidates())
                .forEach(p -> candidates.add(new Candidate(p.id(), false, platform(p))));
        for (var e : signedUp.entrySet()) {
            if (!isMayor(e.getKey()) && isHonoured(e.getKey())) candidates.add(new Candidate(e.getKey(), true, e.getValue()));
        }
        if (candidates.isEmpty()) {
            voteDate = -1;
            return;
        }
        // A player's name is not known here: "@" and their id, for the Minecraft layer to fill in.
        String names = String.join(", ", candidates.stream().map(c -> c.player() ? "@" + c.id() : nameOf(c.id())).toList());
        chronicle.write(today, early ? Chronicle.Kind.SNAP_ELECTION : Chronicle.Kind.CAMPAIGN, null, "", names, "");
    }

    private boolean isHonoured(UUID player) { return standing.level(player) == Standing.Level.HONOURED; }

    /** The vote. */
    private void count(int day) {
        int today = date.applyAsInt(day);
        candidates.removeIf(c -> !c.player() && !people.containsKey(c.id()));
        if (candidates.isEmpty()) {
            voteDate = -1;
            return;
        }
        int[] votes = new int[candidates.size()];
        for (Person p : grownUps()) {
            int best = -1;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < candidates.size(); i++) {
                double s = score(p, candidates.get(i));
                if (s > bestScore) {
                    bestScore = s;
                    best = i;
                }
            }
            votes[best]++;
        }
        for (UUID choice : playerVotes.values()) {
            for (int i = 0; i < candidates.size(); i++) if (candidates.get(i).id().equals(choice)) votes[i]++;
        }
        int winner = 0;
        for (int i = 1; i < votes.length; i++) {
            boolean tieToMayor = votes[i] == votes[winner] && isMayor(candidates.get(i).id());
            if (votes[i] > votes[winner] || tieToMayor) winner = i;
        }
        List<Integer> tally = new ArrayList<>();
        for (int v : votes) tally.add(v);
        last = new Result(today, List.copyOf(candidates), List.copyOf(tally), winner, early);
        Candidate elected = candidates.get(winner);
        take(day, elected);
        chronicle.write(today, Chronicle.Kind.ELECTED, elected.id(), elected.player() ? "" : nameOf(elected.id()), "",
                votes[winner] + "/" + tally.stream().mapToInt(Integer::intValue).sum() + "|" + lawsText(elected.laws()));
        voteDate = -1;
        early = false;
        candidates.clear();
        playerVotes.clear();
        bribes.clear();
        signedUp.keySet().removeIf(id -> !id.equals(mayor)); // who lost signs up again if they want
    }

    /** The elected takes the desk, or the clerk takes it for them. */
    private void take(int day, Candidate elected) {
        UUID desk = atTheDesk();
        laws.clear();
        laws.addAll(elected.laws());
        lawsChanged.run();
        if (isMayor(elected.id())) return;
        approval.clear();
        if (elected.player()) {
            // The villager mayor stays to do the papers; after another player, their clerk stays on.
            if (!playerMayor) clerk = mayor;
            mayor = elected.id();
            playerMayor = true;
            return;
        }
        leaveStore.accept(day, elected.id());
        mayor = elected.id();
        playerMayor = false;
        clerk = null;
        changes.add(new Change(desk, elected.id()));
    }

    // ---------------------------------------------------------------- how people choose

    private List<Person> grownUps() {
        return people.values().stream().filter(p -> !p.isChild() && village.villager(p.id()).isPresent()).toList();
    }

    /** What a villager makes of a candidate, with their laws. */
    double score(Person voter, Candidate c) {
        if (c.id().equals(voter.id())) return 1_000; // everybody votes for themselves
        double s;
        if (c.player()) {
            s = standing.opinion(c.id(), voter.id());
            if (c.id().equals(bribes.get(voter.id()))) s += tuning.bribe();
        } else {
            Person them = people.get(c.id());
            s = them == null ? 0 : esteem(them);
            if (them != null && isFamily(voter, them)) s += tuning.familyVote();
            if (isMayor(c.id())) s += approval.getOrDefault(voter.id(), 0.0);
        }
        for (Law law : c.laws()) s += benefit(voter, law);
        return s;
    }

    /** What the neighbours think of somebody to govern them: a store, a quiet life, years, family; a thief, no. */
    double esteem(Person p) {
        double e = 0;
        if (stores.of(p.id()).isPresent()) e += 10;
        e += Math.min(10, p.calmDays / 7.0);
        if (elder.test(p)) e += 5;
        if (p.ill) e -= 10;
        if (justice.thefts().stream().anyMatch(t -> t.caught() && t.thief().equals(p.id()))) e -= 20;
        e += 3 * people.values().stream().filter(o -> o != p && !o.isChild() && isFamily(p, o)).count();
        // Something of their own nobody can put a finger on, different each season.
        e += new java.util.Random(p.id().hashCode() * 31L + season).nextInt(11) - 5;
        return e;
    }

    private boolean isFamily(Person a, Person b) {
        return b.id().equals(a.partner) || a.isCloseFamilyOf(b);
    }

    /** The two laws that would do most for this villager. */
    List<Law> platform(Person p) {
        List<Law> best = new ArrayList<>();
        List<Law> order = new ArrayList<>(List.of(Law.values()));
        order.sort(Comparator.comparingDouble((Law l) -> -benefit(p, l))
                .thenComparingInt(l -> Math.floorMod(p.id().hashCode() * 31 + l.ordinal(), 97)));
        for (Law l : order) {
            if (best.size() == 2 || benefit(p, l) <= 0) break;
            best.add(l);
            if (!Law.fit(best)) best.remove(best.size() - 1);
        }
        return best;
    }

    /** What a law would do for a villager, as they see it. */
    double benefit(Person p, Law law) {
        Optional<Villager> v = village.villager(p.id());
        long purse = v.map(Villager::purse).orElse(0L);
        long median = medianPurse();
        boolean poor = purse < median * 0.6, rich = purse > median * 1.5;
        boolean hungry = p.hunger > 0;
        boolean keeper = stores.of(p.id()).isPresent();
        boolean robbed = stores.of(p.id()).map(s -> !justice.theftsFrom(s.id(), 0).isEmpty()).orElse(false);
        return switch (law) {
            case TAX_HIGH -> rich ? -10 : poor ? 0 : -4;
            case TAX_LOW -> rich ? 10 : keeper ? 5 : 3;
            case FOOD_CAP -> keeper ? -15 : hungry ? 15 : poor ? 6 : 2;
            case CURFEW -> robbed ? 8 : -3;
            case POOR_RELIEF -> hungry ? 20 : poor ? 10 : rich ? -6 : -1;
            case MORE_HOLIDAYS -> keeper ? -6 : 4;
            case FEWER_HOLIDAYS -> keeper ? 6 : -4;
            case DEAR_LICENCES -> keeper ? 8 : 0;
        };
    }

    private long medianPurse() {
        List<Long> purses = village.villagers().stream().map(Villager::purse).sorted().toList();
        return purses.isEmpty() ? 0 : purses.get(purses.size() / 2);
    }

    private String nameOf(UUID id) { return people.containsKey(id) ? people.get(id).name() : ""; }

    static String lawsText(List<Law> laws) { return String.join(",", laws.stream().map(Enum::name).toList()); }

    // ---------------------------------------------------------------- saving

    public record GovState(UUID mayor, boolean playerMayor, UUID clerk, List<Law> laws, Map<UUID, Double> approval,
                           List<Candidate> candidates, int voteDate, boolean early, Map<UUID, List<Law>> signedUp,
                           Map<UUID, UUID> playerVotes, Map<UUID, UUID> bribes, int hungryDays, Result last) {}

    GovState snapshot() {
        return new GovState(mayor, playerMayor, clerk, List.copyOf(laws), Map.copyOf(approval), List.copyOf(candidates),
                voteDate, early, Map.copyOf(signedUp), Map.copyOf(playerVotes), Map.copyOf(bribes), hungryDays, last);
    }

    void restore(GovState s) {
        if (s == null) return; // a world from before the elections: it starts without a known mayor
        mayor = s.mayor();
        playerMayor = s.playerMayor();
        clerk = s.clerk();
        if (s.laws() != null) laws.addAll(s.laws());
        if (s.approval() != null) approval.putAll(s.approval());
        if (s.candidates() != null) candidates.addAll(s.candidates());
        voteDate = s.voteDate();
        early = s.early();
        if (s.signedUp() != null) signedUp.putAll(s.signedUp());
        if (s.playerVotes() != null) playerVotes.putAll(s.playerVotes());
        if (s.bribes() != null) bribes.putAll(s.bribes());
        hungryDays = s.hungryDays();
        last = s.last();
    }
}
