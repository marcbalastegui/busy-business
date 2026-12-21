package io.github.marcbalastegui.busybusiness.core.save;

import java.util.List;
import java.util.UUID;

/**
 * A company, to save and load. Its licence and grant bills are saved with the bank; here only their ids.
 * {@code grantReturn} is null if no bill to give the grant back was issued.
 */
public record CompanyState(UUID id, String name, UUID owner, int foundedDay, boolean hasLetter,
                           List<LicenceState> licences, List<UUID> shops, long grant, String grantStatus,
                           int grantDay, int openDays, UUID grantReturn) {
    public record LicenceState(String sector, int sinceDay, boolean suspended, List<UUID> bills) {}
}
