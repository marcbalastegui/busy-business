package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The beerman's games that are seen (DESIGN.md 6, "VIDA"): the dice that roll over his table, and the darts, three each
 * at the board on the wall. The bets are {@link Tavern}'s. The figures are a proposal.
 */
public final class TavernGames {
    private TavernGames() {}

    // ---------------------------------------------------------------- who is playing

    /** The beerman plays with one at a time. By the village's bell, who with. */
    private static final Map<BlockPos, UUID> PLAYING = new HashMap<>();

    static boolean isPlaying(BlockPos bell) { return PLAYING.containsKey(bell); }

    static boolean isPlaying(UUID player) { return PLAYING.containsValue(player); }

    static void begin(BlockPos bell, ServerPlayer player) {
        PLAYING.put(bell, player.getUUID());
        BACK.remove(bell);
    }

    static void done(BlockPos bell) { PLAYING.remove(bell); }

    /** He goes back to his table from this place of {@code toTheLine}, or straight there from anywhere (0). */
    static void goBack(ServerLevel level, BlockPos bell, int from) { BACK.put(bell, new Back(level, from)); }

    /** What belongs to a world that was closed. */
    public static void clear() {
        PLAYING.clear();
        DARTS.clear();
        SHOWN.clear();
        BACK.clear();
        ArmWrestle.clear();
    }

    // ---------------------------------------------------------------- the dice

    private static final String DIE = BusyBusiness.MOD_ID + ":die";
    private static final float SIDE = 0.15f;
    private static final int FALL = 9, HIS_TURN = 32, SETTLED = 62, TAKEN_AWAY = 150;

    /** The things on the table and in the board, to take away. */
    private record Shown(Entity entity, long until) {}

    private static final List<Shown> SHOWN = new ArrayList<>();

    /** Two dice of the player's, two of his, and then what comes of it: only if the player is still about. */
    static void dice(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, int[] mine, int[] his, Consumer<ServerPlayer> then) {
        UUID who = player.getUUID();
        PLAYING.put(v.bell, who);
        Vec3 table = Vec3.atBottomCenterOf(v.town.diceTable()).add(0, 1.07, 0);
        throwDice(level, table, mine, -0.16);
        Ambience.later(level, HIS_TURN, () -> {
            Tavern.beermanOf(level, v).ifPresent(x -> Gestures.play(level, x, Gesture.GIVE, 24));
            throwDice(level, table, his, 0.16);
        });
        Ambience.later(level, SETTLED, () -> {
            PLAYING.remove(v.bell);
            if (level.getServer().getPlayerList().getPlayer(who) instanceof ServerPlayer p && p.level() == level) then.accept(p);
        });
    }

    private static void throwDice(ServerLevel level, Vec3 table, int[] faces, double side) {
        var random = level.random;
        for (int i = 0; i < faces.length; i++) {
            Vec3 at = table.add((i == 0 ? -0.17 : 0.17) + random.nextDouble() * 0.06, SIDE / 2, side + random.nextDouble() * 0.08);
            float yaw = random.nextFloat() * 6.28f;
            Quaternionf thrown = new Quaternionf().rotateXYZ(random.nextFloat() * 6, random.nextFloat() * 6, random.nextFloat() * 6);
            Quaternionf lands = new Quaternionf().rotateY(yaw);
            CompoundTag cube = cube("minecraft:white_concrete");
            cube.put("transformation", turned(thrown, new Vector3f(0, 0.55f, 0), SIDE, new Vector3f(0.5f)));
            Entity die = show(level, cube, at, TAKEN_AWAY);
            if (die == null) continue;
            // A tick later, so that the player's side has it in the air before it falls.
            Ambience.later(level, 2, () -> {
                CompoundTag now = die.saveWithoutId(new CompoundTag());
                now.put("transformation", turned(lands, new Vector3f(), SIDE, new Vector3f(0.5f)));
                now.putInt("start_interpolation", 0);
                now.putInt("interpolation_duration", FALL);
                die.load(now);
            });
            int face = faces[i];
            Ambience.later(level, 2 + FALL, () -> {
                level.playSound(null, at.x, at.y, at.z, SoundEvents.BONE_BLOCK_HIT, SoundSource.NEUTRAL, 0.7f, 1.6f + random.nextFloat() * 0.2f);
                // The pips: thin black tiles on the top of the cube.
                for (float[] pip : PIPS[face - 1]) {
                    CompoundTag dot = cube("minecraft:black_concrete");
                    Vector3f by = new Vector3f(pip[0] * SIDE * 0.27f, SIDE / 2, pip[1] * SIDE * 0.27f).rotate(lands);
                    CompoundTag flat = turned(lands, by, SIDE * 0.2f, new Vector3f(0.5f));
                    flat.put("scale", floats(SIDE * 0.2f, 0.006f, SIDE * 0.2f));
                    Vector3f corner = new Vector3f(SIDE * 0.1f, 0.003f, SIDE * 0.1f).rotate(lands).negate().add(by);
                    flat.put("translation", floats(corner.x, corner.y, corner.z));
                    dot.put("transformation", flat);
                    show(level, dot, at, TAKEN_AWAY - FALL);
                }
            });
        }
    }

