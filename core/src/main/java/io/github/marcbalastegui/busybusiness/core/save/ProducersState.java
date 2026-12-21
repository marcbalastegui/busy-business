package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * A village's producer companies, to save (DESIGN.md 5). Their workers are the villagers with their trade, and
 * their contracts are saved with the suppliers.
 *
 * @param day the last day they lived
 */
public record ProducersState(int day, List<CompanyState> companies) {
    public record CompanyState(UUID id, String type, int nameIndex, int foundedDay, int breakdownStart, int emptyDays,
                               long owedInside, long owedOutside) {}
}
