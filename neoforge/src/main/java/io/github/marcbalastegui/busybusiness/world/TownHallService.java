package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.company.Paper;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.land.TownHall;
import io.github.marcbalastegui.busybusiness.core.land.Zone;
import io.github.marcbalastegui.busybusiness.network.TownHallActionPayload;
import io.github.marcbalastegui.busybusiness.network.TownHallActionPayload.Action;
import io.github.marcbalastegui.busybusiness.network.TownHallPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The town hall in the world (DESIGN.md 4.6 and 4.7): talking to the mayor shows the village's land and the
 * player's. A stall is set up around a counter in the centre; land is bought between four boundary stones. The
 * papers go through the village's agency (the clerk, or the town hall itself where there is none) and are paid
 * from the bank. Server side only.
 */
public final class TownHallService {
    private TownHallService() {}

    /** Boundary stones further than this from the bell do not count for the village. */
    static final int STONE_RANGE = 96;
    private static final int MAX_CANDIDATES = 4;
    private static final LandTuning LAND = LandTuning.defaults();
    private static final CompanyTuning COMPANY = CompanyTuning.defaults();

    public record Result(boolean ok, Component message) {}

    public static boolean isMayor(Villager v) {
        return !v.isBaby() && v.getVillagerData().getProfession() == ModContent.MAYOR.get();
    }

    public static void stonePlaced(ServerLevel level, BlockPos pos, UUID owner) {
        ShopWorld world = ShopWorld.get(level);
        world.stones.put(pos.immutable(), owner);
        world.setDirty();
    }

    public static void stoneRemoved(ServerLevel level, BlockPos pos) {
        ShopWorld world = ShopWorld.get(level);
        if (world.stones.remove(pos) != null) world.setDirty();
    }

    private record Desk(ShopWorld world, ShopWorld.VillageEntry v, Optional<Company> company) {
        int today() { return ShopService.today(v); }
        TownHall hall() { return v.townHall; }
    }

    private static Optional<Desk> desk(ServerLevel level, Villager mayor, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        return AgencyService.villageOf(level, world, mayor).map(v -> new Desk(world, v,
                v.agency == null ? Optional.empty() : v.agency.companyOf(player.getUUID())));
    }

