package io.github.marcbalastegui.busybusiness.core.rich;

import java.util.Map;
import java.util.UUID;

/**
 * Something the rich village wants by a date: "four paintings and two cakes for the ball".
 *
 * @param wants   units of each good
 * @param pay     in cents, for all of it: nothing for a part
 * @param offered the day it was put on offer
 * @param days    how long whoever takes it has, besides the days on the road
 * @param player  who took it, or null while it is on offer
 * @param due     the last day to bring it, or -1 while it is on offer
 */
public record Commission(UUID id, Event event, Map<String, Integer> wants, long pay, int offered, int days, UUID player, int due) {
    public enum Event { BALL, BANQUET, PLAY, RECITAL }

    public Commission {
        wants = Map.copyOf(wants);
    }

    Commission takenBy(UUID who, int day, int road) { return new Commission(id, event, wants, pay, offered, days, who, day + days + road); }
}
