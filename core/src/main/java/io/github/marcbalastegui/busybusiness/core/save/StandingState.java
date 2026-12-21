package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/** What a village thinks of each player, its rumours and its errands, to save and load (DESIGN.md 6). */
public record StandingState(List<OpinionState> opinions, List<LetterState> letters, List<UUID> landedBefore,
                            List<RumourState> rumours, List<ErrandState> errands, List<TakenState> taken) {

    /** The last day errands of the store were taken, and how many that day (0 in older worlds: one). */
    public record TakenState(UUID store, int day, int count) {}

    public record OpinionState(UUID player, UUID person, double value) {}

    public record LetterState(UUID player, String level) {}

    public record RumourState(UUID player, double change, int day, List<UUID> knowers) {}

    /** good, recipient and player are null when there is none; dueDay is -1 while it is on offer. */
    public record ErrandState(UUID id, UUID store, UUID keeper, String kind, String good, int units, UUID recipient,
                              String place, String recipientName, int days,
                              long pay, int offeredDay, UUID player, int dueDay, long held) {}
}
