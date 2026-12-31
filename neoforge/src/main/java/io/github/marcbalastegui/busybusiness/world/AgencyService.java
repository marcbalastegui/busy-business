package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.company.Agency;
import io.github.marcbalastegui.busybusiness.core.company.ChecklistStep;
import io.github.marcbalastegui.busybusiness.core.company.Company;
import io.github.marcbalastegui.busybusiness.core.company.CompanyTuning;
import io.github.marcbalastegui.busybusiness.core.company.Licence;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.network.AgencyActionPayload;
import io.github.marcbalastegui.busybusiness.network.AgencyPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The agency in the world (DESIGN.md 3): talking to a clerk opens it. Registering a company, adding a sector and
 * the checklist; the papers (stall, plot, contracts, hiring) come with their systems. Server side only.
 */
public final class AgencyService {
    private AgencyService() {}

    /** The answer to something done at the agency: whether it worked and what to tell the player. */
    public record Result(boolean ok, Component message) {}

    private static final CompanyTuning TUNING = CompanyTuning.defaults();

    public static boolean isClerk(Villager v) {
        return !v.isBaby() && v.getVillagerData().getProfession() == ModContent.CLERK.get();
    }

    /** Right-clicking a clerk opens the agency, and a banker the bank, instead of the (empty) trading screen. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager v)) return;
        boolean clerk = isClerk(v);
        boolean mayor = TownHallService.isMayor(v);
        if (!clerk && !mayor && !BankService.isBanker(v)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
                && v.level() instanceof ServerLevel level) {
            if (clerk) open(level, v, player, guideIfMissing(level, v, player));
            else if (mayor) TownHallService.open(level, v, player, Component.empty());
            else BankService.open(level, v, player, Component.empty());
        }
    }

    /** The village a clerk works for: the bell they meet at, or the nearest one. */
    static Optional<ShopWorld.VillageEntry> villageOf(ServerLevel level, ShopWorld world, Villager clerk) {
        Optional<GlobalPos> meeting = clerk.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
        Optional<BlockPos> bell = meeting.isPresent() && meeting.get().dimension() == level.dimension()
                ? Optional.of(meeting.get().pos()) : ShopService.bellNear(level, clerk.blockPosition());
        return bell.map(b -> ShopService.villageAt(level, world, b));
    }

    /** The village's agency, run by this clerk. If another clerk took over, the companies move to them. */
    /**
     * The agency this villager serves: a clerk runs the village's agency; the mayor acts as agency only where there
     * is no clerk (DESIGN.md 3). Null if the mayor is asked in a village that has a clerk.
     */
    static Agency agencyFor(ShopWorld world, ShopWorld.VillageEntry v, Villager office) {
        if (isClerk(office)) return agencyAt(world, v, office.getUUID());
        if (v.agency == null) {
            v.agency = world.newAgency(v, null);
            v.clerk = null;
            world.setDirty();
        }
        return v.agency.kind() == Agency.Kind.TOWN_HALL ? v.agency : null;
    }

    /** Whether this villager can open the agency screen: a clerk, or the mayor. */
    static boolean isOffice(Villager v) {
        return isClerk(v) || TownHallService.isMayor(v);
    }

    static Agency agencyAt(ShopWorld world, ShopWorld.VillageEntry v, UUID clerk) {
        if (v.agency != null && clerk.equals(v.clerk)) return v.agency;
        Agency fresh = world.newAgency(v, clerk);
        if (v.agency != null) {
            Map<UUID, Shop> shops = new HashMap<>();
            world.shops.values().stream().filter(s -> s.shop != null).forEach(s -> shops.put(s.shop.id(), s.shop));
            v.agency.snapshot().forEach(c -> fresh.restore(c, shops::get));
            fresh.restorePending(v.agency.pendingSnapshot(), shops::get);
        }
        v.agency = fresh;
        v.clerk = clerk;
        world.setDirty();
        return fresh;
    }

