package io.github.marcbalastegui.busybusiness.core.region;

import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Neighbours who own estates (Marc, 31 Dec): who has saved enough buys one that is for sale, even one a player had an eye on.
 * They take what it earns, and when they die it goes to their family, or up for sale.
 */
public final class Landowners {
    private Landowners() {}

    /** Days an estate has to be for sale before a neighbour buys it: time for the player to make up their mind. */
    public static final int FIRST_REFUSAL = 30;
    /** Of all the estates, the most that are the neighbours': there are always some left for the player. */
    public static final double MOST = 0.5;

    /** Once a day, after the estates have lived theirs. */
    public static void day(Region region, Collection<Estate> estates, int date) {
        for (Estate e : estates) {
            e.neighbour().ifPresent(id -> settle(region, e, id));
            if (e.forSale() && estates.stream().filter(o -> o.neighbour().isPresent()).count() < Math.floor(estates.size() * MOST) && date - e.forSaleSince() >= FIRST_REFUSAL) sell(region, estates, e);
        }
    }

    private static Optional<Region.Member> homeOf(Region region, UUID id) {
        return region.members().stream().filter(m -> m.life().person(id).filter(p -> !p.isChild()).isPresent()).findFirst();
    }

    private static void settle(Region region, Estate e, UUID id) {
        Optional<Region.Member> home = homeOf(region, id);
        if (home.isPresent()) {
            home.get().life().landPays(id, e.collectEarnings());
            e.setHeir(home.get().life().heir(id).orElse(null));
            return;
        }
        Optional<UUID> heir = e.heir().filter(h -> homeOf(region, h).isPresent());
        if (heir.isPresent()) e.inherit(heir.get(), homeOf(region, heir.get()).orElseThrow().life().person(heir.get()).orElseThrow().name());
        else e.putForSale();
    }

    private static void sell(Region region, Collection<Estate> estates, Estate e) {
        Predicate<UUID> hasOne = id -> estates.stream().anyMatch(o -> o.neighbour().filter(id::equals).isPresent());
        region.members().stream().filter(m -> !m.life().occupied() && Math.hypot(m.x() - e.x(), m.z() - e.z()) <= e.reach())
                .sorted(Comparator.comparingDouble(m -> Math.hypot(m.x() - e.x(), m.z() - e.z())))
                .filter(m -> m.life().landBuyer(e.price(), hasOne).isPresent()).findFirst().ifPresent(m -> {
                    UUID buyer = m.life().landBuyer(e.price(), hasOne).orElseThrow();
                    String name = m.life().buyLand(buyer, e.price(), e.name());
                    e.boughtBy(buyer, name);
                });
    }
}
