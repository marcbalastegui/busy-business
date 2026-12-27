package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.save.HospitalState;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The hospital of a town (Marc, 27 Dec): the wounded heal sooner in its beds, and those ill with hunger get a meal a day.
 * It makes no food: what it gives, the treasury has bought in the village's shops, so in a famine it only buys time. It is
 * also a steady customer for the player ({@link Contract}). The epidemics are for later. The figures are a proposal.
 */
public final class Hospital {
    public static final String DOCTOR = "busybusiness:doctor", NURSE = "busybusiness:nurse", APOTHECARY = "busybusiness:apothecary";
    public static final List<String> STAFF = List.of(DOCTOR, NURSE, APOTHECARY);

    static final String BANDAGE = DefaultCatalog.BANDAGE, SYRUP = DefaultCatalog.SYRUP, OINTMENT = DefaultCatalog.OINTMENT;
    static final String CLOTH = "minecraft:white_wool", HONEY = "minecraft:honey_bottle", PAPER = "minecraft:paper", HERBS = DefaultCatalog.HERBS;

    /** What it likes to have in store of each thing, food in meals under the bread's id, and how much it takes a day at most. */
    private record Order(int target, int perDay) {}

    private static final Map<String, Order> ORDERS = new LinkedHashMap<>();

    static {
        ORDERS.put(Village.FOOD, new Order(0, 3)); // the target is the tuning's
        ORDERS.put(BANDAGE, new Order(8, 2));
        ORDERS.put(SYRUP, new Order(5, 1));
        ORDERS.put(OINTMENT, new Order(5, 1));
        ORDERS.put(CLOTH, new Order(3, 1));
        ORDERS.put(HONEY, new Order(3, 1));
        ORDERS.put(HERBS, new Order(8, 2));
        ORDERS.put(PAPER, new Order(8, 2));
    }

    /**
     * A player's shop supplies the hospital: up to so many units a day, whatever it is short of, at a price that does not
     * change. The hospital sends for them; the player need not be there.
     */
    public static final class Contract {
        final UUID shop, player;
        final String good;
        final int perDay;
        final long price;
        final int lastDay;
        int misses;

        Contract(UUID shop, UUID player, String good, int perDay, long price, int lastDay, int misses) {
            this.shop = shop;
            this.player = player;
            this.good = good;
            this.perDay = perDay;
            this.price = price;
            this.lastDay = lastDay;
            this.misses = misses;
        }

        public UUID shop() { return shop; }
        public UUID player() { return player; }
        public String good() { return good; }
        public int perDay() { return perDay; }
        public long price() { return price; }
        /** The last day it counts, as the village counts them. */
        public int lastDay() { return lastDay; }
        public int misses() { return misses; }
    }

    /** What it would sign: up to so many units a day at this price each. */
    public record Offer(String good, int perDay, long price, int days) {}

    /** What became of a contract, for the player to be told. */
    public record Notice(Kind kind, UUID player, String good, int units, long cents) {
        public enum Kind { DELIVERED, MISSED, BROKEN, ENDED, NO_MONEY }
    }

    private final Village village;
    private final Catalog catalog;
    private final Standing standing;
    private final Map<UUID, Person> people;
    private HospitalTuning tuning = HospitalTuning.defaults();
    private boolean open;
    private final Map<String, Integer> stock = new LinkedHashMap<>();
    private final Set<UUID> patients = new LinkedHashSet<>();
    private final List<Contract> contracts = new ArrayList<>();
    private final List<Notice> notices = new ArrayList<>();
    /** How many meals it has given since it is there, and the days its beds were in use. Not saved. */
    private int mealsGiven, bedDays;

    Hospital(Village village, Catalog catalog, Standing standing, Map<UUID, Person> people) {
        this.village = village;
        this.catalog = catalog;
        this.standing = standing;
        this.people = people;
    }

    public void setTuning(HospitalTuning tuning) { this.tuning = tuning; }
    public HospitalTuning tuning() { return tuning; }

    /** The building is up: from tonight on it takes people in. */
    public void open() { open = true; }

    public boolean isOpen() { return open; }

