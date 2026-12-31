package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.land.TownHall;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.save.BankState;
import io.github.marcbalastegui.busybusiness.core.save.DiaryState;
import io.github.marcbalastegui.busybusiness.core.save.PendingPaperState;
import io.github.marcbalastegui.busybusiness.core.save.RegisterState;
import io.github.marcbalastegui.busybusiness.core.save.ProducersState;
import io.github.marcbalastegui.busybusiness.core.save.SupplyState;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerTuning;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import io.github.marcbalastegui.busybusiness.core.save.TownHallState;
import io.github.marcbalastegui.busybusiness.core.save.CashBookState;
import io.github.marcbalastegui.busybusiness.core.save.StaffState;
import io.github.marcbalastegui.busybusiness.core.cashbook.CashBook;
import io.github.marcbalastegui.busybusiness.core.staff.Staff;
import io.github.marcbalastegui.busybusiness.core.staff.StaffTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The villages and shops of one dimension, saved with the world. Villages are known by their bell; shops by
 * their counter.
 */
public final class ShopWorld extends SavedData {
    private static final String NAME = "busybusiness_shops";

    /** A village: its economy (core) and when it last lived a day. */
    public static final class VillageEntry {
        public final BlockPos bell;
        public final Village village;
        /** The Minecraft day it last lived, or -1 before its first. */
        public long lastDay = -1;
        /** Whether somebody may be missing at the offices, and it has to be looked at ({@link Offices}; not saved: it is, after loading). */
        boolean officesDue = true;
        /** Villagers not seen when the village was last counted, and how many times in a row. */
        public final Map<UUID, Integer> unseen = new HashMap<>();

        /**
         * The village's bank (DESIGN.md 4.5), open through its banker, and its town hall (for now only collecting
         * licence fees and grants given back; the land comes in a later step).
         */
        public final Bank bank;
        public final TownHall townHall;
        /** The village's producers as suppliers (DESIGN.md 4.8). */
        public final Suppliers suppliers;
        /** The village's producer companies, which sell through the suppliers' contracts (DESIGN.md 5). */
        public final Producers producers;
        /** The buildings of the producers founded after the village was made, by type (DESIGN.md 5). */
        public final Map<String, ProducerBuildings.Place> founded = new java.util.TreeMap<>();
        /** The village's market, or null while it has none (DESIGN.md 6). */
        public Market.Site market;
        /** The barter of the tribe ({@link Tribe}); null until it is first needed, and always in any other village. */
        io.github.marcbalastegui.busybusiness.core.tribe.TribeTrade barter;
        /** Its greasy pole, and who is of the village and who would go with them ({@link Poles}): the same. */
        io.github.marcbalastegui.busybusiness.core.tribe.GreasyPole pole;
        io.github.marcbalastegui.busybusiness.core.tribe.Companions companions;
        /** The day of the pole whose feast has been told. Not saved. */
        int poleTold;
        /** The days its hospital ({@link Infirmary}) was last tried, and its people looked for (not saved). */
        int hospitalTried = Integer.MIN_VALUE, hospitalStaffed = Integer.MIN_VALUE;
        /** Its own town hall, cemetery and campfire, once built (DESIGN.md 6, "El ayuntamiento propio"). */
        public final Town.Places town = new Town.Places();
        /** Its people with their names, and the stores they keep (DESIGN.md 6); null until a player first arrives. */
        public io.github.marcbalastegui.busybusiness.core.life.VillageLife life;
        /** Suppliers' notices from during the day (a cheat caught), for the next dawn's books (not saved). */
        public final List<io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice> lateSupply =
                new java.util.ArrayList<>();
        /** What the core decided about people that is still to be done to the villagers ({@link Lives}). */
        public final Map<UUID, Lives.Move> moves = new java.util.LinkedHashMap<>();
        /** The day the whole village left (DESIGN.md 6, "Entre aldeas"): those leaving that day go in a column. */
        public int columnDay = -1;
        /** The day a new commander golem comes, after one was killed (0: he is there, or never was). */
        public int commanderBack;
        /** The last day the commander's golems were counted. */
        public int golemDay = -1;
        /** From which day another firefighter may come, after one is killed. */
        public int firefighterBack;
        /** The good pillager's name, "dead" once killed, or empty if none came. */
        public String goodPillager = "";
        /** The last day he warned of a raid. */
        public int omenWarnedDay = -1;
        /** The last day an assault was weighed for the village (saved: once a day, not once a start). */
        public int assaultPlannedOn = -1;
        /** The assault day already warned of. */
        public int assaultWarned = -1;
        /** The name it had while it was only heard of (DESIGN.md 6, "Entre aldeas"); null: made from the bell. */
        public String placeName;
        /** Whether the villages around it were looked up (once; for worlds from before step 7 too). */
        public boolean lookedAround;
        /** The same for the mod's own villages, which are looked for apart. */
        public boolean lookedForTowns;
        /** And for the coast, which may have a fishery ({@link Fisheries}). */
        public boolean lookedForCoast;
        /** Those the offices cannot do without: they do not age, leave or die yet ({@link Lives#noteSteady}). */
        public final java.util.Set<UUID> steady = new java.util.HashSet<>();
        /** Whether those who had land here before letters of a neighbour were needed have been noted. */
        public boolean standingSettled;
        /** The day its place was last looked for (not saved). */
        long marketTried = -1;
        /** The village's employees (DESIGN.md 4.10). */
        public final Staff staff;
        /** What happened with employees between dawns (fired at the agency, a shop closed), for the books. */
        public final List<io.github.marcbalastegui.busybusiness.core.staff.StaffNotice> staffNotes =
                new java.util.ArrayList<>();
        /**
         * The agency, once a company has been registered here; and the clerk it was opened with, or null if the
         * town hall acts as agency (no clerk in the village, DESIGN.md 3).
         */
        public Agency agency;
        public UUID clerk;

