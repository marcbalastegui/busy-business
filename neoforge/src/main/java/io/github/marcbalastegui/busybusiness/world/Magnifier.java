package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.StationBlock;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.block.StoreroomMenu;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.network.LinkPayload;
import io.github.marcbalastegui.busybusiness.network.MagnifierPayload;
import io.github.marcbalastegui.busybusiness.network.MagnifierPayload.Card;
import io.github.marcbalastegui.busybusiness.network.MagnifierPayload.Row;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The analyst's magnifier (DESIGN.md 5): held in either hand, it shows what is normally hidden. What the player
 * looks at gets a full card (a villager, the counter, the storeroom, a producer, the carter); the villagers near by
 * who think something of the player's shop, a small one with their face. With the magnifier in the other hand, using a
 * storeroom or a counter draws a green line between them.
 * <p>
 * Everything is worked out here, on the server, and sent ready to be drawn ({@code client.MagnifierView}). The
 * figures of a shop are only for its owner.
 */
public final class Magnifier {
    private Magnifier() {}

    /** How often the cards are worked out, in ticks. They are only sent when they change. */
    private static final int EVERY = 5;
    /** Things further than this are too far to look at. */
    private static final double REACH = 20;
    /** Villagers this near show their small card. */
    private static final double NEARBY = 12;

    /** The colours of the design, on paper. */
    private static final int GOOD = 0x1D6B2D;
    private static final int WARN = 0x8A5A10;
    private static final int BAD = 0x8A2020;
    private static final int FAINT = 0x8A7A5A;

    /** What each player was last sent. */
    private static final Map<UUID, MagnifierPayload> SENT = new HashMap<>();

    public static boolean holds(Player player) {
        return isLens(player.getMainHandItem()) || isLens(player.getOffhandItem());
    }

    /** Either magnifier: the normal one or the exclusive. */
    static boolean isLens(net.minecraft.world.item.ItemStack stack) {
        return stack.is(ModContent.MAGNIFIER.get()) || stack.is(ModContent.EXCLUSIVE_MAGNIFIER.get());
    }