    public Collection<UUID> patients() { return Collections.unmodifiableSet(patients); }
    public boolean isPatient(UUID id) { return patients.contains(id); }
    /** What is left of this good in its store; of bread, meals. */
    public int stockOf(String good) { return stock.getOrDefault(good, 0); }
    public List<Contract> contracts() { return List.copyOf(contracts); }
    public int mealsGiven() { return mealsGiven; }
    public int bedDays() { return bedDays; }

    /** What there is to tell the suppliers, once. */
    public List<Notice> takeNotices() {
        List<Notice> out = List.copyOf(notices);
        notices.clear();
        return out;
    }

    /** Who of its people there is now. */
    public Optional<Villager> staff(String trade) {
        return village.villagers().stream().filter(v -> v.profession().id().equals(trade)).findFirst();
    }

    public boolean isStaff(UUID id) { return village.villager(id).filter(v -> STAFF.contains(v.profession().id())).isPresent(); }

    /** The beds that can be looked after with the people there are. */
    public int beds() {
        if (!open) return 0;
        int cared = (staff(NURSE).isPresent() ? tuning.perNurse() : 0) + (staff(DOCTOR).isPresent() ? tuning.perDoctor() : 0);
        return Math.min(tuning.beds(), cared);
    }

    // ---------------------------------------------------------------- its night

    /** After the village's day, once it is known who has eaten. */
    void evening(int day) {
        if (!open) {
            for (Person p : people.values()) rest(p, 0);
            return;
        }
        patients.removeIf(id -> !people.containsKey(id));
        for (String trade : STAFF) staff(trade).ifPresent(v -> {
            if (canPay(tuning.wage())) {
                village.takeFromTreasury(tuning.wage());
                village.payVillager(v.id(), tuning.wage(), Diary.Kind.WAGE);
            }
        });
        supply(day);
        prepare();
        heal();
        discharge();
        admit();
        feed();
        consult();
        bedDays += patients.size();
    }

    private boolean canPay(long cents) { return village.treasury() - cents >= tuning.keep(); }

    private int target(String good) { return good.equals(Village.FOOD) ? tuning.larder() : ORDERS.get(good).target(); }

    private int missing(String good) { return Math.max(0, target(good) - stockOf(good)); }

    /** First what its suppliers agreed to bring, and then whatever is on sale in the village at a fair enough price. */
    private void supply(int day) {
        for (Contract c : List.copyOf(contracts)) {
            Optional<Shop> shop = village.shops().stream().filter(s -> s.id().equals(c.shop)).findFirst();
            int want = Math.min(c.perDay, units(c.good, missing(need(c.good))));
            if (want > 0) {
                int paid = 0;
                while (paid < want && canPay(c.price * (paid + 1))) paid++;
                int had = shop.filter(s -> s.hasPremises() && s.covers(catalog.good(c.good).sector())).map(s -> s.stockOf(c.good)).orElse(0);
                int units = Math.min(paid, had);
                if (paid == 0) {
                    notices.add(new Notice(Notice.Kind.NO_MONEY, c.player, c.good, 0, 0)); // the treasury's fault, not theirs
                } else if (units == 0) {
                    c.misses++;
                    if (c.misses >= tuning.missesToBreak()) {
                        contracts.remove(c);
                        standing.hearFromAfar(c.player, -tuning.fameBroken(), true);
                        notices.add(new Notice(Notice.Kind.BROKEN, c.player, c.good, 0, 0));
                        continue;
                    }
                    notices.add(new Notice(Notice.Kind.MISSED, c.player, c.good, tuning.missesToBreak() - c.misses, 0));
                } else {
                    c.misses = 0;
                    shop.get().supply(c.good, units, c.price);
                    village.takeFromTreasury(units * c.price);
                    put(c.good, units);
                    standing.hearFromAfar(c.player, tuning.fameSupplied(), true);
                    notices.add(new Notice(Notice.Kind.DELIVERED, c.player, c.good, units, units * c.price));
                }
            }
            if (day >= c.lastDay) {
                contracts.remove(c);
                notices.add(new Notice(Notice.Kind.ENDED, c.player, c.good, 0, 0));
            }
        }
        for (var o : ORDERS.entrySet()) {
            if (o.getKey().equals(Village.FOOD)) {
                int meals = Math.min(o.getValue().perDay(), missing(Village.FOOD));
                if (meals > 0) stock.merge(Village.FOOD, village.buyMeals(meals, tuning.dearest(), tuning.keep()), Integer::sum);
            } else {
                int units = Math.min(o.getValue().perDay(), missing(o.getKey()));
                if (units > 0) stock.merge(o.getKey(), village.buyForTheVillage(o.getKey(), units, tuning.dearest(), tuning.keep()), Integer::sum);
            }
        }
    }

