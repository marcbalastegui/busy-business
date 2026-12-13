package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * A paper the town hall (acting as agency) has not done yet, to save: it is submitted again on loading, with the
 * same day, so it gets done on the same day as before.
 *
 * @param args the rectangle of a plot or a stall where it was asked for (x1, z1, x2, z2), or empty
 */
public record PendingPaperState(String kind, UUID company, int submittedDay, List<Integer> args) {}
