package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The arrest, on foot (Marc, 18 Dec: nobody is whisked away to the cells). A golem walks up to whom the village wants,
 * takes hold of them with both arms, carries them in front of it to the cell, opens its door and throws them in.
 * While it comes, the player can run, or pay it.
 */
public final class Custody {
    private Custody() {}

    /** How near a golem comes to take hold of somebody: the gap between the two bodies, in blocks. */
    private static final double REACH = 0.9;
    /** How long it has to be beside them, in ticks: time enough to pay it. */
    private static final int HOLD = 12;
    /** How near the cell's door it has to come, and how near will do if it gets no nearer. */
    private static final double DOOR = 1.2, NEAR_DOOR = 3.5;
    /** Ticks from opening the door to the throw, and from the throw to shutting it. */
    private static final int OPENING = 14, LANDING = 22;
    /** What the fall hurts: half a heart (Marc, 18 Dec). */
    private static final float BUMP = 1f;
    /** If the way is cut off, or it takes too long (ticks), it puts them in all the same. */
    private static final int STUCK = 160, TOO_LONG = 1200;
    /** Golems this near go for the wanted; if none is, the nearest of the village comes. */
    private static final double NEAR = 32;

    private static final ResourceLocation FAR_PATH =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "custody");

    /** How a player is being carried: since when, and where the golem last got on. */
    private static final class Way {
        int ticks;
        int stuck;
        /** When the golem opened the cell's door, or -1. */
        int opened = -1;
        Vec3 last = Vec3.ZERO;
    }

    private static final Map<UUID, Integer> BESIDE = new HashMap<>();
    private static final Map<UUID, Way> WAYS = new HashMap<>();
    /** True while the golem itself lets go, so that a player who crouches just then is let off too. */
    private static boolean lettingGo;

    /** The golem carrying this player to the cells, if any. */
    public static Optional<IronGolem> carrier(Player player) {
        return player.getVehicle() instanceof IronGolem g ? Optional.of(g) : Optional.empty();
    }

    /** Every tick, for a player some village with cells wants (and who plays in survival). */
    static void tick(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        Optional<IronGolem> carrier = carrier(player);
        if (carrier.isPresent()) {
            carry(level, player, v, carrier.get());
            return;
        }
        WAYS.remove(player.getUUID());
        if (Contraband.hasPass(player)) {
            BESIDE.remove(player.getUUID());
            return;
        }
        IronGolem beside = level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(REACH),
                g -> fit(g) && g.hasLineOfSight(player)).stream().findFirst().orElse(null);
        if (beside == null) {
            BESIDE.remove(player.getUUID());
            return;
        }
        // It stops in front of them instead of hitting.
        beside.setTarget(null);
        beside.getNavigation().stop();
        beside.getLookControl().setLookAt(player, 30, 30);
        if (BESIDE.merge(player.getUUID(), 1, Integer::sum) >= HOLD) take(level, player, v, beside);
    }

    static boolean fit(IronGolem g) {
        return g.isAlive() && !Firefighters.is(g) && !g.isVehicle() && !g.isNoAi() && !Contraband.isAsleep(g);
    }

    /** The golems near go for a wanted player; if there is none, the nearest of the village that wants them comes. */
    static void chase(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, boolean firm) {
        if (carrier(player).isPresent() || BESIDE.containsKey(player.getUUID())) return;
        List<IronGolem> near = level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(NEAR), Custody::fit);
        if (near.isEmpty()) {
            near = level.getEntitiesOfClass(IronGolem.class,
                            new AABB(v.bell).inflate(ShopService.radius(v) + NEAR), Custody::fit)
                    .stream().min(Comparator.comparingDouble(g -> g.distanceToSqr(player))).map(List::of).orElse(List.of());
        }
        if (!v.town.hasCell()) {
            // Nowhere to take them: they drive them out with blows.
            for (IronGolem g : near) {
                g.setPersistentAngerTarget(player.getUUID());
                g.startPersistentAngerTimer();
                g.setTarget(player);
            }
            return;
        }
        long now = level.getGameTime();
        near.forEach(g -> pursuit(g).after(player, now + 40));
        // Half a minute without getting there (a cliff, a river): the nearest comes another way, unseen.
        long since = LOOKED_FOR.computeIfAbsent(player.getUUID(), k -> now);
        if (now - since < LATE) return;
        LOOKED_FOR.put(player.getUUID(), now);
        IronGolem first = near.stream().min(Comparator.comparingDouble(g -> g.distanceToSqr(player))).orElse(null);
        if (first == null) return;
        boolean comes = first.distanceTo(player) > 10 && comeAnotherWay(level, player, first);
        // To the cells whatever they do (Marc, 25 Dec): inside a house, where it does not fit, it drags them out.
        if (firm && !comes && first.distanceTo(player) <= NEAR) {
            var path = wholeWay(first, player);
            if (path == null || !path.canReach()) take(level, player, v, first);
        }
    }

    /** Since when the golems look for each wanted player, and how long they try before coming another way (ticks). */
    private static final Map<UUID, Long> LOOKED_FOR = new HashMap<>();
    private static final int LATE = 600;

    /** The golem turns up behind the player, some way off, where there is a way to them. */
    private static boolean comeAnotherWay(ServerLevel level, ServerPlayer player, IronGolem g) {
        Vec3 was = g.position(), look = player.getLookAngle().multiply(1, 0, 1).normalize();
        for (int i = 0; i < 24; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2, far = 14 + level.random.nextInt(8);
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            if (dir.dot(look) > 0) continue;
            BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    BlockPos.containing(player.position().add(dir.scale(far))));
            if (Math.abs(at.getY() - player.getY()) > 8 || !level.getFluidState(at.below()).isEmpty()) continue;
            g.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            if (!level.noCollision(g)) continue;
            g.setOnGround(true);
            var path = wholeWay(g, player);
            if (path != null && path.canReach()) return true;
        }
        g.teleportTo(was.x, was.y, was.z);
        return false;
    }

    /** The whole way to the player, however far (a golem thinks only sixteen blocks ahead). */
    private static net.minecraft.world.level.pathfinder.Path wholeWay(IronGolem g, ServerPlayer player) {
        boolean already = g.getAttribute(Attributes.FOLLOW_RANGE).hasModifier(FAR_PATH);
        farSighted(g);
        var path = g.getNavigation().createPath(player, 1);
        if (!already) shortSighted(g);
        return path;
    }

    static void shortSighted(net.minecraft.world.entity.Mob golem) {
        golem.getNavigation().resetMaxVisitedNodesMultiplier();
        var range = golem.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null) range.removeModifier(FAR_PATH);
    }

    private static Pursuit pursuit(IronGolem g) {
        for (var w : g.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof Pursuit p) return p;
        Pursuit p = new Pursuit(g);
        g.goalSelector.addGoal(0, p);
        return p;
    }

    /** A golem walks to a wanted player, without hitting them, for as long as it is told to. */
    private static final class Pursuit extends Goal {
        private final IronGolem golem;
        private ServerPlayer who;
        private long until;
        private int ticks;

        Pursuit(IronGolem golem) {
            this.golem = golem;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        void after(ServerPlayer who, long until) {
            this.who = who;
            this.until = until;
        }

        @Override
        public boolean canUse() {
            return who != null && who.isAlive() && who.level() == golem.level() && !golem.isVehicle() && !who.isPassenger()
                    && golem.level().getGameTime() < until;
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() { ticks = 0; }

        @Override
        public void tick() {
            golem.getLookControl().setLookAt(who, 30, 30);
            if (BESIDE.containsKey(who.getUUID()) && golem.distanceTo(who) < 3) return;
            boolean near = golem.distanceTo(who) < 12;
            if (ticks++ % (near ? 10 : 30) != 0 && !golem.getNavigation().isDone()) return;
            if (ticks % 5 == 1 || near) golem.getNavigation().moveTo(wholeWay(golem, who), 1.0);
        }

        @Override
        public void stop() {
            golem.getNavigation().stop();
            who = null;
        }
    }

    /** The golem takes hold of the player. Public for the game tests. */
    public static void take(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, IronGolem golem) {
        BESIDE.remove(player.getUUID());
        LOOKED_FOR.remove(player.getUUID());
        Crimes.calm(level, player);
        golem.stopBeingAngry();
        golem.setTarget(null);
        player.closeContainer();
        player.sendSystemMessage(Component.translatable("busybusiness.crime.arrested"));
        level.playSound(null, golem.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.NEUTRAL, 1f, 0.7f);
        if (!player.startRiding(golem, true)) {
            Crimes.lockUp(level, player, v);
            return;
        }
        WAYS.put(player.getUUID(), new Way());
        Town.mendCell(level, v); // whoever was in there may have broken any of it
        carry(level, player, v, golem);
    }

    private static void carry(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v, IronGolem golem) {
        Way way = WAYS.computeIfAbsent(player.getUUID(), k -> new Way());
        // Also after leaving the game in its hands and coming back.
        if (golem.goalSelector.getAvailableGoals().stream().noneMatch(w -> w.getGoal() instanceof Hands)) {
            golem.goalSelector.addGoal(0, new Hands(golem));
        }
        farSighted(golem);
        if (golem.getOfferFlowerTick() <= 40) golem.offerFlower(true);
        if (way.opened >= 0) {
            // In front of the open door: it turns to it, and in they go.
            way.ticks++;
            golem.getNavigation().stop();
            Vec3 in = Vec3.atBottomCenterOf(v.town.cellInside()).subtract(golem.position());
            float yaw = (float) Math.toDegrees(Math.atan2(in.z, in.x)) - 90f;
            golem.setYRot(yaw);
            golem.setYBodyRot(yaw);
            golem.setYHeadRot(yaw);
            if (way.ticks - way.opened >= OPENING) Crimes.lockUp(level, player, v, true);
            return;
        }
        Vec3 to = Vec3.atBottomCenterOf(v.town.cellOutside());
        if (way.ticks % 40 == 0 || golem.getNavigation().isDone() && way.ticks % 5 == 0) {
            golem.getNavigation().moveTo(to.x, to.y, to.z, 1.0);
        }
        way.ticks++;
        // Over Minecraft's own "press shift to dismount", which here is not true.
        if (way.ticks <= 20 && way.ticks % 4 == 0) {
            player.displayClientMessage(Component.translatable("busybusiness.crime.carried"), true);
        }
        if (golem.position().distanceToSqr(way.last) > 1) {
            way.last = golem.position();
            way.stuck = 0;
        } else {
            way.stuck++;
        }
        double off = golem.position().subtract(to).horizontalDistance();
        boolean there = (off < DOOR || off < NEAR_DOOR && way.stuck > 20) && Math.abs(golem.getY() - to.y) < 4;
        if (there && Town.cellDoor(level, v, true)) {
            way.opened = way.ticks;
            return;
        }
        if (there || way.stuck > STUCK || way.ticks > TOO_LONG) Crimes.lockUp(level, player, v);
    }

    /** Those just thrown into a cell, and the ticks since. */
    private static final Map<UUID, Integer> LANDINGS = new HashMap<>();

    /** Through the open door and onto the floor: they fly in, and the bump hurts a little. */
    static void throwIn(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        Vec3 door = Vec3.atBottomCenterOf(v.town.cellDoor());
        Vec3 way = Vec3.atBottomCenterOf(v.town.cellInside()).subtract(door).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90f;
        player.teleportTo(level, door.x, door.y + 0.1, door.z, yaw, 10f);
        player.setDeltaMovement(way.x * 0.55, 0.22, way.z * 0.55);
        player.hurtMarked = true; // tells the player's own game
        LANDINGS.put(player.getUUID(), 0);
        level.playSound(null, v.town.cellDoor(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.NEUTRAL, 1f, 0.8f);
    }

    /** Whether the player is still landing in the cell: then they have not escaped. The door shuts behind them. */
    static boolean landing(ServerLevel level, ServerPlayer player, ShopWorld.VillageEntry v) {
        Integer t = LANDINGS.get(player.getUUID());
        if (t == null) {
            // Left the game in the middle of it: the door does not stay open.
            if (player.tickCount % 20 == 0 && v.town.inCell(player.position())) Town.cellDoor(level, v, false);
            return false;
        }
        LANDINGS.put(player.getUUID(), ++t);
        if (t == 8 && player.getHealth() > BUMP) {
            player.invulnerableTime = 0;
            player.hurt(level.damageSources().fall(), BUMP);
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_SMALL_FALL, SoundSource.PLAYERS, 1f, 1f);
        }
        if (t < LANDING) return true;
        LANDINGS.remove(player.getUUID());
        if (!v.town.inCell(player.position()) || player.getBoundingBox().inflate(0.05).intersects(new AABB(v.town.cellDoor()))) {
            Vec3 in = Vec3.atBottomCenterOf(v.town.cellInside());
            player.teleportTo(level, in.x, in.y, in.z, player.getYRot(), player.getXRot());
        }
        Town.cellDoor(level, v, false);
        return true;
    }

    /** The whole way to the cells fits in one path (a golem thinks only sixteen blocks ahead). */
    static void farSighted(net.minecraft.world.entity.Mob golem) {
        var range = golem.getAttribute(Attributes.FOLLOW_RANGE);
        if (range == null || range.hasModifier(FAR_PATH)) return;
        range.addTransientModifier(new AttributeModifier(FAR_PATH, 80, AttributeModifier.Operation.ADD_VALUE));
        golem.getNavigation().setMaxVisitedNodesMultiplier(6);
    }

    /** The golem lets go of the player, if it has them. */
    static void letGo(ServerPlayer player) {
        BESIDE.remove(player.getUUID());
        WAYS.remove(player.getUUID());
        LOOKED_FOR.remove(player.getUUID());
        if (carrier(player).isEmpty()) return;
        lettingGo = true;
        try {
            player.stopRiding();
        } finally {
            lettingGo = false;
        }
    }

    /** Crouching does not get anybody out of a golem's hands. */
    public static void onMount(EntityMountEvent event) {
        if (lettingGo || !event.isDismounting() || !(event.getEntityMounting() instanceof ServerPlayer player)
                || !(event.getEntityBeingMounted() instanceof IronGolem golem)) return;
        if (player.isShiftKeyDown() && player.isAlive() && golem.isAlive() && !player.hasDisconnected()
                && WAYS.containsKey(player.getUUID())) event.setCanceled(true);
    }

    /** While it carries somebody a golem does nothing else; on letting go it lowers the arm. */
    private static final class Hands extends Goal {
        private final IronGolem golem;

        Hands(IronGolem golem) {
            this.golem = golem;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() { return golem.getFirstPassenger() instanceof Player; }

        @Override
        public void stop() {
            golem.offerFlower(false);
            golem.getNavigation().stop();
            shortSighted(golem);
        }
    }
}