        VillageEntry(BlockPos bell, Village village, DefaulterRegistry defaulters) {
            this.bell = bell;
            this.village = village;
            UUID id = UUID.nameUUIDFromBytes(("village@" + bell.asLong()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Location square = new Location(bell.getX(), bell.getZ());
            this.bank = new Bank(id, village.name(), square, BankTuning.defaults(), defaulters);
            this.townHall = new TownHall(id, village, bank, defaulters, square, LandTuning.defaults());
            townHall.useStallsWhereWanted(); // in the game a stall goes where the counter is
            this.suppliers = new Suppliers(village, BusyBusiness.CATALOG, bank, defaulters, square,
                    SupplyTuning.defaults());
            this.producers = new Producers(village, BusyBusiness.CATALOG, ProducerTuning.defaults());
            suppliers.setProducers(producers);
            this.staff = new Staff(village, bank, StaffTuning.defaults());
        }
    }

    /** A shop: who owns it, where its counter stands and its economy (core) once a sector is chosen. */
    public static final class ShopEntry {
        public final BlockPos counter;
        public final UUID owner;
        public final String ownerName;
        /** The name the counter item had, if it was renamed in an anvil. */
        public final String customName;
        public BlockPos bell;
        public Shop shop;
        public PageData lastPage;
        /** What the suppliers did since the last time the village lived its days (not saved). */
        public final List<Component> supplyNotes = new java.util.ArrayList<>();
        /** The same notes as data, for the counter's cards (not saved). */
        public final List<io.github.marcbalastegui.busybusiness.network.CounterPayload.Note> supplyCards =
                new java.util.ArrayList<>();
        /** Ticks the owner spent at the counter since the last day was lived. */
        public int presenceTicks;
        /**
         * The storerooms as last seen with the counter loaded: their slots, and how many held things that are not
         * goods. With the counter unloaded, deliveries fit into that room (-1: never seen, nothing is delivered).
         */
        public int roomSlots = -1;
        public int junkSlots;
        /** Which part of its goods is as low as the street, as last seen; and the last flood it was in, and was saved from. */
        public double lowShare;
        public int soakedDay = -1, porterDay = -1;
        /**
         * The shop lived days with its counter unloaded: its books are ahead of its storerooms, which are brought
         * up to date (books into the storerooms, not the other way round) the next time it is loaded.
         */
        public boolean storeroomsBehind;
        /**
         * Goods delivered this morning that are still on the carter's mule (DESIGN.md 4.8): they are the shop's in
         * its books, but not in the storerooms until the carter unloads them. Saved, so a restart loses nothing.
         */
        public final Map<String, Integer> onCart = new java.util.LinkedHashMap<>();
        /** The type of the producer company that sends what is on the cart (two mules), or "" (one mule). */
        public String cartCompany = "";

        ShopEntry(BlockPos counter, UUID owner, String ownerName, String customName) {
            this.counter = counter;
            this.owner = owner;
            this.ownerName = ownerName;
            this.customName = customName;
        }

        public String displayName() {
            return customName != null ? customName : ownerName;
        }
    }

    /** A storm asked for with the debug command, or -1. */
    public int stormDay = -1;
    /** 0 only rain, and 1 to 3 a flood. */
    public int stormLevel;
    /** The world's day as last seen, or -1; and how many days its clock has been set back in all. */
    private long seenDay = -1;
    private long setBack;

    /**
     * The date this day of the world is, on a calendar that never goes back. {@code /time set noon} takes the world to its
     * first day: the storm of that day came again and again (Marc, 28 Dec), and the far villages and the estates stood still
     * till the world was where it had been. The villages of the world count the days they live, and need none of this.
     */
    public int dateOf(long day) {
        if (day != seenDay) {
            if (day < seenDay) setBack += seenDay - day;
            seenDay = day;
            setDirty();
        }
        return (int) (day + setBack);
    }

    /** The same for another day of the world, as it counts them now. */
    public int asDate(long day) { return (int) (day + setBack); }
    final Map<BlockPos, VillageEntry> villages = new LinkedHashMap<>();
    final Map<BlockPos, ShopEntry> shops = new LinkedHashMap<>();
    /** The villages as a region: who moves, food and news between them (DESIGN.md 6, "Entre aldeas"). */
    public final io.github.marcbalastegui.busybusiness.core.region.Region region =
            new io.github.marcbalastegui.busybusiness.core.region.Region(
                    io.github.marcbalastegui.busybusiness.core.region.RegionTuning.defaults());
    /** The villages of the region the player has not been to, living in summary. */
    public final Map<String, io.github.marcbalastegui.busybusiness.core.region.FarVillage> far = new LinkedHashMap<>();
    /** The odd characters and what they know (DESIGN.md 6, paso 8). */
    public Oddfolk.State odd = new Oddfolk.State();
    /** The auctions of the rich villages ({@link Auctions}). */
    Auctions.State auctions = new Auctions.State();
    /** The hikers' camps in the wild (DESIGN.md 6, "Entre aldeas"). */
    public final Map<String, Hikers.Entry> camps = new LinkedHashMap<>();
    /** The estates in the country, one for each village woken (DESIGN.md 6, "Entre aldeas"). */
    public final Map<String, Estates.Entry> estates = new LinkedHashMap<>();
    /** The fisheries of the coast. */
    public final Map<String, Fisheries.Entry> fisheries = new LinkedHashMap<>();
    /** Shared by all the banks of this dimension (DESIGN.md 4.5). */
    final DefaulterRegistry defaulters = new DefaulterRegistry(BankTuning.defaults().registerBlocksPerDay());
    /** Company names and who had a company or a grant where (DESIGN.md 3). */
    CompanyRegistry registry = new CompanyRegistry();

    /** A new village around this bell. */
    VillageEntry newVillage(BlockPos bell) {
        return new VillageEntry(bell, new Village(bell.toShortString(), BusyBusiness.CATALOG, BusyBusiness.TUNING),
                defaulters);
    }

    public CompanyRegistry registry() { return registry; }

    /** Supply contracts whose paper copy was already given to the player. */
    final Set<UUID> handedContracts = new java.util.HashSet<>();
    /** The number of the newest bankbook of each company's account: older ones are void. */
    final Map<UUID, Integer> bankbooks = new HashMap<>();
    /** Players in the cells, or whose things a village keeps until they pay (DESIGN.md 6, "Delitos"). */
    public final Map<UUID, Crimes.Record> crimes = new HashMap<>();
    /** "player/villager": the keys villagers have given, each only once (DESIGN.md 6, "Delitos"). */
    public final Set<String> keysGiven = new java.util.HashSet<>();

    /** Each company's cash book (DESIGN.md 4.9), made at its first dusk with a bank account. */
    final Map<UUID, CashBook> books = new LinkedHashMap<>();

    public Map<UUID, CashBook> books() { return books; }

    /** Boundary stones and who put them (DESIGN.md 4.7). */
    final Map<BlockPos, UUID> stones = new LinkedHashMap<>();

    /**
     * An agency for this village run by this clerk, or by the town hall if {@code clerk} is null (empty: put
     * companies in with restore).
     */
    Agency newAgency(VillageEntry v, UUID clerk) {
        return new Agency(clerk == null ? Agency.Kind.TOWN_HALL : Agency.Kind.AGENCY, clerk, v.village, BusyBusiness.CATALOG, v.bank, v.townHall, v.suppliers, v.staff,
                registry, CompanyTuning.defaults());
    }

    public static ShopWorld get(ServerLevel level) {
        ShopWorld world = level.getDataStorage().computeIfAbsent(new Factory<>(ShopWorld::new, (tag, registries) -> load(tag)), NAME);
        if (world.plans == null) {
            world.plans = TownPlan.read(level);
            world.plans.addAll(world.towns);
        }
        return world;
    }

    /** The villages laid out in blocks in this world: those built by hand, which have their own file, and {@link #towns}. */
    public List<TownPlan> plans;
    /** Those that came with the world. */
    final List<TownPlan> towns = new ArrayList<>();

    /** The bell of the village laid out in blocks that reaches here, if there is one. */
    java.util.Optional<BlockPos> plannedBell(BlockPos pos) {
        if (plans == null) return java.util.Optional.empty();
        return plans.stream().filter(p -> p.bell().closerThan(pos, p.radius)).map(TownPlan::bell)
                .min(java.util.Comparator.comparingDouble((BlockPos b) -> b.distSqr(pos)));
    }

    public Map<BlockPos, VillageEntry> villages() { return villages; }

    /** Forgets a village and its shops and stones (the game tests start each run on a clean village). */
    public void forgetVillage(BlockPos bell) {
        villages.remove(bell);
        region.forget(Long.toString(bell.asLong()));
        shops.values().removeIf(s -> bell.equals(s.bell));
        stones.keySet().removeIf(p -> p.closerThan(bell, 128));
        setDirty();
    }
    public Map<BlockPos, ShopEntry> shops() { return shops; }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag plans = new ListTag();
        for (TownPlan p : towns) {
            CompoundTag t = new CompoundTag();
            Nbt.putText(t, "plan", p.write());
            plans.add(t);
        }
        if (!plans.isEmpty()) tag.put("towns", plans);
        tag.putInt("stormDay", stormDay);
        tag.putInt("stormLevel", stormLevel);
        tag.putLong("seenDay", seenDay);
        tag.putLong("setBack", setBack);
        ListTag vs = new ListTag();
        for (VillageEntry v : villages.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("bell", v.bell.asLong());
            t.putLong("lastDay", v.lastDay);
            t.put("state", Nbt.village(v.village.snapshot()));
            t.put("lonjaBefore", Nbt.longs(v.village.lonja().yesterday()));
            if (!v.village.diaries().isEmpty()) {
                Nbt.putText(t, "diaries", Nbt.json(v.village.diaries().stream().map(Diary::snapshot).toArray(DiaryState[]::new)));
            }
            CompoundTag unseen = new CompoundTag();
            v.unseen.forEach((id, n) -> unseen.putInt(id.toString(), n));
            t.put("unseen", unseen);
            Nbt.putText(t, "bank", Nbt.json(v.bank.snapshot()));
            Nbt.putText(t, "townHall", Nbt.json(v.townHall.snapshot()));
            Nbt.putText(t, "producers", Nbt.json(v.producers.snapshot()));
            if (!v.founded.isEmpty()) {
                CompoundTag founded = new CompoundTag();
                v.founded.forEach((type, place) -> {
                    CompoundTag f = new CompoundTag();
                    f.putLong("origin", place.origin().asLong());
                    f.putInt("turn", place.rotation().ordinal());
                    if (place.designId() != null) f.putString("design", place.designId());
                    founded.put(type, f);
                });
                t.put("founded", founded);
            }
            if (v.town.hospital != null) t.put("hospital", v.town.hospital.save());
            if (v.market != null) {
                CompoundTag m = new CompoundTag();
                m.putLong("origin", v.market.origin.asLong());
                m.putInt("turn", v.market.rotation.ordinal());
                m.putInt("pairs", v.market.pairs);
                if (v.market.designId != null) m.putString("design", v.market.designId);
                m.putIntArray("dressed", List.copyOf(v.market.dressed));
                m.putIntArray("furnished", List.copyOf(v.market.furnished));
                t.put("market", m);
            }
            if (!v.town.isEmpty() || v.town.mayorMoved) t.put("town", v.town.save());
            if (v.life != null) Nbt.putText(t, "life", Nbt.json(v.life.snapshot()));
            if (v.barter != null) Nbt.putText(t, "barter", Nbt.json(v.barter.snapshot()));
            if (v.pole != null) Nbt.putText(t, "pole", Nbt.json(v.pole.snapshot()));
            if (v.companions != null) Nbt.putText(t, "companions", Nbt.json(v.companions.snapshot()));
            if (!v.moves.isEmpty()) t.put("moves", Lives.save(v.moves));
            if (v.columnDay >= 0) t.putInt("columnDay", v.columnDay);
            t.putInt("commanderBack", v.commanderBack);
            t.putInt("firefighterBack", v.firefighterBack);
            t.putString("goodPillager", v.goodPillager);
            t.putInt("assaultPlannedOn", v.assaultPlannedOn);
            if (v.placeName != null) t.putString("placeName", v.placeName);
            t.putBoolean("lookedAround", v.lookedAround);
            t.putBoolean("lookedForCoast", v.lookedForCoast);
            t.putBoolean("lookedForTowns", v.lookedForTowns);
            if (v.standingSettled) t.putBoolean("standingSettled", true);
            if (!v.steady.isEmpty()) {
                ListTag steady = new ListTag();
                v.steady.forEach(id -> steady.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
                t.put("steady", steady);
            }
            Nbt.putText(t, "supply", Nbt.json(v.suppliers.snapshot()));
            Nbt.putText(t, "staff", Nbt.json(v.staff.snapshot()));
            if (v.agency != null) {
                if (v.clerk != null) t.putUUID("clerk", v.clerk);
                t.putBoolean("hasAgency", true);
                ListTag companies = new ListTag();
                v.agency.snapshot().forEach(c -> companies.add(Nbt.company(c)));
                t.put("companies", companies);
                Nbt.putText(t, "pending", Nbt.json(v.agency.pendingSnapshot().toArray(new PendingPaperState[0])));
            }
            vs.add(t);
        }
        tag.put("villages", vs);
        ListTag ss = new ListTag();
        for (ShopEntry s : shops.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("counter", s.counter.asLong());
            t.putUUID("owner", s.owner);
            t.putString("ownerName", s.ownerName);
            if (s.customName != null) t.putString("customName", s.customName);
            if (s.bell != null) t.putLong("bell", s.bell.asLong());
            if (s.shop != null) t.put("shop", Nbt.shop(s.shop.snapshot()));
            if (s.lastPage != null) t.put("lastPage", s.lastPage.save());
            t.putInt("presence", s.presenceTicks);
            t.putInt("roomSlots", s.roomSlots);
            t.putInt("junkSlots", s.junkSlots);
            t.putDouble("lowShare", s.lowShare);
            t.putInt("soakedDay", s.soakedDay);
            t.putInt("porterDay", s.porterDay);
            t.putBoolean("behind", s.storeroomsBehind);
            if (!s.onCart.isEmpty()) {
                CompoundTag cart = new CompoundTag();
                s.onCart.forEach(cart::putInt);
                t.put("cart", cart);
                t.putString("cartCompany", s.cartCompany);
            }
            ss.add(t);
        }
        tag.put("shops", ss);
        tag.put("registry", Nbt.registry(registry.snapshot()));
        Nbt.putText(tag, "defaulters", Nbt.json(defaulters.snapshot()));
        ListTag st = new ListTag();
        stones.forEach((pos, owner) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("pos", pos.asLong());
            t.putUUID("owner", owner);
            st.add(t);
        });
        tag.put("stones", st);
        ListTag handed = new ListTag();
        handedContracts.forEach(id -> handed.add(net.minecraft.nbt.StringTag.valueOf(id.toString())));
        tag.put("handedContracts", handed);
        CompoundTag bb = new CompoundTag();
        bankbooks.forEach((company, n) -> bb.putInt(company.toString(), n));
        tag.put("bankbooks", bb);
        tag.put("crimes", Crimes.save(crimes));
        ListTag keys = new ListTag();
        keysGiven.forEach(k -> keys.add(net.minecraft.nbt.StringTag.valueOf(k)));
        tag.put("keysGiven", keys);
        Nbt.putText(tag, "books", Nbt.json(books.values().stream().map(CashBook::snapshot).toArray(CashBookState[]::new)));
        Nbt.putText(tag, "region", Nbt.json(region.snapshot()));
        Nbt.putText(tag, "fisheries", Nbt.json(fisheries.values().stream().map(Fisheries::save).toArray(Fisheries.Saved[]::new)));
        Nbt.putText(tag, "estates", Nbt.json(estates.values().stream().map(Estates::save).toArray(Estates.Saved[]::new)));
        Nbt.putText(tag, "odd", Nbt.json(odd));
        Nbt.putText(tag, "auctions", Auctions.json(auctions));
        Nbt.putText(tag, "camps", Nbt.json(camps.values().stream().map(Hikers::save).toArray(Hikers.Saved[]::new)));
        Nbt.putText(tag, "far", Nbt.json(far.values().stream()
                .map(io.github.marcbalastegui.busybusiness.core.region.FarVillage::snapshot)
                .toArray(io.github.marcbalastegui.busybusiness.core.region.FarVillage.State[]::new)));
        return tag;
    }