    /** Where the pips of each face go, in thirds of the face from its middle. */
    private static final float[][][] PIPS = {
            {{0, 0}}, {{-1, -1}, {1, 1}}, {{-1, -1}, {0, 0}, {1, 1}}, {{-1, -1}, {1, 1}, {-1, 1}, {1, -1}},
            {{-1, -1}, {1, 1}, {-1, 1}, {1, -1}, {0, 0}}, {{-1, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, 0}, {1, 0}}};

    private static CompoundTag cube(String block) {
        CompoundTag cube = new CompoundTag(), of = new CompoundTag();
        cube.putString("id", "minecraft:block_display");
        of.putString("Name", block);
        cube.put("block_state", of);
        return cube;
    }

    /** Turned about the middle of the thing, which is at {@code middle} in its own measure, and moved this much. */
    private static CompoundTag turned(Quaternionf turn, Vector3f by, float scale, Vector3f middle) {
        Vector3f move = new Vector3f(middle).mul(scale).rotate(turn).negate().add(by);
        CompoundTag t = new CompoundTag();
        t.put("left_rotation", floats(turn.x, turn.y, turn.z, turn.w));
        t.put("right_rotation", floats(0, 0, 0, 1));
        t.put("translation", floats(move.x, move.y, move.z));
        t.put("scale", floats(scale, scale, scale));
        return t;
    }

    private static ListTag floats(float... n) {
        ListTag out = new ListTag();
        for (float f : n) out.add(FloatTag.valueOf(f));
        return out;
    }

    private static Entity show(ServerLevel level, CompoundTag tag, Vec3 at, int ticks) {
        Entity e = EntityType.loadEntityRecursive(tag, level, x -> x);
        if (!(e instanceof Display)) return null;
        e.moveTo(at.x, at.y, at.z, 0, 0);
        e.getPersistentData().putBoolean(DIE, true);
        level.addFreshEntity(e);
        SHOWN.add(new Shown(e, level.getGameTime() + ticks));
        return e;
    }

    /** Dice left on the table when the game was closed. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(DIE)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- the darts

    public static final int EACH = 3;
    /** The nearest to the board one may throw from, and the furthest one may go before the game is over. */
    private static final double LINE = 3.5, TOO_FAR = 14;
    /** How far from where they aim it goes, in blocks (one in three goes further): the player's, each drink's, his. */
    private static final double HAND = 0.11, PER_DRINK = 0.05, HIS_HAND = 0.15;
    private static final int BETWEEN = 12, RELEASE = 11, WAIT_FOR = 20 * 60;
    private static final double GLIDE = 0.13;

    private static final class Darts {
        final ServerLevel level;
        final BlockPos bell;
        final UUID player;
        int mine, his, thrown, landed, hisThrown, hisLanded;
        long next, ends;
        boolean swinging;
        int swingTime;
        /** Which of the places on his way he goes to now: out to the line, and back. */
        int way;

        Darts(ServerLevel level, BlockPos bell, UUID player) {
            this.level = level;
            this.bell = bell;
            this.player = player;
            this.next = level.getGameTime() + 10; // the click that chose it is not a throw
            this.ends = level.getGameTime() + WAIT_FOR;
        }
    }

