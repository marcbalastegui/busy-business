package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.GesturePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The villagers move their arms (DESIGN.md 6, "VIDA"): they greet who they like, work with a hammer or a broom, talk
 * with their hands ({@link Rounds} has them go about with things). The server says who does what, only to the players near enough to see it; the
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
    private static final double AT_WORK = 2.5;

    private record Doing(ServerLevel level, Gesture gesture, long until) {}

    private record Pair(UUID villager, UUID player) {}

    private static final Map<UUID, Doing> DOING = new HashMap<>();
    private static final Map<Pair, Long> GREETED = new HashMap<>();

    /** Who is at their bench, and which it is: they keep to it while the gesture lasts, and it ends if they leave. */
    private static final Map<UUID, BlockPos> BENCH = new HashMap<>();
    /** At the bench is this near to its middle, at its side and not on it. */
    private static final double BENCH_REACH = 1.7, BENCH_SIDE = 0.7;

    /** Starts a gesture, instead of whatever they were doing. */
    public static void play(ServerLevel level, Villager mc, Gesture gesture) { play(level, mc, gesture, gesture.ticks); }

    static void play(ServerLevel level, Villager mc, Gesture gesture, int ticks) { play(level, mc, gesture, ticks, Items.AIR); }

    /** @param item what they hold meanwhile: only drawn, they do not have it */
    static void play(ServerLevel level, Villager mc, Gesture gesture, int ticks, Item item) { play(level, mc, gesture, ticks, item, Sack.USUAL); }

    /** For the debug command: as {@link #play}, and if it is to carry, the sacks go from small to large. */
    public static void show(ServerLevel level, Villager mc, Gesture gesture, int which) {
        play(level, mc, gesture, gesture.ticks, Items.AIR, gesture == Gesture.CARRY ? Sack.values()[which % Sack.values().length] : Sack.USUAL);
    }

    /** With a sack on the shoulder, as big as what is in it. */
    static void carry(ServerLevel level, Villager mc, int ticks, Sack sack) { play(level, mc, Gesture.CARRY, ticks, Items.AIR, sack); }

    static void play(ServerLevel level, Villager mc, Gesture gesture, int ticks, Item item, Sack sack) {
        if (!mc.isAlive() || mc.isSleeping() || Mourning.isMerry(gesture) && Mourning.isMourning(mc)) return;
        DOING.put(mc.getUUID(), new Doing(level, gesture, level.getGameTime() + ticks));
        BENCH.remove(mc.getUUID());
        send(level, mc, new GesturePayload(mc.getId(), gesture, ticks, item, sack));
    }

    /** They leave it at once. */
    static void stop(ServerLevel level, Villager mc) {
        BENCH.remove(mc.getUUID());
        Doing d = DOING.remove(mc.getUUID());
        if (d != null) send(level, mc, new GesturePayload(mc.getId(), d.gesture, 0, Items.AIR, Sack.USUAL));
    }

    private static void send(ServerLevel level, Villager mc, GesturePayload payload) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(mc) > SEEN * SEEN) continue;
            // Only to a real player whose game has the mod: a test player has no such channel.
            if (p.connection != null && p.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(p, payload);
        }
    }

    /** Called again and again while something lasts: the gesture goes on until it is no longer called. */
    static void hold(ServerLevel level, Villager mc, Gesture gesture) { hold(level, mc, gesture, Items.AIR); }

    static void hold(ServerLevel level, Villager mc, Gesture gesture, Item item) { hold(level, mc, gesture, item, Sack.USUAL); }

    static void hold(ServerLevel level, Villager mc, Sack sack) { hold(level, mc, Gesture.CARRY, Items.AIR, sack); }

    static void hold(ServerLevel level, Villager mc, Gesture gesture, Item item, Sack sack) {
        Doing d = DOING.get(mc.getUUID());
        if (d != null && d.level == level && d.gesture == gesture && d.until - level.getGameTime() > RENEW) return;
        play(level, mc, gesture, 2 * RENEW, item, sack);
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

    // ---------------------------------------------------------------- at the bench

    /** On the floor before their work block or beside it, standing still: not on top of it, nor on the way. */
    public static boolean isBefore(Villager mc, BlockPos bench) {
        double dx = Math.abs(mc.getX() - bench.getX() - 0.5), dz = Math.abs(mc.getZ() - bench.getZ() - 0.5), up = bench.getY() - mc.getY();
        return mc.onGround() && up > -0.6 && up < 1.6 && Math.max(dx, dz) > BENCH_SIDE && Math.hypot(dx, dz) < BENCH_REACH;
    }

    /** Every tick: whoever hammers stands before the bench, facing it; if they have to go, they put the hammer down first. */
    static void steer(ServerLevel level) {
        long now = level.getGameTime();
        for (var e : List.copyOf(BENCH.entrySet())) {
            Doing d = DOING.get(e.getKey());
            if (d == null || d.level != level) {
                if (d == null) BENCH.remove(e.getKey());
                continue;
            }
            if (!(level.getEntity(e.getKey()) instanceof Villager mc) || now >= d.until) {
                BENCH.remove(e.getKey());
                continue;
            }
            UUID id = mc.getUUID();
            if (!isBefore(mc, e.getValue()) || isScared(mc) || mc.isSleeping() || mc.isTrading() || Rounds.isBusy(id) || OfficeLife.isGoing(id) || Workers.isGoing(id)
                    || CustomerVisits.isCustomer(id) || TavernLife.isHere(id) || !mc.getBrain().isActive(Activity.WORK) && !Workers.isKept(id)) {
                stop(level, mc);
                continue;
            }
            CustomerVisits.stay(mc);
            mc.setDeltaMovement(0, mc.getDeltaMovement().y, 0);
            CustomerVisits.look(mc, d.gesture == Gesture.SWEEP ? openSide(level, mc, e.getValue()) : e.getValue());
        }
    }

    /** Where there is floor to sweep: the broom goes a block before them, and into the counter it was not seen (Marc, 25 Dec). */
    static BlockPos openSide(ServerLevel level, Villager mc, BlockPos from) {
        BlockPos at = mc.blockPosition(), best = null;
        double furthest = -1;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos p = at.relative(d);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || p.distSqr(from) <= furthest) continue;
            best = p;
            furthest = p.distSqr(from);
        }
        return best == null ? from : best;
    }

    static boolean isSweeping(Villager mc) {
        Doing d = DOING.get(mc.getUUID());
        return d != null && d.gesture == Gesture.SWEEP && mc.level().getGameTime() < d.until;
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
                if (!mc.isAlive() || mc.isSleeping() || isScared(mc) || Dealer.isOut(mc.getUUID()) || Hazards.isFleeing(mc.getUUID())) continue;
                Doing d = DOING.get(mc.getUUID());
                if (d != null) {
                    // Sparks, for whoever beats iron.
                    if (d.gesture == Gesture.HAMMER && done.add(mc.getUUID())) sparks(level, mc);
                    continue;
                }
                if (Rounds.isBusy(mc.getUUID()) || TavernLife.isHere(mc.getUUID()) || Rites.isIn(mc.getUUID())) continue;
                if (greet(level, world, mc, player, now) || !done.add(mc.getUUID())) continue;
                everyday(level, mc);
            }
        }
    }

    static boolean isScared(Villager mc) {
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

    private static void everyday(ServerLevel level, Villager mc) {
        var random = level.getRandom();
        var data = mc.getPersistentData();
        if (data.contains(Temple.PRIEST)) {
            if (random.nextInt(20) == 0) play(level, mc, Gesture.PRAY, 200);
            return;
        }
        if (data.contains(Tavern.BEERMAN)) {
            if (random.nextInt(15) == 0 && !Barkeep.isServing(BlockPos.of(data.getLong(Tavern.BEERMAN))) && !BeermanHome.isAway(BlockPos.of(data.getLong(Tavern.BEERMAN)))
                    && !TavernGames.isPlaying(BlockPos.of(data.getLong(Tavern.BEERMAN)))) {
                if (random.nextInt(3) == 0) play(level, mc, Gesture.DRINK);
                else play(level, mc, Gesture.WIPE); // the bottles are not going to wash themselves
            }
            return;
        }
        if (mc.isBaby() || mc.isNoAi() || mc.isPassenger() || OfficeLife.isGoing(mc.getUUID())
                || Workers.isKept(mc.getUUID())) return; // those have their own chores
        if (Neighbours.isIdleAtStall(mc)) {
            if (Neighbours.isCook(mc.getUUID())) { // something is always on the fire
                if (random.nextInt(3) == 0) play(level, mc, Gesture.WORK, 70, random.nextBoolean() ? Items.BOWL : Items.BEEF);
            } else if (random.nextInt(25) == 0) play(level, mc, Gesture.SWEEP);
            return;
        }
        if (!mc.getBrain().isActive(Activity.WORK)) return;
        VillagerProfession trade = mc.getVillagerData().getProfession();
        if (mc.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) return;
        GlobalPos site = mc.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        if (site == null || site.dimension() != level.dimension() || !isBefore(mc, site.pos())
                || !mc.getNavigation().isDone()) return;
        if (hammers(trade)) {
            if (random.nextInt(3) == 0) atBench(level, mc, site, Gesture.HAMMER, Items.AIR);
        } else if (random.nextInt(25) == 0) atBench(level, mc, site, Gesture.SWEEP, Items.AIR);
        else if (random.nextInt(3) == 0) atBench(level, mc, site, Gesture.WORK, tool(trade));
    }

    private static boolean hammers(VillagerProfession t) {
        return t == VillagerProfession.ARMORER || t == VillagerProfession.TOOLSMITH || t == VillagerProfession.WEAPONSMITH
                || t == VillagerProfession.MASON || t == ModContent.QUARRYMAN.get() || t == ModContent.FOUNDRY_HAND.get();
    }

    /** At their work, looking at it. */
    private static void atBench(ServerLevel level, Villager mc, GlobalPos site, Gesture gesture, Item tool) {
        CustomerVisits.look(mc, site.pos());
        play(level, mc, gesture, gesture.ticks, tool);
        BENCH.put(mc.getUUID(), site.pos());
    }

    private static void sparks(ServerLevel level, Villager mc) {
        VillagerProfession t = mc.getVillagerData().getProfession();
        if (t == VillagerProfession.MASON || t == ModContent.QUARRYMAN.get()) return;
        var at = mc.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, mc.yBodyRot).scale(0.8)).add(0, 1.05, 0);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.1, 0.05, 0.1, 0.15);
    }

    /** What each trade works with. */
    private static Item tool(VillagerProfession t) {
        if (t == VillagerProfession.FARMER) return Items.IRON_HOE;
        if (t == ModContent.FARM_HAND.get()) return Items.WHEAT;
        if (t == ModContent.BAKER.get()) return Items.BREAD;
        if (t == VillagerProfession.BUTCHER) return Items.IRON_AXE;
        if (t == VillagerProfession.FISHERMAN) return Items.COD;
        if (t == VillagerProfession.FLETCHER) return Items.ARROW;
        if (t == VillagerProfession.LEATHERWORKER) return Items.LEATHER;
        if (t == VillagerProfession.SHEPHERD) return Items.SHEARS;
        if (t == VillagerProfession.CLERIC) return Items.GLASS_BOTTLE;
        if (t == VillagerProfession.CARTOGRAPHER) return Items.MAP;
        if (t == VillagerProfession.LIBRARIAN) return Items.BOOK;
        if (t == ModContent.BANKER.get()) return Items.EMERALD;
        if (t == ModContent.CLERK.get() || t == ModContent.MAYOR.get()) return Items.FEATHER;
        return Items.AIR;
    }
}
