package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.network.DiaryPayload;
import io.github.marcbalastegui.busybusiness.network.MagnifierActionPayload;
import io.github.marcbalastegui.busybusiness.network.OverviewPayload;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * What the analyst reads with the magnifier in hand, beyond what floats over things (DESIGN.md 5): the village at a
 * glance, with a key, and the diary of a villager followed for a day. What is sent is worked out here; the screens
 * only show it.
 */
public final class Analyst {
    private Analyst() {}

    private static final LandTuning LAND = LandTuning.defaults();

    /** What the player asks for from the key or the screens. Without the magnifier in hand, nothing. */
    public static void act(ServerPlayer player, MagnifierActionPayload p) {
        if (!Magnifier.holds(player)) return;
        switch (p.action()) {
            case OVERVIEW -> overview(player).ifPresentOrElse(o -> PacketDistributor.sendToPlayer(player, o),
                    () -> player.displayClientMessage(text("no_bell", ShopService.VILLAGE_RADIUS), true));
            case DIARY -> showDiary(player);
            case FOLLOW -> {
                if (follow(player, p.villager())) showDiary(player);
            }
        }
    }

    private static void showDiary(ServerPlayer player) {
        diary(player).ifPresent(d -> PacketDistributor.sendToPlayer(player, d));
    }

    /** Crouching and using the magnifier on a villager marks them, instead of trading. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager v) || !event.getEntity().isSecondaryUseActive()
                || !Magnifier.holds(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (follow(player, v.getUUID())) {
            player.displayClientMessage(text("following", here(player).map(x -> Neighbours.nameAndTrade(x, v)).orElseGet(v::getDisplayName)), true);
        } else {
            player.displayClientMessage(text("no_village"), true);
        }
    }

    // ---------------------------------------------------------------- the village at a glance

    private static Optional<ShopWorld.VillageEntry> here(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        return ShopService.bellNear(level, player.blockPosition())
                .map(bell -> ShopService.villageAt(level, ShopWorld.get(level), bell));
    }

    private static List<Villager> villagersOf(ServerLevel level, ShopWorld.VillageEntry v) {
        List<Villager> out = new ArrayList<>();
        for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.VILLAGE_RADIUS))) {
            ShopService.meetVillager(level, v, mc);
            if (v.village.villager(mc.getUUID()).isPresent()) out.add(mc);
        }
        return out;
    }

    /** The village the player is in, or empty if there is no bell around. */
    public static Optional<OverviewPayload> overview(ServerPlayer player) {
        return here(player).map(v -> overview(player, v));
    }

    private static OverviewPayload overview(ServerPlayer player, ShopWorld.VillageEntry v) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        Optional<Diary> diary = villageOfDiary(world, player).flatMap(x -> x.village.diary(player.getUUID()));
        List<OverviewPayload.Home> homes = new ArrayList<>();
        for (Villager mc : villagersOf(level, v)) {
            Optional<GlobalPos> bed = mc.getBrain().getMemory(MemoryModuleType.HOME);
            if (bed.isEmpty() || bed.get().dimension() != level.dimension()) continue;
            homes.add(new OverviewPayload.Home(mc.getUUID(), bed.get().pos().getX(), bed.get().pos().getZ(),
                    Neighbours.nameAndTrade(v, mc),
                    diary.filter(d -> !d.closed() && d.villager().equals(mc.getUUID())).isPresent()));
        }
        List<OverviewPayload.Price> prices = BusyBusiness.CATALOG.goods().stream().map(g -> new OverviewPayload.Price(
                g.id(), v.village.lonja().price(g.id()), v.village.lonja().trend(g.id()))).toList();