    public static void open(ServerLevel level, Villager mayor, ServerPlayer player, Component message) {
        Optional<Desk> found = desk(level, mayor, player);
        if (found.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.town_hall.no_village",
                    ShopService.VILLAGE_RADIUS), true);
            return;
        }
        Desk d = found.get();
        TownHall hall = d.hall();
        ShopService.refreshVillageShops(level, d.world(), d.v());
        int today = d.today();
        boolean townHallAgency = d.v().agency == null || d.v().agency.kind() == Agency.Kind.TOWN_HALL;
        double commissionFactor = townHallAgency ? COMPANY.townHallCommission() : 1.0;
        int readyDay = townHallAgency ? today + COMPANY.townHallDelayDays() : -1;
        List<Component> hints = new ArrayList<>();
        Optional<Company> company = d.company();
        UUID me = company.map(Company::id).orElse(null);
        if (company.isEmpty()) {
            hints.add(Component.translatable(townHallAgency ? "busybusiness.town_hall.no_agency"
                    : "busybusiness.town_hall.register_at_agency"));
        } else {
            if (d.v().bank.account(me).isEmpty()) hints.add(Component.translatable("busybusiness.town_hall.no_account"));
            if (hall.owes(me)) hints.add(Component.translatable("busybusiness.town_hall.owes"));
            for (Paper paper : d.v().agency.papers()) {
                if (paper.company().equals(me) && paper.status() == Paper.Status.PENDING) {
                    hints.add(Component.translatable("busybusiness.town_hall.pending", paperName(paper.kind()),
                            paper.dueDay()));
                }
            }
        }
        List<TownHallPayload.Land> land = new ArrayList<>();
        for (Plot p : hall.plots()) {
            if (p.holder() == null) continue;
            boolean mine = p.holder().equals(me);
            boolean stall = p.kind() == Plot.Kind.STALL;
            Component holder = p.isNeighbours() ? Neighbours.storeName(d.v(), p.holder())
                    .orElse(Component.translatable("busybusiness.town_hall.someone"))
                    : d.v().agency == null ? Component.translatable("busybusiness.town_hall.someone")
                    : d.v().agency.company(p.holder()).map(c -> (Component) Component.literal(c.name()))
                    .orElse(Component.translatable("busybusiness.town_hall.someone"));
            long tax = stall ? LAND.stallRent() : Math.round(p.purchasePrice() * LAND.weeklyTaxRate());
            long sell = stall ? 0 : Math.round(hall.value(p) * LAND.buyBackRate());
            land.add(new TownHallPayload.Land(p.id(), p.x1(), p.z1(), p.x2(), p.z2(), mine, stall, holder,
                    zoneKey(hall.zoneOf(p)), tax, sell, p.failedTaxBills(), mine && d.v().bank.isPledged(p.id()),
                    p.leavingDay()));
        }
        int reach = LAND.quarterRadius() + 16;
        List<TownHallPayload.Point> points = new ArrayList<>();
        level.getPoiManager().getInSquare(h -> h.is(PoiTypes.HOME) || h.is(PoiTypeTags.ACQUIRABLE_JOB_SITE),
                        d.v().bell, reach, PoiManager.Occupancy.ANY)
                .forEach(rec -> points.add(new TownHallPayload.Point(rec.getPos().getX(), rec.getPos().getZ())));
        List<TownHallPayload.Deed> deeds = new ArrayList<>();
        List<TownHallPayload.Counter> counters = new ArrayList<>();
        if (company.isPresent()) {
            for (int[] r : candidates(d.world(), d.v(), player.getUUID())) {
                String why = whyNot(level, hall, r);
                long price = hall.price(r[0], r[1], r[2], r[3]);
                deeds.add(new TownHallPayload.Deed(r[0], r[1], r[2], r[3],
                        zoneKey(hall.zoneOf((r[0] + r[2]) / 2.0, (r[1] + r[3]) / 2.0)), price,
                        Math.round(price * LAND.weeklyTaxRate()),
                        Math.round(price * COMPANY.plotCommissionRate() * commissionFactor), readyDay,
                        why == null ? Component.empty()
                                : Component.translatable("busybusiness.town_hall.why." + why, LAND.minSide(), LAND.maxSide())));
            }
            for (Plot p : hall.marketStalls()) {
                if (p.holder() != null) continue;
                BlockPos at = new BlockPos(p.x1() + 1, 0, p.z1() + 1);
                counters.add(new TownHallPayload.Counter(at.asLong(), at.getX(), at.getZ(), zoneKey(hall.zoneOf(p)),
                        Math.round(COMPANY.stallCommission() * commissionFactor), readyDay));
            }
            for (ShopWorld.ShopEntry s : d.world().shops.values()) {
                if (hall.hasMarket()) break; // there the stalls are the market's, with a counter or without
                if (!s.owner.equals(player.getUUID()) || !d.v().bell.equals(s.bell) || s.shop == null
                        || s.shop.hasPremises()) continue;
                counters.add(new TownHallPayload.Counter(s.counter.asLong(), s.counter.getX(), s.counter.getZ(),
                        zoneKey(hall.zoneOf(s.counter.getX(), s.counter.getZ())),
                        Math.round(COMPANY.stallCommission() * commissionFactor), readyDay));
            }
        }
        double f = hall.sizeFactor();
        PacketDistributor.sendToPlayer(player, new TownHallPayload(mayor.getId(),
                Component.translatable("busybusiness.town_hall.title", d.v().bell.toShortString()),
                d.v().village.treasury(), d.v().bell.getX(), d.v().bell.getZ(), LAND.centreRadius(),
                LAND.quarterRadius(), List.of(Math.round(LAND.centrePrice() * f), Math.round(LAND.quarterPrice() * f),
                Math.round(LAND.outskirtsPrice() * f)), LAND.stallRent(), hall.freeStalls(), hall.stallCount(),
                townHallAgency, company.isPresent(), hints, land, points, deeds, counters, message));
    }

    private static String zoneKey(Zone zone) {
        return zone.name().toLowerCase(Locale.ROOT);
    }

    /** A button of the town hall. Everything is checked again here. */
    public static void act(ServerPlayer player, TownHallActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(p.mayor()) instanceof Villager mayor) || !isMayor(mayor)
                || player.distanceToSqr(mayor) > 64) return;
        if (p.action() == Action.OPEN) {
            open(level, mayor, player, Component.empty());
            return;
        }
        if (p.action() == Action.AGENCY) {
            AgencyService.open(level, mayor, player, Component.empty());
            return;
        }
        if (p.action() == Action.GOVERNMENT) {
            Elections.openDesk(level, mayor, player);
            return;
        }
        Result r;
        try {
            r = switch (p.action()) {
                case RENT_STALL -> rentStall(level, mayor, player, BlockPos.of(Long.parseLong(p.arg())));
                case LEAVE_STALL -> leaveStall(level, mayor, player, p.arg());
                case BUY -> {
                    String[] parts = p.arg().split(",");
                    yield buy(level, mayor, player, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                }
                case SELL -> sellBack(level, mayor, player, p.arg());
                case AGENCY, OPEN, GOVERNMENT -> throw new IllegalStateException();
            };
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return;
        }
        open(level, mayor, player, r.message());
    }

    /** The company of the player at this mayor's village, or why not. */
    private static Result withCompany(ServerLevel level, Villager mayor, ServerPlayer player,
                                      java.util.function.BiFunction<Desk, Company, Result> action) {
        Optional<Desk> found = desk(level, mayor, player);
        if (found.isEmpty()) return fail("busybusiness.town_hall.no_village", ShopService.VILLAGE_RADIUS);
        Desk d = found.get();
        if (d.company().isEmpty()) return fail("busybusiness.bank.register_first");
        Result r = action.apply(d, d.company().get());
        ShopService.refreshVillageShops(level, d.world(), d.v());
        d.world().setDirty();
        return r;
    }

    /**
     * Rents the market's stall at this place or, in a village without a market, one set up around this counter (a 3x3
     * with the counter in the middle).
     */
    public static Result rentStall(ServerLevel level, Villager mayor, ServerPlayer player, BlockPos counter) {
        return withCompany(level, mayor, player, (d, c) -> {
            if (d.hall().hasMarket()) {
                return d.hall().marketStalls().stream()
                        .filter(p -> p.overlaps(counter.getX(), counter.getZ(), counter.getX(), counter.getZ())).findFirst()
                        .map(p -> outsider(d, player, c, LAND.stallRent()).orElseGet(() ->
                                paperResult(d.v().agency.rentStallAt(c, p.x1(), p.z1(), p.x2(), p.z2(), d.today()))))
                        .orElseGet(() -> fail("busybusiness.town_hall.error.market"));
            }
            ShopWorld.ShopEntry s = d.world().shops.get(counter);
            if (s == null || !s.owner.equals(player.getUUID()) || !d.v().bell.equals(s.bell) || s.shop == null) {
                return fail("busybusiness.town_hall.error.not_your_counter");
            }
            if (s.shop.hasPremises()) return fail("busybusiness.town_hall.error.already_premises");
            int x = counter.getX(), z = counter.getZ();
            Optional<Result> refused = outsider(d, player, c, LAND.stallRent());
            if (refused.isPresent()) return refused.get();
            return paperResult(d.v().agency.rentStallAt(c, x - 1, z - 1, x + 1, z + 1, d.today()));
        });
    }

    /**
     * Under "dear licences" (DESIGN.md 6, "Elecciones y leyes") who is not a neighbour pays as much again, to the
     * treasury, before the paper goes ahead. Empty if it went ahead; the refusal otherwise.
     */
    private static Optional<Result> outsider(Desk d, ServerPlayer player, Company c, long price) {
        if (d.v().life == null) return Optional.empty();
        long extra = Math.round(price * (d.v().life.outsiderFactor(player.getUUID()) - 1));
        if (extra <= 0) return Optional.empty();
        if (!d.v().bank.pay(c.id(), d.today(), io.github.marcbalastegui.busybusiness.core.bank.Concept.of("gov.entry.outsider"), extra)) {
            return Optional.of(fail("busybusiness.gov.outsider_no_money", io.github.marcbalastegui.busybusiness.core.econ.Money.format(extra)));
        }
        d.v().village.addToTreasury(extra);
        player.sendSystemMessage(Component.translatable("busybusiness.gov.outsider_paid",
                io.github.marcbalastegui.busybusiness.core.econ.Money.format(extra)));
        return Optional.empty();
    }

    /** Buys the land between four of the player's boundary stones. */
    public static Result buy(ServerLevel level, Villager mayor, ServerPlayer player, int x1, int z1, int x2, int z2) {
        return withCompany(level, mayor, player, (d, c) -> {
            boolean marked = candidates(d.world(), d.v(), player.getUUID()).stream()
                    .anyMatch(r -> r[0] == x1 && r[1] == z1 && r[2] == x2 && r[3] == z2);
            if (!marked) return fail("busybusiness.town_hall.error.not_marked");
            Reputation.settle(d.v());
            if (!Reputation.mayBuyLand(d.v(), player.getUUID())) return fail("busybusiness.town_hall.error.not_neighbour");
            String why = whyNot(level, d.hall(), new int[]{x1, z1, x2, z2});
            if (why != null) {
                return fail("busybusiness.town_hall.why." + why, LAND.minSide(), LAND.maxSide());
            }
            return paperResult(d.v().agency.buyPlot(c, x1, z1, x2, z2, d.today()));
        });
    }

    public static Result leaveStall(ServerLevel level, Villager mayor, ServerPlayer player, String plotId) {
        return withCompany(level, mayor, player, (d, c) -> {
            Optional<Plot> p = d.hall().plot(plotId).filter(x -> c.id().equals(x.holder()));
            if (p.isEmpty()) return fail("busybusiness.town_hall.error.not_yours");
            d.hall().leaveStall(p.get(), d.today());
            return new Result(true, Component.translatable("busybusiness.town_hall.left_stall", p.get().leavingDay()));
        });
    }

    public static Result sellBack(ServerLevel level, Villager mayor, ServerPlayer player, String plotId) {
        return withCompany(level, mayor, player, (d, c) -> {
            Optional<Plot> p = d.hall().plot(plotId).filter(x -> c.id().equals(x.holder()));
            if (p.isEmpty()) return fail("busybusiness.town_hall.error.not_yours");
            if (d.v().bank.account(c.id()).isEmpty()) return fail("busybusiness.bank.error.no_account");
            try {
                long amount = d.hall().sellBack(c.id(), p.get(), d.today());
                return new Result(true, Component.translatable("busybusiness.town_hall.sold", Money.format(amount)));
            } catch (IllegalArgumentException e) {
                return fail(reason(e.getMessage()));
            }
        });
    }

    /** What a paper's outcome means to the player: done at once, waiting at the town hall, or why it failed. */
    static Result paperResult(Paper paper) {
        return switch (paper.status()) {
            case DONE -> new Result(true, Component.translatable("busybusiness.town_hall.paper_done",
                    paperName(paper.kind()), Money.format(paper.commission())));
            case PENDING -> new Result(true, Component.translatable("busybusiness.town_hall.paper_pending",
                    paperName(paper.kind()), paper.dueDay()));
            case FAILED -> fail(reason(paper.failure()));
        };
    }

    /** The core's reasons (English, for the logs) as translation keys. */
    static String reason(String failure) {
        String f = failure == null ? "" : failure;
        if (f.contains("without a trade") || f.contains("works for someone") || f.contains("Unknown villager")) {
            return "busybusiness.staff.error.not_hirable";
        }
        if (f.contains("already has an assistant")) return "busybusiness.staff.error.staffed";
        if (f.contains("already has a")) return "busybusiness.staff.error.role_taken";
        if (f.contains("needs one of the company's shops")) return "busybusiness.town_hall.error.not_your_counter";
        if (f.contains("No free stall")) return "busybusiness.town_hall.error.no_stall";
        if (f.contains("in the market")) return "busybusiness.town_hall.error.market";
        if (f.contains("centre")) return "busybusiness.town_hall.error.centre";
        if (f.contains("already taken")) return "busybusiness.town_hall.why.taken";
        if (f.contains("owes this producer")) return "busybusiness.supply.error.owes";
        if (f.contains("does not sell so little")) return "busybusiness.supply.error.minimum";
        if (f.contains("owes")) return "busybusiness.town_hall.owes";
        if (f.contains("no bank account")) return "busybusiness.bank.error.no_account";
        if (f.contains("Not enough money")) return "busybusiness.bank.error.balance";
        if (f.contains("backs a loan")) return "busybusiness.town_hall.pledged";
        if (f.contains("treasury")) return "busybusiness.town_hall.error.treasury";
        if (f.contains("sides")) return "busybusiness.town_hall.why.size";
        if (f.contains("cannot supply that much")) return "busybusiness.supply.error.too_much";
        if (f.contains("does not cover")) return "busybusiness.supply.error.sector";
        if (f.contains("dailyUnits")) return "busybusiness.supply.error.units";
        return "busybusiness.town_hall.error.other";
    }

    /** Why this land cannot be bought (a key under "busybusiness.town_hall.why."), or null if it can. */
    static String whyNot(ServerLevel level, TownHall hall, int[] r) {
        int w = r[2] - r[0] + 1, dpt = r[3] - r[1] + 1;
        if (Math.min(w, dpt) < LAND.minSide() || Math.max(w, dpt) > LAND.maxSide()) return "size";
        if (hall.landTaken(r[0], r[1], r[2], r[3])) return "taken";
        if (villagersLiveOrWorkIn(level, r)) return "houses";
        return null;
    }

    /** A villager's bed, workstation or the bell inside the rectangle (at any height). */
    static boolean villagersLiveOrWorkIn(ServerLevel level, int[] r) {
        return !obstaclesIn(level, r).isEmpty();
    }

    /** The beds, workstations and bells inside the rectangle (at any height): land with them is not sold. */
    static List<BlockPos> obstaclesIn(ServerLevel level, int[] r) {
        BlockPos centre = new BlockPos((r[0] + r[2]) / 2, level.getSeaLevel(), (r[1] + r[3]) / 2);
        int radius = Math.max(r[2] - r[0], r[3] - r[1]) / 2 + 1;
        return level.getPoiManager().getInSquare(h -> h.is(PoiTypes.HOME) || h.is(PoiTypes.MEETING)
                        || h.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), centre, radius, PoiManager.Occupancy.ANY)
                .map(rec -> rec.getPos())
                .filter(p -> p.getX() >= r[0] && p.getX() <= r[2] && p.getZ() >= r[1] && p.getZ() <= r[3])
                .toList();
    }

    /**
     * Rectangles whose four corners have a boundary stone of this player near the village (at any height), and
     * that the player's company does not hold yet. At most a few, smallest first.
     */
    static List<int[]> candidates(ShopWorld world, ShopWorld.VillageEntry v, UUID owner) {
        List<BlockPos> mine = world.stones.entrySet().stream()
                .filter(e -> e.getValue().equals(owner)
                        && Math.abs(e.getKey().getX() - v.bell.getX()) <= STONE_RANGE
                        && Math.abs(e.getKey().getZ() - v.bell.getZ()) <= STONE_RANGE)
                .map(java.util.Map.Entry::getKey).toList();
        Optional<UUID> company = v.agency == null ? Optional.empty() : v.agency.companyOf(owner).map(Company::id);
        List<int[]> out = new ArrayList<>();
        for (int[] r : rectangles(mine)) {
            if (company.isEmpty() || !holds(v.townHall, company.get(), r)) out.add(r);
        }
        return out.subList(0, Math.min(MAX_CANDIDATES, out.size()));
    }

    /** Whether the company already holds exactly this rectangle. */
    static boolean holds(TownHall hall, UUID company, int[] r) {
        return hall.heldBy(company).stream()
                .anyMatch(p -> p.x1() == r[0] && p.z1() == r[1] && p.x2() == r[2] && p.z2() == r[3]);
    }

    /**
     * The rectangles {x1, z1, x2, z2} with a stone at each corner (at any height), smallest first. A stone can be
     * the corner of several.
     */
    static List<int[]> rectangles(java.util.Collection<BlockPos> stones) {
        Set<Long> corners = new HashSet<>();
        for (BlockPos p : stones) corners.add(key(p.getX(), p.getZ()));
        Set<String> seen = new LinkedHashSet<>();
        List<int[]> out = new ArrayList<>();
        for (BlockPos a : stones) {
            for (BlockPos b : stones) {
                if (a.getX() >= b.getX() || a.getZ() >= b.getZ()) continue;
                if (!corners.contains(key(a.getX(), b.getZ())) || !corners.contains(key(b.getX(), a.getZ()))) continue;
                int[] r = {a.getX(), a.getZ(), b.getX(), b.getZ()};
                if (seen.add(r[0] + "," + r[1] + "," + r[2] + "," + r[3])) out.add(r);
            }
        }
        out.sort(java.util.Comparator.comparingInt(r -> (r[2] - r[0] + 1) * (r[3] - r[1] + 1)));
        return out;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private static String rect(Plot p) {
        return p.x1() + ", " + p.z1() + " / " + p.x2() + ", " + p.z2();
    }

    private static String rect(int[] r) {
        return r[0] + ", " + r[1] + " / " + r[2] + ", " + r[3];
    }

    static Component zone(Zone zone) {
        return Component.translatable("busybusiness.zone." + zone.name().toLowerCase(Locale.ROOT));
    }

    static Component paperName(Paper.Kind kind) {
        return Component.translatable("busybusiness.paper." + kind.name().toLowerCase(Locale.ROOT));
    }

    private static Result fail(String key, Object... args) {
        return new Result(false, Component.translatable(key, args));
    }
}
