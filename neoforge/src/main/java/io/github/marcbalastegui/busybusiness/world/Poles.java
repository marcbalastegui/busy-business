package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.tribe.Climb;
import io.github.marcbalastegui.busybusiness.core.tribe.Climber;
import io.github.marcbalastegui.busybusiness.core.tribe.CompanionTuning;
import io.github.marcbalastegui.busybusiness.core.tribe.Companions;
import io.github.marcbalastegui.busybusiness.core.tribe.GreasyPole;
import io.github.marcbalastegui.busybusiness.core.tribe.PoleTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The greasy pole of the tribe (Marc, 28 Dec), in the world: whoever the tribe trusts touches it and climbs, pulling while they
 * keep the forward key down and holding on while they do not. Who gets to the top is one of the village
 * ({@link Companions}). And every so often there is a feast: neighbours and players in turns, and a prize for the first
 * one up there. The rules are those of the core's {@link GreasyPole}; the hours, and that a feast is open to anybody, are a proposal.
 */
public final class Poles {
    private Poles() {}

    private static final PoleTuning TUNING = PoleTuning.defaults();
    private static final Random RANDOM = new Random();

    /** How far up their feet are when their hands are on what there is on top. */
    private static final double FEET = 16.3;
    /** From the middle of the pole to whoever is on it. */
    private static final double OUT = 0.78;
    /** Blocks a tick coming down, and ticks up there before it. */
    private static final double DOWN = 0.45;
    private static final int UP_THERE = 50;
    /** How near the pole, and how high from the ground, it is taken hold of. */
    private static final double REACH = 3;
    private static final int LOW = 3;

    /** The feast: from when to when it can begin, when night is falling, and how near somebody has to be. */
    private static final int FROM = 6000, UNTIL = 9000, DUSK = 12400, NEAR = 48, TOLD = 96, HEARD = 40;
    private static final int CLIMBERS = 5, WATCHERS = 9, FEWEST = 2, LIVE_NEAR = 70;
    /** Ticks: to gather, for a neighbour to get to the pole, for a player to, between two of them, and the cheering. */
    private static final int COME_LEAST = 100, COME_MOST = 20 * 40, WALKS = 20 * 12, CALLED = 20 * 20, BREATH = 40, CHEERS = 20 * 8;

    // ---------------------------------------------------------------- what is saved

    /** The pole of this village; null in any other. */
    public static GreasyPole poleOf(ShopWorld.VillageEntry v) {
        if (!Tribe.is(v)) return null;
        if (v.pole == null) v.pole = new GreasyPole(TUNING);
        return v.pole;
    }

    /** Who is of this village, and its warriors; null in any other. */
    public static Companions companionsOf(ShopWorld.VillageEntry v) {
        if (!Tribe.is(v)) return null;
        if (v.companions == null) v.companions = new Companions(CompanionTuning.defaults(), new Random(v.bell.asLong() * 41));
        return v.companions;
    }

    static GreasyPole restore(GreasyPole.State s) { return GreasyPole.restore(TUNING, s); }

    static Companions restore(Companions.State s) { return Companions.restore(CompanionTuning.defaults(), s); }

    static void nextDay(ShopWorld.VillageEntry v) {
        if (!Tribe.is(v)) return;
        poleOf(v).nextDay();
        // Nobody goes out with a player yet, so nobody eats of what they carry.
        companionsOf(v).nextDay((player, meals) -> 0, RANDOM);
    }

    // ---------------------------------------------------------------- the trunk

    /** The pole as it stands: its lowest log, and the side it is climbed from. */
    public record Trunk(BlockPos foot, Direction side) {
        Vec3 at(double height) {
            return Vec3.atBottomCenterOf(foot).add(side.getStepX() * OUT, height, side.getStepZ() * OUT);
        }

        BlockPos before() { return foot.relative(side); }

        float yaw() { return side.getOpposite().toYRot(); }
    }

