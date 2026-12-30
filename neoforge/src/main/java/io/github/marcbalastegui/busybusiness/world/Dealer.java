package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The dealer (DESIGN.md 6, paso 8, decided by Marc on 17 Dec): in towns and cities, at night, a hooded man in some
 * alley sells made-up substances and illegal things. A golem that sees him goes for him: he runs, and that night he
 * does not come back. Like the beerman he is no neighbour and is not saved.
 */
public final class Dealer {
    private Dealer() {}

    public static final String DEALER = BusyBusiness.MOD_ID + ":dealer";
    public static final String COMMAND = BusyBusiness.MOD_ID + "_dealer";
    private static final int EVERY = 20, NEAR = 64, FROM_BELL = 12, TO_BELL = 44;
    /** A golem this near that sees him goes for him; he is gone this many ticks after he starts to run. */
    private static final double GOLEM_SEES = 10;
    private static final int RUNS = 20 * 8;
    /** With the sun he makes off, for this long at most; brought in broad day, he dares to stay this long. */
    private static final int MAKES_OFF = 20 * 25, BY_DAY = 20 * 60;
    /**
     * A golem on its rounds comes by his corner one night in so many, some while after he has settled; brought by
     * command, always. How near one has to be to be sent, and for how long it looks for him. The figures are a proposal.
     */
    private static final int ROUND_ONE_IN = 2, ROUND_FROM = 20 * 90, ROUND_OVER = 20 * 180, BROUGHT_ROUND = 20 * 200, LOOKS_FOR = 20 * 60;
    private static final double SENT_FROM = 72;
    /** Things he has on him each night. */
    private static final int STOCK = 5;

    /** What he sells, and for how much. */
    public enum Good {
        HERB_SMOKE(ModContent.HERB_SMOKE::get, 1, 4), MUSHROOM_POWDER(ModContent.MUSHROOM_POWDER::get, 1, 4),
        BITTER_ROOT(ModContent.BITTER_ROOT::get, 1, 5), LOCKPICK(ModContent.LOCKPICK::get, 1, 6),
        POISON(ModContent.POISON::get, 1, 10), LOADED_DICE(ModContent.LOADED_DICE::get, 1, 12),
        FAKE_PASS(ModContent.FAKE_PASS::get, 1, 15), SLEEPING_POWDER(ModContent.SLEEPING_POWDER::get, 1, 8),
        THIEF_CLOAK(ModContent.THIEF_CLOAK::get, 1, 25), FAKE_EMERALD(ModContent.FAKE_EMERALD::get, 4, 2),
        FAKE_SEAL(ModContent.FAKE_SEAL::get, 1, 20);

        final Supplier<Item> item;
        final int count;
        public final int price;

        Good(Supplier<Item> item, int count, int price) {
            this.item = item;
            this.count = count;
            this.price = price;
        }

        ItemStack stack() { return new ItemStack(item.get(), count); }
    }

    /** The night he was chased away, by the village's bell; and, brought by command, until when he stays. */
    private static final Map<BlockPos, Long> CHASED = new HashMap<>(), BROUGHT = new HashMap<>();
    /** Running from a golem, and until when. */
    private static final Map<UUID, Long> RUNNING = new HashMap<>();

    /** One of him, from when he settles in his corner. */
    private static final class Night {
        final long since, round;
        /** Brought by command while the sun was up. */
        final boolean byDay;
        UUID golem;
        long sent;

        Night(long since, long round, boolean byDay) {
            this.since = since;
            this.round = round;
            this.byDay = byDay;
        }
    }