    private boolean isFood(String good) { return catalog.foods().stream().anyMatch(f -> f.id().equals(good)); }

    private String need(String good) { return isFood(good) ? Village.FOOD : good; }

    private int units(String good, int missing) { return isFood(good) ? (int) Math.ceil(missing / catalog.good(good).meals()) : missing; }

    private void put(String good, int units) {
        stock.merge(need(good), isFood(good) ? (int) Math.floor(units * catalog.good(good).meals()) : units, Integer::sum);
    }

    private boolean use(String good) {
        if (stockOf(good) < 1) return false;
        stock.merge(good, -1, Integer::sum);
        return true;
    }

    /** The apothecary picks herbs and makes what the hospital is shortest of. */
    private void prepare() {
        if (staff(APOTHECARY).isEmpty()) return;
        stock.merge(HERBS, Math.min(tuning.garden(), missing(HERBS)), Integer::sum);
        for (int i = 0; i < tuning.makes(); i++) {
            List<String> short_ = java.util.stream.Stream.of(BANDAGE, SYRUP, OINTMENT).filter(g -> missing(g) > 0)
                    .sorted(Comparator.comparingDouble(g -> stockOf(g) / (double) target(g))).toList();
            boolean made = false;
            for (String good : short_) {
                if (made) break;
                if (good.equals(BANDAGE) && use(CLOTH)) {
                    stock.merge(BANDAGE, 2, Integer::sum);
                    made = true;
                } else if (good.equals(SYRUP) && stockOf(HERBS) > 0 && use(HONEY)) {
                    use(HERBS);
                    stock.merge(SYRUP, 1, Integer::sum);
                    made = true;
                } else if (good.equals(OINTMENT) && stockOf(HERBS) > 1) {
                    use(HERBS);
                    use(HERBS);
                    stock.merge(OINTMENT, 1, Integer::sum);
                    made = true;
                }
            }
            if (!made) return;
        }
    }

    private void heal() {
        int visits = staff(DOCTOR).isPresent() ? tuning.homeVisits() : 0;
        for (Person p : people.values()) {
            if (!p.isWounded()) continue;
            if (patients.contains(p.id())) {
                p.wounded = Math.max(0, p.wounded - tuning.bedHeals() - (use(BANDAGE) || use(OINTMENT) ? tuning.remedyHeals() : 0));
            } else {
                boolean seen = visits > 0 && stockOf(PAPER) > 0 && (use(BANDAGE) || use(OINTMENT));
                if (seen) {
                    use(PAPER);
                    visits--;
                }
                rest(p, seen ? tuning.remedyHeals() : 0);
            }
        }
    }

    /** A night at home, with what the doctor did or, if not, with what there is in the house. */
    private void rest(Person p, int seen) {
        if (!p.isWounded()) return;
        int more = seen > 0 ? seen : village.useRemedy(p.id(), BANDAGE) || village.useRemedy(p.id(), OINTMENT) ? tuning.remedyHeals() : 0;
        p.wounded = Math.max(0, p.wounded - tuning.restHeals() - more);
    }

    private void discharge() {
        patients.removeIf(id -> {
            Person p = people.get(id);
            return !p.isWounded() && p.hunger <= tuning.dischargeAt();
        });
    }

