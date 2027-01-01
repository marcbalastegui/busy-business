package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The village that lives on its own, seen in the game (DESIGN.md 6): every villager has a name, shown when looked at
 * up close, and those who keep a store spend the day behind a stall of the market, with their goods on the counter.
 * Villagers and players buy there for real. What happens is decided by the core's {@link VillageLife}; here it is only
 * shown. Births, deaths and people leaving are done to the villagers by {@link Lives}.
 */
public final class Neighbours {
    private Neighbours() {}

    /** Whether villages come to life by themselves when a player arrives (the game tests switch it off). */
    public static boolean automatic = true;
    /** Whether people are born, grow old, die and leave ({@link Lives}); the older game tests switch it off. */
    public static boolean peopleChange = true;

    private static final int LOOK_EVERY_TICKS = 100;
    /** How near to the bell a player wakes a village that nobody has dealt with yet. */
    private static final int NEAR = 64;
    /** When the stores open and close, in ticks of the day: seven in the morning to five in the afternoon. */
    private static final int OPENS = 1000, CLOSES = 11000;
    /** Seconds a keeper may take to walk to the stall before being put there (the simple version, for lost ones). */
    private static final int LOST_SECONDS = 60;
    /** Things that fit on a counter, and how many units in store each one stands for. */
    private static final int ON_COUNTER = 6, UNITS_EACH = 2;
    /** The name this class gave a villager: another one was put by the player with a name tag, and stays. */
    private static final String NAME = "busybusiness_name";

    /** A keeper at work: where they stand and what they look at. */
    private static final class Duty {
        final ServerLevel level;
        final UUID store;
        BlockPos spot;
        BlockPos counter;
        BlockPos look;
        AABB top;
        Vec3 down;
        boolean cook;
        int walking;
        boolean there;

        Duty(ServerLevel level, UUID store) {
            this.level = level;
            this.store = store;
        }
    }

    private record Shown(ServerLevel level, BlockPos counter, List<String> goods, List<Display.ItemDisplay> items) {}

    private static final Map<UUID, Duty> DUTIES = new HashMap<>();
    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    // ---------------------------------------------------------------- the village comes to life

    /** The life of a village's people, empty until its first morning or until what was saved is put back. */
    static VillageLife newLife(ShopWorld.VillageEntry v, String culture) {
        VillageLife life = new VillageLife(v.village, BusyBusiness.CATALOG, LifeTuning.defaults(), culture, v.producers,
                (villager, good) -> v.suppliers.promised(villager, good));
        life.setPeopleChange(peopleChange);
        life.setSteady(v.steady::contains);
        v.suppliers.setPledged(life.justice()::pledged);
        return life;
    }

