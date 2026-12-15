package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.block.ShopPartBlock;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The customers you can see (DESIGN.md 4.3, the hybrid purchases, decided by Marc): while a player is near an open
 * shop, villagers who lack something the shop sells walk up to the counter, queue in front of it, and buy there and
 * then, with the same choices as the day's shopping ({@code Village.visitCounter}): goods leave the storeroom, money
 * goes into the till, the page of the day counts them. That counts as their visit for the day, so the evening does
 * not sell to them twice. The walk itself is not saved: after a restart they go back to what they were doing.
 * <p>
 * Villagers are steered by setting the walk and look targets in their brain every second; when a visit ends both
 * are cleared and the villager's own routine takes over again.
 */
public final class CustomerVisits {
    private CustomerVisits() {}

    /** A player this close to the counter (in blocks) brings the shop to life. */
    static final int WATCH_RADIUS = 48;
    /** Customers come from this close to the counter. */
    static final int CUSTOMER_RADIUS = 32;
    /** Places in the queue, the first at the counter. */
    static final int QUEUE = 3;
    /** Chance each second that a new customer sets off, while there is room in the queue (the tests raise it). */
    public static double arrivalChance = 0.08;
    /** Seconds a customer spends at the counter. */
    static final int AT_COUNTER_SECONDS = 4;
    /** Seconds before giving up a walk that does not get there. */
    static final int GIVE_UP_SECONDS = 40;
    /** Seconds a customer walks away for before going back to their routine. */
    static final int LEAVE_SECONDS = 6;
    /** A villager does not come back to the same shop for this many ticks (about 3 minutes). */
    static final long COOLDOWN_TICKS = 3600;

    private enum Phase { WALKING, AT_COUNTER, LEAVING }

    private static final class Visit {
        final UUID villager;
        final BlockPos counter;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        Phase phase = Phase.WALKING;
        int seconds;
        BlockPos away;
        /** Their place in the queue now (null while leaving). */
        BlockPos spot;

        Visit(UUID villager, BlockPos counter, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
            this.villager = villager;
            this.counter = counter;
            this.dimension = dimension;
        }
    }

    /** The visits under way, in the order the customers set off (that is their place in the queue). */
    private static final List<Visit> VISITS = new ArrayList<>();
    /** When each villager last left a shop (game time). */
    private static final Map<UUID, Long> LAST_VISIT = new HashMap<>();

    /** Called every second from {@link ShopService#onLevelTick}. */
    static void tick(ServerLevel level, ShopWorld world, boolean daytime) {
        Set<BlockPos> lively = new HashSet<>();
        for (ShopWorld.ShopEntry s : world.shops.values()) {
            if (daytime && lively(level, s)) lively.add(s.counter);
        }
        // Visits to shops that closed (night, the owner left, unloaded) end where they are.
        for (Iterator<Visit> it = VISITS.iterator(); it.hasNext(); ) {
            Visit v = it.next();
            if (v.dimension != level.dimension()) continue; // another dimension's shop
            Villager villager = level.getEntity(v.villager) instanceof Villager x ? x : null;
            if (villager == null || !villager.isAlive() || villager.isSleeping()) {
                if (villager != null) release(villager);
                it.remove();
            } else if (!lively.contains(v.counter) && v.phase != Phase.LEAVING) {
                release(villager);
                it.remove();
            }
        }
        for (BlockPos counter : lively) {
            ShopWorld.ShopEntry s = world.shops.get(counter);
            List<BlockPos> queue = queue(level, counter);
            if (queue.isEmpty()) continue;
            step(level, world, s, queue);
            long waiting = VISITS.stream().filter(v -> v.dimension == level.dimension() && v.counter.equals(counter)
                    && v.phase != Phase.LEAVING).count();
            if (waiting < queue.size() && level.random.nextDouble() < arrivalChance) send(level, world, s);
        }
    }

    /** A shop comes to life when it can sell (premises, not on holiday, someone at the counter) and a player can see it. */
    private static boolean lively(ServerLevel level, ShopWorld.ShopEntry s) {
        Shop shop = s.shop;
        if (shop == null || !shop.isOpenForBusiness() || !ShopService.loadedCheck.test(level, s.counter)) return false;
        boolean minded = shop.isStaffed() || level.getPlayerByUUID(s.owner) instanceof ServerPlayer owner
                && owner.distanceToSqr(Vec3.atCenterOf(s.counter)) <= 64;
        if (!minded) return false;
        return level.players().stream().anyMatch(p -> !p.isSpectator()
                && p.distanceToSqr(Vec3.atCenterOf(s.counter)) <= WATCH_RADIUS * WATCH_RADIUS);
    }

