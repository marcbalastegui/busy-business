package io.github.marcbalastegui.busybusiness.core.rich;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The auction of the rich village (Marc, 28 Dec): once a week, at the theatre, one bids against the lords for what is in
 * no shop, or takes something of one's own to sell. And its scammer, with his three {@link Trick}s.
 * <p>
 * What keeps it from being a mine: each player sells one piece at a time, the lords have only so much set aside, the
 * house keeps its part, and the tricks make everybody suspicious far quicker than they forget. The player's fame is not
 * kept here, as in {@link RichTown}.
 */
public final class AuctionHouse {
    /**
     * How a piece ended.
     *
     * @param buyer   who has it now; null if it goes back to who sold it
     * @param price   what the buyer pays, in cents
     * @param toSeller what the seller gets, the house's part already taken
     * @param toScammer what whoever asked for the trick owes him
     * @param caught  the trick was found out: nothing is sold, whoever asked for it is out, and a copy is broken
     * @param fame    for whoever asked for the trick
     */
    public record Outcome(Lot lot, UUID buyer, long price, long toSeller, long toScammer, boolean caught, double fame) {}

    /** What is saved. */
    public record State(int day, Map<UUID, Long> lords, List<Lot> lots, Map<UUID, Double> suspicion, Map<UUID, Integer> bannedUntil) {}

    private final AuctionTuning tuning;
    private final List<Piece> pieces;
    /** The lords, and what each has set aside. */
    private final Map<UUID, Long> lords = new LinkedHashMap<>();
    private final List<Lot> lots = new ArrayList<>();
    private final Map<UUID, Double> suspicion = new HashMap<>();
    private final Map<UUID, Integer> bannedUntil = new HashMap<>();
    private int day;

    private AuctionHouse(AuctionTuning tuning, List<Piece> pieces) {
        if (pieces.isEmpty()) throw new IllegalArgumentException("an auction of nothing");
        this.tuning = tuning;
        this.pieces = List.copyOf(pieces);
    }

    public AuctionHouse(AuctionTuning tuning, List<Piece> pieces, RandomGenerator random) {
        this(tuning, pieces);
        for (int i = 0; i < tuning.lords(); i++) {
            lords.put(new UUID(random.nextLong(), random.nextLong()), tuning.lordSpends() * (1 + random.nextInt(tuning.lordSaves())));
        }
        fill(random);
    }

    public int day() { return day; }
    public List<Lot> lots() { return List.copyOf(lots); }
    public Map<UUID, Long> lords() { return Map.copyOf(lords); }
    /** Whether it is held today. */
    public boolean isToday() { return day > 0 && day % tuning.every() == 0; }
    public int daysToNext() { return Math.floorMod(-day, tuning.every()); }
    public double suspicion(UUID player) { return suspicion.getOrDefault(player, 0.0); }
    public boolean isBanned(UUID player) { return bannedUntil.getOrDefault(player, -1) >= day; }

    /** How likely it is that this trick is found out, for the scammer to say it. */
    public double risk(UUID player, Trick trick) { return Math.min(1, tuning.risks().get(trick) + suspicion(player)); }

    /** What he asks for a copy of that piece, in cents, before it is sold. */
    public long copyCost(Piece piece) { return Math.round(piece.value() * tuning.copyCost()); }

    /**
     * A player brings a piece to be sold: one each time.
     *
     * @param least what they take for it at least, in cents; 0 to leave it to the house
     */
    public Optional<Lot> consign(UUID player, Piece piece, long least, boolean copy, RandomGenerator random) {
        if (isBanned(player) || least < 0 || lots.stream().anyMatch(l -> player.equals(l.seller()))) return Optional.empty();
        Lot lot = new Lot(new UUID(random.nextLong(), random.nextLong()), piece, player, least, copy);
        lots.add(lot);
        return Optional.of(lot);
    }

    /** They think better of it, before it goes up. */
    public boolean withdraw(UUID player) { return lots.removeIf(l -> player.equals(l.seller())); }

    /** The bidding for one of the pieces starts, with nothing arranged. */
    public Bidding open(Lot lot, RandomGenerator random) { return open(lot, null, 0, random); }