        // What the player has just put in or taken out of a storeroom counts.
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (s.shop != null && v.bell.equals(s.bell) && !s.storeroomsBehind && ShopService.loaded(level, s.counter)) {
                ShopService.readStorerooms(level, world, s);
            }
        }
        Map<String, Integer> missing = v.village.shortages();
        List<OverviewPayload.Amount> lacks = missing.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(e -> new OverviewPayload.Amount(e.getKey(), e.getValue(), text("tip.lacks", e.getValue()))).toList();
        // Left over: what is on sale and nobody lacks, and what the producers could make a day and nobody buys.
        Map<String, Integer> unsold = v.village.leftovers();
        List<OverviewPayload.Amount> spare = new ArrayList<>();
        for (Good g : BusyBusiness.CATALOG.goods()) {
            if (missing.containsKey(g.id())) continue;
            int shops = unsold.getOrDefault(g.id(), 0);
            int aDay = (int) Math.floor(Stream.concat(
                            v.village.villagers().stream().map(x -> x.id()),
                            v.producers.companies().stream().map(ProducerCompany::id))
                    .mapToDouble(id -> v.suppliers.freeCapacity(id, g.id())).sum() + 1e-9);
            if (shops + aDay < 1) continue;
            spare.add(new OverviewPayload.Amount(g.id(), shops > 0 ? shops : aDay, shops == 0 ? text("tip.spare_made", aDay)
                    : aDay == 0 ? text("tip.spare_sale", shops) : text("tip.spare_both", shops, aDay)));
        }

        UUID mine = v.agency == null ? null : v.agency.companyOf(player.getUUID()).map(c -> c.id()).orElse(null);
        List<OverviewPayload.Land> land = new ArrayList<>();
        for (Plot p : v.townHall.plots()) {
            if (p.holder() == null) continue;
            Component holder = p.isNeighbours() ? Neighbours.storeName(v, p.holder())
                    .orElse(Component.translatable("busybusiness.town_hall.someone"))
                    : v.agency == null ? Component.translatable("busybusiness.town_hall.someone")
                    : v.agency.company(p.holder()).map(c -> (Component) Component.literal(c.name()))
                    .orElse(Component.translatable("busybusiness.town_hall.someone"));
            land.add(new OverviewPayload.Land(p.x1(), p.z1(), p.x2(), p.z2(), p.holder().equals(mine), holder));
        }
        long average = Math.round(v.village.villagers().stream().mapToLong(x -> x.purse()).average().orElse(0));
        Component read = diary.map(d -> name(level, villageOfDiary(world, player).orElseThrow(), d.villager()))
                .orElse(Component.empty());
        world.setDirty();
        return new OverviewPayload(v.bell.getX(), v.bell.getZ(), LAND.centreRadius(), LAND.quarterRadius(),
                v.village.treasury(), average, v.village.villagers().size(), prices, spare, lacks, land, homes, read,
                diary.filter(d -> !d.closed()).isPresent(), Reputation.overviewLine(v, player.getUUID()));
    }

    // ---------------------------------------------------------------- following a villager

    /** Minutes since midnight: the game's day starts at six. */
    static int clock(ServerLevel level) {
        return (int) ((Math.floorMod(level.getDayTime(), 24000L) * 60 / 1000 + 360) % 1440);
    }

    /** Marks a villager of the village the player is in. Whoever they followed before is dropped. */
    public static boolean follow(ServerPlayer player, UUID villager) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = here(player).orElse(null);
        if (v == null) return false;
        villagersOf(level, v);
        if (v.village.villager(villager).isEmpty()) return false;
        Optional<Diary> now = v.village.diary(player.getUUID());
        // Marking again the one being followed must not lose what is already written.
        if (now.isPresent() && !now.get().closed() && now.get().villager().equals(villager)) return true;
        for (ShopWorld.VillageEntry other : world.villages.values()) other.village.forgetDiary(player.getUUID());
        v.village.follow(player.getUUID(), villager, clock(level));
        world.setDirty();
        return true;
    }

    private static Optional<ShopWorld.VillageEntry> villageOfDiary(ShopWorld world, ServerPlayer player) {
        return world.villages.values().stream().filter(v -> v.village.diary(player.getUUID()).isPresent()).findFirst();
    }

    private static Component name(ServerLevel level, ShopWorld.VillageEntry v, UUID villager) {
        return level.getEntity(villager) instanceof Villager mc ? Neighbours.nameAndTrade(v, mc)
                : SupplyService.named(v, villager);
    }

    /** The player's diary, wherever the villager lives, or empty if they follow nobody. */
    public static Optional<DiaryPayload> diary(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        return villageOfDiary(world, player).map(v -> {
            Diary d = v.village.diary(player.getUUID()).orElseThrow();
            List<DiaryPayload.Line> lines = new ArrayList<>();
            Set<String> bought = new HashSet<>(), left = new HashSet<>();
            for (Diary.Entry e : d.entries()) {
                ShopWorld.ShopEntry shop = e.shop() == null ? null : world.shops.values().stream()
                        .filter(s -> s.shop != null && s.shop.id().equals(e.shop())).findFirst().orElse(null);
                boolean mine = shop != null && player.getUUID().equals(shop.owner);
                // Why customers leave other players' shops is those players' business.
                if (e.kind().leftEmpty() && !mine) continue;
                if (mine) (e.kind().leftEmpty() ? left : bought).add(e.time() + "@" + e.shop());
                lines.add(line(world, v, e, shop, mine));
            }
            left.removeAll(bought); // the same visit: they bought one thing and missed another
            return new DiaryPayload(name(level, v, d.villager()), d.day(), d.start(), d.purse(), d.purseNow(), d.closed(),
                    lines, bought.size(), left.size());
        });
    }

    private static DiaryPayload.Line line(ShopWorld world, ShopWorld.VillageEntry v, Diary.Entry e, ShopWorld.ShopEntry shop, boolean mine) {
        String kind = e.kind().name().toLowerCase(java.util.Locale.ROOT);
        if (e.good() == null) {
            String picture = switch (e.kind()) {
                case WAGE -> "minecraft:gold_ingot";
                case DELIVERY -> "busybusiness:supply_contract";
                case FEE -> "minecraft:paper";
                case EXTRAS -> "minecraft:cake";
                default -> "minecraft:emerald";
            };
            return new DiaryPayload.Line(e.time(), picture, text("diary." + kind), e.cents());
        }
        Component where = mine ? text("diary.your_shop") : shop == null ? Neighbours.storeName(v, e.shop()).orElseGet(() -> text("diary.a_shop"))
                : shop.customName != null ? Component.literal(shop.customName)
                : ShopService.companyOf(world, shop).<Component>map(c -> Component.literal(c.name()))
                .orElseGet(() -> Component.translatable("busybusiness.shop.name", shop.ownerName));
        Component good = ShopService.item(e.good()).getDescription();
        return new DiaryPayload.Line(e.time(), e.good(), e.kind() == Diary.Kind.BOUGHT
                ? text("diary.bought", where, e.units(), good) : text("diary." + kind, where, good), e.cents());
    }

    /** A day of this village has just closed: whoever followed someone in it can read the whole page. */
    static void dayClosed(ServerLevel level, ShopWorld.VillageEntry v) {
        for (Diary d : v.village.diaries()) {
            if (d.day() != v.village.day()) continue;
            var player = level.getServer().getPlayerList().getPlayer(d.follower());
            if (player != null) player.sendSystemMessage(text("diary_ready", name(level, v, d.villager())));
        }
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("busybusiness.magnifier." + key, args);
    }
}