    /**
     * The places to stand in, in a line out from the counter's front (the side it faces). The line stops at the first
     * place a villager cannot stand on.
     */
    public static List<BlockPos> queue(ServerLevel level, BlockPos counter) {
        BlockState state = level.getBlockState(counter);
        if (!state.hasProperty(ShopPartBlock.FACING)) return List.of();
        Direction front = state.getValue(ShopPartBlock.FACING);
        List<BlockPos> out = new ArrayList<>();
        BlockPos at = counter;
        for (int i = 0; i < QUEUE; i++) {
            at = at.relative(front);
            BlockPos stand = standable(level, at);
            if (stand == null) break;
            out.add(stand);
            at = stand;
        }
        return out;
    }

    /**
     * Where a villager can stand at this column: the block itself, one up or one down. A low block (a carpet, like
     * the stall's, or a bottom slab) is something to stand on inside the same block, not a step up.
     */
    static BlockPos standable(ServerLevel level, BlockPos pos) {
        for (BlockPos p : List.of(pos, pos.above(), pos.below())) {
            var feet = level.getBlockState(p).getCollisionShape(level, p);
            boolean low = feet.isEmpty() || feet.max(Direction.Axis.Y) <= 0.5;
            boolean head = level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
            boolean ground = !feet.isEmpty() || !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty();
            if (low && head && ground) return p;
        }
        return null;
    }

    /** Moves the customers of one shop on. */
    private static void step(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s, List<BlockPos> queue) {
        int place = 0;
        for (Iterator<Visit> it = VISITS.iterator(); it.hasNext(); ) {
            Visit v = it.next();
            if (v.dimension != level.dimension() || !v.counter.equals(s.counter)) continue;
            Villager villager = (Villager) level.getEntity(v.villager);
            v.seconds++;
            if (v.phase == Phase.LEAVING) {
                v.spot = null;
                if (v.seconds >= LEAVE_SECONDS) {
                    release(villager);
                    it.remove();
                } else {
                    walk(villager, v.away, 2);
                }
                continue;
            }
            if (place >= queue.size()) { // the queue got shorter (something was built in it)
                release(villager);
                it.remove();
                continue;
            }
            BlockPos spot = queue.get(place);
            v.spot = spot;
            walk(villager, spot, 0);
            look(villager, s.counter);
            Vec3 at = villager.position(), centre = Vec3.atBottomCenterOf(spot);
            boolean there = Math.abs(at.x - centre.x) < 0.7 && Math.abs(at.z - centre.z) < 0.7
                    && Math.abs(at.y - centre.y) < 0.7;
            if (v.phase == Phase.WALKING) {
                if (there && place == 0) {
                    v.phase = Phase.AT_COUNTER;
                    v.seconds = 0;
                } else if (!there && v.seconds > GIVE_UP_SECONDS) {
                    release(villager);
                    LAST_VISIT.put(v.villager, level.getGameTime());
                    it.remove();
                    continue;
                } else if (there) {
                    v.seconds = 0; // waiting in the queue is not getting lost
                }
            } else if (v.seconds >= AT_COUNTER_SECONDS) {
                served(level, world, s, villager);
                v.phase = Phase.LEAVING;
                v.seconds = 0;
                v.away = awayFrom(level, s.counter, villager);
                LAST_VISIT.put(v.villager, level.getGameTime());
                continue; // the place at the counter is free for the next one
            }
            place++;
        }
    }