    /** The worst wounds first, and then those who have gone hungry for longest. */
    private void admit() {
        int beds = beds();
        if (patients.size() > beds) { // the nurse is gone, say: those who are best go home
            List<UUID> stay = patients.stream().sorted(Comparator.comparingInt((UUID id) -> -badness(people.get(id)))).limit(beds).toList();
            patients.retainAll(stay);
        }
        List<Person> bad = people.values().stream().filter(p -> !patients.contains(p.id()) && !isStaff(p.id()) && needsBed(p))
                .sorted(Comparator.comparingInt((Person p) -> -badness(p))).toList();
        for (Person p : bad) {
            if (patients.size() >= beds) return;
            if (!p.isWounded() && patients.stream().filter(id -> !people.get(id).isWounded()).count() >= tuning.hungryBeds()) continue;
            patients.add(p.id());
        }
    }

    private boolean needsBed(Person p) { return p.isWounded() || !p.isChild() && p.hunger >= tuning.admitAt(); }

    private static int badness(Person p) { return p.wounded * 100 + p.hunger; }

    /** Somebody hurt in the day need not wait for the night: there is a bed for them now, if any is free. */
    public boolean takeIn(UUID id) {
        Person p = people.get(id);
        if (p == null || !p.isWounded() || isStaff(id) || patients.contains(id) || patients.size() >= beds()) return false;
        return patients.add(id);
    }

    /** A meal for each of those who have none, from its store or, if it is empty, from a shop. It lasts them tomorrow. */
    private void feed() {
        for (UUID id : patients) {
            Optional<Villager> v = village.villager(id);
            if (v.isEmpty() || v.get().atHome(Village.FOOD) >= 1) continue;
            boolean fed = use(Village.FOOD) && village.serve(id) || village.buyMeals(1, tuning.dearest(), tuning.keep()) > 0 && village.serve(id);
            if (!fed) continue;
            mealsGiven++;
            Person p = people.get(id);
            if (p.hunger > 0 && use(SYRUP)) p.hunger--; // it does them good, but it is no food
        }
    }

    /** The afternoon's consultations: coughs and scratches, which use up remedies. */
    private void consult() {
        if (staff(DOCTOR).isEmpty()) return;
        int n = village.villagers().size() / Math.max(1, tuning.adultsPerConsult());
        for (int i = 0; i < n; i++) {
            if (stockOf(PAPER) < 1 || !(stockOf(SYRUP) >= stockOf(OINTMENT) ? use(SYRUP) : use(OINTMENT))) return;
            use(PAPER);
        }
    }

    // ---------------------------------------------------------------- the player supplies it

    /** What it would sign with this shop: of what the shop may sell, and nobody else brings already. */
    public List<Offer> offers(Shop shop) {
        List<Offer> out = new ArrayList<>();
        if (!open) return out;
        for (var o : ORDERS.entrySet()) {
            String good = o.getKey();
            if (!shop.covers(catalog.good(good).sector()) || contracts.stream().anyMatch(c -> need(c.good).equals(good))) continue;
            out.add(new Offer(good, o.getValue().perDay(), Math.max(1, Math.round(village.fairPrice(good) * tuning.contractPrice())), tuning.contractDays()));
        }
        return out;
    }

    /** Signs one of its {@link #offers}, from the day after {@code day}. Empty if that is not on offer any more. */
    public Optional<Contract> sign(int day, UUID player, Shop shop, String good) {
        Optional<Offer> o = offers(shop).stream().filter(x -> x.good().equals(good)).findFirst();
        if (o.isEmpty() || !village.shops().contains(shop)) return Optional.empty();
        Contract c = new Contract(shop.id(), player, good, o.get().perDay(), o.get().price(), day + o.get().days(), 0);
        contracts.add(c);
        return Optional.of(c);
    }

    // ---------------------------------------------------------------- saving

    HospitalState snapshot() {
        return new HospitalState(open, Map.copyOf(stock), List.copyOf(patients), contracts.stream().map(c ->
                new HospitalState.ContractState(c.shop, c.player, c.good, c.perDay, c.price, c.lastDay, c.misses)).toList());
    }

    /** Null in a world from before there were hospitals. */
    void restore(HospitalState s) {
        if (s == null) return;
        open = s.open();
        stock.putAll(s.stock());
        patients.addAll(s.patients());
        for (var c : s.contracts()) contracts.add(new Contract(c.shop(), c.player(), c.good(), c.perDay(), c.price(), c.lastDay(), c.misses()));
    }
}
