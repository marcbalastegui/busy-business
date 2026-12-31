package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTrade;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTuning;
import io.github.marcbalastegui.busybusiness.core.tribe.Ware;
import io.github.marcbalastegui.busybusiness.core.tribe.Wish;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.network.BarterActionPayload;
import io.github.marcbalastegui.busybusiness.network.BarterPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The people of the trees and their barter (Marc, 27 Dec): by day one of them waits at the post, and whoever brings
 * something they want is shown what they would give for it. There is not one emerald in it (T2) nor any other shop (T1):
 * the rest of them do not trade at all. What it is all worth is for the core's {@link TribeTrade}.
 */
public final class Tribe {
    private Tribe() {}

    /** When there is somebody at the post, in ticks of the day (as the stores); and how far one can barter from. */
    private static final int OPENS = 1000, CLOSES = 11000, REACH = 8;
    /** Seconds the trader may take to get there before being put there. */
    private static final int LOST_SECONDS = 90;

    /** Who is at the post, or on the way. */
    private static final class Duty {
        final ServerLevel level;
        final UUID who;
        final BlockPos spot, look;
        int walking;
        boolean there;

        Duty(ServerLevel level, UUID who, BlockPos spot, BlockPos look) {
            this.level = level;
            this.who = who;
            this.spot = spot;
            this.look = look;
        }
    }

    /** By the village's bell. */
    private static final Map<BlockPos, Duty> DUTIES = new HashMap<>();

    static boolean is(ShopWorld.VillageEntry v) { return v.life != null && v.life.isTribe(); }

    /** Their barter; null in any other village. */
    public static TribeTrade tradeOf(ShopWorld.VillageEntry v) {
        if (!is(v)) return null;
        if (v.barter == null) v.barter = new TribeTrade(TribeTuning.defaults(), Wish.defaults(), Ware.defaults());
        return v.barter;
    }

    static TribeTrade restore(TribeTrade.State s) { return TribeTrade.restore(TribeTuning.defaults(), Wish.defaults(), Ware.defaults(), s); }

    /** A day has gone by in the village. */
    static void nextDay(ShopWorld.VillageEntry v) {
        TribeTrade t = tradeOf(v);
        if (t != null) t.nextDay();
        Poles.nextDay(v);
    }

    public static void clear() { DUTIES.clear(); }

    // ---------------------------------------------------------------- at the post

