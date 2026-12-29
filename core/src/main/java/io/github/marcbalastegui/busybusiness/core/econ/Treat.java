package io.github.marcbalastegui.busybusiness.core.econ;

import java.util.List;

/**
 * Something villagers can do without: they buy it only when a shop has it and they have money to spare, and nobody
 * misses it when there is none.
 *
 * @param professions who likes it; empty for everybody
 * @param need        how much of it they would use
 */
public record Treat(List<String> professions, Need need) {
    public Treat {
        professions = List.copyOf(professions);
    }

    public boolean isFor(String professionId) { return professions.isEmpty() || professions.contains(professionId); }
}
