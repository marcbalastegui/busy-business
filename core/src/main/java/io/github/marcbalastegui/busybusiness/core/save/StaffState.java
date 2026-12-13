package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * The employees of a village, as saved with the world (DESIGN.md 4.10). Bills are saved by id: they live in the
 * bank, which is restored first.
 *
 * @param handledFailures wage bills whose failure was already dealt with (the employee walked out)
 */
public record StaffState(List<EmployeeState> employees, List<UUID> handledFailures) {
    /**
     * One employee.
     *
     * @param shop      the shop a shop assistant minds, by id (null for other roles)
     * @param paidSeen  wage bills already handed to the employee
     */
    public record EmployeeState(UUID id, UUID company, UUID villager, String role, UUID shop, long wage, int hiredDay,
                                int intervalDays, int lastTripDay, long accrued, boolean active, int trips,
                                List<UUID> bills, List<UUID> paidSeen) {}
}