    /** Each second: whose turn it is goes to the post, and stays till the evening. */
    static void tick(ServerLevel level, ShopWorld world) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        DUTIES.entrySet().removeIf(e -> {
            Duty d = e.getValue();
            if (d.level != level) return false;
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            Villager mc = level.getEntity(d.who) instanceof Villager x && x.isAlive() ? x : null;
            if (v != null && mc != null && isOpen(v, time)) return false;
            CustomerVisits.release(mc);
            return true;
        });
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (!is(v) || !level.isLoaded(v.bell) || !isOpen(v, time)) continue;
            Duty d = DUTIES.get(v.bell);
            if (d == null) {
                Town.Place post = TownPlan.place(level, v.bell, "barter").orElse(null);
                Villager mc = trader(level, v).orElse(null);
                if (post == null || mc == null) continue;
                BlockPos spot = post.spot("trader", 0, 0, 0);
                if (!level.isLoaded(spot)) continue;
                d = new Duty(level, mc.getUUID(), spot, spot.relative(post.facing("trader", Direction.SOUTH), 2).above());
                DUTIES.put(v.bell, d);
            }
            if (!(level.getEntity(d.who) instanceof Villager mc) || mc.isSleeping() || mc.isPassenger()) continue;
            d.there = mc.position().distanceToSqr(Vec3.atBottomCenterOf(d.spot)) < 1.5;
            d.walking = d.there ? 0 : d.walking + 1;
            if (d.walking > LOST_SECONDS && CustomerVisits.standable(level, d.spot) != null) {
                mc.moveTo(Vec3.atBottomCenterOf(d.spot));
                d.walking = 0;
            }
        }
    }

    private static boolean isOpen(ShopWorld.VillageEntry v, long time) { return time >= OPENS && time < CLOSES && !Pillagers.occupied(v); }

    /** Always the same one while they live there: a grown-up, whoever it is. */
    private static Optional<Villager> trader(ServerLevel level, ShopWorld.VillageEntry v) {
        return v.life.people().stream().filter(p -> !p.isChild() && !v.life.isTeen(p)).map(Person::id).sorted(Comparator.naturalOrder())
                .map(level::getEntity).filter(Villager.class::isInstance).map(Villager.class::cast).filter(mc -> mc.isAlive() && !mc.isBaby()).findFirst();
    }

    /** Every tick: they keep to their place, unless something scares them away. */
    static void steer(ServerLevel level) {
        for (Duty d : DUTIES.values()) {
            if (d.level != level || !(level.getEntity(d.who) instanceof Villager mc) || mc.isSleeping() || mc.isPassenger()) continue;
            var brain = mc.getBrain();
            if (brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID) || Hazards.isFleeing(d.who)) continue;
            CustomerVisits.hold(mc, d.spot, d.look);
        }
    }

    /** Whether they have the post to be at now; and whether they are there. */
    static boolean hasPost(UUID id) { return DUTIES.values().stream().anyMatch(d -> d.who.equals(id)); }

    static boolean isAtThePost(UUID id) { return DUTIES.values().stream().anyMatch(d -> d.there && d.who.equals(id)); }

    /** Who is at the post of this village now (for the game tests too). */
    public static Optional<Villager> atThePost(ServerLevel level, BlockPos bell) {
        Duty d = DUTIES.get(bell);
        return d != null && d.there && d.level == level && level.getEntity(d.who) instanceof Villager mc ? Optional.of(mc) : Optional.empty();
    }

    // ---------------------------------------------------------------- the player barters

    private static Optional<ShopWorld.VillageEntry> tribeOf(ServerLevel level, UUID id) {
        return ShopWorld.get(level).villages.values().stream().filter(v -> is(v) && v.life.person(id).isPresent()).findFirst();
    }

    /** Who is at the post barters; the others send whoever wants to trade there. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Villager mc) || !mc.isAlive() || mc.isBaby()
                || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        ItemStack held = event.getItemStack();
        if (held.is(Items.NAME_TAG) || held.is(Items.LEAD) || held.is(Items.VILLAGER_SPAWN_EGG)) return;
        ShopWorld.VillageEntry v = tribeOf(level, mc.getUUID()).orElse(null);
        if (v == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (mc.isSleeping()) return;
        if (atThePost(level, v.bell).filter(x -> x == mc).isPresent()) {
            send(level, v, mc, player, "", 0, Component.empty());
            return;
        }
        Gestures.play(level, mc, Gesture.SHRUG);
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.8f, mc.getVoicePitch());
        boolean open = isOpen(v, Math.floorMod(level.getDayTime(), 24000L));
        player.displayClientMessage(Component.translatable(open ? "busybusiness.barter.not_me" : "busybusiness.barter.closed"), true);
    }

    /** What the player does on the screen. */
    public static void act(ServerPlayer player, BarterActionPayload a) {
        ServerLevel level = player.serverLevel();
        if (!(level.getEntity(a.trader()) instanceof Villager mc) || player.isSpectator() || mc.distanceTo(player) > REACH) return;
        ShopWorld.VillageEntry v = tribeOf(level, mc.getUUID()).orElse(null);
        if (v == null || atThePost(level, v.bell).filter(x -> x == mc).isEmpty()) {
            player.closeContainer();
            player.displayClientMessage(Component.translatable("busybusiness.barter.closed"), true);
            return;
        }
        Component message = Component.empty();
        if (!a.ware().isEmpty() && a.units() > 0 && a.gives() > 0) message = take(level, v, mc, player, new Deal(a.good(), a.units(), a.ware(), a.gives()));
        send(level, v, mc, player, a.good(), a.units(), message);
    }

    /** The things change hands, if the deal stands and the player has theirs. */
    private static Component take(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, ServerPlayer player, Deal deal) {
        if (carried(player, deal.good()) < deal.takes()) return Component.translatable("busybusiness.barter.short");
        if (!tradeOf(v).accept(player.getUUID(), deal)) return Component.translatable("busybusiness.barter.changed");
        int left = deal.takes();
        for (int i = 0; i < player.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (isGood(s, deal.good())) left -= player.getInventory().removeItem(i, left).getCount();
        }
        var ware = ShopService.item(deal.ware());
        for (int n = deal.gives(); n > 0; ) {
            ItemStack s = new ItemStack(ware, Math.min(n, ware.getDefaultMaxStackSize()));
            n -= s.getCount();
            player.getInventory().placeItemBackInInventory(s);
        }
        // What can be eaten, they eat.
        if (deal.good().equals(Village.FOOD)) v.life.shareOut(deal.takes());
        Gestures.play(level, mc, Gesture.GIVE);
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.8f, mc.getVoicePitch());
        level.playSound(null, mc.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.5f, 1);
        ShopWorld.get(level).setDirty();
        return Component.translatable("busybusiness.barter.done");
    }

    /** Only as it comes: not a sword with a name nor a potion. */
    private static boolean isGood(ItemStack s, String good) { return s.is(ShopService.item(good)) && s.getComponentsPatch().isEmpty(); }

    private static int carried(ServerPlayer player, String good) {
        int n = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (isGood(s, good)) n += s.getCount();
        }
        return n;
    }

    private static void send(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, ServerPlayer player, String good, int units, Component message) {
        BarterPayload shown = payload(v, mc, player, good, units, message);
        if (player.connection.hasChannel(BarterPayload.TYPE)) PacketDistributor.sendToPlayer(player, shown);
    }

    /** What the player is shown. Public for the game tests. */
    public static BarterPayload payload(ShopWorld.VillageEntry v, Villager mc, ServerPlayer player, String good, int units, Component message) {
        TribeTrade t = tradeOf(v);
        int has = carried(player, good);
        int offered = Math.clamp(units, Math.min(1, has), has);
        List<Deal> deals = offered < 1 ? List.of() : t.offer(player.getUUID(), good, offered);
        return new BarterPayload(mc.getId(), (int) t.trust(player.getUUID()),
                t.wishes().stream().map(w -> new BarterPayload.Wanted(w.good(), (int) Math.round(t.tired(w.good()) * 100), carried(player, w.good()))).toList(),
                t.wares().stream().map(w -> new BarterPayload.Has(w.good(), t.stock(w.good()))).toList(), good, offered, deals, message);
    }

    // ---------------------------------------------------------------- up in the trees

    /** They have lived up there all their lives: a jump from the ramp does them no harm. */
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Villager mc && mc.level() instanceof ServerLevel level && tribeOf(level, mc.getUUID()).isPresent()) event.setCanceled(true);
    }
}
