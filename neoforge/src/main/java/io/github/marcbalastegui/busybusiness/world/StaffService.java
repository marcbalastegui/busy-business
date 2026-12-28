package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.staff.Employee;
import io.github.marcbalastegui.busybusiness.core.staff.Role;
import io.github.marcbalastegui.busybusiness.core.staff.StaffNotice;
import io.github.marcbalastegui.busybusiness.core.staff.StaffTuning;
import io.github.marcbalastegui.busybusiness.network.StaffActionPayload;
import io.github.marcbalastegui.busybusiness.network.StaffPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Employees in the world (DESIGN.md 4.10, decided on 13 Dec): villagers without a trade are hired at the agency
 * (or the town hall where there is no clerk), on its "Staff" bookmark. A hired villager carries a visible name and
 * does not take a trade while employed. The shop assistant works behind their counter in the stores' hours; with one,
 * the shop is open all day. Wages are the table's. Server side only.
 */
public final class StaffService {
    private StaffService() {}

    private static final StaffTuning STAFF = StaffTuning.defaults();
    private static final CompanyTuning COMPANY = CompanyTuning.defaults();
    /** Marks a villager whose name this mod set, to take it off when the job ends. */
    private static final String NAME_TAG = "busybusiness_staff";
    /** How often the names of former employees are looked for (ticks). */
    private static final int CLEAR_NAMES_EVERY = 200;
    /** Villagers whose brain does not look for a workstation (not saved: a loaded villager has a new brain). */
    private static final java.util.Set<Villager> NOT_LOOKING =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private record Desk(ShopWorld world, ShopWorld.VillageEntry v, Agency agency, Company company) {
        int today() { return ShopService.today(v); }
    }

    /** The agency (or town hall) of this office and the player's company there, or why not. */
    private static Object desk(ServerLevel level, Villager office, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.VillageEntry> village = AgencyService.villageOf(level, world, office);
        if (village.isEmpty()) return Component.translatable("busybusiness.agency.no_village", ShopService.VILLAGE_RADIUS);
        ShopWorld.VillageEntry v = village.get();
        Agency agency = AgencyService.agencyFor(world, v, office);
        if (agency == null) return Component.translatable("busybusiness.agency.error.has_clerk");
        Optional<Company> company = agency.companyOf(player.getUUID());
        if (company.isEmpty()) return Component.translatable("busybusiness.bank.register_first");
        return new Desk(world, v, agency, company.get());
    }

