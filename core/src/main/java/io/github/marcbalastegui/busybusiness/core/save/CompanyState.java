package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * A company, to save and load. The bills of its licences and grant are not here yet: they live in the bank,
 * which is saved once it is in the game.
 */
public record CompanyState(UUID id, String name, UUID owner, int foundedDay, boolean hasLetter,
                           List<LicenceState> licences, List<UUID> shops, long grant, String grantStatus,
                           int grantDay, int openDays) {
    public record LicenceState(String sector, int sinceDay, boolean suspended) {}
}
