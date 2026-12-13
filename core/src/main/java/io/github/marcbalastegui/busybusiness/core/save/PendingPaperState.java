package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * A paper the town hall (acting as agency) has not done yet, to save: it is submitted again on loading, with the
 * same day, so it gets done on the same day as before.
 *
 * @param args the rectangle of a plot or a stall where it was asked for (x1, z1, x2, z2); for a contract, the
 *             weeks and the daily units in hundredths; or empty
 * @param text for a contract: the shop's id, the producer's id and the good (null in older saves)
 */
public record PendingPaperState(String kind, UUID company, int submittedDay, List<Integer> args, List<String> text) {
    public PendingPaperState(String kind, UUID company, int submittedDay, List<Integer> args) {
        this(kind, company, submittedDay, args, List.of());
    }
}