    public static void open(ServerLevel level, Villager clerk, ServerPlayer player, Component message) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.VillageEntry> village = villageOf(level, world, clerk);
        if (village.isEmpty()) {
            player.displayClientMessage(Component.translatable("busybusiness.agency.no_village",
                    ShopService.VILLAGE_RADIUS), true);
            return;
        }
        ShopWorld.VillageEntry v = village.get();
        Agency agency = agencyFor(world, v, clerk);
        if (agency == null) {
            player.displayClientMessage(Component.translatable("busybusiness.agency.error.has_clerk"), true);
            return;
        }
        Optional<Company> company = agency.companyOf(player.getUUID());
        boolean townHall = agency.kind() == Agency.Kind.TOWN_HALL;
        List<Component> hints = new ArrayList<>();
        List<AgencyPayload.Step> steps = new ArrayList<>();
        List<AgencyPayload.Sector> sectors = new ArrayList<>();
        Component grant;
        if (townHall) hints.add(Component.translatable("busybusiness.agency.town_hall_note", TUNING.townHallDelayDays()));
        if (company.isEmpty()) {
            hints.add(0, Component.translatable("busybusiness.agency.intro",
                    Money.format(Math.min(TUNING.grant(), v.village.treasury()))));
            hints.add(Component.translatable("busybusiness.agency.name_rule", TUNING.minNameLength(),
                    TUNING.maxNameLength()));
            grant = Component.translatable("busybusiness.agency.grant_offer",
                    Money.format(Math.min(TUNING.grant(), v.village.treasury())));
        } else {
            Company c = company.get();
            grant = Component.translatable("busybusiness.agency.grant_short." + c.grantStatus().name().toLowerCase(Locale.ROOT),
                    Money.format(c.grant()), c.openDays(), TUNING.grantOpenDays());
            hints.add(Component.translatable("busybusiness.grant." + c.grantStatus().name().toLowerCase(Locale.ROOT),
                    Money.format(c.grant()), c.openDays(), TUNING.grantOpenDays(), TUNING.grantDays()));
            hints.add(Component.translatable("busybusiness.agency.licence_fee", Money.format(TUNING.licenceWeeklyFee())));
            for (ChecklistStep step : agency.checklist(c)) {
                steps.add(new AgencyPayload.Step(step.step().key(), step.done(), step.optional()));
            }
        }
        // To buy at the fisheries is not a trade to begin with: only for who has a company already.
        java.util.stream.Stream.concat(BusyBusiness.CATALOG.goods().stream().map(Good::sector).distinct(), company.isPresent()
                ? java.util.stream.Stream.of(io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.FISHERY)
                : java.util.stream.Stream.<String>empty()).forEach(sector -> {
            Licence l = company.map(c -> c.licences().get(sector)).orElse(null);
            sectors.add(new AgencyPayload.Sector(sector, l == null ? AgencyPayload.Licence.NONE
                    : l.isSuspended() ? AgencyPayload.Licence.SUSPENDED : AgencyPayload.Licence.ACTIVE));
        });
        PacketDistributor.sendToPlayer(player, new AgencyPayload(clerk.getId(),
                Component.translatable(townHall ? "busybusiness.agency.title_town_hall" : "busybusiness.agency.title",
                        v.bell.toShortString()), townHall, company.isPresent(), company.map(Company::name).orElse(""),
                hints, grant, steps, sectors, TUNING.newSectorFee(), TUNING.minNameLength(), TUNING.maxNameLength(),
                message));
    }

    /** What the player asked for on the agency screen. Everything is checked again here. */
    public static void act(ServerPlayer player, AgencyActionPayload p) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(p.clerk()) instanceof Villager clerk) || !isOffice(clerk)
                || player.distanceToSqr(clerk) > 64) return;
        Result r = switch (p.action()) {
            case REGISTER -> {
                Result done = register(level, clerk, player.getUUID(), p.name(), p.sector());
                if (done.ok()) {
                    giveLetter(level, clerk, player);
                    giveLicence(level, clerk, player, p.sector());
                    giveGuide(player);
                }
                yield done;
            }
            case ADD_SECTOR -> {
                Result done = addSector(level, clerk, player.getUUID(), p.sector());
                if (done.ok()) giveLicence(level, clerk, player, p.sector());
                yield done;
            }
            // A company's owner without the guide gets another one, free (DESIGN.md 5).
            case OPEN -> new Result(true, guideIfMissing(level, clerk, player));
        };
        open(level, clerk, player, r.message());
    }

    /** Registers a company for {@code owner} at this clerk; the owner's counters in the village join it. */
    public static Result register(ServerLevel level, Villager clerk, UUID owner, String name, String sector) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.VillageEntry> village = villageOf(level, world, clerk);
        if (village.isEmpty()) return fail("busybusiness.agency.no_village", ShopService.VILLAGE_RADIUS);
        ShopWorld.VillageEntry v = village.get();
        Agency agency = agencyFor(world, v, clerk);
        if (agency == null) return fail("busybusiness.agency.error.has_clerk");
        String clean = name == null ? "" : name.trim();
        if (clean.length() < TUNING.minNameLength() || clean.length() > TUNING.maxNameLength()) {
            return fail("busybusiness.agency.error.name_length", TUNING.minNameLength(), TUNING.maxNameLength());
        }
        if (world.registry().nameTaken(clean)) return fail("busybusiness.agency.error.name_taken", clean);
        if (agency.companyOf(owner).isPresent()) return fail("busybusiness.agency.error.already");
        try {
            agency.register(owner, clean, sector, ShopService.today(v));
        } catch (IllegalArgumentException e) {
            return fail("busybusiness.agency.error.other", e.getMessage());
        }
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (s.owner.equals(owner) && v.bell.equals(s.bell)) ShopService.refreshShop(level, world, s);
        }
        world.setDirty();
        return new Result(true, Component.translatable("busybusiness.agency.registered", clean));
    }

    public static Result addSector(ServerLevel level, Villager clerk, UUID owner, String sector) {
        ShopWorld world = ShopWorld.get(level);
        Optional<ShopWorld.VillageEntry> village = villageOf(level, world, clerk);
        if (village.isEmpty()) return fail("busybusiness.agency.no_village", ShopService.VILLAGE_RADIUS);
        ShopWorld.VillageEntry v = village.get();
        Agency agency = agencyFor(world, v, clerk);
        if (agency == null) return fail("busybusiness.agency.error.has_clerk");
        Optional<Company> c = agency.companyOf(owner);
        if (c.isEmpty()) return fail("busybusiness.agency.error.no_company");
        if (v.bank.account(c.get().id()).isEmpty()) return fail("busybusiness.agency.error.no_account");
        try {
            agency.addSector(c.get(), sector, ShopService.today(v));
        } catch (IllegalArgumentException e) {
            return fail("busybusiness.agency.error.other", e.getMessage());
        }
        world.setDirty();
        return new Result(true, Component.translatable("busybusiness.agency.sector_added",
                Component.translatable("busybusiness.sector." + sector)));
    }

    /** The clerk hands over the letter of introduction for the bank (DESIGN.md 3). */
    private static void giveLetter(ServerLevel level, Villager clerk, ServerPlayer player) {
        ShopWorld world = ShopWorld.get(level);
        villageOf(level, world, clerk).ifPresent(v -> v.agency.companyOf(player.getUUID()).filter(Company::hasLetter)
                .ifPresent(c -> BankService.give(player, ModContent.INTRODUCTION_LETTER.get().forCompany(c.id(),
                        c.name(), t -> {
                            // What the letter shows when read (docs/GUI_TIENDA_Y_PAPELES.md): who wrote it and when.
                            t.putInt("day", ShopService.today(v));
                            t.putString("office", TownHallService.isMayor(clerk) ? "town_hall" : "agency");
                            t.putString("bell", v.bell.getX() + ", " + v.bell.getZ());
                        }))));
    }

    /**
     * The licence on paper, for a sector the company now holds (decided by Marc on 14 Dec): only to show it, what
     * counts is kept on the server.
     */
    private static void giveLicence(ServerLevel level, Villager clerk, ServerPlayer player, String sector) {
        ShopWorld world = ShopWorld.get(level);
        villageOf(level, world, clerk).ifPresent(v -> v.agency.companyOf(player.getUUID())
                .filter(c -> c.licences().containsKey(sector))
                .ifPresent(c -> BankService.give(player, ModContent.LICENCE.get().forCompany(c.id(), c.name(), t -> {
                    t.putString("sector", sector);
                    t.putLong("bell", v.bell.asLong());
                }))));
    }

    /** A company's owner without the guide gets another one, free (DESIGN.md 5): the clerk says so. */
    public static Component guideIfMissing(ServerLevel level, Villager clerk, ServerPlayer player) {
        boolean owner = villageOf(level, ShopWorld.get(level), clerk)
                .filter(v -> v.agency != null) // a village whose agency has not opened yet: nobody is registered
                .flatMap(v -> v.agency.companyOf(player.getUUID())).isPresent();
        return owner && giveGuide(player) ? Component.translatable("busybusiness.guide.given") : Component.empty();
    }

    /** Hands the guide book over if the player has none on them; true if it did. */
    private static boolean giveGuide(ServerPlayer player) {
        if (player.getInventory().contains(new ItemStack(ModContent.GUIDE_BOOK.get()))) return false;
        BankService.give(player, new ItemStack(ModContent.GUIDE_BOOK.get()));
        return true;
    }

    /** Reads a licence's paper: whether the company still holds it and whether it is suspended. */
    public static void showLicence(ServerLevel level, ServerPlayer player, ItemStack stack) {
        net.minecraft.nbt.CompoundTag tag = io.github.marcbalastegui.busybusiness.item.PaperItem.data(stack);
        if (!tag.hasUUID("company") || !tag.contains("sector")) {
            player.displayClientMessage(Component.translatable("busybusiness.licence.blank"), true);
            return;
        }
        String sector = tag.getString("sector");
        ShopWorld.VillageEntry v = tag.contains("bell")
                ? ShopWorld.get(level).villages().get(net.minecraft.core.BlockPos.of(tag.getLong("bell"))) : null;
        Licence l = v == null ? null : v.agency.companies().stream().filter(c -> c.id().equals(tag.getUUID("company")))
                .findFirst().map(c -> c.licences().get(sector)).orElse(null);
        String status = l == null ? "gone" : l.isSuspended() ? "suspended" : "active";
        PacketDistributor.sendToPlayer(player, new io.github.marcbalastegui.busybusiness.network.LicencePayload(
                tag.getString("companyName"), sector, TUNING.licenceWeeklyFee(), status));
    }

    private static Result fail(String key, Object... args) {
        return new Result(false, Component.translatable(key, args));
    }
}