    /** Reads a saved world (public for the game tests, which check that saving loses nothing). */
    public static ShopWorld load(CompoundTag tag) {
        ShopWorld w = new ShopWorld();
        for (Tag t : tag.getList("towns", Tag.TAG_COMPOUND)) w.towns.add(TownPlan.parse(Nbt.getText((CompoundTag) t, "plan")));
        w.stormDay = tag.contains("stormDay") ? tag.getInt("stormDay") : -1;
        w.stormLevel = tag.contains("stormLevel") ? tag.getInt("stormLevel") : tag.getBoolean("stormFlood") ? 2 : 0;
        w.seenDay = tag.contains("seenDay") ? tag.getLong("seenDay") : -1;
        w.setBack = tag.getLong("setBack");
        if (tag.contains("registry")) w.registry = CompanyRegistry.restore(Nbt.registry(tag.getCompound("registry")));
        if (tag.contains("defaulters")) {
            w.defaulters.restore(Nbt.json(Nbt.getText(tag, "defaulters"), RegisterState.class));
        }
        Map<BlockPos, ListTag> savedCompanies = new HashMap<>();
        Map<BlockPos, String> savedTownHalls = new HashMap<>();
        Map<BlockPos, String> savedPending = new HashMap<>();
        Map<BlockPos, String> savedSupply = new HashMap<>();
        Map<BlockPos, String> savedStaff = new HashMap<>();
        if (tag.contains("books")) {
            // A world saved before long texts were cut into pieces may have lost its books (the save failed): empty.
            CashBookState[] saved = Nbt.json(Nbt.getText(tag, "books"), CashBookState[].class);
            for (CashBookState b : saved == null ? new CashBookState[0] : saved) {
                w.books.put(b.company(), CashBook.restore(b));
            }
        }
        Crimes.load(tag.getCompound("crimes"), w.crimes);
        for (Tag x : tag.getList("keysGiven", Tag.TAG_STRING)) w.keysGiven.add(x.getAsString());
        for (Tag x : tag.getList("handedContracts", Tag.TAG_STRING)) w.handedContracts.add(UUID.fromString(x.getAsString()));
        CompoundTag bb = tag.getCompound("bankbooks");
        for (String k : bb.getAllKeys()) w.bankbooks.put(UUID.fromString(k), bb.getInt(k));
        for (Tag x : tag.getList("stones", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            w.stones.put(BlockPos.of(t.getLong("pos")), t.getUUID("owner"));
        }
        for (Tag x : tag.getList("villages", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            BlockPos bell = BlockPos.of(t.getLong("bell"));
            VillageEntry v = new VillageEntry(bell, Village.restore(Nbt.village(t.getCompound("state")),
                    BusyBusiness.CATALOG, BusyBusiness.TUNING), w.defaulters);
            v.village.lonja().restoreYesterday(Nbt.longs(t.getCompound("lonjaBefore")));
            if (t.contains("diaries")) {
                v.village.restoreDiaries(List.of(Nbt.json(Nbt.getText(t, "diaries"), DiaryState[].class)));
            }
            // The bank first: the town hall and the companies find their bills in it.
            if (t.contains("bank")) v.bank.restore(Nbt.json(Nbt.getText(t, "bank"), BankState.class));
            if (t.contains("townHall")) savedTownHalls.put(bell, Nbt.getText(t, "townHall"));
            // The companies before their contracts, which name them.
            if (t.contains("producers")) {
                v.producers.restore(Nbt.json(Nbt.getText(t, "producers"), ProducersState.class));
            }
            CompoundTag founded = t.getCompound("founded");
            for (String type : founded.getAllKeys()) {
                CompoundTag f = founded.getCompound(type);
                v.founded.put(type, new ProducerBuildings.Place(BlockPos.of(f.getLong("origin")),
                        net.minecraft.world.level.block.Rotation.values()[f.getInt("turn") & 3],
                        f.contains("design") ? f.getString("design") : null));
            }
            if (t.contains("hospital")) v.town.hospital = Town.Place.load(t.getCompound("hospital"));
            if (t.contains("market")) {
                CompoundTag m = t.getCompound("market");
                v.market = new Market.Site(BlockPos.of(m.getLong("origin")),
                        net.minecraft.world.level.block.Rotation.values()[m.getInt("turn") & 3], m.getInt("pairs"),
                        m.contains("design") ? m.getString("design") : null);
                for (int i : m.getIntArray("dressed")) v.market.dressed.add(i);
                for (int i : m.getIntArray("furnished")) v.market.furnished.add(i);
            }
            if (t.contains("life")) {
                var life = Nbt.json(Nbt.getText(t, "life"), io.github.marcbalastegui.busybusiness.core.save.LifeState.class);
                v.life = Neighbours.newLife(v, life.culture());
                v.life.restore(life);
                if (v.life.traditionsDrawn()) v.life.setTraditions(Traditions.all(), 0);
                Regions.join(w, v);
            }
            if (t.contains("pole")) v.pole = Poles.restore(Nbt.json(Nbt.getText(t, "pole"), io.github.marcbalastegui.busybusiness.core.tribe.GreasyPole.State.class));
            if (t.contains("companions")) v.companions = Poles.restore(Nbt.json(Nbt.getText(t, "companions"), io.github.marcbalastegui.busybusiness.core.tribe.Companions.State.class));
            if (t.contains("barter")) v.barter = Tribe.restore(Nbt.json(Nbt.getText(t, "barter"), io.github.marcbalastegui.busybusiness.core.tribe.TribeTrade.State.class));
            if (t.contains("town")) v.town.load(t.getCompound("town"));
            if (t.contains("moves")) Lives.load(t.getCompound("moves"), v.moves);
            v.columnDay = t.contains("columnDay") ? t.getInt("columnDay") : -1;
            v.commanderBack = t.getInt("commanderBack");
            v.firefighterBack = t.getInt("firefighterBack");
            v.goodPillager = t.getString("goodPillager");
            v.assaultPlannedOn = t.contains("assaultPlannedOn") ? t.getInt("assaultPlannedOn") : -1;
            if (t.contains("placeName")) v.placeName = t.getString("placeName");
            v.lookedAround = t.getBoolean("lookedAround");
            v.lookedForCoast = t.getBoolean("lookedForCoast");
            v.lookedForTowns = t.getBoolean("lookedForTowns");
            for (Tag id : t.getList("steady", Tag.TAG_INT_ARRAY)) v.steady.add(net.minecraft.nbt.NbtUtils.loadUUID(id));
            v.standingSettled = t.getBoolean("standingSettled");
            if (t.contains("supply")) savedSupply.put(bell, Nbt.getText(t, "supply"));
            if (t.contains("staff")) savedStaff.put(bell, Nbt.getText(t, "staff"));
            if (t.hasUUID("clerk")) v.clerk = t.getUUID("clerk");
            if (t.hasUUID("clerk") || t.getBoolean("hasAgency")) {
                savedCompanies.put(bell, t.getList("companies", Tag.TAG_COMPOUND));
                if (t.contains("pending")) savedPending.put(bell, Nbt.getText(t, "pending"));
            }
            v.lastDay = t.getLong("lastDay");
            CompoundTag unseen = t.getCompound("unseen");
            for (String k : unseen.getAllKeys()) v.unseen.put(UUID.fromString(k), unseen.getInt(k));
            w.villages.put(bell, v);
        }
        for (Tag x : tag.getList("shops", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            ShopEntry s = new ShopEntry(BlockPos.of(t.getLong("counter")), t.getUUID("owner"),
                    t.getString("ownerName"), t.contains("customName") ? t.getString("customName") : null);
            if (t.contains("bell")) s.bell = BlockPos.of(t.getLong("bell"));
            if (t.contains("shop")) s.shop = Shop.restore(Nbt.shop(t.getCompound("shop")));
            if (t.contains("lastPage")) s.lastPage = PageData.load(t.getCompound("lastPage"));
            s.presenceTicks = t.getInt("presence");
            s.roomSlots = t.contains("roomSlots") ? t.getInt("roomSlots") : -1;
            s.junkSlots = t.getInt("junkSlots");
            s.lowShare = t.getDouble("lowShare");
            s.soakedDay = t.contains("soakedDay") ? t.getInt("soakedDay") : -1;
            s.porterDay = t.contains("porterDay") ? t.getInt("porterDay") : -1;
            s.storeroomsBehind = t.getBoolean("behind");
            CompoundTag cart = t.getCompound("cart");
            for (String g : cart.getAllKeys()) s.onCart.put(g, cart.getInt(g));
            s.cartCompany = t.getString("cartCompany");
            w.shops.put(s.counter, s);
            VillageEntry v = s.bell == null ? null : w.villages.get(s.bell);
            if (v != null && s.shop != null) v.village.addShop(s.shop);
        }
        // Companies last: they find their shops by id.
        Map<UUID, Shop> shopsById = new HashMap<>();
        w.shops.values().stream().filter(s -> s.shop != null).forEach(s -> shopsById.put(s.shop.id(), s.shop));
        savedTownHalls.forEach((bell, json) -> w.villages.get(bell).townHall.restore(
                Nbt.json(json, TownHallState.class), shopsById::get));
        savedSupply.forEach((bell, json) -> w.villages.get(bell).suppliers.restore(
                Nbt.json(json, SupplyState.class), shopsById::get));
        // The staff before the companies: a hiring paper waiting at the town hall finds who is already hired.
        savedStaff.forEach((bell, json) -> w.villages.get(bell).staff.restore(
                Nbt.json(json, StaffState.class), shopsById::get));
        savedCompanies.forEach((bell, list) -> {
            VillageEntry v = w.villages.get(bell);
            v.agency = w.newAgency(v, v.clerk);
            for (Tag x : list) v.agency.restore(Nbt.company((CompoundTag) x), shopsById::get);
            String pending = savedPending.get(bell);
            if (pending != null) {
                v.agency.restorePending(List.of(Nbt.json(pending, PendingPaperState[].class)), shopsById::get);
            }
        });
        if (tag.contains("fisheries")) {
            for (Fisheries.Saved s : Nbt.json(Nbt.getText(tag, "fisheries"), Fisheries.Saved[].class)) w.fisheries.put(s.fishery().id(), Fisheries.load(s));
        }
        if (tag.contains("estates")) {
            for (Estates.Saved s : Nbt.json(Nbt.getText(tag, "estates"), Estates.Saved[].class)) {
                Estates.Entry e = Estates.load(s);
                w.estates.put(e.estate.id(), e);
            }
        }
        if (tag.contains("odd")) w.odd = Nbt.json(Nbt.getText(tag, "odd"), Oddfolk.State.class);
        if (tag.contains("auctions")) w.auctions = Nbt.json(Nbt.getText(tag, "auctions"), Auctions.State.class);
        if (tag.contains("camps")) {
            for (Hikers.Saved s : Nbt.json(Nbt.getText(tag, "camps"), Hikers.Saved[].class)) {
                Hikers.Entry e = Hikers.load(s);
                w.camps.put(e.camp.id(), e);
            }
        }
        if (tag.contains("far")) {
            for (var s : Nbt.json(Nbt.getText(tag, "far"), io.github.marcbalastegui.busybusiness.core.region.FarVillage.State[].class)) {
                var f = io.github.marcbalastegui.busybusiness.core.region.FarVillage.restore(s, BusyBusiness.CATALOG,
                        BusyBusiness.TUNING, io.github.marcbalastegui.busybusiness.core.life.LifeTuning.defaults());
                w.far.put(f.id(), f);
                w.region.join(f.id(), f.name(), f.x(), f.z(), f.life());
            }
        }
        if (tag.contains("region")) {
            w.region.restore(Nbt.json(Nbt.getText(tag, "region"),
                    io.github.marcbalastegui.busybusiness.core.region.Region.RegionState.class));
        }
        return w;
    }
}