    /** Whether the player holds the exclusive magnifier, which also shows what is "premium" (DESIGN.md 5). */
    static boolean holdsExclusive(Player player) {
        return player.getMainHandItem().is(ModContent.EXCLUSIVE_MAGNIFIER.get())
                || player.getOffhandItem().is(ModContent.EXCLUSIVE_MAGNIFIER.get());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % EVERY != 0) return;
        if (!holds(player)) {
            SENT.remove(player.getUUID()); // the player's side stops drawing by itself
            return;
        }
        if (player.tickCount % (4 * EVERY) == 0) line(player);
        MagnifierPayload now = new MagnifierPayload(cards(player));
        if (now.equals(SENT.put(player.getUUID(), now))) return;
        PacketDistributor.sendToPlayer(player, now);
    }

    /** Just looking at a storeroom, a counter or a till draws the green line (Marc, 27 Dec: it took a click nobody guessed). */
    private static void line(ServerPlayer player) {
        if (!(lookingAt(player) instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK) return;
        Block block = player.serverLevel().getBlockState(b.getBlockPos()).getBlock();
        if (block != ModContent.STOREROOM.get() && block != ModContent.COUNTER.get() && block != ModContent.TILL.get()) return;
        LinkPayload link = link(player, b.getBlockPos());
        if (link != null) PacketDistributor.sendToPlayer(player, link);
    }

    /** What this player sees through the magnifier now. */
    public static List<Card> cards(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        List<Card> out = new ArrayList<>();
        HitResult hit = lookingAt(player);
        Entity aimed = hit instanceof EntityHitResult e ? e.getEntity() : null;
        if (aimed instanceof Villager v) {
            out.add(villager(level, world, player, v));
        } else if (aimed != null) {
            Card c = carter(world, player, aimed);
            if (c != null) out.add(c);
        } else if (hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
            Card c = block(level, world, player, b.getBlockPos());
            if (c != null) out.add(c);
        }
        for (Villager v : level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(NEARBY))) {
            if (v == aimed || v.isBaby() || !player.hasLineOfSight(v)) continue;
            ShopWorld.VillageEntry village = knownVillage(world, v);
            if (village == null) continue;
            String mark = holdsExclusive(player) ? crimeMark(village, v) : "";
            String face = !mark.isEmpty() ? mark : face(opinion(world, village, player, v).orElse(0.0));
            if (!face.isEmpty()) {
                out.add(new Card(v.getId(), BlockPos.ZERO, Component.empty(), List.of(row(face, Component.empty()))));
            }
        }
        return out;
    }

    /** The villager, carter or block the player looks at: whatever comes first. */
    private static HitResult lookingAt(ServerPlayer player) {
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getLookAngle().scale(REACH));
        BlockHitResult block = player.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) to = block.getLocation();
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, from, to, new AABB(from, to).inflate(1),
                e -> e.isPickable() && !e.isSpectator() && !e.isInvisible(), from.distanceToSqr(to));
        return entity != null ? entity : block;
    }

    // ---------------------------------------------------------------- villagers and producers

    private static Card villager(ServerLevel level, ShopWorld world, ServerPlayer player, Villager mc) {
        List<Row> rows = new ArrayList<>();
        ShopWorld.VillageEntry v = mc.isBaby() ? null : AgencyService.villageOf(level, world, mc).orElse(null);
        if (v != null) ShopService.meetVillager(level, v, mc);
        var known = v == null ? Optional.<io.github.marcbalastegui.busybusiness.core.village.Villager>empty()
                : v.village.villager(mc.getUUID());
        if (known.isPresent()) {
            rows.add(new Row("purse", List.of("minecraft:emerald"),
                    Component.literal(Money.format(known.get().purse()))));
            List<String> lacks = v.village.lacks(mc.getUUID());
            rows.add(lacks.isEmpty() ? row("needs", text("needs_nothing").withColor(FAINT))
                    : new Row("needs", lacks, Component.empty()));
            if (nearestShop(world, v, player, mc.blockPosition()).isPresent()) {
                rows.add(opinion(world, v, player, mc).map(Magnifier::opinionRow)
                        .orElseGet(() -> row("customers", text("opinion.unknown").withColor(FAINT))));
            }
            var company = v.producers.companies().stream()
                    .filter(c -> c.type().professionId().equals(known.get().profession().id())).findFirst();
            company.ifPresent(c -> rows.add(row("", ProducerBuildings.name(c))));
            if (Neighbours.isTeen(v, mc.getUUID())) rows.add(row("", text("teen")));
            if (Workers.isCarrier(v, mc.getUUID())) rows.add(row("cart", text("carrier")));
            produce(v, player, company.map(ProducerCompany::id).orElse(mc.getUUID()), rows);
            // Only the exclusive magnifier sees thieves and cheats (DESIGN.md 6, "Delitos"); a click catches them.
            if (holdsExclusive(player)) {
                if (v.life != null && v.life.justice().isThief(mc.getUUID())) {
                    rows.add(row("thief", text("thief").withColor(BAD)));
                }
                if (v.suppliers.isCheating(mc.getUUID())) rows.add(row("cheat", text("cheat").withColor(BAD)));
            }
        } else if (!mc.isBaby()) {
            rows.add(row("", text("no_village").withColor(FAINT)));
        }
        return new Card(mc.getId(), BlockPos.ZERO, Neighbours.nameAndTrade(v, mc), rows);
    }

    /** What this producer makes a day, what is left to promise, and what it brings to the player's company. */
    private static void produce(ShopWorld.VillageEntry v, ServerPlayer player, UUID producer, List<Row> rows) {
        UUID mine = v.agency == null ? null : v.agency.companyOf(player.getUUID()).map(c -> c.id()).orElse(null);
        for (Good g : BusyBusiness.CATALOG.goods()) {
            double offered = v.suppliers.offeredCapacity(producer, g.id());
            if (offered < Suppliers.MIN_DAILY_UNITS - 1e-9) continue;
            rows.add(new Row("", List.of(g.id()), text("makes", aDay(offered),
                    aDay(v.suppliers.freeCapacity(producer, g.id())))));
            double bought = v.suppliers.contracts().stream().filter(c -> c.isRunning() && c.buyer().equals(mine)
                            && c.producer().equals(producer) && c.goodId().equals(g.id()))
                    .mapToDouble(SupplyContract::dailyUnits).sum();
            if (bought > 0) rows.add(row("cart", text("contract", aDay(bought)).withColor(GOOD)));
        }
        // Only the exclusive magnifier sees whether a producer keeps their word.
        if (holdsExclusive(player)) {
            rows.add(row("", text("reliability", Math.round(v.suppliers.reliability(producer) * 100))));
        }
    }

    /** Units a day with one decimal at most. */
    private static String aDay(double units) { return SupplyService.units(Math.round(units * 10) / 10.0); }

    /** The village that has this villager in its books, without opening new books. */
    private static ShopWorld.VillageEntry knownVillage(ShopWorld world, Villager mc) {
        return world.villages.values().stream().filter(v -> v.village.villager(mc.getUUID()).isPresent())
                .findFirst().orElse(null);
    }

    /** The player's shop in this village that is nearest to here. */
    private static Optional<ShopWorld.ShopEntry> nearestShop(ShopWorld world, ShopWorld.VillageEntry v,
                                                             ServerPlayer player, BlockPos at) {
        return world.shops.values().stream()
                .filter(s -> s.shop != null && v.bell.equals(s.bell) && player.getUUID().equals(s.owner))
                .min(Comparator.comparingDouble(s -> s.counter.distSqr(at)));
    }

    /** What the villager thinks of the player's nearest shop; empty without a shop, or if they never dealt with it. */
    private static Optional<Double> opinion(ShopWorld world, ShopWorld.VillageEntry v, ServerPlayer player,
                                            Villager mc) {
        return nearestShop(world, v, player, mc.blockPosition()).flatMap(s -> v.village.villager(mc.getUUID())
                .map(x -> x.opinions().get(s.shop.id())));
    }

    private static Row opinionRow(double opinion) {
        String face = face(opinion);
        return switch (face) {
            case "opinion_regular" -> row(face, text("opinion.regular").withColor(GOOD));
            case "opinion_wary" -> row(face, text("opinion.wary").withColor(WARN));
            case "opinion_boycott" -> row(face, text("opinion.boycott").withColor(BAD));
            default -> row("customers", text("opinion.neutral"));
        };
    }

    /** "thief" or "cheat" for one the exclusive magnifier marks, or "". */
    private static String crimeMark(ShopWorld.VillageEntry v, Villager mc) {
        if (v.life != null && v.life.justice().isThief(mc.getUUID())) return "thief";
        return v.suppliers.isCheating(mc.getUUID()) ? "cheat" : "";
    }

    /** The face for an opinion that changes how they buy, or "". */
    private static String face(double opinion) {
        if (opinion <= BusyBusiness.TUNING.boycottOpinion()) return "opinion_boycott";
        if (opinion <= BusyBusiness.TUNING.distrustOpinion()) return "opinion_wary";
        return opinion >= BusyBusiness.TUNING.regularOpinion() ? "opinion_regular" : "";
    }

    // ---------------------------------------------------------------- blocks

    private static Card block(ServerLevel level, ShopWorld world, ServerPlayer player, BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        if (block == ModContent.COUNTER.get()) {
            ShopWorld.ShopEntry s = world.shops.get(pos);
            return s == null ? null : counter(world, player, s);
        }
        if (block == ModContent.STOREROOM.get()) return storeroom(level, world, player, pos);
        if (block instanceof StationBlock station) {
            return ShopService.villageNear(level, pos).filter(v -> v.bell.closerThan(pos, ShopService.radius(v)))
                    .flatMap(v -> v.producers.ofType(station.typeId()).map(c -> company(v, player, c, pos)))
                    .orElse(null);
        }
        return null;
    }

    private static Card company(ShopWorld.VillageEntry v, ServerPlayer player, ProducerCompany c, BlockPos pos) {
        List<Row> rows = new ArrayList<>();
        rows.add(row("customers", text("workers", v.producers.workers(c).size())));
        produce(v, player, c.id(), rows);
        return new Card(-1, pos.immutable(), ProducerBuildings.name(c), rows);
    }

    private static Card counter(ShopWorld world, ServerPlayer player, ShopWorld.ShopEntry s) {
        Component title = s.customName != null ? Component.literal(s.customName)
                : ShopService.companyOf(world, s).<Component>map(c -> Component.literal(c.name()))
                .orElseGet(() -> Component.translatable("busybusiness.shop.name", s.ownerName));
        ShopWorld.VillageEntry v = s.bell == null ? null : world.villages.get(s.bell);
        List<Row> rows = new ArrayList<>();
        if (s.shop == null || v == null) {
            rows.add(row("", text("not_open").withColor(FAINT)));
            return new Card(-1, s.counter, title, rows);
        }
        if (player.getUUID().equals(s.owner)) {
            rows.add(row("sales", text("sold",
                    s.shop.today().unitsSold().values().stream().mapToInt(Integer::intValue).sum())));
            rows.add(row("customers", text("customers", s.shop.today().customers())));
            rows.add(row("presence", s.shop.isStaffed() ? text("staffed").withColor(GOOD)
                    : text("presence", ShopService.presencePercent(s))));
            rows.add(row("reach", s.shop.hasPremises() ? text("reach", Math.round(s.shop.reach() * 100))
                    : text("no_premises").withColor(BAD)));
        }
        long reputation = Math.round(v.village.reputationOf(s.shop.id()));
        rows.add(row("reputation", text("reputation", (reputation > 0 ? "+" : "") + reputation)
                .withColor(reputation > 0 ? GOOD : reputation < 0 ? BAD : FAINT)));
        return new Card(-1, s.counter, title, rows);
    }

    private static Card storeroom(ServerLevel level, ShopWorld world, ServerPlayer player, BlockPos pos) {
        ShopWorld.ShopEntry s = ShopService.shopNear(world, pos).orElse(null);
        Component title = Component.translatable("block.busybusiness.storeroom");
        if (s == null || s.shop == null) {
            return new Card(-1, pos.immutable(), title, List.of(row("", text("no_shop").withColor(BAD)),
                    row("", text("too_far", ShopService.SHOP_RADIUS).withColor(FAINT))));
        }
        if (!player.getUUID().equals(s.owner)) return null;
        int[] units = byAge(level, world, s, pos);
        List<Row> rows = new ArrayList<>();
        if (units[0] > 0 || units[1] + units[2] == 0) rows.add(row("fresh", text("fresh", units[0])));
        if (units[1] > 0) rows.add(row("soon", text("soon", units[1]).withColor(WARN)));
        if (units[2] > 0) rows.add(row("today", text("today", units[2]).withColor(BAD)));
        rows.add(nextDelivery(level, world, s));
        // What they have not the licence for is not on sale, however much of it there is.
        List<String> not = s.shop.storedGoods().stream().filter(g -> s.shop.stockOf(g) > 0 && !s.shop.covers(BusyBusiness.CATALOG.good(g).sector())).sorted().toList();
        if (!not.isEmpty()) rows.add(new Row("", not, text("no_licence").withColor(BAD)));
        // Nor what has no price.
        List<String> free = s.shop.storedGoods().stream().filter(g -> s.shop.stockOf(g) > 0 && !not.contains(g) && !s.shop.prices().containsKey(g)).sorted().toList();
        if (!free.isEmpty()) rows.add(new Row("", free, text("no_price").withColor(BAD)));
        return new Card(-1, pos.immutable(), title, rows);
    }

    /**
     * Units of goods in this storeroom: those that keep, go off soon and go off tonight. The counter sells the oldest
     * first from the first storeroom, so what lies in those before this one is older (see ShopService.freshness,
     * which also tidies them up: just looking must not).
     */
    private static int[] byAge(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s, BlockPos pos) {
        int[] out = new int[3];
        Map<String, Integer> before = new HashMap<>();
        for (StoreroomBlockEntity room : ShopService.storeroomsOf(level, world, s)) {
            boolean here = room.getBlockPos().equals(pos);
            for (int i = 0; i < room.getContainerSize(); i++) {
                ItemStack stack = room.getItem(i);
                if (stack.isEmpty()) continue;
                String good = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                if (BusyBusiness.CATALOG.goods().stream().noneMatch(g -> g.id().equals(good))) continue;
                int from = before.getOrDefault(good, 0);
                int to = from + stack.getCount();
                before.put(good, to);
                if (!here) continue;
                int life = BusyBusiness.CATALOG.shelfLife(good);
                int at = 0;
                for (var b : s.shop.batchesOf(good, life)) {
                    int n = Math.min(to, at + b.units()) - Math.max(from, at);
                    at += b.units();
                    if (n > 0) out[age(b.daysLeft(), life)] += n;
                }
                // What the player has just put in is not in the books yet: it counts from today.
                int fresh = to - Math.max(from, at);
                if (fresh > 0) out[age(life <= 0 ? -1 : life - 1, life)] += fresh;
            }
            if (here) break;
        }
        return out;
    }

    /** Where in {@link #byAge} a good with these days left goes. */
    private static int age(int daysLeft, int life) {
        return daysLeft < 0 ? 0 : daysLeft == 0 ? 2 : StoreroomMenu.goesOffSoon(daysLeft, life) ? 1 : 0;
    }

    // ---------------------------------------------------------------- deliveries

    /** What is on the cart now, or what the contracts bring at the next dawn and in how long. */
    private static Row nextDelivery(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s) {
        if (!s.onCart.isEmpty()) {
            return new Row("cart", List.copyOf(s.onCart.keySet()), text("on_the_way").withColor(GOOD));
        }
        ShopWorld.VillageEntry v = s.bell == null ? null : world.villages.get(s.bell);
        Set<String> goods = new LinkedHashSet<>();
        if (v != null) {
            int next = ShopService.today(v); // the coming dawn is this day's, see ShopService.liveDays
            for (SupplyContract c : v.suppliers.contracts()) {
                if (c.status() == SupplyContract.Status.ACTIVE && c.shop() == s.shop && c.startDay() < next
                        && next <= c.endDay()) goods.add(c.goodId());
            }
        }
        if (goods.isEmpty()) return row("cart", text("no_delivery").withColor(FAINT));
        long left = 24000 - Math.floorMod(level.getDayTime(), 24000L);
        return new Row("cart", List.copyOf(goods), text("in_hours", (left + 999) / 1000));
    }

    /** The carter or one of his mules: what he brings and from whom. */
    private static Card carter(ShopWorld world, ServerPlayer player, Entity e) {
        BlockPos counter = Carters.bringingTo(e);
        ShopWorld.ShopEntry s = counter == null ? null : world.shops.get(counter);
        if (s == null) return null;
        List<Row> rows = new ArrayList<>();
        if (!player.getUUID().equals(s.owner)) {
            rows.add(row("cart", Component.translatable("busybusiness.shop.name", s.ownerName)));
        } else if (s.onCart.isEmpty()) {
            rows.add(row("cart", text("unloaded").withColor(FAINT)));
        } else {
            s.onCart.forEach((good, n) -> rows.add(new Row("cart", List.of(good), Component.literal("x" + n))));
            ShopWorld.VillageEntry v = s.bell == null ? null : world.villages.get(s.bell);
            if (v != null) {
                v.suppliers.contracts().stream()
                        .filter(c -> c.isRunning() && c.shop() == s.shop && s.onCart.containsKey(c.goodId()))
                        .map(SupplyContract::producer).distinct()
                        .forEach(p -> rows.add(row("customers", SupplyService.named(v, p))));
            }
        }
        return new Card(e.getId(), BlockPos.ZERO, Component.translatable("busybusiness.carter.name"), rows);
    }

    // ---------------------------------------------------------------- the green line

    /**
     * With the magnifier in the other hand, using a storeroom shows which counter it serves, and a counter or till,
     * its storerooms, instead of opening them.
     */
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!isLens(event.getEntity().getOffhandItem())) return;
        Block block = event.getLevel().getBlockState(event.getPos()).getBlock();
        boolean storeroom = block == ModContent.STOREROOM.get();
        if (!storeroom && block != ModContent.COUNTER.get() && block != ModContent.TILL.get()) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)) return;
        LinkPayload link = link(player, event.getPos());
        if (link != null) PacketDistributor.sendToPlayer(player, link);
        else player.displayClientMessage(text(storeroom ? "link.no_shop" : "link.no_storeroom", ShopService.SHOP_RADIUS), true);
    }

    /** The counter and the storerooms this block goes with, or null if there are none of the player's. */
    public static LinkPayload link(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry s = ShopService.shopNear(world, pos).orElse(null);
        if (s == null || !player.getUUID().equals(s.owner)) return null;
        List<BlockPos> rooms = level.getBlockState(pos).is(ModContent.STOREROOM.get()) ? List.of(pos.immutable())
                : ShopService.storeroomsOf(level, world, s).stream().map(r -> r.getBlockPos().immutable()).toList();
        return rooms.isEmpty() ? null : new LinkPayload(s.counter, rooms);
    }

    private static Row row(String icon, Component text) { return new Row(icon, List.of(), text); }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("busybusiness.magnifier." + key, args);
    }
}
