package io.github.marcbalastegui.busybusiness.core.econ;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** All goods and professions known to the economy. In the mod this will be filled from datapack JSON. */
public final class Catalog {
    private final Map<String, Good> goods = new LinkedHashMap<>();
    private final Map<String, Profession> professions = new LinkedHashMap<>();

    public Catalog addGood(Good good) {
        goods.put(good.id(), good);
        return this;
    }

    public Catalog addProfession(Profession profession) {
        for (Need need : profession.needs()) {
            if (!goods.containsKey(need.goodId())) {
                throw new IllegalArgumentException(profession.id() + " needs unknown good " + need.goodId());
            }
        }
        professions.put(profession.id(), profession);
        return this;
    }

    public Good good(String id) {
        Good good = goods.get(id);
        if (good == null) throw new IllegalArgumentException("Unknown good: " + id);
        return good;
    }

    public Optional<Profession> profession(String id) {
        return Optional.ofNullable(professions.get(id));
    }

    public Collection<Good> goods() {
        return Collections.unmodifiableCollection(goods.values());
    }

    public Collection<Profession> professions() {
        return Collections.unmodifiableCollection(professions.values());
    }
}
