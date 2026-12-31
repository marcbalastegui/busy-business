package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * One piece while hands go up. Whoever draws it calls {@link #next} now and then, and players bid with {@link #bid}
 * whenever they want: when nobody answers a few times in a row, down comes the hammer ({@link AuctionHouse#close}).
 * It is not saved: if the world closes halfway, the piece goes up again.
 */
public final class Bidding {
    /** The scammer when he bids: nobody else has this id. */
    public static final UUID SCAMMER = new UUID(0x5CA44E2L, 0);

    private final AuctionTuning tuning;
    private final Lot lot;
    /** The most each lord would pay, of those who want it. */
    private final Map<UUID, Long> limits = new LinkedHashMap<>();
    private final Map<UUID, Long> purses;
    private final Map<UUID, Integer> heated = new HashMap<>();
    private final long opens, step;
    /** Up to where the scammer bids, or 0. */
    private final long falseTo;
    private long price, falseFrom = -1;
    private UUID leader;

    Bidding(AuctionTuning tuning, Lot lot, Map<UUID, Long> purses, Trick trick, long falseTo, RandomGenerator random) {
        this.tuning = tuning;
        this.lot = lot;
        this.purses = purses;
        this.falseTo = trick == Trick.FALSE_BID ? falseTo : 0;
        opens = lot.least() > 0 ? whole(lot.least()) : tuning.opensAt(lot.piece());
        step = whole(Math.round(lot.piece().value() * tuning.step()));
        List<UUID> want = new ArrayList<>(purses.keySet());
        want.removeIf(l -> random.nextDouble() >= tuning.interested());
        while (trick == Trick.SCENE && want.size() > tuning.stay()) want.remove(random.nextInt(want.size()));
        for (UUID l : want) limits.put(l, Math.round(lot.piece().value() * tuning.longing() * Math.exp(random.nextGaussian() * tuning.spread())
                * (trick == Trick.SCENE ? tuning.distracted() : 1)));
    }

    /** Hands go up by whole emeralds: nobody can pay less than one. */
    static long whole(long cents) { return Math.max(Money.SCALE, Math.round(cents / (double) Money.SCALE) * Money.SCALE); }

    public Lot lot() { return lot; }
    /** The last bid, in cents; 0 if there is none. */
    public long price() { return price; }
    public Optional<UUID> leader() { return Optional.ofNullable(leader); }
    /** What the next hand up means. */
    public long asks() { return leader == null ? opens : price + step; }
    /** The price at which the scammer came in, or -1. */
    long falseFrom() { return falseFrom; }

    /** A player raises their hand. Not over themself, nor for what they sell. */
    public boolean bid(UUID player, long purse) {
        if (player.equals(leader) || player.equals(lot.seller()) || purse < asks()) return false;
        raise(player);
        return true;
    }

    /** Whoever else wants it bids, one at a time. Empty if nobody does. */
    public Optional<UUID> next(RandomGenerator random) {
        long asks = asks();
        List<UUID> willing = limits.entrySet().stream().filter(l -> !l.getKey().equals(leader) && l.getValue() >= asks
                && purses.getOrDefault(l.getKey(), 0L) >= asks).map(Map.Entry::getKey).toList();
        if (!willing.isEmpty()) {
            raise(willing.get(random.nextInt(willing.size())));
            return leader();
        }
        // He never opens: nobody would believe it.
        if (leader == null || leader.equals(SCAMMER) || asks > falseTo) return Optional.empty();
        if (falseFrom < 0) falseFrom = price;
        raise(SCAMMER);
        return leader();
    }

    private void raise(UUID who) {
        long now = asks();
        UUID before = leader;
        price = now;
        leader = who;
        // The one outbid takes it to heart.
        if (before != null && limits.containsKey(before) && heated.merge(before, 1, Integer::sum) <= tuning.heats()) {
            limits.merge(before, Math.round(lot.piece().value() * tuning.heat()), Long::sum);
        }
    }
}
