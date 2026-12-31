package io.github.marcbalastegui.busybusiness.core.econ;

import java.util.Collection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** All goods and professions known to the economy. In the mod this will be filled from datapack JSON. */
public final class Catalog {
    private final Map<String, Good> goods = new LinkedHashMap<>();
    private final Map<String, Profession> professions = new LinkedHashMap<>();
    private final List<Production> productions = new ArrayList<>();
    private final List<ProducerType> producerTypes = new ArrayList<>();
    private final List<Treat> treats = new ArrayList<>();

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

    /** Declares that a profession can supply a good (both must already be in the catalogue). */
    public Catalog addProduction(Production production) {
        if (!professions.containsKey(production.professionId())) {
            throw new IllegalArgumentException("Unknown profession " + production.professionId());
        }
        good(production.goodId());
        productions.add(production);
        return this;
    }

    /** How much one villager of this profession can supply of this good per day (0 if they do not make it). */
    public double production(String professionId, String goodId) {
        return productions.stream()
                .filter(p -> p.professionId().equals(professionId) && p.goodId().equals(goodId))
                .mapToDouble(Production::unitsPerDay).sum();
    }

    /** Declares something villagers buy only when it is on sale and they have money to spare. */
    public Catalog addTreat(Treat treat) {
        good(treat.need().goodId());
        for (String trade : treat.professions()) {
            if (!professions.containsKey(trade)) throw new IllegalArgumentException("Unknown profession " + trade);
        }
        treats.add(treat);
        return this;
    }

    /** What somebody of this profession would treat themselves to. */
    public List<Need> treats(String professionId) {
        return treats.stream().filter(t -> t.isFor(professionId)).map(Treat::need).toList();
    }

    /** Declares a kind of producer company (its profession and goods must already be in the catalogue). */
    public Catalog addProducerType(ProducerType type) {
        if (!professions.containsKey(type.professionId())) {
            throw new IllegalArgumentException("Unknown profession " + type.professionId());
        }
        type.outputs().forEach(o -> good(o.goodId()));
        if (type.input() != null) good(type.input().goodId());
        producerTypes.add(type);
        return this;
    }

    public List<ProducerType> producerTypes() {
        return Collections.unmodifiableList(producerTypes);
    }

    public Optional<ProducerType> producerType(String id) {
        return producerTypes.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    /** Whether someone of this profession makes this good, on their own or in a producer company. */
    public boolean makes(String professionId, String goodId) {
        return production(professionId, goodId) > 0 || producerTypes.stream()
                .anyMatch(t -> t.professionId().equals(professionId) && t.output(goodId).isPresent());
    }

    /** Everything that can be eaten, in catalogue order. */
    public List<Good> foods() {
        return goods.values().stream().filter(g -> g.meals() > 0).toList();
    }

    public List<Production> productions() {
        return Collections.unmodifiableList(productions);
    }

    public Good good(String id) {
        Good good = goods.get(id);
        if (good == null) throw new IllegalArgumentException("Unknown good: " + id);
        return good;
    }

    /** Days a good keeps in a storeroom (0 = never goes bad). Unknown goods never go bad. */
    public int shelfLife(String goodId) {
        Good good = goods.get(goodId);
        return good == null ? 0 : good.shelfLifeDays();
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