    public static void act(ServerPlayer player, StaffActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(p.office()) instanceof Villager office)
                || !AgencyService.isOffice(office) || player.distanceToSqr(office) > 64) return;
        Component message = switch (p.action()) {
            case OPEN -> Component.empty();
            case HIRE -> hire(level, office, player, p.role(), p.villager(), BlockPos.of(p.counter())).message();
            case FIRE -> fire(level, office, player, p.employee()).message();
            case INTERVAL -> interval(level, office, player, p.employee(), p.days()).message();
        };
        open(level, office, player, message);
    }

    // ---------------------------------------------------------------- the screen

    public static void open(ServerLevel level, Villager office, ServerPlayer player, Component message) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) {
            player.displayClientMessage(why, true);
            return;
        }
        Desk d = (Desk) found;
        syncShops(level, d.world(), d.v());
        UUID company = d.company().id();
        boolean townHall = d.agency().kind() == Agency.Kind.TOWN_HALL;
        List<Component> hints = new ArrayList<>();
        hints.add(Component.translatable("busybusiness.staff.intro"));
        if (townHall) hints.add(Component.translatable("busybusiness.staff.town_hall", COMPANY.townHallDelayDays()));
        if (d.v().bank.account(company).isEmpty()) hints.add(Component.translatable("busybusiness.bank.error.no_account"));
        if (bankDesk(level, d.v().bell).isEmpty()) hints.add(Component.translatable("busybusiness.staff.no_bank_desk"));

        List<StaffPayload.Hired> employees = new ArrayList<>();
        for (Employee e : d.v().staff.activeEmployees(company)) {
            Component detail = switch (e.role()) {
                case SHOP_ASSISTANT -> Component.translatable("busybusiness.staff.at_counter", counterOf(d, e.shop()));
                case COLLECTOR -> Component.translatable("busybusiness.staff.every_days", e.intervalDays());
                case ACCOUNTANT -> Component.translatable("busybusiness.staff.keeps_book");
            };
            var entity = level.getEntity(e.villager());
            employees.add(new StaffPayload.Hired(e.id().toString(), e.role().key(),
                    entity != null && entity.distanceToSqr(player) < 48 * 48 ? entity.getId() : -1, detail, e.wage(),
                    e.role() == Role.COLLECTOR ? e.intervalDays() : 0, e.accrued()));
        }
        List<StaffPayload.Candidate> candidates = new ArrayList<>();
        for (UUID id : d.v().staff.hirable()) {
            if (isPendingHire(d, id) || Neighbours.isTeen(d.v(), id)) continue;
            var entity = level.getEntity(id);
            int distance = entity == null ? -1 : (int) Math.round(Math.sqrt(entity.distanceToSqr(player)));
            candidates.add(new StaffPayload.Candidate(id.toString(),
                    entity != null && distance < 48 ? entity.getId() : -1, SupplyService.named(d.v(), id), distance));
        }
        candidates.sort((a, b) -> Integer.compare(a.distance() < 0 ? Integer.MAX_VALUE : a.distance(),
                b.distance() < 0 ? Integer.MAX_VALUE : b.distance()));
        List<StaffPayload.Counter> counters = new ArrayList<>();
        for (ShopWorld.ShopEntry s : d.world().shops.values()) {
            if (s.shop == null || !d.v().bell.equals(s.bell) || !d.company().shops().contains(s.shop)) continue;
            counters.add(new StaffPayload.Counter(s.counter.asLong(),
                    Component.translatable("busybusiness.supply.shop", s.counter.toShortString()), s.shop.isStaffed()));
        }
        List<StaffPayload.Job> jobs = new ArrayList<>();
        for (Role role : Role.values()) {
            boolean open = role == Role.SHOP_ASSISTANT ? counters.stream().anyMatch(c -> !c.staffed())
                    : d.v().staff.activeEmployees(company).stream().noneMatch(e -> e.role() == role);
            jobs.add(new StaffPayload.Job(role.key(), wage(role), open));
        }
        long commission = townHall ? Math.round(COMPANY.hireCommission() * COMPANY.townHallCommission())
                : COMPANY.hireCommission();
        PacketDistributor.sendToPlayer(player, new StaffPayload(office.getId(),
                Component.translatable("busybusiness.staff.title", d.company().name()), townHall, hints, employees,
                candidates, counters, jobs, commission,
                townHall ? d.today() + COMPANY.townHallDelayDays() : -1, STAFF.maxCollectorInterval(), message));
    }

    /** A villager already on a hiring paper waiting at the town hall. */
    private static boolean isPendingHire(Desk d, UUID villager) {
        return d.agency().papers().stream().anyMatch(p -> p.kind() == io.github.marcbalastegui.busybusiness.core.company.Paper.Kind.HIRE
                && p.status() == io.github.marcbalastegui.busybusiness.core.company.Paper.Status.PENDING
                && p.textArgs() != null && !p.textArgs().isEmpty() && p.textArgs().get(0).equals(villager.toString()));
    }

    /** The table's wage (DESIGN.md 4.10, fixed in phase 1): per day, or per trip for the collector. */
    static long wage(Role role) {
        return switch (role) {
            case SHOP_ASSISTANT -> STAFF.assistantWage();
            case COLLECTOR -> STAFF.collectorWagePerTrip();
            case ACCOUNTANT -> STAFF.accountantWage();
        };
    }

    private static Component counterOf(Desk d, Shop shop) {
        return d.world().shops.values().stream().filter(s -> s.shop == shop).findFirst()
                .map(s -> (Component) Component.literal(s.counter.toShortString()))
                .orElse(Component.literal("?"));
    }

    // ---------------------------------------------------------------- what the player does

    public static TownHallService.Result hire(ServerLevel level, Villager office, ServerPlayer player, String roleKey,
                                              String villagerId, BlockPos counter) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) return new TownHallService.Result(false, why);
        Desk d = (Desk) found;
        Role role;
        UUID villager;
        try {
            role = Role.valueOf(roleKey.toUpperCase(Locale.ROOT));
            villager = UUID.fromString(villagerId);
        } catch (IllegalArgumentException e) {
            return fail("busybusiness.staff.error.choose");
        }
        if (!d.v().staff.hirable().contains(villager) || isPendingHire(d, villager)) {
            return fail("busybusiness.staff.error.not_hirable");
        }
        syncShops(level, d.world(), d.v());
        Shop shop = null;
        if (role == Role.SHOP_ASSISTANT) {
            ShopWorld.ShopEntry s = d.world().shops.get(counter);
            if (s == null || s.shop == null || !d.v().bell.equals(s.bell) || !d.company().shops().contains(s.shop)) {
                return fail("busybusiness.town_hall.error.not_your_counter");
            }
            shop = s.shop;
        }
        TownHallService.Result r = TownHallService.paperResult(
                d.agency().hire(d.company(), villager, role, shop, wage(role), d.today()));
        d.world().setDirty();
        return r;
    }

    public static TownHallService.Result fire(ServerLevel level, Villager office, ServerPlayer player, String id) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) return new TownHallService.Result(false, why);
        Desk d = (Desk) found;
        Optional<Employee> e = employee(d, id);
        if (e.isEmpty()) return fail("busybusiness.staff.error.no_employee");
        long earned = e.get().accrued();
        d.v().staffNotes.add(d.v().staff.fire(e.get(), d.today()));
        d.world().setDirty();
        return new TownHallService.Result(true, Component.translatable("busybusiness.staff.fired",
                roleName(e.get().role()), Money.format(earned)));
    }

    public static TownHallService.Result interval(ServerLevel level, Villager office, ServerPlayer player, String id,
                                                  int days) {
        Object found = desk(level, office, player);
        if (found instanceof Component why) return new TownHallService.Result(false, why);
        Desk d = (Desk) found;
        Optional<Employee> e = employee(d, id);
        if (e.isEmpty() || e.get().role() != Role.COLLECTOR) return fail("busybusiness.staff.error.no_employee");
        int clamped = Math.max(1, Math.min(STAFF.maxCollectorInterval(), days));
        d.v().staff.setCollectorInterval(e.get(), clamped);
        d.world().setDirty();
        return new TownHallService.Result(true, Component.empty());
    }

    private static Optional<Employee> employee(Desk d, String id) {
        try {
            UUID uuid = UUID.fromString(id);
            return d.v().staff.employee(uuid).filter(e -> e.isActive() && e.company().equals(d.company().id()));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    static Component roleName(Role role) {
        return Component.translatable("busybusiness.staff.role." + role.key());
    }

    private static TownHallService.Result fail(String key, Object... args) {
        return new TownHallService.Result(false, Component.translatable(key, args));
    }

    // ---------------------------------------------------------------- the world

    /** The banker's desk of the village, if it has one (the collector walks there). */
    static Optional<BlockPos> bankDesk(ServerLevel level, BlockPos bell) {
        return level.getPoiManager().findClosest(h -> h.is(ModContent.BANK_DESK_POI.getKey()), bell,
                ShopService.radius(level, bell), PoiManager.Occupancy.ANY);
    }

    /** Whether this villager wears an employee's name. */
    static boolean hasTag(Villager villager) { return villager.getPersistentData().getBoolean(NAME_TAG); }

    /**
     * Tells the village's staff which shops each company has and where they stand. The core measures the walk
     * from a shop to the bank's square; in the game the walk is to the banker's desk, so each counter is placed
     * that far from the square. Assistants of shops that closed for good lose the job; the notice goes to the book.
     */
    static void syncShops(ServerLevel level, ShopWorld world, ShopWorld.VillageEntry v) {
        Optional<BlockPos> desk = bankDesk(level, v.bell);
        Map<UUID, Map<Shop, Location>> byCompany = new LinkedHashMap<>();
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (s.shop == null || !v.bell.equals(s.bell) || v.agency == null) continue;
            Optional<Company> c = v.agency.companyOf(s.owner);
            if (c.isEmpty() || !c.get().shops().contains(s.shop)) continue;
            BlockPos from = desk.orElse(v.bell);
            Location where = new Location(v.bell.getX() + s.counter.getX() - from.getX(),
                    v.bell.getZ() + s.counter.getZ() - from.getZ());
            byCompany.computeIfAbsent(c.get().id(), k -> new LinkedHashMap<>()).put(s.shop, where);
        }
        v.staffNotes.addAll(v.staff.setShops(byCompany, ShopService.today(v)));
    }

    // ---------------------------------------------------------------- the assistant at the counter

    /**
     * The assistant works behind their counter, like a keeper at their stall (Marc's test, 17 Dec: they wandered off
     * and did not come back). Hours and the minute before turning up there are the keepers'.
     */
    private static final int OPENS = 1000, CLOSES = 11000, LOST_TICKS = 60 * 20;

    private static final class Post {
        final ServerLevel level;
        BlockPos spot, look;
        int lost;

        Post(ServerLevel level) { this.level = level; }
    }

    private static final Map<UUID, Post> POSTS = new java.util.HashMap<>();

    /** Where the assistant of this shop stands: behind the counter, the other side from the queue. */
    private static Optional<BlockPos> behind(ServerLevel level, BlockPos counter) {
        var state = level.getBlockState(counter);
        if (!state.hasProperty(io.github.marcbalastegui.busybusiness.block.ShopPartBlock.FACING)) return Optional.empty();
        var front = state.getValue(io.github.marcbalastegui.busybusiness.block.ShopPartBlock.FACING);
        return Optional.ofNullable(CustomerVisits.standable(level, counter.relative(front.getOpposite())));
    }

    private static void post(ServerLevel level, ShopWorld world, Employee e, Villager villager) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        Optional<ShopWorld.ShopEntry> shop = world.shops.values().stream().filter(s -> s.shop != null && s.shop == e.shop())
                .findFirst();
        Optional<BlockPos> spot = shop.filter(s -> level.isLoaded(s.counter)).flatMap(s -> behind(level, s.counter));
        if (time < OPENS || time >= CLOSES || spot.isEmpty() || villager.isSleeping()) {
            POSTS.remove(villager.getUUID());
            return;
        }
        Post p = POSTS.computeIfAbsent(villager.getUUID(), k -> new Post(level));
        p.spot = spot.get();
        List<BlockPos> queue = CustomerVisits.queue(level, shop.get().counter);
        p.look = (queue.isEmpty() ? shop.get().counter : queue.get(0)).above();
    }

    /** Every tick: assistants keep to their counter, unless something scares them away. */
    static void steer(ServerLevel level) {
        POSTS.entrySet().removeIf(en -> en.getValue().level == level && !(level.getEntity(en.getKey()) instanceof Villager));
        POSTS.forEach((id, p) -> {
            if (p.level != level || !(level.getEntity(id) instanceof Villager mc) || mc.isPassenger()) return;
            var brain = mc.getBrain();
            if (brain.isActive(net.minecraft.world.entity.schedule.Activity.PANIC)
                    || brain.isActive(net.minecraft.world.entity.schedule.Activity.HIDE)
                    || brain.isActive(net.minecraft.world.entity.schedule.Activity.RAID)) return;
            boolean there = mc.position().distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(p.spot)) < 1.5;
            p.lost = there ? 0 : p.lost + 1;
            if (p.lost > LOST_TICKS) { // lost on the way: they turn up there
                mc.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(p.spot));
                p.lost = 0;
            }
            CustomerVisits.hold(mc, p.spot, p.look);
        });
    }

    /** The assistant who is behind this counter now, if there is one. */
    static Optional<Villager> behindNow(ServerLevel level, BlockPos counter) {
        BlockPos spot = behind(level, counter).orElse(null);
        if (spot == null) return Optional.empty();
        return POSTS.entrySet().stream().filter(e -> e.getValue().level == level && spot.equals(e.getValue().spot))
                .map(e -> level.getEntity(e.getKey()) instanceof Villager mc && !mc.isSleeping()
                        && mc.position().distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(spot)) < 1.5 ? mc : null)
                .filter(java.util.Objects::nonNull).findFirst();
    }

    /** Test hook: where the assistant works now, if they are at work. */
    public static Optional<BlockPos> postOf(Villager villager) {
        return Optional.ofNullable(POSTS.get(villager.getUUID())).map(p -> p.spot);
    }

    /**
     * Every check: hired villagers carry their name and keep no trade; the name comes off once the job ends.
     */
    static void tick(ServerLevel level, ShopWorld world) {
        boolean clear = level.getGameTime() % CLEAR_NAMES_EVERY == 0;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            List<UUID> working = new ArrayList<>();
            for (Employee e : v.staff.employees()) {
                if (!e.isActive()) continue;
                working.add(e.villager());
                if (!(level.getEntity(e.villager()) instanceof Villager villager)) continue;
                keepWithoutTrade(villager);
                if (e.role() == Role.SHOP_ASSISTANT) post(level, world, e, villager);
                Component name = Component.translatable("busybusiness.staff.tag", roleName(e.role()),
                        v.agency == null ? "" : v.agency.company(e.company()).map(Company::name).orElse(""));
                if (!name.equals(villager.getCustomName())) {
                    villager.setCustomName(name);
                    villager.setCustomNameVisible(true);
                    villager.getPersistentData().putBoolean(NAME_TAG, true);
                }
            }
            POSTS.keySet().removeIf(id -> v.staff.employees().stream().anyMatch(x -> x.villager().equals(id) && !x.isActive()));
            if (!clear) continue;
            for (Villager villager : level.getEntitiesOfClass(Villager.class,
                    new AABB(v.bell).inflate(ShopService.radius(v)),
                    x -> x.getPersistentData().getBoolean(NAME_TAG) && !working.contains(x.getUUID()))) {
                villager.setCustomName(null);
                villager.setCustomNameVisible(false);
                villager.getPersistentData().remove(NAME_TAG);
                lookForWork(villager);
            }
        }
    }

    /**
     * A villager without a trade takes the first free workstation it finds. An employee must not: the workstation
     * it eyes or took is given back, a trade taken anyway is undone (no trading has been done with it yet) and, so
     * that it does not start over a moment later, it stops looking.
     */
    static void keepWithoutTrade(Villager villager) {
        if (villager.getVillagerData().getProfession() == VillagerProfession.NITWIT || villager.isBaby()) return;
        var brain = villager.getBrain();
        boolean looking = !NOT_LOOKING.contains(villager) || brain.getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).isPresent()
                || brain.getMemory(MemoryModuleType.JOB_SITE).isPresent();
        if (brain.getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).isPresent()) {
            villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
            brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
        }
        if (brain.getMemory(MemoryModuleType.JOB_SITE).isPresent()) {
            villager.releasePoi(MemoryModuleType.JOB_SITE);
            brain.eraseMemory(MemoryModuleType.JOB_SITE);
        }
        if (villager.getVillagerData().getProfession() != VillagerProfession.NONE && villager.getVillagerXp() == 0) {
            villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.NONE));
        }
        if (!looking || !(villager.level() instanceof ServerLevel level)) return;
        // Minecraft decides what a villager looks for when it puts its brain together, from its trade at that moment:
        // put together as a nitwit's, who never want one, and back to what they are. Done again after each load.
        var data = villager.getVillagerData();
        villager.setVillagerData(data.setProfession(VillagerProfession.NITWIT));
        villager.refreshBrain(level);
        villager.setVillagerData(data);
        NOT_LOOKING.add(villager);
    }

    /** Back to looking for a trade, like any villager without one. */
    static void lookForWork(Villager villager) {
        if (NOT_LOOKING.remove(villager) && villager.level() instanceof ServerLevel level) villager.refreshBrain(level);
    }

    /** The company's employee notices among the village's, for its cash book. */
    static List<StaffNotice> noticesOf(ShopWorld.VillageEntry v, UUID company, List<StaffNotice> all) {
        return all.stream().filter(n -> v.staff.employee(n.employee()).map(e -> e.company().equals(company))
                .orElse(false)).toList();
    }
}
