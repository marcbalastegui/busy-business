package io.github.marcbalastegui.busybusiness.core.company;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * What all agencies of the world share: company names (unique in the world) and who has already had a grant in
 * which village (one per player and village).
 */
public final class CompanyRegistry {
    private final Set<String> names = new HashSet<>();
    private final Set<String> companiesByPlayerAndVillage = new HashSet<>();
    private final Set<String> grants = new HashSet<>();

    public io.github.marcbalastegui.busybusiness.core.save.RegistryState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.RegistryState(Set.copyOf(names),
                Set.copyOf(companiesByPlayerAndVillage), Set.copyOf(grants));
    }

    public static CompanyRegistry restore(io.github.marcbalastegui.busybusiness.core.save.RegistryState s) {
        CompanyRegistry r = new CompanyRegistry();
        r.names.addAll(s.names());
        r.companiesByPlayerAndVillage.addAll(s.companiesByPlayerAndVillage());
        r.grants.addAll(s.grants());
        return r;
    }

    public boolean nameTaken(String name) {
        return names.contains(normal(name));
    }

    boolean hasCompanyIn(UUID player, String village) {
        return companiesByPlayerAndVillage.contains(player + "|" + village);
    }

    boolean hadGrantIn(UUID player, String village) {
        return grants.contains(player + "|" + village);
    }

    void register(String name, UUID player, String village) {
        names.add(normal(name));
        companiesByPlayerAndVillage.add(player + "|" + village);
    }

    void recordGrant(UUID player, String village) {
        grants.add(player + "|" + village);
    }

    private static String normal(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