    /**
     * The customer is served, for real: they buy what they lack, if the price and their purse allow it. Pleased
     * (green sparks, "yes", the money changes hands) if they bought; cross (angry cloud, "no") if they left without
     * something they wanted from this shop; a plain "no" if they could not pay for it.
     */
    private static void served(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s, Villager villager) {
        var visit = ShopService.sellAtCounter(level, world, s, villager.getUUID());
        Vec3 head = villager.position().add(0, villager.getBbHeight() + 0.3, 0);
        Vec3 label = head.add(0, 0.3, 0);
        if (visit.boughtSomething()) {
            // What they take and what they pay, over their head (Marc, 15 Dec: it has to be seen).
            for (var e : visit.bought().entrySet()) {
                long paid = e.getValue() * s.shop.offer(e.getKey()).orElse(0L);
                Labels.show(level, label, Component.translatable("busybusiness.label.bought", e.getValue(),
                        ShopService.item(e.getKey()).getDescription(), io.github.marcbalastegui.busybusiness.core.econ
                                .Money.format(paid)).withStyle(net.minecraft.ChatFormatting.GREEN));
                label = label.add(0, 0.3, 0);
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, head.x, head.y, head.z, 5, 0.3, 0.2, 0.3, 0);
            level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.6f, 1f);
            level.playSound(null, s.counter, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, 1.4f);
            villager.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        } else if (visit.disappointed()) {
            Labels.show(level, label, Component.translatable("busybusiness.label.left_empty")
                    .withStyle(net.minecraft.ChatFormatting.RED));
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, head.x, head.y, head.z, 2, 0.2, 0.1, 0.2, 0);
            level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.6f, 1f);
        } else {
            Labels.show(level, label, Component.translatable("busybusiness.label.no_money")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
            level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.6f, 1f);
        }
    }

    /** Sends a villager of the village nearby to the shop, if there is one free. */
    private static void send(ServerLevel level, ShopWorld world, ShopWorld.ShopEntry s) {
        Set<UUID> busy = new HashSet<>();
        VISITS.forEach(v -> busy.add(v.villager));
        ShopWorld.VillageEntry village = s.bell == null ? null : world.villages().get(s.bell);
        if (village != null) village.staff.employees().forEach(e -> busy.add(e.villager()));
        long now = level.getGameTime();
        if (village != null) {
            for (Villager x : level.getEntitiesOfClass(Villager.class, new AABB(s.counter).inflate(CUSTOMER_RADIUS))) {
                ShopService.meetVillager(level, village, x);
            }
        }
        List<Villager> free = level.getEntitiesOfClass(Villager.class,
                new AABB(s.counter).inflate(CUSTOMER_RADIUS), x -> x.isAlive() && !x.isBaby() && !x.isSleeping()
                        && !x.isPassenger() && !busy.contains(x.getUUID())
                        && now - LAST_VISIT.getOrDefault(x.getUUID(), -COOLDOWN_TICKS) >= COOLDOWN_TICKS
                        && (s.bell == null || x.blockPosition().closerThan(s.bell, ShopService.VILLAGE_RADIUS))
                        // Only those who lack something this shop sells, and have not been today, come.
                        && village != null && village.village.wantsFrom(x.getUUID(), s.shop));
        if (free.isEmpty()) return;
        Villager chosen = free.get(level.random.nextInt(free.size()));
        VISITS.add(new Visit(chosen.getUUID(), s.counter, level.dimension()));
    }

    /**
     * Every tick: each customer keeps heading for their place, and stays put once there. A villager's own routine
     * sends them for a stroll as soon as they reach where they were going; checked only once a second, that showed
     * as a couple of steps away and back.
     */
    static void steer(ServerLevel level) {
        for (Visit v : VISITS) {
            if (v.dimension != level.dimension() || v.spot == null) continue;
            if (!(level.getEntity(v.villager) instanceof Villager villager)) continue;
            Vec3 at = villager.position(), centre = Vec3.atBottomCenterOf(v.spot);
            boolean there = Math.abs(at.x - centre.x) < 0.45 && Math.abs(at.z - centre.z) < 0.45
                    && Math.abs(at.y - centre.y) < 0.7;
            if (there) {
                // Standing in the queue: no wandering off, just facing the counter.
                villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
                villager.getNavigation().stop();
                Vec3 m = villager.getDeltaMovement();
                villager.setDeltaMovement(0, m.y, 0);
            } else {
                var target = villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
                if (target.isEmpty() || !target.get().getTarget().currentBlockPosition().equals(v.spot)) {
                    walk(villager, v.spot, 0);
                }
            }
            look(villager, v.counter);
        }
    }

    /** A spot a few blocks away from the counter, on the customer's side, to walk off to. */
    private static BlockPos awayFrom(ServerLevel level, BlockPos counter, Villager villager) {
        Vec3 out = villager.position().subtract(Vec3.atCenterOf(counter)).normalize();
        double angle = (level.random.nextDouble() - 0.5) * Math.PI / 1.5;
        double x = out.x * Math.cos(angle) - out.z * Math.sin(angle);
        double z = out.x * Math.sin(angle) + out.z * Math.cos(angle);
        return BlockPos.containing(villager.getX() + x * 7, villager.getY(), villager.getZ() + z * 7);
    }

    private static void walk(Villager villager, BlockPos to, int closeEnough) {
        villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, 0.5f, closeEnough));
    }

    private static void look(Villager villager, BlockPos at) {
        villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at));
    }

    /** Gives the villager back to its own routine. */
    private static void release(Villager villager) {
        if (villager == null) return;
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
    }

    /** How many customers are on their way to, or at, this counter (for the game tests). */
    public static long visitorsAt(BlockPos counter) {
        return VISITS.stream().filter(v -> v.counter.equals(counter)).count();
    }

    /** Forgets every visit (a new world, or a test). */
    static void clear() {
        VISITS.clear();
        LAST_VISIT.clear();
    }
}
