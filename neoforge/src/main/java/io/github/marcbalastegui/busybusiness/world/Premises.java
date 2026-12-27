package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.LocalStore;
import io.github.marcbalastegui.busybusiness.core.life.Stores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Businesses of the village with a building of their own (Marc, 26 Dec: ordinary shops, with a storeroom and a till, as
 * if we opened one, and restaurants): the grocery, which is the village's food store behind a real counter instead of a
 * stall in the market, and the eating house ({@link Diners}). Each goes up on free ground by a street, when the village is
 * big enough. The goods, the prices and the money are those of the store ({@link LocalStore}). The figures are a proposal.
 */
public final class Premises {
    private Premises() {}

    static final String GROCERY = "busybusiness:grocery", EATERY = "busybusiness:eatery";
    /** Blocks across, over the ground and from the street to the back, and where along the front the door is. */
    private static final int[] GROCERY_SIZE = {13, 9, 11, 6}, EATERY_SIZE = {14, 9, 11, 5};
    /** The adults a village has before the grocer leaves the stall for a shop. */
    private static final int GROCERY_FROM = 8;
    private static final int EVERY = 100;

    /**
     * Where a store sells: the keeper's place, the three blocks of the counter, the way it looks and where the customers
     * stand, the first in the middle. {@code out} is the street before the door, or null at a stall.
     */
    record Stand(BlockPos spot, List<BlockPos> counter, Direction front, List<BlockPos> queue, BlockPos out) {}

    static BoundingBox box(Town.Place p, boolean grocery) {
        int[] s = grocery ? GROCERY_SIZE : EATERY_SIZE;
        return p.box(s[0], s[1], s[2]);
    }

    /** Where this store sells now; empty if it has nowhere. */
    static Optional<Stand> standOf(ShopWorld.VillageEntry v, LocalStore s) {
        Town.Place p = placeOf(v, s);
        if (p != null && p.design() != null) {
            return Optional.of(new Stand(p.spot("keeper", 0, 0, 0), three(p, "counter"), p.facing("counter", Direction.NORTH),
                    three(p, "queue"), p.at(p.design().spots().get("door")[0], 0, -1)));
        }
        if (s.isEatery()) return Optional.empty();
        var stall = Market.stallOf(v, s.id());
        if (stall.isEmpty()) return Optional.empty();
        int i = stall.getAsInt();
        return Optional.of(new Stand(v.market.stall(i), List.of(v.market.counter(i, 0), v.market.counter(i, 1), v.market.counter(i, 2)),
                v.market.aisle(i), v.market.queue(i), null));
    }

    private static List<BlockPos> three(Town.Place p, String name) {
        return List.of(p.spot(name + 0, 0, 0, 0), p.spot(name + 1, 0, 0, 0), p.spot(name + 2, 0, 0, 0));
    }

    /** The building of this store, or null: the grocery is of the first food store there is. */
    private static Town.Place placeOf(ShopWorld.VillageEntry v, LocalStore s) {
        if (s.isEatery()) return v.town.eatery;
        return v.town.grocery != null && grocery(v).filter(x -> x == s).isPresent() ? v.town.grocery : null;
    }

    private static Optional<LocalStore> grocery(ShopWorld.VillageEntry v) {
        return v.life.stores().all().stream().filter(s -> s.sector().equals(DefaultCatalog.FOOD)).findFirst();
    }

    static boolean has(ShopWorld.VillageEntry v, LocalStore s) { return placeOf(v, s) != null; }