    /**
     * The bidding for one of the pieces starts.
     *
     * @param trick   what has been arranged with the scammer for it, or null
     * @param falseTo with a false bid, up to how much he bids, in cents
     */
    public Bidding open(Lot lot, Trick trick, long falseTo, RandomGenerator random) {
        if (!lots.contains(lot)) throw new IllegalArgumentException("not here: " + lot);
        return new Bidding(tuning, lot, lords, trick, falseTo, random);
    }

    /**
     * Down comes the hammer. The lords pay from what they had set aside; whatever a player pays or gets, it is for
     * whoever calls this to move.
     *
     * @param trick what had been arranged for it, or null, and {@code by} the player who asked for it
     */
    public Outcome close(Bidding b, Trick trick, UUID by, RandomGenerator random) {
        Lot lot = b.lot();
        if (!lots.remove(lot)) throw new IllegalArgumentException("not here: " + lot);
        Trick used = lot.copy() ? Trick.FORGERY : trick;
        UUID cheat = lot.copy() ? lot.seller() : by;
        UUID buyer = b.leader().orElse(null);
        boolean his = Bidding.SCAMMER.equals(buyer);
        // What nobody saw does not count: he did not have to bid, or nobody took the copy.
        boolean seen = used != null && cheat != null && switch (used) {
            case FALSE_BID -> b.falseFrom() >= 0;
            case FORGERY -> buyer != null;
            case SCENE -> true;
        };
        if (seen) {
            boolean caught = random.nextDouble() < risk(cheat, used);
            suspicion.merge(cheat, tuning.suspicion(), (x, y) -> Math.min(1, x + y));
            if (caught) {
                bannedUntil.put(cheat, day + tuning.banned() * tuning.every());
                return new Outcome(lot, null, 0, 0, 0, true, tuning.caught());
            }
        }
        long worth = lot.piece().value(), retainer = Math.round(worth * tuning.retainer());
        if (buyer == null || his) return new Outcome(lot, null, 0, 0, used == null || used == Trick.FORGERY ? 0 : retainer, false, 0);
        long price = b.price();
        lords.computeIfPresent(buyer, (l, purse) -> purse - price);
        long toSeller = lot.seller() == null ? 0 : Math.round(price * (1 - tuning.fee()));
        long won = used == null ? 0 : switch (used) {
            case FALSE_BID -> b.falseFrom() < 0 ? 0 : price - b.falseFrom();
            case FORGERY -> toSeller;
            case SCENE -> buyer.equals(cheat) ? worth - price : 0;
        };
        long hisPart = used == null ? 0 : Math.max(used == Trick.FORGERY ? 0 : retainer, Math.round(won * tuning.share()));
        return new Outcome(lot, buyer, price, toSeller, hisPart, false, 0);
    }

    /** A new day. After each auction there are new pieces, the lords save up again, and everybody forgets a little. */
    public void nextDay(RandomGenerator random) {
        boolean after = isToday();
        day++;
        bannedUntil.values().removeIf(until -> until < day);
        if (!after) return;
        lords.replaceAll((l, purse) -> Math.min(purse + tuning.lordSpends(), tuning.lordSpends() * tuning.lordSaves()));
        suspicion.replaceAll((p, s) -> s - tuning.forgets());
        suspicion.values().removeIf(s -> s <= 1e-9);
        fill(random);
    }

    /** The house's own; what a player left waits for the next. */
    private void fill(RandomGenerator random) {
        lots.removeIf(l -> l.seller() == null);
        for (int i = 0; i < tuning.lots(); i++) {
            lots.add(i, new Lot(new UUID(random.nextLong(), random.nextLong()), pieces.get(random.nextInt(pieces.size())), null, 0, false));
        }
    }

    // ---------------------------------------------------------------- saving

    public State snapshot() { return new State(day, new LinkedHashMap<>(lords), List.copyOf(lots), Map.copyOf(suspicion), Map.copyOf(bannedUntil)); }

    public static AuctionHouse restore(AuctionTuning tuning, List<Piece> pieces, State s) {
        AuctionHouse a = new AuctionHouse(tuning, pieces);
        a.day = s.day();
        a.lords.putAll(s.lords());
        a.lots.addAll(s.lots());
        a.suspicion.putAll(s.suspicion());
        a.bannedUntil.putAll(s.bannedUntil());
        return a;
    }
}
