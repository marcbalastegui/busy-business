package io.github.marcbalastegui.busybusiness.core.tribe;

import java.util.List;
import java.util.UUID;

/**
 * Those who are out with a player.
 *
 * @param since  the day they left
 * @param order  what they have been told, and {@code target} whom to attack, or null
 * @param hungry days in a row without enough to eat
 */
public record Party(UUID player, List<UUID> warriors, int since, Order order, UUID target, int hungry) {
    /** What they can be told. To go home is to end the party: {@link Companions#home}. */
    public enum Order { FOLLOW, WAIT, ATTACK }

    public Party {
        warriors = List.copyOf(warriors);
        if ((order == Order.ATTACK) != (target != null)) throw new IllegalArgumentException(order + " " + target);
    }

    Party told(Order o, UUID whom) { return new Party(player, warriors, since, o, whom, hungry); }

    Party hungryFor(int days) { return new Party(player, warriors, since, order, target, days); }

    Party without(UUID warrior) {
        return new Party(player, warriors.stream().filter(w -> !w.equals(warrior)).toList(), since, order, target, hungry);
    }
}