    // ---------------------------------------------------------------- they go up

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || level.players().stream().noneMatch(p -> !p.isSpectator()
                    && p.blockPosition().closerThan(v.bell, 64))) continue;
            if (!v.town.casks && Neighbours.inView(level, v.bell, 48)) casks(level, v);
            // One at a time, once a day, and after the town hall has had its choice of the ground.
            int today = ShopService.today(v);
            if (Market.automatic && v.town.hasHall() && v.town.premisesTried != today && Neighbours.inView(level, v.bell, 48)) {
                if (missing(v, true) && v.town.groceryTried != today) {
                    v.town.groceryTried = today;
                    build(level, v, true);
                } else {
                    v.town.premisesTried = today;
                    if (missing(v, false)) build(level, v, false);
                }
            } else if (Market.automatic && v.town.hasHall() && v.town.refuge == null && v.town.refugeTried != today && Neighbours.inView(level, v.bell, 48)) {
                v.town.refugeTried = today;
                Refuge.build(level, v);
            }
            open(level, v);
            if (v.life.stores().all().stream().noneMatch(s -> StoreTrade.isBusy(s.id())) && v.life.stores().cookAgain(today)) world.setDirty();
        }
    }

    /**
     * The barrels of the shops and the tavern, in a village from before they were only for show: whoever had taken one for a
     * fisherman's looks for something else (Marc, 27 Dec). One with something in it is left alone.
     */
    static void casks(ServerLevel level, ShopWorld.VillageEntry v) {
        v.town.casks = true;
        List<BoundingBox> boxes = new ArrayList<>();
        if (v.town.grocery != null) boxes.add(box(v.town.grocery, true));
        if (v.town.eatery != null) boxes.add(box(v.town.eatery, false));
        if (v.town.hasTavern()) boxes.add(v.town.tavernBox());
        for (BoundingBox b : boxes) {
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                if (!level.isLoaded(p)) {
                    v.town.casks = false; // another time
                    continue;
                }
                var s = level.getBlockState(p);
                if (!s.is(Blocks.BARREL) || !(level.getBlockEntity(p) instanceof net.minecraft.world.Container c) || !c.isEmpty()) continue;
                level.setBlock(p, ModContent.CASK.get().defaultBlockState().setValue(net.minecraft.world.level.block.DirectionalBlock.FACING,
                        s.getValue(net.minecraft.world.level.block.BarrelBlock.FACING)), Block.UPDATE_ALL);
            }
        }
    }

    private static boolean missing(ShopWorld.VillageEntry v, boolean grocery) {
        return (grocery ? v.town.grocery : v.town.eatery) == null
                && v.village.villagers().size() >= (grocery ? GROCERY_FROM : Stores.EATERY_FROM);
    }

    /** The eating house opens as soon as somebody can keep it; if it closes, whoever has the savings opens it again. */
    private static void open(ServerLevel level, ShopWorld.VillageEntry v) {
        int today = ShopService.today(v);
        if (v.town.eatery == null || v.town.eateryAsked == today || v.life.stores().eatery().isPresent()
                || v.life.stores().all().stream().anyMatch(s -> StoreTrade.isBusy(s.id()))) return;
        v.town.eateryAsked = today;
        Neighbours.prepare(level, v);
        if (v.life.openEatery(today, !v.town.eateryOpened, new Random(level.getSeed() ^ v.bell.asLong() * 43 ^ today)).isEmpty()) return;
        v.town.eateryOpened = true;
        ShopWorld.get(level).setDirty();
    }

    /** Puts up those the village lacks, whatever its size, and opens them. Returns where each one is. */
    public static List<Component> buildAll(ServerLevel level, ShopWorld.VillageEntry v) {
        List<Component> out = new ArrayList<>();
        for (boolean grocery : new boolean[] {true, false}) {
            Town.Place p = grocery ? v.town.grocery : v.town.eatery;
            if (p == null) p = build(level, v, grocery).orElse(null);
            Component name = Component.translatable(grocery ? "busybusiness.premises.grocery" : "busybusiness.premises.eatery");
            out.add(p == null ? Component.translatable("commands.busybusiness.shops.no", name)
                    : Component.translatable("commands.busybusiness.shops.at", name, doorOf(p).toShortString()));
        }
        Component refuge = Component.translatable("busybusiness.refuge.name");
        out.add(Refuge.build(level, v).<Component>map(p -> Component.translatable("commands.busybusiness.shops.at", refuge, doorOf(p).toShortString()))
                .orElse(Component.translatable("commands.busybusiness.shops.no", refuge)));
        Component hospital = Component.translatable("busybusiness.hospital.name");
        out.add(Infirmary.build(level, v).<Component>map(p -> Component.translatable("commands.busybusiness.shops.at", hospital, p.toShortString()))
                .orElse(Component.translatable("commands.busybusiness.shops.no", hospital)));
        v.town.eateryAsked = Integer.MIN_VALUE;
        open(level, v);
        Neighbours.look(level, v);
        return out;
    }

    private static BlockPos doorOf(Town.Place p) { return p.spot("door", 0, 0, 0); }

    /** Before the door of the grocery or of the eating house, or null. For the game tests. */
    public static BlockPos door(ShopWorld.VillageEntry v, boolean grocery) {
        Town.Place p = grocery ? v.town.grocery : v.town.eatery;
        return p == null ? null : doorOf(p);
    }

    private static Optional<Town.Place> build(ServerLevel level, ShopWorld.VillageEntry v, boolean grocery) {
        String id = TownDesign.idFor(grocery ? GROCERY : EATERY, v.life.culture());
        TownDesign d = TownDesign.of(id);
        if (d == null) return Optional.empty();
        int[] s = grocery ? GROCERY_SIZE : EATERY_SIZE;
        var found = BuildingSite.byTheStreet(level, v.bell, s[0], s[2], s[1], s[3], ProducerBuildings.taken(level, v));
        if (found.isEmpty()) return Optional.empty();
        BuildingSite.Site site = found.get();
        BuildingSite.prepare(level, site, s[1]);
        Town.Place p = new Town.Place(StructureTemplate.getZeroPositionWithTransform(site.corner(), Mirror.NONE, site.rotation(), s[0], s[2]),
                site.rotation(), id);
        d.furnish(level, p, v.life.culture());
        BuildingSite.freeTrapped(level, box(p, grocery));
        if (grocery) v.town.grocery = p;
        else v.town.eatery = p;
        path(level, p, s[3]);
        Town.write(level, p.spot("sign", 0, 0, 0), Component.empty(),
                Component.translatable(grocery ? "busybusiness.premises.grocery" : "busybusiness.premises.eatery"));
        ShopWorld.get(level).setDirty();
        return Optional.of(p);
    }

    /** From the door to the street, if it is only a few steps. */
    static void path(ServerLevel level, Town.Place p, int door) {
        List<BlockPos> way = new ArrayList<>();
        for (int out = 1; out <= BuildingSite.TO_THE_STREET; out++) {
            BlockPos at = BuildingSite.surface(level, p.at(door, 0, -out));
            if (BuildingSite.isStreet(level, at)) {
                for (BlockPos g : way) {
                    level.setBlock(g, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); // the grass on it
                    level.setBlock(g.below(), Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL);
                }
                return;
            }
            way.add(at);
        }
    }

    // ---------------------------------------------------------------- a player at the counter, the till or the storeroom

    /** The blocks of a shop in there are the neighbour's. False if this is no premises of the village. */
    public static boolean use(ServerLevel level, BlockPos pos, ServerPlayer player) {
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (v.life == null || !v.town.isPremises(pos)) continue;
            LocalStore s = v.life.stores().all().stream().filter(x -> placeOf(v, x) != null && box(placeOf(v, x), !x.isEatery()).isInside(pos))
                    .findFirst().orElse(null);
            if (s == null || s.isForSale()) {
                player.displayClientMessage(Component.translatable("busybusiness.premises.empty"), true);
                return true;
            }
            var state = level.getBlockState(pos);
            Component name = Neighbours.nameOf(v, s);
            if (state.is(ModContent.TILL.get())) {
                player.displayClientMessage(Component.translatable("busybusiness.premises.till", name, Money.format(s.shop().till())), true);
            } else if (state.is(ModContent.STOREROOM.get())) {
                MutableComponent goods = Component.empty();
                boolean any = false;
                for (String g : s.shop().storedGoods().stream().sorted().toList()) {
                    if (s.shop().stockOf(g) == 0) continue;
                    if (any) goods.append(", ");
                    goods.append(s.shop().stockOf(g) + " ").append(ShopService.item(g).getDescription());
                    any = true;
                }
                player.displayClientMessage(any ? Component.translatable("busybusiness.premises.storeroom", name, goods)
                        : Component.translatable("busybusiness.premises.nothing", name), true);
            } else if (Pillagers.occupied(v)) {
                player.displayClientMessage(Component.translatable("busybusiness.raid.closed"), true);
            } else if (level.getEntity(s.keeper()) instanceof Villager mc && Neighbours.serves(level, v, s, mc)) {
                StoreTrade.open(level, v, s, mc, player);
            } else {
                player.displayClientMessage(Component.translatable("busybusiness.premises.closed", name), true);
            }
            return true;
        }
        return false;
    }
}