    private static final Map<BlockPos, Darts> DARTS = new HashMap<>();
    /** Beermen on their way back to their table. */
    private static final Map<BlockPos, Back> BACK = new HashMap<>();

    private record Back(ServerLevel level, int way) {}

    static boolean hasBoard(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getBlockState(v.town.dartboard()).is(Blocks.TARGET);
    }

    static void darts(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        PLAYING.put(v.bell, player.getUUID());
        DARTS.put(v.bell, new Darts(level, v.bell, player.getUUID()));
        BACK.remove(v.bell);
        Tavern.beermanOf(level, v).ifPresent(Town::getUp);
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        SHOWN.removeIf(s -> {
            if (s.entity.level() != level) return s.entity.level().getServer() != level.getServer();
            if (level.getGameTime() < s.until) return false;
            s.entity.discard();
            return true;
        });
        for (Darts d : List.copyOf(DARTS.values())) {
            if (d.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(d.bell);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(d.player);
            Villager him = v == null || !v.town.hasTavern() ? null : Tavern.beermanOf(level, v).orElse(null);
            if (him == null || player == null || player.level() != level || !player.isAlive()) {
                over(d);
                continue;
            }
            step(d, v, player, him);
        }
        for (BlockPos bell : List.copyOf(BACK.keySet())) {
            if (BACK.get(bell).level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(bell);
            if (v == null) BACK.remove(bell);
            else if (v.town.hasTavern() && level.isLoaded(v.town.beermanSpot())) Tavern.beermanOf(level, v).ifPresent(x -> {
                List<BlockPos> way = v.town.toTheLine();
                int i = BACK.get(bell).way;
                if (!glide(x, way.get(i))) return;
                if (i > 0) BACK.put(bell, new Back(level, i - 1));
                else {
                    BACK.remove(bell);
                    Oddfolk.turn(x, v.town.beermanLooks().toYRot());
                    Tavern.sitDown(level, v, x);
                }
            });
        }
    }

    private static void over(Darts d) {
        DARTS.remove(d.bell);
        PLAYING.remove(d.bell);
        BACK.put(d.bell, new Back(d.level, Math.max(0, d.way - 1)));
    }

    private static void step(Darts d, ShopWorld.VillageEntry v, ServerPlayer player, Villager him) {
        ServerLevel level = d.level;
        long now = level.getGameTime();
        BlockPos board = v.town.dartboard();
        Vec3 middle = Vec3.atCenterOf(board);
        List<BlockPos> way = v.town.toTheLine();
        if (d.way < way.size() && glide(him, way.get(d.way))) d.way++;
        if (d.way == way.size()) Oddfolk.turn(him, yawTo(him.position(), middle));
        boolean swung = player.swinging && (!d.swinging || player.swingTime < d.swingTime);
        d.swinging = player.swinging;
        d.swingTime = player.swingTime;
        if (d.thrown < EACH) {
            if (now > d.ends || player.getEyePosition().distanceTo(middle) > TOO_FAR) {
                Tavern.say(player, Component.translatable("busybusiness.beerman.darts_left"));
                over(d);
                return;
            }
            if (!swung || now < d.next) return;
            if (player.getEyePosition().distanceTo(middle) < LINE) {
                player.displayClientMessage(Component.translatable("busybusiness.beerman.darts_back"), true);
                return;
            }
            d.thrown++;
            d.next = now + BETWEEN;
            double hand = HAND + PER_DRINK * Drinks.lately(player);
            fly(level, player.getEyePosition().subtract(0, 0.1, 0), player.getEyePosition().add(player.getLookAngle()
                    .scale(player.getEyePosition().distanceTo(middle))), hand, board, points -> {
                d.mine += points;
                d.landed++;
                player.displayClientMessage(Component.translatable("busybusiness.beerman.darts_yours", points, d.mine, EACH - d.landed), true);
            });
            if (d.thrown == EACH) d.next = now + 30;
            return;
        }
        if (d.hisThrown < EACH) {
            if (now < d.next || d.landed < EACH || d.way < way.size()) return;
            d.hisThrown++;
            d.next = now + 34;
            Gestures.play(level, him, Gesture.THROW, Gesture.THROW.ticks, Items.ARROW);
            Ambience.later(level, RELEASE, () -> fly(level, him.getEyePosition().subtract(0, 0.05, 0), middle, HIS_HAND, board, points -> {
                d.his += points;
                d.hisLanded++;
                player.displayClientMessage(Component.translatable("busybusiness.beerman.darts_his", points, d.his, d.mine), true);
                if (d.hisLanded == EACH) d.next = level.getGameTime() + 20;
            }));
            return;
        }
        if (d.hisLanded < EACH || now < d.next) return;
        over(d);
        Tavern.dartsOver(level, v, player, d.mine, d.his);
    }

    /** Goes there in a straight line, his legs moving. True once there. */
    static boolean glide(Villager mc, BlockPos to) {
        Vec3 left = Vec3.atBottomCenterOf(to).subtract(mc.position());
        if (left.length() <= GLIDE) {
            mc.setPos(Vec3.atBottomCenterOf(to));
            return true;
        }
        Vec3 at = mc.position().add(left.normalize().scale(GLIDE));
        mc.setPos(at);
        Oddfolk.turn(mc, yawTo(Vec3.ZERO, left));
        return false;
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90f;
    }

    /** A dart from here to about there. What it scores is told when it lands: 10 in the middle, less further out. */
    private static void fly(ServerLevel level, Vec3 from, Vec3 aim, double hand, BlockPos board, IntConsumer scored) {
        Vec3 way = aim.subtract(from).normalize();
        Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way);
        Vec3 to = aim.add(side.scale(level.random.nextGaussian() * hand)).add(up.scale(level.random.nextGaussian() * hand));
        Dart dart = new Dart(level, from, board, scored);
        Vec3 v = to.subtract(from).normalize().scale(1.4);
        dart.shoot(v.x, v.y, v.z, 1.4f, 0);
        level.addFreshEntity(dart);
        SHOWN.add(new Shown(dart, level.getGameTime() + 20 * 9));
        level.playSound(null, from.x, from.y, from.z, SoundEvents.ARROW_SHOOT, SoundSource.NEUTRAL, 0.3f, 1.7f);
    }

    /** How many points a hit here is worth, of a block of side 1 with its middle at 0. Public for the tests. */
    public static int points(double off) { return (int) Math.max(1, Math.round(10 * (1 - off / 0.55))); }

    /** An arrow for the eyes: it goes through people and nobody can pick it up. */
    private static final class Dart extends Arrow {
        private final BlockPos board;
        private IntConsumer scored;

        Dart(ServerLevel level, Vec3 at, BlockPos board, IntConsumer scored) {
            super(level, at.x, at.y, at.z, new ItemStack(Items.ARROW), null);
            this.board = board;
            this.scored = scored;
            pickup = AbstractArrow.Pickup.DISALLOWED;
            setNoGravity(true);
        }

        @Override
        protected boolean canHitEntity(Entity target) { return false; }

        @Override
        public boolean shouldBeSaved() { return false; }

        @Override
        protected void onHitBlock(BlockHitResult hit) {
            super.onHitBlock(hit);
            if (scored == null) return;
            Vec3 off = hit.getLocation().subtract(Vec3.atCenterOf(board));
            Direction.Axis through = hit.getDirection().getAxis();
            double a = through == Direction.Axis.X ? off.z : off.x, b = through == Direction.Axis.Y ? off.z : off.y;
            scored.accept(hit.getBlockPos().equals(board) ? points(Math.hypot(a, b)) : 0);
            scored = null;
        }

        @Override
        public void tick() {
            super.tick();
            // Out of a door or a window: it scores nothing.
            if (scored != null && tickCount > 40) {
                scored.accept(0);
                scored = null;
                discard();
            }
        }
    }

    // While they throw, the left hand's click neither breaks nor hits.

    private static boolean throwing(Entity player) {
        return DARTS.values().stream().anyMatch(d -> d.player.equals(player.getUUID()));
    }

    public static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getLevel().isClientSide() && throwing(event.getEntity())) event.setCanceled(true);
    }

    public static void onAttack(AttackEntityEvent event) {
        if (!event.getEntity().level().isClientSide() && throwing(event.getEntity())) event.setCanceled(true);
    }
}
