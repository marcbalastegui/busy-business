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
    private static final int STONE_RANGE = 96;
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
        List<Component> lines = new ArrayList<>();
        List<TownHallPayload.Option> options = new ArrayList<>();
        lines.add(Component.translatable("busybusiness.town_hall.treasury", Money.format(d.v().village.treasury()),
                Money.format(d.v().village.publicWorksSpent())));
        lines.add(Component.translatable("busybusiness.town_hall.prices",
                Money.format(Math.round(LAND.centrePrice() * hall.sizeFactor())),
                Money.format(Math.round(LAND.quarterPrice() * hall.sizeFactor())),
                Money.format(Math.round(LAND.outskirtsPrice() * hall.sizeFactor())),
                LAND.centreRadius(), LAND.quarterRadius()));
        lines.add(Component.translatable("busybusiness.town_hall.stalls", hall.freeStalls(), hall.stallCount(),
                Money.format(LAND.stallRent())));
        boolean townHallAgency = d.v().agency == null || d.v().agency.kind() == Agency.Kind.TOWN_HALL;
        if (townHallAgency) {
            options.add(new TownHallPayload.Option(Action.AGENCY, "",
                    Component.translatable("busybusiness.town_hall.agency_button")));
        }
        if (d.company().isEmpty()) {
            lines.add(Component.empty());
            lines.add(Component.translatable(townHallAgency ? "busybusiness.town_hall.no_agency"
                    : "busybusiness.town_hall.register_at_agency"));
            send(player, mayor, d, lines, options, message);
            return;
        }
        Company c = d.company().get();
        int today = d.today();
        lines.add(Component.empty());
        lines.add(Component.translatable("busybusiness.town_hall.company", c.name()));
        if (d.v().bank.account(c.id()).isEmpty()) lines.add(Component.translatable("busybusiness.town_hall.no_account"));
        if (hall.owes(c.id())) lines.add(Component.translatable("busybusiness.town_hall.owes"));
        for (Plot p : hall.heldBy(c.id())) {
            if (p.kind() == Plot.Kind.STALL) {
                lines.add(Component.translatable(p.leavingDay() >= 0 ? "busybusiness.town_hall.stall_leaving"
                        : "busybusiness.town_hall.stall_line", rect(p), Money.format(LAND.stallRent()), p.leavingDay()));
                if (p.leavingDay() < 0) {
                    options.add(new TownHallPayload.Option(Action.LEAVE_STALL, p.id(),
                            Component.translatable("busybusiness.town_hall.leave_stall", rect(p))));
                }
            } else {
                long tax = Math.round(p.purchasePrice() * LAND.weeklyTaxRate());
                lines.add(Component.translatable("busybusiness.town_hall.plot_line", rect(p), p.width(), p.depth(),
                        zone(hall.zoneOf(p)), Money.format(tax), Money.format(hall.value(p)), p.failedTaxBills()));
                if (d.v().bank.isPledged(p.id())) {
                    lines.add(Component.translatable("busybusiness.town_hall.pledged"));
                } else {
                    options.add(new TownHallPayload.Option(Action.SELL, p.id(), Component.translatable(
                            "busybusiness.town_hall.sell", rect(p),
                            Money.format(Math.round(hall.value(p) * LAND.buyBackRate())))));
                }
            }
        }
        for (Paper paper : d.v().agency.papers()) {
            if (paper.company().equals(c.id()) && paper.status() == Paper.Status.PENDING) {
                lines.add(Component.translatable("busybusiness.town_hall.pending", paperName(paper.kind()),
                        paper.dueDay()));
            }
        }
        for (ShopWorld.ShopEntry s : d.world().shops.values()) {
            if (!s.owner.equals(player.getUUID()) || !d.v().bell.equals(s.bell) || s.shop == null
                    || s.shop.hasPremises()) continue;
            options.add(new TownHallPayload.Option(Action.RENT_STALL, Long.toString(s.counter.asLong()),
                    Component.translatable("busybusiness.town_hall.rent_stall", s.counter.toShortString(),
                            Money.format(LAND.stallRent()))));
        }
        for (int[] r : candidates(d.world(), d.v(), player.getUUID())) {
            String why = whyNot(level, hall, r);
            if (why != null) {
                lines.add(Component.translatable("busybusiness.town_hall.candidate_bad", rect(r),
                        Component.translatable("busybusiness.town_hall.why." + why, LAND.minSide(), LAND.maxSide())));
                continue;
            }
            long price = hall.price(r[0], r[1], r[2], r[3]);
            options.add(new TownHallPayload.Option(Action.BUY, r[0] + "," + r[1] + "," + r[2] + "," + r[3],
                    Component.translatable("busybusiness.town_hall.buy", r[2] - r[0] + 1, r[3] - r[1] + 1,
                            zone(hall.zoneOf((r[0] + r[2]) / 2.0, (r[1] + r[3]) / 2.0)), Money.format(price),
                            Money.format(Math.round(price * LAND.weeklyTaxRate())))));
        }
        if (options.stream().noneMatch(o -> o.action() == Action.RENT_STALL || o.action() == Action.BUY)) {
            lines.add(Component.empty());
            lines.add(Component.translatable("busybusiness.town_hall.how_to", LAND.centreRadius()));
        }
        send(player, mayor, d, lines, options, message);
    }

    private static void send(ServerPlayer player, Villager mayor, Desk d, List<Component> lines,
                             List<TownHallPayload.Option> options, Component message) {
        PacketDistributor.sendToPlayer(player, new TownHallPayload(mayor.getId(),
                Component.translatable("busybusiness.town_hall.title", d.v().bell.toShortString()), lines, options,
                message));
    }

    /** A button of the town hall. Everything is checked again here. */
    public static void act(ServerPlayer player, TownHallActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(p.mayor()) instanceof Villager mayor) || !isMayor(mayor)
                || player.distanceToSqr(mayor) > 64) return;
        if (p.action() == Action.AGENCY) {
            AgencyService.open(level, mayor, player, Component.empty());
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
                case AGENCY -> throw new IllegalStateException();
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

    /** Rents a stall set up around this counter (a 3x3 with the counter in the middle). */
    public static Result rentStall(ServerLevel level, Villager mayor, ServerPlayer player, BlockPos counter) {
        return withCompany(level, mayor, player, (d, c) -> {
            ShopWorld.ShopEntry s = d.world().shops.get(counter);
            if (s == null || !s.owner.equals(player.getUUID()) || !d.v().bell.equals(s.bell) || s.shop == null) {
                return fail("busybusiness.town_hall.error.not_your_counter");
            }
            if (s.shop.hasPremises()) return fail("busybusiness.town_hall.error.already_premises");
            int x = counter.getX(), z = counter.getZ();
            return paperResult(d.v().agency.rentStallAt(c, x - 1, z - 1, x + 1, z + 1, d.today()));
        });
    }

    /** Buys the land between four of the player's boundary stones. */
    public static Result buy(ServerLevel level, Villager mayor, ServerPlayer player, int x1, int z1, int x2, int z2) {
        return withCompany(level, mayor, player, (d, c) -> {
            boolean marked = candidates(d.world(), d.v(), player.getUUID()).stream()
                    .anyMatch(r -> r[0] == x1 && r[1] == z1 && r[2] == x2 && r[3] == z2);
            if (!marked) return fail("busybusiness.town_hall.error.not_marked");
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
        if (f.contains("No free stall")) return "busybusiness.town_hall.error.no_stall";
        if (f.contains("centre")) return "busybusiness.town_hall.error.centre";
        if (f.contains("already taken")) return "busybusiness.town_hall.why.taken";
        if (f.contains("owes")) return "busybusiness.town_hall.owes";
        if (f.contains("no bank account")) return "busybusiness.bank.error.no_account";
        if (f.contains("Not enough money")) return "busybusiness.bank.error.balance";
        if (f.contains("backs a loan")) return "busybusiness.town_hall.pledged";
        if (f.contains("treasury")) return "busybusiness.town_hall.error.treasury";
        if (f.contains("sides")) return "busybusiness.town_hall.why.size";
        if (f.contains("cannot supply that much")) return "busybusiness.supply.error.too_much";
        if (f.contains("does not cover")) return "busybusiness.supply.error.sector";
        if (f.contains("owes this producer")) return "busybusiness.supply.error.owes";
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
        BlockPos centre = new BlockPos((r[0] + r[2]) / 2, level.getSeaLevel(), (r[1] + r[3]) / 2);
        int radius = Math.max(r[2] - r[0], r[3] - r[1]) / 2 + 1;
        return level.getPoiManager().getInSquare(h -> h.is(PoiTypes.HOME) || h.is(PoiTypes.MEETING)
                        || h.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), centre, radius, PoiManager.Occupancy.ANY)
                .map(rec -> rec.getPos())
                .anyMatch(p -> p.getX() >= r[0] && p.getX() <= r[2] && p.getZ() >= r[1] && p.getZ() <= r[3]);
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
        Set<Long> corners = new HashSet<>();
        for (BlockPos p : mine) corners.add(key(p.getX(), p.getZ()));
        Optional<UUID> company = v.agency == null ? Optional.empty() : v.agency.companyOf(owner).map(Company::id);
        Set<String> seen = new LinkedHashSet<>();
        List<int[]> out = new ArrayList<>();
        for (BlockPos a : mine) {
            for (BlockPos b : mine) {
                if (a.getX() >= b.getX() || a.getZ() >= b.getZ()) continue;
                if (!corners.contains(key(a.getX(), b.getZ())) || !corners.contains(key(b.getX(), a.getZ()))) continue;
                int[] r = {a.getX(), a.getZ(), b.getX(), b.getZ()};
                if (!seen.add(r[0] + "," + r[1] + "," + r[2] + "," + r[3])) continue;
                boolean held = company.isPresent() && v.townHall.heldBy(company.get()).stream()
                        .anyMatch(p -> p.x1() == r[0] && p.z1() == r[1] && p.x2() == r[2] && p.z2() == r[3]);
                if (!held) out.add(r);
            }
        }
        out.sort(java.util.Comparator.comparingInt(r -> (r[2] - r[0] + 1) * (r[3] - r[1] + 1)));
        return out.subList(0, Math.min(MAX_CANDIDATES, out.size()));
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