    /** Names everybody and opens the village's stores, if it has not been done yet. */
    public static void start(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.life != null) return;
        ShopWorld world = ShopWorld.get(level);
        Optional<TownPlan> plan = world.plans.stream().filter(p -> p.bell().equals(v.bell)).findFirst();
        plan.ifPresent(p -> v.town.radius = p.radius); // before counting who lives there
        ShopService.countVillagers(level, v);
        v.life = newLife(v, plan.map(p -> p.culture).orElseGet(() -> culture(level, v.bell)));
        plan.ifPresent(p -> {
            Town.adopt(level, v, p);
            ProducerBuildings.foundPlanned(level, v, ShopService.today(v), false);
        });
        Regions.join(world, v);
        FarVillages.arrived(world, v); // it was heard of: the same place
        FarVillages.lookAround(level, world, v);
        dawn(level, v);
    }

    static String culture(ServerLevel level, BlockPos bell) { return culture(level.getBiome(bell)); }

    static String culture(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        if (biome.is(BiomeTags.IS_BADLANDS)) return "west";
        if (biome.is(BiomeTags.HAS_VILLAGE_DESERT)) return "desert";
        if (biome.is(BiomeTags.HAS_VILLAGE_SAVANNA)) return "savanna";
        if (biome.is(BiomeTags.HAS_VILLAGE_SNOWY)) return "snowy";
        if (biome.is(BiomeTags.HAS_VILLAGE_TAIGA)) return "taiga";
        return Names.PLAINS;
    }

    /** How those of this place dress: as the biome says, but in the badlands the game would have them dressed for the desert. */
    static net.minecraft.world.entity.npc.VillagerType looks(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return biome.is(BiomeTags.IS_BADLANDS) ? net.minecraft.world.entity.npc.VillagerType.SAVANNA : net.minecraft.world.entity.npc.VillagerType.byBiome(biome);
    }

    /** What the core cannot see by itself: the beds, and who may leave their trade for a store. */
    static void prepare(ServerLevel level, ShopWorld.VillageEntry v) {
        v.life.setFreeStalls(Vendors.freeStalls(v)); // on market day, sellers from outside come to those
        if (ShopService.loaded(level, v.bell)) {
            v.life.setBeds((int) level.getPoiManager().getCountInRange(h -> h.is(PoiTypes.HOME), v.bell,
                    ShopService.radius(v), PoiManager.Occupancy.ANY));
            Lives.noteSteady(level, v);
        }
        v.life.setCanKeep(id -> level.getEntity(id) instanceof Villager mc && mc.isAlive()
                // Nobody the player needs: not the offices, the producers' workers, a supplier or whom they trade with.
                && "minecraft".equals(BuiltInRegistries.VILLAGER_PROFESSION.getKey(mc.getVillagerData().getProfession())
                        .getNamespace())
                && mc.getVillagerXp() == 0
                && v.suppliers.contracts().stream().noneMatch(c -> c.isRunning() && c.producer().equals(id)));
    }

    /** The stores open for the day that begins, and the market shows it. */
    static void dawn(ServerLevel level, ShopWorld.VillageEntry v) {
        Offices.expect(v); // a clerk or a banker for an empty desk
        Offices.tend(level, v);
        prepare(level, v);
        Town.sync(level, v);
        int today = ShopService.today(v);
        Regions.morning(level, v, today);
        v.life.morning(today, new Random(level.getSeed() ^ v.bell.asLong() * 29 ^ today * 6151L));
        Town.announce(level, v);
        Lives.dawn(level, v);
        refresh(level, v);
        ShopWorld.get(level).setDirty();
    }

    /** Names over the villagers and stores in their stalls, as they are now. */
    static void refresh(ServerLevel level, ShopWorld.VillageEntry v) {
        babies(level, v);
        names(level, v);
        elders(level, v);
        ProducerBuildings.giveStations(level, v);
        if (v.market == null) return;
        // The one with a shop of its own, and the eating house, leave the stalls for others.
        v.townHall.seatNeighbours(v.life.stores().all().stream().filter(s -> !s.isEatery() && !Premises.has(v, s)).map(LocalStore::id).toList(), ShopService.today(v));
        Market.dress(level, v);
        Market.furnish(level, v);
    }

    /** Each second: villages nobody had visited come to life, keepers go to their stalls and goods onto the counters. */
    static void tick(ServerLevel level, ShopWorld world) {
        boolean look = level.getGameTime() % LOOK_EVERY_TICKS == 0;
        if (look && automatic) wake(level, world);
        Set<UUID> onDuty = new HashSet<>(), shown = new HashSet<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            if (look) refresh(level, v);
            if (look && automatic) Offices.tend(level, v);
            teens(level, v);
            for (LocalStore s : v.life.stores().all()) {
                // A keeper without a trade does not take one: they have the store.
                if (s.keeper() != null && level.getEntity(s.keeper()) instanceof Villager mc
                        && mc.getVillagerData().getProfession() == VillagerProfession.NONE) StaffService.keepWithoutTrade(mc);
                if (attend(level, v, s)) onDuty.add(s.keeper());
                if (show(level, v, s)) shown.add(s.id());
            }
        }
        DUTIES.entrySet().removeIf(e -> {
            if (e.getValue().level != level || onDuty.contains(e.getKey())) return false;
            if (level.getEntity(e.getKey()) instanceof Villager mc) CustomerVisits.release(mc);
            return true;
        });
        SHOWN.entrySet().removeIf(e -> {
            if (e.getValue().level != level || shown.contains(e.getKey())) return false;
            e.getValue().items.forEach(Display::discard);
            return true;
        });
    }

    private static void wake(ServerLevel level, ShopWorld world) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            Optional<BlockPos> bell = ShopService.bellNear(level, p.blockPosition());
            if (bell.isEmpty() || !bell.get().closerThan(p.blockPosition(), NEAR) || !inView(level, bell.get(), 48)) continue;
            ShopWorld.VillageEntry v = world.villages.get(bell.get());
            if (v != null && v.life != null) continue;
            // A bell somebody put at home does not make a village, unless they deal with it as one.
            if (v == null && world.plannedBell(bell.get()).isEmpty() && !level.structureManager().getStructureWithPieceAt(bell.get(), StructureTags.VILLAGE).isValid()) continue;
            if (ShopService.villagersInView(level, bell.get()).isEmpty()) continue;
            start(level, ShopService.villageAt(level, world, bell.get()));
        }
    }

    /** Whether everything this near to the bell is loaded, villagers included: otherwise some would be missed. */
    static boolean inView(ServerLevel level, BlockPos bell, int radius) {
        for (int x = SectionPos.blockToSectionCoord(bell.getX() - radius); x <= SectionPos.blockToSectionCoord(bell.getX() + radius); x++) {
            for (int z = SectionPos.blockToSectionCoord(bell.getZ() - radius); z <= SectionPos.blockToSectionCoord(bell.getZ() + radius); z++) {
                if (!level.hasChunk(x, z) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x, z))) return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- names

    /** The names and the babies, now. For the game tests. */
    public static void look(ServerLevel level, ShopWorld.VillageEntry v) { refresh(level, v); }

    /** Babies Minecraft had put there before the village came to life: they are somebody's children (Marc, 18 Dec). */
    private static void babies(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Villager mc : level.getEntitiesOfClass(Villager.class,
                new net.minecraft.world.phys.AABB(v.bell).inflate(ShopService.radius(v)),
                x -> x.isAlive() && x.isBaby() && !x.getPersistentData().contains(Lives.CHILD_TAG))) {
            if (Lives.isGoing(v, mc.getUUID()) || Reputation.villageOf(level, mc.getUUID()).isPresent()) continue;
            v.life.takeInChild(mc.getUUID(), new Random(mc.getUUID().getLeastSignificantBits())).ifPresent(p -> {
                Lives.takeIn(mc, p);
                ShopWorld.get(level).setDirty();
            });
        }
    }

    private static void names(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Person p : v.life.people()) {
            if (!(level.getEntity(p.id()) instanceof Villager mc) || StaffService.hasTag(mc)) continue;
            // In case they had a store. Not the teenagers, who are kept from it: told one thing and the other every five
            // seconds, their mind began again each time, and they never slept.
            if (!isKeeper(v, p.id()) && !v.life.isTeen(p)) StaffService.lookForWork(mc);
            Component now = mc.getCustomName();
            if (now != null && !now.getString().equals(mc.getPersistentData().getString(NAME))) continue;
            if (now != null && now.getString().equals(p.name())) continue;
            // Not "visible": Minecraft then shows it only to whoever looks at the villager up close.
            mc.setCustomName(Component.literal(p.name()));
            mc.setCustomNameVisible(false);
            mc.getPersistentData().putString(NAME, p.name());
        }
    }

    /** A teenager of this village: for them there is no work yet, no tavern and no dealer. */
    static boolean isTeen(ShopWorld.VillageEntry v, UUID id) {
        return v != null && v.life != null && v.life.person(id).filter(v.life::isTeen).isPresent();
    }

    /** Who has the whole day for themselves: the elders, the teenagers and those without a trade. */
    static boolean hasTime(ShopWorld.VillageEntry v, Villager mc) {
        var trade = mc.getVillagerData().getProfession();
        return trade == VillagerProfession.NONE || trade == VillagerProfession.NITWIT
                || v != null && v.life != null && v.life.person(mc.getUUID()).filter(p -> v.life.isElder(p) || v.life.isTeen(p)).isPresent();
    }

    /** One of these, and so many times rather one who has the day for themselves (Marc, 26 Dec; the figure is a proposal). */
    private static final int RATHER = 6;

    static Villager oneWithTime(ServerLevel level, ShopWorld.VillageEntry v, List<Villager> some) {
        List<Villager> hat = new ArrayList<>(some);
        for (Villager mc : some) if (hasTime(v, mc)) hat.addAll(java.util.Collections.nCopies(RATHER - 1, mc));
        return hat.get(level.random.nextInt(hat.size()));
    }

    /** The teenagers take no trade; once they are past that, they look for one. */
    private static final Set<UUID> TEENS_HELD = new HashSet<>();

    private static void teens(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Person p : v.life.people()) {
            boolean teen = v.life.isTeen(p);
            if (!teen && !TEENS_HELD.contains(p.id()) || !(level.getEntity(p.id()) instanceof Villager mc)) continue;
            if (teen) {
                TEENS_HELD.add(p.id());
                StaffService.keepWithoutTrade(mc);
            } else {
                TEENS_HELD.remove(p.id());
                if (mc.getVillagerData().getProfession() == VillagerProfession.NONE && !isKeeper(v, p.id())) StaffService.lookForWork(mc);
            }
        }
    }

    /** How near to the bell a player is told who the elders are, to see their grey hair. */
    private static final int ELDERS_SEEN = 128;

    /** Tells the players around who the village's elders are: the player's side draws their grey hair. */
    private static void elders(ServerLevel level, ShopWorld.VillageEntry v) {
        List<ServerPlayer> near = level.players().stream().filter(p -> p.blockPosition().closerThan(v.bell, ELDERS_SEEN)).toList();
        if (near.isEmpty()) return;
        List<Integer> ids = new ArrayList<>(), teens = new ArrayList<>(), all = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (level.getEntity(p.id()) instanceof Villager mc) all.add(mc.getId());
            if (v.life.isTeen(p) && level.getEntity(p.id()) instanceof Villager mc) teens.add(mc.getId());
            if (v.life.isElder(p) && level.getEntity(p.id()) instanceof Villager mc) ids.add(mc.getId());
        }
        var payload = new io.github.marcbalastegui.busybusiness.network.EldersPayload(v.bell.asLong(), ids, teens, v.life.culture(), all);
        for (ServerPlayer p : near) {
            // Only to a real player whose game has the mod: a test player has no such channel.
            if (p.connection != null && p.connection.hasChannel(payload.type())) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
            }
        }
    }

    /** "Alba Trigal, Farmer", for the papers and the magnifier; as Minecraft calls them if they have no name here. */
    static Component nameAndTrade(ShopWorld.VillageEntry v, Villager mc) {
        Component name = mc.getDisplayName().copy();
        if (v == null || v.life == null || v.life.person(mc.getUUID()).isEmpty() || StaffService.hasTag(mc)) return name;
        Optional<LocalStore> store = v.life.stores().of(mc.getUUID());
        Component trade = store.isPresent()
                ? Component.translatable(store.get().isEatery() ? "busybusiness.neighbour.cook" : "busybusiness.neighbour.keeper") : SupplyService.trade(v, mc.getUUID());
        return Component.translatable("busybusiness.neighbour.name", name, trade);
    }

    /** "Alba Trigal's store", if this is the id of a store of the village. */
    static Optional<Component> storeName(ShopWorld.VillageEntry v, UUID store) {
        if (v == null || v.life == null) return Optional.empty();
        return v.life.stores().all().stream().filter(s -> s.id().equals(store)).findFirst().map(s -> nameOf(v, s));
    }

    static Component nameOf(ShopWorld.VillageEntry v, LocalStore s) {
        return v.life.person(s.keeper()).<Component>map(p -> Component.translatable(s.isEatery() ? "busybusiness.neighbour.eatery"
                        : Premises.has(v, s) ? "busybusiness.neighbour.grocery" : "busybusiness.neighbour.store", p.name()))
                .orElseGet(() -> Component.translatable("busybusiness.neighbour.for_sale"));
    }

    static boolean isKeeper(ShopWorld.VillageEntry v, UUID villager) {
        return v != null && v.life != null && v.life.stores().of(villager).isPresent();
    }

    /** Somebody died: the village knows at once, and that evening their store passes to their heirs or is sold. Buried the next morning. */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager mc) || !(mc.level() instanceof ServerLevel level)) return;
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null || v.life.person(mc.getUUID()).isEmpty()) continue;
            v.life.killed(ShopService.today(v), mc.getUUID());
            if (v.life.person(mc.getUUID()).get().isChild()) Lives.childDied(v, mc.getUUID());
            v.village.removeVillager(mc.getUUID());
            v.unseen.remove(mc.getUUID());
            ShopWorld.get(level).setDirty();
        }
    }

    // ---------------------------------------------------------------- keepers

    /** Sends the keeper to the stall while the store is open. Returns whether they are at work. */
    private static boolean attend(ServerLevel level, ShopWorld.VillageEntry v, LocalStore s) {
        if (!isOpen(level, v, s) || !(level.getEntity(s.keeper()) instanceof Villager mc) || !mc.isAlive()
                || mc.isSleeping() || mc.isPassenger()) return false;
        Premises.Stand stand = Premises.standOf(v, s).orElse(null);
        if (stand == null || !level.isLoaded(stand.spot())) return false;
        Duty d = DUTIES.compute(mc.getUUID(), (k, old) -> old != null && old.store.equals(s.id()) && old.level == level
                ? old : new Duty(level, s.id()));
        d.spot = stand.spot();
        d.counter = stand.counter().get(1);
        d.look = stand.queue().get(0).above(); // whoever comes to buy
        d.cook = s.isEatery();
        // With nobody to serve, the cook sees to the fire behind.
        if (d.cook && !Diners.isOrdering(v.bell)) d.look = d.spot.relative(stand.front().getOpposite()).above();
        d.there = mc.position().distanceToSqr(Vec3.atBottomCenterOf(d.spot)) < 1.5;
        d.walking = d.there ? 0 : d.walking + 1;
        d.top = new AABB(stand.counter().get(0).above()).minmax(new AABB(stand.counter().get(2).above()));
        d.down = Vec3.atLowerCornerOf(stand.front().getNormal()).scale(0.3);
        if (d.walking > LOST_SECONDS && CustomerVisits.standable(level, d.spot) != null) {
            mc.moveTo(Vec3.atBottomCenterOf(d.spot));
            d.walking = 0;
        }
        return true;
    }

    static boolean isOpen(ServerLevel level, ShopWorld.VillageEntry v, LocalStore s) {
        // Where they rise early, they open and close earlier. One eats later than one buys.
        long time = Math.floorMod(level.getDayTime(), 24000L) + 1000L * v.life.opensEarlier();
        return !s.isForSale() && !Downpours.shuts(level, v) && s.shop().isOpenForBusiness() && time >= (s.isEatery() ? Diners.OPENS : OPENS) && time < (s.isEatery() ? Diners.CLOSES : CLOSES);
    }

    /** Every tick: keepers stay behind their counters, unless something scares them away. */
    static void steer(ServerLevel level) {
        DUTIES.forEach((id, d) -> {
            if (d.level != level || !(level.getEntity(id) instanceof Villager mc)) return;
            // Somebody on top of the counter (pushed or wandering) gets down on the customers' side.
            // On top, not beside it: a customer's chest is as high as that too.
            for (Villager x : level.getEntitiesOfClass(Villager.class, d.top, x -> x != mc && x.getY() > d.top.minY - 0.1)) {
                x.setDeltaMovement(d.down.x, Math.max(0, x.getDeltaMovement().y), d.down.z);
            }
            var brain = mc.getBrain();
            if (brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID) || Hazards.isFleeing(id)) return;
            CustomerVisits.hold(mc, d.spot, Gestures.isSweeping(mc) ? Gestures.openSide(level, mc, d.look) : d.look);
        });
    }

    /** Whether they are behind the counter of an eating house. */
    static boolean isCook(UUID id) {
        Duty d = DUTIES.get(id);
        return d != null && d.cook;
    }

    /** Whether they have a stall to be at now. */
    static boolean hasStall(UUID id) { return DUTIES.containsKey(id) || Tribe.hasPost(id); }

    /** Whether somebody else stands here behind their counter. */
    static boolean isKeptSpot(UUID but, BlockPos p) {
        return DUTIES.entrySet().stream().anyMatch(e -> !e.getKey().equals(but) && e.getValue().there && p.equals(e.getValue().spot));
    }

    /** Whether they are behind their counter now. */
    static boolean isOnDuty(UUID id) {
        Duty d = DUTIES.get(id);
        return d != null ? d.there : Tribe.isAtThePost(id);
    }

    /** Whether they are behind their counter with nobody to serve. */
    static boolean isIdleAtStall(Villager mc) {
        Duty d = DUTIES.get(mc.getUUID());
        return d != null && d.there && CustomerVisits.visitorsAt(d.counter) == 0;
    }

    /** The stores with somebody behind the counter, as {@link CustomerVisits} wants them. */
    static List<CustomerVisits.Counter> counters(ServerLevel level, ShopWorld world) {
        List<CustomerVisits.Counter> out = new ArrayList<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null) continue;
            for (LocalStore s : v.life.stores().all()) {
                Duty d = s.keeper() == null ? null : DUTIES.get(s.keeper());
                Premises.Stand at = Premises.standOf(v, s).orElse(null);
                if (d == null || d.level != level || !d.there || at == null || s.isEatery()) continue; // one orders there: Diners
                List<BlockPos> queue = new ArrayList<>();
                for (BlockPos p : at.queue()) {
                    BlockPos stand = CustomerVisits.standable(level, p);
                    if (stand != null) queue.add(stand);
                }
                out.add(new CustomerVisits.Counter(d.counter, s.shop(), v.bell, queue, null, at.out()));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- goods on the counter

    /** Lays out what the store has. Returns false if there is nowhere to show it. */
    private static boolean show(ServerLevel level, ShopWorld.VillageEntry v, LocalStore s) {
        Premises.Stand stand = Premises.standOf(v, s).orElse(null);
        if (stand == null || !level.isLoaded(stand.spot())) return false;
        List<String> goods = s.isForSale() ? List.of() : onShow(s);
        Shown now = SHOWN.get(s.id());
        // Also laid out anew when the store moves from its stall to a building (Marc, 26 Dec).
        BlockPos middle = stand.counter().get(1);
        if (now != null && now.level == level && now.counter.equals(middle) && now.goods.equals(goods)
                && now.items.isEmpty() == goods.isEmpty()
                && now.items.stream().noneMatch(Display::isRemoved)) return true;
        if (now != null) now.items.forEach(Display::discard);
        List<Display.ItemDisplay> items = new ArrayList<>();
        Direction aisle = stand.front();
        Direction along = aisle.getClockWise();
        for (int i = 0; i < goods.size(); i++) {
            // Side by side along the three blocks of the counter, centred.
            double off = (i - (goods.size() - 1) / 2.0) * 0.46;
            Vec3 at = Vec3.atBottomCenterOf(middle.above())
                    .add(along.getStepX() * off, 0, along.getStepZ() * off);
            BlockPos counter = BlockPos.containing(at).below();
            if (!level.getBlockState(counter).isFaceSturdy(level, counter, Direction.UP)) continue;
            Display.ItemDisplay d = display(level, new ItemStack(s.isEatery() ? Diners.dish(ShopService.item(goods.get(i))) : ShopService.item(goods.get(i))), at, aisle);
            if (d != null) items.add(d);
        }
        SHOWN.put(s.id(), new Shown(level, middle, goods, items));
        return true;
    }

    /** One of each good and then more of those there is plenty of: the counter empties as the store sells. */
    private static List<String> onShow(LocalStore s) {
        List<String> goods = BusyBusiness.CATALOG.goods().stream().map(g -> g.id())
                .filter(g -> s.shop().stockOf(g) > 0 && s.shop().sells(g)).limit(ON_COUNTER).toList();
        List<String> out = new ArrayList<>(goods);
        for (int n = 1; n < ON_COUNTER && out.size() < ON_COUNTER; n++) {
            for (String g : goods) {
                if (out.size() < ON_COUNTER && s.shop().stockOf(g) > n * UNITS_EACH) out.add(g);
            }
        }
        out.sort(java.util.Comparator.comparingInt(goods::indexOf));
        return out;
    }

    /** An item lying on the counter, upright towards the aisle. Never saved: it carries the carter's tag. */
    static Display.ItemDisplay display(ServerLevel level, ItemStack item, Vec3 at, Direction aisle) {
        Display.ItemDisplay d = EntityType.ITEM_DISPLAY.create(level);
        if (d == null) return null;
        boolean block = item.getItem() instanceof BlockItem;
        float scale = block ? 0.6f : 0.45f;
        CompoundTag look = new CompoundTag();
        look.put("translation", floats(0, 0, 0));
        look.put("scale", floats(scale, scale, scale));
        look.put("left_rotation", block ? floats(0, 0, 0, 1) : floats(-0.70710677f, 0, 0, 0.70710677f));
        look.put("right_rotation", floats(0, 0, 0, 1));
        CompoundTag tag = new CompoundTag();
        d.saveWithoutId(tag);
        tag.put("item", item.save(level.registryAccess()));
        tag.putString("item_display", "fixed");
        tag.put("transformation", look);
        d.load(tag);
        d.moveTo(at.x, at.y + (block ? 0.15 : 0.02), at.z, aisle.toYRot(), 0);
        d.getPersistentData().putBoolean(Carters.TAG, true);
        level.addFreshEntity(d);
        return d;
    }

    private static ListTag floats(float... values) {
        ListTag out = new ListTag();
        for (float f : values) out.add(FloatTag.valueOf(f));
        return out;
    }

    /** How many goods lie on this store's counter (for the game tests). */
    public static int onCounter(UUID store) {
        Shown s = SHOWN.get(store);
        return s == null ? 0 : s.items.size();
    }

    // ---------------------------------------------------------------- the player buys

    /** Using a keeper at work opens their store; at any other time they are a villager like the rest. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Villager mc)
                || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()) return;
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null) continue;
            Optional<LocalStore> store = v.life.stores().of(mc.getUUID());
            if (store.isEmpty() || !serves(level, v, store.get(), mc)) continue;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (Pillagers.occupied(v)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("busybusiness.raid.closed"), true);
                return;
            }
            StoreTrade.open(level, v, store.get(), mc, player);
            return;
        }
    }

    /** Behind the counter or, in a village without a market, wherever they are. */
    static boolean serves(ServerLevel level, ShopWorld.VillageEntry v, LocalStore s, Villager mc) {
        if (!isOpen(level, v, s) || !mc.isAlive() || mc.isSleeping()) return false;
        return Premises.standOf(v, s).map(x -> mc.position().distanceToSqr(Vec3.atBottomCenterOf(x.spot())) < 4).orElse(true);
    }

    /** The trade of a villager as the game names it, for the debug command. */
    public static Component describe(ServerLevel level, ShopWorld.VillageEntry v, Person p) {
        return level.getEntity(p.id()) instanceof Villager mc ? nameAndTrade(v, mc) : Component.literal(p.name());
    }

    /** "Alba Trigal's store: Food. Till 12, 34 goods", for the debug command. */
    public static Component describe(ShopWorld.VillageEntry v, LocalStore s) {
        int stock = s.shop().storedGoods().stream().mapToInt(s.shop()::stockOf).sum();
        return Component.translatable("commands.busybusiness.neighbours.store", nameOf(v, s),
                ShopService.sectorList(s.shop().sectors()), io.github.marcbalastegui.busybusiness.core.econ.Money
                        .format(s.shop().till()), stock);
    }
}
