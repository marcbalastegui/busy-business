package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.GesturePayload;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The villagers move their arms (DESIGN.md 6, "VIDA"): they greet who they like, work with a hammer or a broom, carry
 * sacks, talk with their hands. The server says who does what, only to the players near enough to see it; the
 * player's side draws it (client/GestureModel). What happens elsewhere (a prayer, a dance, a theft seen) calls
 * {@link #play} or {@link #hold}; the everyday ones are chosen here.
 */
public final class Gestures {
    private Gestures() {}

    /** How far gestures are seen, and how far the everyday ones are looked for, in blocks. */
    private static final double SEEN = 64, AROUND = 32;
    /** With less than this left, a held gesture is told again (ticks). */
    private static final int RENEW = 30;
    /** They greet a player this near who they think this well of, once in so many ticks. */
    private static final double GREET = 7, LIKED = 10;
    private static final int GREET_AGAIN = 20 * 120;
    /** Who carries a sack still has this far to go, at least. */
    private static final double FAR_TO_GO = 6;
    private static final double AT_WORK = 2.5;

    private record Doing(ServerLevel level, Gesture gesture, long until) {}

    private record Pair(UUID villager, UUID player) {}

    private static final Map<UUID, Doing> DOING = new HashMap<>();
    private static final Map<Pair, Long> GREETED = new HashMap<>();

    /** Starts a gesture, instead of whatever they were doing. */
    public static void play(ServerLevel level, Villager mc, Gesture gesture) { play(level, mc, gesture, gesture.ticks); }

    static void play(ServerLevel level, Villager mc, Gesture gesture, int ticks) {
        if (!mc.isAlive() || mc.isSleeping()) return;
        DOING.put(mc.getUUID(), new Doing(level, gesture, level.getGameTime() + ticks));
        GesturePayload payload = new GesturePayload(mc.getId(), gesture, ticks);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(mc) > SEEN * SEEN) continue;
            // Only to a real player whose game has the mod: a test player has no such channel.
            if (p.connection != null && p.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(p, payload);
        }
    }

    /** Called again and again while something lasts: the gesture goes on until it is no longer called. */
    static void hold(ServerLevel level, Villager mc, Gesture gesture) {
        Doing d = DOING.get(mc.getUUID());
        if (d != null && d.level == level && d.gesture == gesture && d.until - level.getGameTime() > RENEW) return;
        play(level, mc, gesture, 2 * RENEW);
    }

    /** What this villager is doing now. */
    public static Optional<Gesture> of(Villager mc) {
        Doing d = DOING.get(mc.getUUID());
        return d == null || d.level != mc.level() || mc.level().getGameTime() >= d.until ? Optional.empty() : Optional.of(d.gesture);
    }

    /** Points at somebody, looking at them. */
    static void pointAt(ServerLevel level, Villager mc, Entity whom) {
        mc.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(whom, true));
        play(level, mc, Gesture.POINT);
    }

    // ---------------------------------------------------------------- the everyday ones

    /** Once a second, the villagers around each player. */
    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime();
        DOING.values().removeIf(d -> d.level == level && (now >= d.until || now < d.until - 24000));
        GREETED.values().removeIf(t -> now - t > GREET_AGAIN || now < t);
        Set<UUID> done = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            for (Villager mc : level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(AROUND, 16, AROUND))) {
                if (!mc.isAlive() || mc.isSleeping() || isScared(mc)) continue;
                Doing d = DOING.get(mc.getUUID());
                boolean carrying = d != null && d.gesture == Gesture.CARRY;
                if (d != null && !carrying) continue;
                if (greet(level, world, mc, player, now) || !done.add(mc.getUUID())) continue;
                everyday(level, mc, carrying);
            }
        }
    }

    private static boolean isScared(Villager mc) {
        var brain = mc.getBrain();
        return brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID);
    }

    private static boolean greet(ServerLevel level, ShopWorld world, Villager mc, ServerPlayer player, long now) {
        if (mc.distanceTo(player) > GREET || player.isInvisible()) return false;
        Pair pair = new Pair(mc.getUUID(), player.getUUID());
        if (GREETED.containsKey(pair) || !likes(world, mc, player) || !mc.hasLineOfSight(player)) return false;
        GREETED.put(pair, now);
        mc.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
        play(level, mc, Gesture.WAVE);
        return true;
    }

    private static boolean likes(ShopWorld world, Villager mc, ServerPlayer player) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.life.person(mc.getUUID()).isEmpty()) continue;
            return v.life.standing().opinion(player.getUUID(), mc.getUUID()) >= LIKED;
        }
        return false;
    }

    private static void everyday(ServerLevel level, Villager mc, boolean carrying) {
        var random = level.getRandom();
        var data = mc.getPersistentData();
        if (data.contains(Temple.PRIEST)) {
            if (random.nextInt(20) == 0) play(level, mc, Gesture.PRAY, 200);
            return;
        }
        if (data.contains(Tavern.BEERMAN)) {
            if (random.nextInt(15) == 0) play(level, mc, random.nextInt(3) == 0 ? Gesture.SWEEP : Gesture.DRINK);
            return;
        }
        if (mc.isBaby() || mc.isNoAi() || mc.isPassenger()) return;
        if (Neighbours.isIdleAtStall(mc)) {
            if (random.nextInt(25) == 0) play(level, mc, Gesture.SWEEP);
            return;
        }
        if (!mc.getBrain().isActive(Activity.WORK)) return;
        VillagerProfession trade = mc.getVillagerData().getProfession();
        var way = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
        if (way.isPresent()) {
            boolean far = way.get().getTarget().currentPosition().distanceTo(mc.position()) > (carrying ? 2 : FAR_TO_GO);
            if (carries(trade) && far && (carrying || random.nextInt(3) == 0)) hold(level, mc, Gesture.CARRY);
            return;
        }
        if (carrying) return;
        GlobalPos site = mc.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        if (site == null || site.dimension() != level.dimension() || !site.pos().closerToCenterThan(mc.position(), AT_WORK)) return;
        if (hammers(trade)) {
            if (random.nextInt(5) == 0) play(level, mc, Gesture.HAMMER);
        } else if (random.nextInt(25) == 0) play(level, mc, Gesture.SWEEP);
    }

    private static boolean hammers(VillagerProfession t) {
        return t == VillagerProfession.ARMORER || t == VillagerProfession.TOOLSMITH || t == VillagerProfession.WEAPONSMITH
                || t == VillagerProfession.MASON || t == ModContent.QUARRYMAN.get() || t == ModContent.FOUNDRY_HAND.get();
    }

    private static boolean carries(VillagerProfession t) {
        return t == VillagerProfession.FARMER || t == ModContent.FARM_HAND.get() || t == ModContent.BAKER.get()
                || t == ModContent.QUARRYMAN.get();
    }
}