    private static final Map<UUID, Night> NIGHTS = new HashMap<>();

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        long night = level.getDayTime() / 24000L;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.life.isTribe() || !Presence.ready(level, v.bell, 3)) continue; // he is paid in emeralds
            Optional<Villager> him = Presence.only(dealers(level, v), v.bell);
            if (him.isPresent() && !RUNNING.containsKey(him.get().getUUID())) somebodyComes(level, v, him.get(), night);
            long now = level.getGameTime();
            Night his = him.map(x -> NIGHTS.computeIfAbsent(x.getUUID(), k -> settles(level, v, night))).orElse(null);
            // Brought at night, he goes with the sun like any other night.
            boolean brought = BROUGHT.getOrDefault(v.bell, 0L) > now && (his == null || his.byDay || Keys.isNight(level));
            boolean time = brought || Keys.isNight(level) && (Town.anySize || v.life.size() != VillageLife.Size.VILLAGE)
                    && !Long.valueOf(night).equals(CHASED.get(v.bell)) && !Pillagers.occupied(v);
            if (him.isPresent()) {
                Villager mc = him.get();
                if (now >= his.round || his.byDay && now - his.since > BY_DAY || !time && !Keys.isNight(level)) hunt(level, his, mc);
                if (RUNNING.containsKey(mc.getUUID())) run(level, v, mc);
                else if (!time) makeOff(level, v, mc);
                else if (golemNear(level, mc).isPresent()) {
                    CHASED.put(v.bell, night);
                    BROUGHT.remove(v.bell);
                    RUNNING.put(mc.getUUID(), level.getGameTime() + RUNS);
                    mc.setNoAi(false);
                    level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1f, 0.7f);
                    run(level, v, mc);
                }
                continue;
            }
            if (time && level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), NEAR, false) != null) {
                alley(level, v, night).ifPresent(at -> stand(level, v, at));
            }
        }
    }

    private static Night settles(ServerLevel level, ShopWorld.VillageEntry v, long night) {
        long now = level.getGameTime();
        Random random = new Random(v.bell.asLong() * 131 + night);
        long round = BROUGHT.getOrDefault(v.bell, 0L) > now ? BROUGHT_ROUND : random.nextInt(ROUND_ONE_IN) == 0 ? ROUND_FROM + random.nextInt(ROUND_OVER) : -1;
        return new Night(now, round < 0 ? Long.MAX_VALUE : now + round, !Keys.isNight(level));
    }

    /** The nearest golem goes to look for him. When it sees him it is {@link #golemNear}'s. */
    private static void hunt(ServerLevel level, Night his, Villager mc) {
        long now = level.getGameTime();
        IronGolem g = his.golem != null && level.getEntity(his.golem) instanceof IronGolem x && Custody.fit(x) ? x : null;
        if (g == null) {
            if (his.sent != 0 && now - his.sent > LOOKS_FOR) return;
            g = level.getEntitiesOfClass(IronGolem.class, mc.getBoundingBox().inflate(SENT_FROM, 32, SENT_FROM), x -> Custody.fit(x) && x.getTarget() == null)
                    .stream().min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(mc))).orElse(null);
            if (g == null) return;
            his.golem = g.getUUID();
            if (his.sent == 0) his.sent = now;
        }
        if (g.getTarget() != null || now - his.sent > LOOKS_FOR) { // something worse, or it has not found the way
            letGo(level, his);
            return;
        }
        Custody.farSighted(g);
        g.getNavigation().moveTo(mc, 1.0);
    }

    private static void letGo(ServerLevel level, Night his) {
        if (his == null || his.golem == null) return;
        if (level.getEntity(his.golem) instanceof IronGolem g) Custody.shortSighted(g);
        his.golem = null;
    }

    /** Whether a golem has been sent for him (for the game tests). */
    public static boolean isHunted(UUID dealer) { return NIGHTS.get(dealer) instanceof Night n && n.golem != null; }

    /** The sun is up: he hurries out of the village, or into thin air if nobody looks. */
    private static void makeOff(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        if (level.getNearestPlayer(mc, NEAR) == null) {
            vanish(level, mc);
            return;
        }
        BROUGHT.remove(v.bell);
        RUNNING.put(mc.getUUID(), level.getGameTime() + MAKES_OFF);
        mc.setNoAi(false);
        run(level, v, mc);
    }

    // ---------------------------------------------------------------- the neighbours who buy (Marc, 25 Dec)

    /**
     * Some neighbours buy from him too: they come out at night and take what he gives them there and then. What it does
     * to them depends on who they are and on what it is ({@link #effectOf}): nothing, laughter, a bad stomach, a walk
     * that is not straight, or the ground, on their back or face down, until they come round. Only for the eyes: no
     * money moves. So many a night, one at a time, each second with this chance; how long it lasts. The figures are a
     * proposal.
     */
    private static final int A_NIGHT = 3, TOO_LONG = 20 * 60, SELLING = 90, STAGGERS = 20 * 9, LIES = 20 * 70, LIES_OVER = 20 * 50;
    private static final double LIVES_NEAR = 56;
    /** Chance each second that somebody sets out, if he is alone (the tests raise it). */
    public static double comes = 0.06;

    /** How somebody takes a substance. */
    public enum Effect { NOTHING, MERRY, SICK, DIZZY, DOWN }

    /** For each of the three substances, how many in a hundred take it each way. */
    private static final int[][] TAKES = {{30, 40, 5, 17, 8}, {8, 38, 10, 24, 20}, {12, 3, 42, 18, 25}};
    /** How long each lasts for whoever takes it best, and how much longer for whoever takes it worst (ticks). */
    private static final int MERRY = 20 * 12, SICK = 20 * 14, DIZZY = 20 * 12, OVER = 20 * 18;
    /** The tests have everybody take it the same way. */
    public static Effect always;

    /** Always the same for the same neighbour and the same thing. */
    public static Effect effectOf(UUID who, Good good) {
        int[] takes = TAKES[Math.min(good.ordinal(), TAKES.length - 1)];
        int n = new Random(who.getLeastSignificantBits() * 31 + who.getMostSignificantBits() + good.ordinal() * 7919L).nextInt(100);
        for (Effect e : Effect.values()) if ((n -= takes[e.ordinal()]) < 0) return e;
        return Effect.NOTHING;
    }

    /** How badly they take anything, from 0 to 1. */
    private static double weakness(UUID who) { return new Random(who.getMostSignificantBits() * 17 + 5).nextDouble(); }

    private enum Stage { GOING, BUYING, MERRY, SICK, STAGGERING, DOWN }

    private static final class Buyer {
        final ServerLevel level;
        final BlockPos bell;
        final UUID who;
        final Good good;
        final boolean faceDown;
        final Effect effect;
        /** Bought by night: with the sun they come round. */
        final boolean night;
        Stage stage = Stage.GOING;
        long since;
        int done;
        /** How long what they are at lasts. */
        long lies;
        BlockPos to;

        Buyer(ServerLevel level, BlockPos bell, UUID who, Good good, boolean faceDown) {
            this.level = level;
            this.bell = bell;
            this.who = who;
            this.good = good;
            this.faceDown = faceDown;
            this.effect = always != null ? always : effectOf(who, good);
            this.night = Keys.isNight(level);
            this.since = level.getGameTime();
        }

        void stage(Stage s) {
            stage = s;
            since = level.getGameTime();
            done = 0;
            lies = switch (s) {
                case MERRY -> lasts(MERRY);
                case SICK -> lasts(SICK);
                case STAGGERING -> effect == Effect.DIZZY ? lasts(DIZZY) : STAGGERS;
                case DOWN -> LIES + (long) (weakness(who) * LIES_OVER);
                default -> 0;
            };
        }

        private long lasts(int least) { return least + (long) (weakness(who) * OVER); }
    }

    private static final List<Buyer> BUYERS = new ArrayList<>();
    /** How many have come to him, by the village's bell: the night, and how many. */
    private static final Map<BlockPos, long[]> CAME = new HashMap<>();

    /** Whether this neighbour is buying from him, or is the worse for it. */
    static boolean isOut(UUID id) {
        for (Buyer b : BUYERS) if (b.who.equals(id)) return true;
        return false;
    }

    /** Whether they are lying in the street (for the game tests). */
    public static boolean isDown(UUID id) { return BUYERS.stream().anyMatch(b -> b.who.equals(id) && b.stage == Stage.DOWN); }

    private static void somebodyComes(ServerLevel level, ShopWorld.VillageEntry v, Villager him, long night) {
        long[] came = CAME.get(v.bell);
        if (came == null || came[0] != night) CAME.put(v.bell, came = new long[] {night, 0});
        if (came[1] >= A_NIGHT || level.random.nextDouble() >= comes
                || BUYERS.stream().anyMatch(b -> b.bell.equals(v.bell) && (b.stage == Stage.GOING || b.stage == Stage.BUYING))) return;
        List<Villager> up = new ArrayList<>(), abed = new ArrayList<>();
        for (Villager mc : level.getEntitiesOfClass(Villager.class, him.getBoundingBox().inflate(LIVES_NEAR, 24, LIVES_NEAR))) {
            if (mc == him || Contraband.isAsleep(mc) || TavernLife.isHere(mc.getUUID()) || Neighbours.isKeeper(v, mc.getUUID())) continue;
            if (Neighbours.isTeen(v, mc.getUUID())) continue;
            if (Rounds.canLeave(v, mc)) up.add(mc);
            else if (mc.isSleeping() && !mc.isBaby() && !mc.isNoAi() && !StaffService.hasTag(mc)
                    && v.life.person(mc.getUUID()).filter(p -> !p.isChild()).isPresent()) abed.add(mc);
        }
        List<Villager> who = up.isEmpty() ? abed : up;
        if (who.isEmpty()) return;
        Villager mc = who.get(level.random.nextInt(who.size()));
        if (mc.isSleeping()) mc.stopSleeping();
        Good good = stock(v.bell.asLong(), night).stream().filter(g -> g.ordinal() < 3).findFirst().orElse(Good.HERB_SMOKE);
        BUYERS.add(new Buyer(level, v.bell, mc.getUUID(), good, level.random.nextBoolean()));
        came[1]++;
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        for (Buyer b : List.copyOf(BUYERS)) {
            if (b.level != level) {
                if (b.level.getServer() != level.getServer()) BUYERS.remove(b); // of a world that was closed
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(b.bell);
            Villager mc = level.getEntity(b.who) instanceof Villager x && x.isAlive() ? x : null;
            if (v == null || mc == null || mc.isSleeping() || mc.isPassenger() || Hazards.isFleeing(b.who) || !goesOn(level, v, b, mc)) {
                BUYERS.remove(b);
                if (mc == null) continue;
                Gestures.stop(level, mc);
                if (!mc.isSleeping()) CustomerVisits.release(mc);
            }
        }
    }

    /** One tick of one of them. False: it is over. */
    private static boolean goesOn(ServerLevel level, ShopWorld.VillageEntry v, Buyer b, Villager mc) {
        long t = level.getGameTime() - b.since;
        Villager him = b.stage == Stage.GOING || b.stage == Stage.BUYING ? dealerOf(level, v).orElse(null) : null;
        if (b.night && !Keys.isNight(level) && b.stage.ordinal() > Stage.BUYING.ordinal()) return comesRound(level, mc);
        switch (b.stage) {
            case GOING -> {
                if (him == null || RUNNING.containsKey(him.getUUID()) || t > TOO_LONG) return false;
                if (mc.distanceTo(him) < 2.3) {
                    b.stage(Stage.BUYING);
                    return true;
                }
                Lives.openDoors(level, mc);
                Rounds.walk(mc, him.blockPosition(), 1);
            }
            case BUYING -> {
                if (him == null || RUNNING.containsKey(him.getUUID())) return false;
                CustomerVisits.stay(mc);
                CustomerVisits.look(mc, him.blockPosition().above());
                if (b.done == 0) {
                    b.done = 1;
                    Gestures.play(level, mc, Gesture.GIVE, 30, Items.EMERALD);
                } else if (b.done == 1 && t >= 30) {
                    b.done = 2;
                    Gestures.play(level, him, Gesture.GIVE, 30, b.good.item.get());
                    level.playSound(null, him.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.NEUTRAL, 0.8f, 0.8f);
                } else if (b.done == 2 && t >= 60) {
                    b.done = 3;
                    Gestures.play(level, mc, Gesture.HOLD, SELLING - 60, b.good.item.get());
                    level.playSound(null, mc.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.5f, 0.9f);
                } else if (t >= SELLING) {
                    b.to = downAt(level, him.blockPosition());
                    switch (b.effect) {
                        case NOTHING -> {
                            return comesRound(level, mc); // a shrug, and home
                        }
                        case MERRY -> b.stage(Stage.MERRY);
                        case SICK -> b.stage(Stage.SICK);
                        case DIZZY, DOWN -> b.stage(Stage.STAGGERING);
                    }
                }
            }
            case MERRY -> {
                if (t > b.lies || mc.hurtTime > 0) return comesRound(level, mc);
                stroll(mc, b, t, 60);
                if (t % 60 == 10) Gestures.play(level, mc, Gesture.LAUGH);
                else if (t % 180 == 70) Gestures.play(level, mc, Gesture.DANCE, 90);
                if (t % 15 == 0) level.sendParticles(ParticleTypes.NOTE, mc.getX(), mc.getEyeY() + 0.6, mc.getZ(), 0, level.random.nextDouble(), 0, 0, 1);
            }
            case SICK -> {
                if (t > b.lies || mc.hurtTime > 0) return comesRound(level, mc);
                stroll(mc, b, t, 70);
                // Looking at their feet, and now and then worse.
                CustomerVisits.look(mc, mc.blockPosition().relative(mc.getDirection()).below());
                if (t % 80 == 40) {
                    Vec3 mouth = mc.getEyePosition().add(mc.getViewVector(1).scale(0.35));
                    level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.SLIME_BALL)),
                            mouth.x, mouth.y - 0.2, mouth.z, 12, 0.05, 0.05, 0.05, 0.06);
                    level.playSound(null, mc.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.8f, 0.55f);
                }
                if (t % 50 == 15) level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 0.35f, 0.6f);
            }
            case STAGGERING -> {
                boolean there = b.to == null || mc.position().closerThan(Vec3.atBottomCenterOf(b.to), 1.2);
                if (b.effect == Effect.DIZZY) {
                    if (t > b.lies || mc.hurtTime > 0) return comesRound(level, mc);
                    if (there) b.to = downAt(level, mc.blockPosition());
                    if (b.to == null) return true;
                } else if (t > b.lies || there) {
                    b.stage(Stage.DOWN);
                    level.playSound(null, mc.blockPosition(), SoundEvents.PLAYER_SMALL_FALL, SoundSource.NEUTRAL, 1f, 0.8f);
                    return true;
                }
                mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(b.to, 0.35f, 0));
                // From one side to the other of where they are going.
                Vec3 on = mc.getDeltaMovement(), ahead = Vec3.atBottomCenterOf(b.to).subtract(mc.position()).multiply(1, 0, 1).normalize();
                double sway = Math.sin(t * 0.22) * 0.035;
                mc.setDeltaMovement(on.x - ahead.z * sway, on.y, on.z + ahead.x * sway);
                if (t % 60 == 20) Gestures.play(level, mc, Gesture.LAUGH);
                if (t % 8 == 0) level.sendParticles(ParticleTypes.WITCH, mc.getX(), mc.getEyeY() + 0.3, mc.getZ(), 1, 0.2, 0.1, 0.2, 0);
            }
            case DOWN -> {
                // They come round by themselves, with the sun, or if somebody hits them.
                if (t > b.lies || mc.hurtTime > 0) return comesRound(level, mc);
                CustomerVisits.stay(mc);
                mc.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
                mc.setDeltaMovement(0, mc.getDeltaMovement().y, 0);
                Gestures.hold(level, mc, b.faceDown ? Gesture.SLUMP : Gesture.LIE);
                if (t % 50 == 30) level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.25f, 0.55f);
            }
        }
        return true;
    }

    /** A few steps, and a stop: {@code stand} ticks of each hundred they do not walk. */
    private static void stroll(Villager mc, Buyer b, long t, int stand) {
        if (b.to == null || t % 100 < stand || mc.position().closerThan(Vec3.atBottomCenterOf(b.to), 1.2)) CustomerVisits.stay(mc);
        else mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(b.to, 0.35f, 0));
    }

    /** It is over: they shake themselves and go. Always false. */
    private static boolean comesRound(ServerLevel level, Villager mc) {
        Gestures.stop(level, mc);
        Ambience.later(level, 2, () -> Gestures.play(level, mc, Gesture.SHRUG));
        return false;
    }

    /** Where they end up: open ground some steps from him, or null. */
    private static BlockPos downAt(ServerLevel level, BlockPos from) {
        for (int i = 0; i < 20; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, r = 5 + level.random.nextDouble() * 6;
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, from.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r)));
            if (Math.abs(p.getY() - from.getY()) <= 2 && level.getFluidState(p.below()).isEmpty() && CustomerVisits.standable(level, p) != null) return p;
        }
        return null;
    }

    // ---------------------------------------------------------------- where he is

    public static Optional<Villager> dealerOf(ServerLevel level, ShopWorld.VillageEntry v) {
        return dealers(level, v).stream().findFirst();
    }

    private static java.util.List<Villager> dealers(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v) + 32),
                x -> x.isAlive() && x.getPersistentData().contains(DEALER)
                        && x.getPersistentData().getLong(DEALER) == v.bell.asLong());
    }

    private static Optional<IronGolem> golemNear(ServerLevel level, Villager mc) {
        return level.getEntitiesOfClass(IronGolem.class, mc.getBoundingBox().inflate(GOLEM_SEES),
                g -> !Firefighters.is(g) && !Contraband.isAsleep(g) && g.distanceTo(mc) <= GOLEM_SEES && g.hasLineOfSight(mc)).stream().findFirst();
    }

    /** He runs from the nearest golem, which goes after him, or else out of the village, and is lost to sight. */
    private static void run(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        if (level.getGameTime() >= RUNNING.get(mc.getUUID())) {
            vanish(level, mc);
            return;
        }
        Optional<IronGolem> golem = golemNear(level, mc);
        if (golem.isEmpty()) flee(level, mc, mc.position().subtract(Vec3.atCenterOf(v.bell)));
        golem.ifPresent(g -> {
            g.getNavigation().moveTo(mc, 1.0);
            flee(level, mc, mc.position().subtract(g.position()));
        });
    }

    /** That way, or as near to it as there is ground to run on: not over a roof. */
    private static void flee(ServerLevel level, Villager mc, Vec3 away) {
        if (away.horizontalDistanceSqr() < 0.01) away = new Vec3(1, 0, 0);
        double way = Math.atan2(away.z, away.x);
        for (int i = 0; i < 9; i++) {
            double a = way + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 8;
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mc.blockPosition().offset((int) (Math.cos(a) * 12), 0, (int) (Math.sin(a) * 12)));
            if (Math.abs(p.getY() - mc.getY()) > 5 || !level.getFluidState(p.below()).isEmpty()) continue;
            mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(p, 0.9f, 1));
            return;
        }
    }

    private static void vanish(ServerLevel level, Villager mc) {
        RUNNING.remove(mc.getUUID());
        letGo(level, NIGHTS.remove(mc.getUUID()));
        level.sendParticles(ParticleTypes.LARGE_SMOKE, mc.getX(), mc.getY() + 1, mc.getZ(), 20, 0.3, 0.6, 0.3, 0.01);
        mc.discard();
    }

    /** The darkest corner between walls, out in the open, not far from the bell. The same all night. */
    static Optional<BlockPos> alley(ServerLevel level, ShopWorld.VillageEntry v, long night) {
        Random random = new Random(v.bell.asLong() * 31 + night);
        BlockPos best = null;
        double bestScore = -1;
        for (int i = 0; i < 240; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = FROM_BELL + random.nextDouble() * (TO_BELL - FROM_BELL);
            BlockPos p = v.bell.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
            if (!level.isLoaded(p)) continue;
            p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            var ground = level.getBlockState(p.below());
            // On the ground, not on a roof or in somebody's field.
            if (Math.abs(p.getY() - v.bell.getY()) > 8 || !(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND)
                    || ground.is(Blocks.DIRT_PATH) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.SNOW_BLOCK))) continue;
            if (CustomerVisits.standable(level, p) == null) continue;
            int walls = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos side = p.above().relative(d);
                if (level.getBlockState(side).isCollisionShapeFullBlock(level, side)) walls++;
            }
            if (walls == 4) continue;
            double score = walls * 10 + (15 - level.getMaxLocalRawBrightness(p)) / 2.0;
            if (score > bestScore) {
                best = p;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    public static Villager stand(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at) {
        Villager x = EntityType.VILLAGER.create(level);
        x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
        x.setCustomName(Component.translatable("busybusiness.dealer.name"));
        x.setNoAi(true);
        x.setInvulnerable(true);
        float yaw = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) { // looking out of the corner
            if (level.getBlockState(at.above().relative(d)).isAir()) yaw = d.toYRot();
        }
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        x.setYHeadRot(yaw);
        x.setYBodyRot(yaw);
        x.getPersistentData().putLong(DEALER, v.bell.asLong());
        level.addFreshEntity(x);
        return x;
    }

    /** For trying it out ({@code /busybusiness dealer}): he comes now and stays five minutes. */
    public static Optional<BlockPos> bring(ServerLevel level, ShopWorld.VillageEntry v) {
        dealerOf(level, v).ifPresent(x -> vanish(level, x));
        Optional<BlockPos> at = alley(level, v, level.getDayTime() / 24000L);
        at.ifPresent(p -> {
            BROUGHT.put(v.bell, level.getGameTime() + 20 * 60 * 5);
            stand(level, v, p);
        });
        return at;
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(DEALER)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- the deal

    /** What he has tonight: always one of the substances, and four other things. */
    public static List<Good> stock(long bell, long night) {
        Random random = new Random(bell * 17 + night * 7919);
        List<Good> out = new ArrayList<>();
        out.add(Good.values()[random.nextInt(3)]);
        List<Good> rest = new ArrayList<>(List.of(Good.values()));
        rest.removeAll(out);
        Collections.shuffle(rest, random);
        out.addAll(rest.subList(0, STOCK - 1));
        return out;
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().contains(DEALER)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator() || RUNNING.containsKey(target.getUUID())) return;
        long bell = target.getPersistentData().getLong(DEALER);
        say(player, Component.translatable("busybusiness.dealer.hello"));
        for (Good g : stock(bell, player.level().getDayTime() / 24000L)) {
            ItemStack s = g.stack();
            Component name = g.count > 1 ? Component.literal(g.count + " ").append(s.getHoverName()) : s.getHoverName();
            Component what = Component.translatable("busybusiness.dealer.good." + g.name().toLowerCase(Locale.ROOT));
            player.sendSystemMessage(Component.literal(" ").append(Component.literal("[")
                    .append(Component.translatable("busybusiness.dealer.offer", name, g.price)).append("]")
                    .withStyle(x -> x.withColor(ChatFormatting.LIGHT_PURPLE)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + bell + " " + g.ordinal()))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, what)))));
        }
    }

    private static void say(ServerPlayer player, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says",
                Component.translatable("busybusiness.dealer.name"), what));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("bell", LongArgumentType.longArg())
                        .then(Commands.argument("good", IntegerArgumentType.integer(0, Good.values().length - 1))
                                .executes(ctx -> buy(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "bell"),
                                        Good.values()[IntegerArgumentType.getInteger(ctx, "good")])))));
    }

    /** The player buys one of tonight's things, beside him. Only good emeralds. Public for the game tests. */
    public static int buy(ServerPlayer player, long bell, Good good) {
        ServerLevel level = player.serverLevel();
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(bell));
        Optional<Villager> him = v == null ? Optional.empty() : dealerOf(level, v);
        if (him.isEmpty() || him.get().distanceTo(player) > 8 || RUNNING.containsKey(him.get().getUUID())
                || !stock(bell, level.getDayTime() / 24000L).contains(good)) return 0;
        if (!player.getAbilities().instabuild) {
            if (player.getInventory().countItem(Items.EMERALD) < good.price) {
                say(player, Component.translatable("busybusiness.dealer.no_money"));
                return 0;
            }
            Contraband.takeGood(player, good.price);
        }
        ItemStack stack = good.stack();
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        level.playSound(null, him.get().blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.NEUTRAL, 1f, 0.8f);
        say(player, Component.translatable("busybusiness.dealer.sold"));
        Contraband.used(player, null);
        return 1;
    }
}