    /** Empty if it is not there, or not whole. */
    public static Optional<Trunk> trunk(ServerLevel level, BlockPos bell) {
        Town.Place grove = TownPlan.place(level, bell, "square").orElse(null);
        if (grove == null || grove.design() == null) return Optional.empty();
        BlockPos spot = grove.spot("pole", 0, 0, 0);
        if (!level.isLoaded(spot)) return Optional.empty();
        for (BlockPos ground : List.of(spot, spot.above(), spot.below())) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos foot = ground.relative(d);
                if (isWhole(level, foot)) return Optional.of(new Trunk(foot, d.getOpposite()));
            }
        }
        return Optional.empty();
    }

    private static boolean isWhole(ServerLevel level, BlockPos foot) {
        if (level.getBlockState(foot.below()).is(Blocks.STRIPPED_JUNGLE_LOG)) return false;
        for (int y = 0; y < TUNING.height(); y++) if (!level.getBlockState(foot.above(y)).is(Blocks.STRIPPED_JUNGLE_LOG)) return false;
        return true;
    }

    // ---------------------------------------------------------------- somebody on it

    /** One climb, from the ground to the ground. */
    private static final class Ascent {
        final ServerLevel level;
        final BlockPos bell;
        final Trunk trunk;
        final Climb climb;
        final PoleGrip grip;
        final UUID who;
        /** A neighbour's; a player has their own. */
        final Climber.Hands hands;
        final GreasyPole.Feast feast;
        Climb.Now last = Climb.Now.HOLDING;
        /** Where they are when the climb is over, and since when. */
        double shown;
        long over = -1;
        boolean letGo, down;
        /** For the game tests, instead of a key. */
        java.util.function.BooleanSupplier pulls;

        Ascent(ServerLevel level, BlockPos bell, Trunk trunk, Climb climb, PoleGrip grip, Climber.Hands hands, GreasyPole.Feast feast) {
            this.level = level;
            this.bell = bell;
            this.trunk = trunk;
            this.climb = climb;
            this.grip = grip;
            this.who = climb.who();
            this.hands = hands;
            this.feast = feast;
        }
    }

    /** By the village's bell: one at a time. */
    private static final Map<BlockPos, Ascent> ASCENTS = new HashMap<>();

    public static boolean isClimbing(UUID who) { return ASCENTS.values().stream().anyMatch(a -> a.who.equals(who)); }

    private static double feet(double height) { return height * FEET / TUNING.height(); }

    private static boolean mount(ServerLevel level, BlockPos bell, Trunk trunk, LivingEntity who, Climb climb, GreasyPole.Feast feast) {
        PoleGrip grip = new PoleGrip(level, trunk.at(0), trunk.yaw());
        if (who.isPassenger()) who.stopRiding();
        if (who instanceof ServerPlayer p) {
            p.setShiftKeyDown(false);
            p.zza = 0;
        }
        who.setYRot(trunk.yaw());
        if (!level.addFreshEntity(grip)) return false;
        if (!who.startRiding(grip, true)) {
            grip.discard();
            return false;
        }
        ASCENTS.put(bell, new Ascent(level, bell, trunk, climb, grip, who instanceof ServerPlayer ? null : Climber.of(who.getUUID()).hands(), feast));
        sound(level, trunk.foot, SoundEvents.SLIME_BLOCK_PLACE, 0.7f, 0.9f);
        return true;
    }

    /** Every tick. */
    private static void go(Ascent a, ShopWorld.VillageEntry v) {
        LivingEntity who = a.level.getEntity(a.who) instanceof LivingEntity x && x.isAlive() ? x : null;
        if (who == null || v == null || who.getVehicle() != a.grip) {
            // Dead, gone or taken somewhere else: it was a try, and no more.
            finish(a, v, who, true);
            drop(a, null);
            return;
        }
        who.resetFallDistance();
        long now = a.level.getGameTime();
        if (a.over < 0) {
            boolean pull = a.pulls != null ? a.pulls.getAsBoolean() : a.hands != null ? a.hands.pull(a.climb, RANDOM) : ((ServerPlayer) who).zza > 0;
            boolean warned = a.climb.isWarned();
            double before = a.climb.height();
            Climb.Now is = a.climb.tick(pull, RANDOM);
            if (is == Climb.Now.FELL) a.shown = before;
            else a.shown = a.climb.height();
            if (!warned && a.climb.isWarned() && who instanceof ServerPlayer p) p.playNotifySound(SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.PLAYERS, 1, 1.6f);
            if (is != a.last) heard(a, is);
            a.last = is;
            if (is == Climb.Now.PULLING && now % 9 == 0) sound(a.level, BlockPos.containing(a.grip.position()), SoundEvents.SLIME_BLOCK_STEP, 0.4f, 0.8f + RANDOM.nextFloat() * 0.3f);
            if (is == Climb.Now.SLIPPING) grease(a);
            if (who instanceof Villager mc) Gestures.hold(a.level, mc, Gesture.CLIMB);
            place(a, is);
            if (a.climb.isOver() || a.letGo) {
                a.over = now;
                finish(a, v, who, !a.climb.isOver());
            }
            return;
        }
        if (who instanceof Villager mc) Gestures.hold(a.level, mc, Gesture.CLIMB); // until they are on the ground
        // Up there a moment, or down at once; and always down the pole, never through the air.
        if (a.climb.now() == Climb.Now.TOP && now - a.over < UP_THERE) {
            if (now % 5 == 0) a.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, a.grip.getX(), a.grip.getY() + 1.5, a.grip.getZ(), 4, 0.6, 0.6, 0.6, 0);
            return;
        }
        a.shown = Math.max(0, a.shown - DOWN);
        grease(a);
        if (now % 4 == 0) sound(a.level, BlockPos.containing(a.grip.position()), SoundEvents.HONEY_BLOCK_SLIDE, 0.6f, 1);
        place(a, Climb.Now.SLIPPING);
        if (a.shown <= 0) drop(a, who);
    }

    private static void place(Ascent a, Climb.Now now) {
        Vec3 to = a.trunk.at(feet(a.shown));
        a.grip.setPos(to.x, to.y, to.z);
        a.grip.show(a.climb, now);
    }

    private static void heard(Ascent a, Climb.Now is) {
        if (is != Climb.Now.SLIPPING && is != Climb.Now.FELL) return;
        sound(a.level, BlockPos.containing(a.grip.position()), SoundEvents.SLIME_BLOCK_FALL, 1, 0.8f);
        Feast f = FEASTS.get(a.bell);
        if (f != null) f.watchers().filter(mc -> Gestures.of(mc).isEmpty() && RANDOM.nextInt(3) == 0).forEach(mc -> Gestures.play(a.level, mc, Gesture.LAUGH, 30));
    }

    private static void grease(Ascent a) {
        if (a.level.getGameTime() % 3 != 0) return;
        a.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HONEY_BLOCK.defaultBlockState()),
                a.grip.getX(), a.grip.getY() + 1, a.grip.getZ(), 3, 0.2, 0.3, 0.2, 0);
    }

    private static void sound(ServerLevel level, BlockPos at, SoundEvent what, float volume, float pitch) {
        level.playSound(null, at, what, SoundSource.NEUTRAL, volume, pitch);
    }

    /** Back on the ground, before the pole. */
    private static void drop(Ascent a, LivingEntity who) {
        ASCENTS.remove(a.bell, a);
        a.down = true;
        if (who != null) {
            who.stopRiding();
            BlockPos before = a.trunk.before();
            BlockPos to = CustomerVisits.standable(a.level, before);
            Vec3 at = Vec3.atBottomCenterOf(to == null ? before : to);
            if (who instanceof ServerPlayer p) p.connection.teleport(at.x, at.y, at.z, p.getYRot(), p.getXRot());
            else who.moveTo(at.x, at.y, at.z, who.getYRot(), 0);
            who.setDeltaMovement(Vec3.ZERO);
            who.resetFallDistance();
            if (who instanceof Villager mc) Gestures.stop(a.level, mc);
        }
        a.grip.discard();
    }

    /** The climb is over, on top or not: what it is worth. */
    private static void finish(Ascent a, ShopWorld.VillageEntry v, LivingEntity who, boolean gaveUp) {
        if (v == null || a.over >= 0 && gaveUp && a.climb.isOver()) return;
        // Who lets go half way has fallen, as far as the core knows.
        if (gaveUp) a.climb.letGo();
        GreasyPole pole = poleOf(v);
        GreasyPole.Outcome o = a.feast == null ? pole.finish(a.climb, true) : a.feast.finish(a.climb, true);
        ShopWorld.get(a.level).setDirty();
        if (o.trust() != 0) Tribe.tradeOf(v).befriend(a.who, o.trust());
        if (o.top()) {
            sound(a.level, a.trunk.foot, SoundEvents.VILLAGER_CELEBRATE, 1.2f, 1);
            sound(a.level, BlockPos.containing(a.grip.position()), SoundEvents.NOTE_BLOCK_BELL.value(), 2, 1.2f);
        }
        if (!(who instanceof ServerPlayer player)) return;
        if (o.top()) {
            boolean kin = companionsOf(v).reachedTheTop(a.who, Tribe.tradeOf(v).trust(a.who));
            if (kin) {
                tell(a.level, v, HEARD, Component.translatable("busybusiness.pole.kin", player.getDisplayName()));
                cheer(a.level, v, a.trunk);
            } else if (a.feast == null) player.sendSystemMessage(Component.translatable("busybusiness.pole.top"));
            return;
        }
        String high = String.valueOf(Math.round(o.best()));
        if (a.feast != null) player.sendSystemMessage(Component.translatable("busybusiness.pole.fell", high, (int) TUNING.height()));
        else player.sendSystemMessage(Component.translatable("busybusiness.pole.fell_left", high, (int) TUNING.height(), pole.triesLeft(a.who), pole.daysToFeast()));
    }

    /** Whoever is about is glad. */
    private static void cheer(ServerLevel level, ShopWorld.VillageEntry v, Trunk trunk) {
        for (Person p : v.life.people()) {
            if (level.getEntity(p.id()) instanceof Villager mc && !mc.isSleeping() && mc.blockPosition().closerThan(trunk.foot, 24)) {
                Gestures.play(level, mc, RANDOM.nextBoolean() ? Gesture.DANCE : Gesture.WAVE, CHEERS / 2);
            }
        }
    }

    // ---------------------------------------------------------------- the player

    /** Touching the pole: to climb it or, on the day of the feast, to put one's name down. Crouching, blocks are as anywhere. */
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level) || player.isSpectator()
                || player.isSecondaryUseActive() || !level.getBlockState(event.getPos()).is(Blocks.STRIPPED_JUNGLE_LOG)) return;
        ShopWorld.VillageEntry v = at(level, event.getPos());
        if (v == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() == InteractionHand.MAIN_HAND) player.displayClientMessage(touch(level, v, player), true);
    }

    /** The village whose pole this is a low log of. */
    private static ShopWorld.VillageEntry at(ServerLevel level, BlockPos log) {
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (!Tribe.is(v) || !v.bell.closerThan(log, 64)) continue;
            Trunk t = trunk(level, v.bell).orElse(null);
            if (t != null && t.foot.getX() == log.getX() && t.foot.getZ() == log.getZ() && log.getY() >= t.foot.getY() && log.getY() < t.foot.getY() + LOW) return v;
        }
        return null;
    }

    /** What happens, in words. Public for the game tests. */
    public static Component touch(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        Trunk trunk = trunk(level, v.bell).orElse(null);
        if (trunk == null) return Component.translatable("busybusiness.pole.broken");
        if (player.isPassenger() || player.position().distanceTo(Vec3.atBottomCenterOf(trunk.foot)) > REACH + 1) return Component.empty();
        GreasyPole pole = poleOf(v);
        UUID me = player.getUUID();
        Feast f = FEASTS.get(v.bell);
        if (f != null) {
            if (f.stage != Stage.CALL || !f.turn.equals(me)) return Component.translatable("busybusiness.pole.not_your_turn");
            if (ASCENTS.containsKey(v.bell)) return Component.translatable("busybusiness.pole.taken");
            f.climbs(player, trunk);
            return Component.empty();
        }
        if (Pillagers.occupied(v)) return Component.translatable("busybusiness.pole.not_now");
        if (pole.isFeast()) {
            if (pole.isFeastHeld() || hour(level) >= UNTIL) return Component.translatable("busybusiness.pole.rests");
            boolean in = pole.signed().contains(me);
            if (in) pole.withdraw(me);
            else pole.signUp(me);
            ShopWorld.get(level).setDirty();
            return Component.translatable(in ? "busybusiness.pole.withdrawn" : "busybusiness.pole.signed");
        }
        if (ASCENTS.containsKey(v.bell)) return Component.translatable("busybusiness.pole.taken");
        Companions c = companionsOf(v);
        double trust = Tribe.tradeOf(v).trust(me);
        if (!c.isKin(me) && !c.mayTry(me, trust)) {
            return Component.translatable("busybusiness.pole.little_trust", (int) trust, (int) CompanionTuning.defaults().trialTrust());
        }
        Climb climb = pole.climb(me, false, RANDOM).orElse(null);
        if (climb == null) return Component.translatable("busybusiness.pole.no_tries");
        ShopWorld.get(level).setDirty();
        mount(level, v.bell, trunk, player, climb, null);
        return Component.empty(); // how it is done is on the screen while they climb
    }

    /** Crouching up there is not to jump off: they come down along the pole. */
    public static void onMount(EntityMountEvent event) {
        if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof PoleGrip grip) || grip.isRemoved()
                || !(event.getEntityMounting() instanceof ServerPlayer player) || !player.isAlive() || player.isRemoved() || !player.isShiftKeyDown()) return;
        for (Ascent a : ASCENTS.values()) {
            if (a.grip != grip) continue;
            a.letGo = true;
            event.setCanceled(true);
        }
    }

    /** Before they are saved: on the ground, not up there with nothing to hold on to. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (Ascent a : List.copyOf(ASCENTS.values())) {
            if (!a.who.equals(player.getUUID())) continue;
            if (a.over < 0) finish(a, ShopWorld.get(a.level).villages.get(a.bell), null, true);
            player.setShiftKeyDown(false);
            drop(a, player);
            Vec3 at = Vec3.atBottomCenterOf(a.trunk.before());
            player.setPos(at.x, at.y, at.z);
        }
    }

    public static void clear() {
        ASCENTS.clear();
        FEASTS.clear();
    }

    // ---------------------------------------------------------------- the feast

    private enum Stage { GATHER, CALL, CLIMB, BREATH, CHEER }

    private static final class Feast {
        final ServerLevel level;
        final ShopWorld.VillageEntry v;
        final Trunk trunk;
        final boolean forced;
        final List<UUID> climbers = new ArrayList<>();
        /** Everybody there but the players, and their place round the pole. */
        final Map<UUID, BlockPos> places = new HashMap<>();
        GreasyPole.Feast feast;
        Stage stage = Stage.GATHER;
        long since;
        UUID turn;

        Feast(ServerLevel level, ShopWorld.VillageEntry v, Trunk trunk, boolean forced) {
            this.level = level;
            this.v = v;
            this.trunk = trunk;
            this.forced = forced;
            this.since = level.getGameTime();
        }

        void next(Stage stage) {
            this.stage = stage;
            since = level.getGameTime();
        }

        long lasts() { return level.getGameTime() - since; }

        java.util.stream.Stream<Villager> people() {
            return places.keySet().stream().map(level::getEntity).filter(Villager.class::isInstance).map(Villager.class::cast).filter(LivingEntity::isAlive);
        }

        java.util.stream.Stream<Villager> watchers() { return people().filter(mc -> !mc.getUUID().equals(turn)); }

        boolean climbs(LivingEntity who, Trunk trunk) {
            if (!mount(level, v.bell, trunk, who, feast.climb(false, RANDOM), feast)) return false;
            next(Stage.CLIMB);
            return true;
        }
    }

    private static final Map<BlockPos, Feast> FEASTS = new HashMap<>();

    /** Whether this villager is at one of these feasts, or on the pole. */
    static boolean isIn(UUID id) { return isClimbing(id) || FEASTS.values().stream().anyMatch(f -> f.places.containsKey(id)); }

    public static boolean isOn(BlockPos bell) { return FEASTS.containsKey(bell); }

    private static int hour(ServerLevel level) { return (int) Math.floorMod(level.getDayTime(), 24000L); }

    private static void tell(ServerLevel level, ShopWorld.VillageEntry v, double reach, Component what) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.blockPosition().closerThan(v.bell, reach)) p.sendSystemMessage(what);
    }

    /** Each second: the day of the feast is told, and it begins at noon if there is somebody to see it. */
    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (!Tribe.is(v) || !level.isLoaded(v.bell) || FEASTS.containsKey(v.bell) || !poleOf(v).isFeast() || poleOf(v).isFeastHeld()) continue;
            int hour = hour(level);
            if (hour < 500 || hour >= UNTIL || Pillagers.occupied(v)) continue;
            int today = poleOf(v).day();
            if (v.poleTold != today && Oddfolk.playerNear(level, v.bell, TOLD)) {
                v.poleTold = today;
                tell(level, v, TOLD, Component.translatable("busybusiness.pole.today"));
            }
            if (hour >= FROM && !ASCENTS.containsKey(v.bell)) begin(level, v, false);
        }
    }

    /** Held now, whatever the day and the hour ({@code /busybusiness pole feast}). The player's name is put down for it. */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        GreasyPole pole = poleOf(v);
        if (pole == null || FEASTS.containsKey(v.bell) || ASCENTS.containsKey(v.bell) || trunk(level, v.bell).isEmpty()) return false;
        while (!pole.isFeast() || pole.isFeastHeld()) pole.nextDay();
        if (player != null) pole.signUp(player.getUUID());
        return begin(level, v, true);
    }

    /** They trust the player enough, there are tries again, and there they are before the pole ({@code /busybusiness pole trust}). */
    public static boolean trust(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        GreasyPole pole = poleOf(v);
        Trunk trunk = pole == null ? null : trunk(level, v.bell).orElse(null);
        if (trunk == null) return false;
        Tribe.tradeOf(v).trusted(player.getUUID(), CompanionTuning.defaults().trialTrust() + 10);
        do pole.nextDay(); while (pole.isFeast());
        if (!player.isPassenger()) {
            BlockPos before = trunk.before().relative(trunk.side);
            player.connection.teleport(before.getX() + 0.5, before.getY(), before.getZ() + 0.5, trunk.yaw(), 0);
        }
        ShopWorld.get(level).setDirty();
        return true;
    }

    private static boolean begin(ServerLevel level, ShopWorld.VillageEntry v, boolean forced) {
        Trunk trunk = trunk(level, v.bell).orElse(null);
        if (trunk == null || !Presence.ready(level, trunk.foot, 1) || !Oddfolk.playerNear(level, trunk.foot, NEAR)) return false;
        List<Villager> free = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (!p.isChild() && !v.life.isTeen(p) && level.getEntity(p.id()) instanceof Villager mc && mc.isAlive() && mc.blockPosition().closerThan(trunk.foot, LIVE_NEAR)
                    && !Tribe.hasPost(p.id()) && Rounds.isAvailable(v, mc)) free.add(mc);
        }
        free.sort(Comparator.comparingDouble(mc -> mc.blockPosition().distSqr(trunk.foot)));
        List<BlockPos> ring = ring(level, trunk);
        if (free.size() < FEWEST || ring.size() < FEWEST) return false;
        Feast f = new Feast(level, v, trunk, forced);
        for (Villager mc : free.subList(0, Math.min(ring.size(), Math.min(free.size(), CLIMBERS + WATCHERS)))) {
            Rounds.callAway(mc);
            if (f.climbers.size() < CLIMBERS) f.climbers.add(mc.getUUID());
            f.places.put(mc.getUUID(), ring.get(f.places.size()));
        }
        FEASTS.put(v.bell, f);
        tell(level, v, TOLD, Component.translatable("busybusiness.pole.gather"));
        return true;
    }

    /** Places in a half circle before the pole, from the middle out. */
    private static List<BlockPos> ring(ServerLevel level, Trunk trunk) {
        List<BlockPos> out = new ArrayList<>();
        double ahead = Math.atan2(trunk.side.getStepZ(), trunk.side.getStepX());
        for (double radius : new double[] {4.5, 6}) {
            for (int i = 0; i < 11; i++) {
                double a = ahead + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.toRadians(radius < 5 ? 20 : 15);
                BlockPos at = BlockPos.containing(trunk.foot.getX() + 0.5 + Math.cos(a) * radius, trunk.foot.getY(), trunk.foot.getZ() + 0.5 + Math.sin(a) * radius);
                BlockPos to = CustomerVisits.standable(level, at);
                if (to != null && level.getFluidState(to).isEmpty() && !level.getBlockState(to.below()).is(Blocks.CAMPFIRE) && !level.getBlockState(to).is(Blocks.CAMPFIRE)
                        && out.stream().noneMatch(p -> p.closerThan(to, 1.1))) out.add(to);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        ASCENTS.values().removeIf(a -> a.level.getServer() != level.getServer());
        FEASTS.values().removeIf(f -> f.level.getServer() != level.getServer());
        for (Ascent a : List.copyOf(ASCENTS.values())) if (a.level == level) go(a, world.villages.get(a.bell));
        for (Feast f : List.copyOf(FEASTS.values())) {
            if (f.level != level) continue;
            if (world.villages.get(f.v.bell) != f.v || f.v.life == null || interrupted(f)) {
                boolean began = f.stage != Stage.GATHER;
                end(f);
                if (began) tell(level, f.v, TOLD, Component.translatable("busybusiness.pole.cut"));
                continue;
            }
            f.people().forEach(mc -> stand(f, mc));
            switch (f.stage) {
                case GATHER -> gather(f);
                case CALL -> call(f);
                case CLIMB -> { if (!ASCENTS.containsKey(f.v.bell)) over(f); }
                case BREATH -> { if (f.lasts() > BREATH) turn(f); }
                case CHEER -> {
                    if (f.lasts() % 40 == 1) sound(level, f.trunk.foot, SoundEvents.VILLAGER_CELEBRATE, 1, 0.9f + RANDOM.nextFloat() * 0.3f);
                    if (f.lasts() > CHEERS) end(f);
                }
            }
        }
    }

    private static boolean interrupted(Feast f) {
        return Pillagers.occupied(f.v) || f.level.isRaided(f.v.bell) || !f.forced && hour(f.level) >= DUSK || !Oddfolk.playerNear(f.level, f.trunk.foot, NEAR * 1.5)
                || f.people().findAny().isEmpty() || f.people().anyMatch(mc -> mc.hurtTime > 0 && mc.getLastHurtByMob() != null);
    }

    /** In their place and looking at the pole, or on their way there. */
    private static void stand(Feast f, Villager mc) {
        if (mc.isPassenger() && mc.getVehicle() instanceof PoleGrip) return;
        if (mc.getUUID().equals(f.turn) && f.stage == Stage.CALL) return;
        Rites.own(f.level, mc);
        Vec3 place = Vec3.atBottomCenterOf(f.places.get(mc.getUUID()));
        if (mc.position().distanceToSqr(place) > 1.2) {
            Rites.go(f.level, mc, place, 0.6, 60);
            return;
        }
        mc.getNavigation().stop();
        Ascent a = ASCENTS.get(f.v.bell);
        Vec3 to = a != null ? a.grip.position().add(0, 1, 0) : Vec3.atCenterOf(f.trunk.foot.above(2));
        mc.getLookControl().setLookAt(to.x, to.y, to.z, 20, 60);
    }

    private static void gather(Feast f) {
        long there = f.people().filter(mc -> mc.position().distanceToSqr(Vec3.atBottomCenterOf(f.places.get(mc.getUUID()))) <= 1.5).count();
        if (f.lasts() < COME_LEAST || there < f.places.size() && f.lasts() < COME_MOST) return;
        BusyBusiness.LOGGER.info("The feast of the pole begins with {} of {} there after {} ticks", there, f.places.size(), f.lasts());
        f.climbers.removeIf(id -> !(f.level.getEntity(id) instanceof Villager mc) || !mc.isAlive());
        f.feast = poleOf(f.v).feast(f.climbers, RANDOM);
        ShopWorld.get(f.level).setDirty();
        tell(f.level, f.v, HEARD, Component.translatable("busybusiness.pole.begins", f.feast.turns().size()));
        turn(f);
    }

    /** Whoever is next, or the end of it. */
    private static void turn(Feast f) {
        f.turn = f.feast.next().orElse(null);
        if (f.turn == null) {
            tell(f.level, f.v, HEARD, Component.translatable("busybusiness.pole.nobody"));
            end(f);
            return;
        }
        LivingEntity who = f.level.getEntity(f.turn) instanceof LivingEntity x && x.isAlive() ? x : null;
        if (who == null) {
            f.feast.leave(f.turn);
            f.next(Stage.BREATH);
            return;
        }
        f.next(Stage.CALL);
        for (ServerPlayer p : f.level.players()) {
            if (p == who) {
                p.sendSystemMessage(Component.translatable("busybusiness.pole.your_turn", CALLED / 20));
                p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 1.4f);
            } else if (!p.isSpectator() && p.blockPosition().closerThan(f.trunk.foot, HEARD)) {
                p.displayClientMessage(Component.translatable("busybusiness.pole.turn", who.getDisplayName()), true);
            }
        }
    }

    private static void call(Feast f) {
        Entity who = f.level.getEntity(f.turn);
        if (who instanceof ServerPlayer p) {
            if (f.lasts() < CALLED && p.isAlive()) return;
            p.sendSystemMessage(Component.translatable("busybusiness.pole.missed"));
        } else if (who instanceof Villager mc && mc.isAlive()) {
            Rites.own(f.level, mc);
            Vec3 before = Vec3.atBottomCenterOf(f.trunk.before());
            if (mc.position().distanceToSqr(before) > 1.2 && f.lasts() < WALKS) {
                Rites.go(f.level, mc, before, 0.6, 40);
                return;
            }
            mc.getNavigation().stop();
            if (f.climbs(mc, f.trunk)) return;
        }
        f.feast.leave(f.turn);
        f.next(Stage.BREATH);
    }

    /** Down again: the next one, or the prize. */
    private static void over(Feast f) {
        UUID winner = f.feast.winner().orElse(null);
        if (winner == null) {
            f.turn = null;
            f.next(Stage.BREATH);
            return;
        }
        Entity who = f.level.getEntity(winner);
        if (who != null) tell(f.level, f.v, HEARD, Component.translatable("busybusiness.pole.winner", who.getDisplayName()));
        if (who instanceof ServerPlayer p) {
            GreasyPole.prize().forEach((good, n) -> Oddfolk.give(p, new ItemStack(ShopService.item(good), n)));
            p.sendSystemMessage(Component.translatable("busybusiness.pole.prize"));
        }
        f.turn = null;
        f.people().forEach(mc -> Gestures.play(f.level, mc, RANDOM.nextInt(3) == 0 ? Gesture.WAVE : Gesture.DANCE, CHEERS));
        f.next(Stage.CHEER);
    }

    private static void end(Feast f) {
        FEASTS.remove(f.v.bell);
        Ascent a = ASCENTS.get(f.v.bell);
        if (a != null) {
            if (a.over < 0) finish(a, f.v, null, true);
            drop(a, f.level.getEntity(a.who) instanceof LivingEntity x ? x : null);
        }
        f.people().forEach(mc -> Rites.free(f.level, mc));
        ShopWorld.get(f.level).setDirty();
    }

    // ---------------------------------------------------------------- for the game tests

    /** Instead of a key: a player who climbs as this one would. */
    public static void climbsLike(UUID player, Climber how) {
        for (Ascent a : ASCENTS.values()) {
            if (!a.who.equals(player)) continue;
            Climber.Hands hands = how.hands();
            a.pulls = () -> hands.pull(a.climb, RANDOM);
        }
    }

    /** Whose turn it is to touch the pole now. */
    public static Optional<UUID> called(BlockPos bell) { return Optional.ofNullable(FEASTS.get(bell)).filter(f -> f.stage == Stage.CALL).map(f -> f.turn); }
}
