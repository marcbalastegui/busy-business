package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import io.github.marcbalastegui.busybusiness.network.DartsPayload;
import net.neoforged.neoforge.network.PacketDistributor;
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

    /** Playing with a player, or on his way back from it. */
    static boolean isBusy(BlockPos bell) { return isPlaying(bell) || isWalking(bell); }

    static boolean isPlaying(UUID player) { return PLAYING.containsValue(player); }

    static void begin(BlockPos bell, ServerPlayer player) {
        PLAYING.put(bell, player.getUUID());
    }

    static void done(BlockPos bell) { PLAYING.remove(bell); }

    // ---------------------------------------------------------------- the beerman walks

    /** His pace indoors, and when he runs. */
    static final double RUNS = 0.24;

    private static final class Walk {
        final ServerLevel level;
        final List<BlockPos> way;
        final double pace;
        final Runnable there;
        int at;

        Walk(ServerLevel level, List<BlockPos> way, double pace, Runnable there) {
            this.level = level;
            this.way = way;
            this.pace = pace;
            this.there = there;
        }
    }

    /** By the village's bell. */
    private static final Map<BlockPos, Walk> WALKS = new HashMap<>();

    /** He stops where he is. */
    static void halt(BlockPos bell) { WALKS.remove(bell); }

    static boolean isWalking(BlockPos bell) { return WALKS.containsKey(bell); }

    /** The blocks he goes through to get there; none if he cannot. */
    static List<BlockPos> way(ServerLevel level, Villager him, BlockPos to) {
        if (him.blockPosition().equals(to)) return List.of(to);
        him.setOnGround(true); // the path finder only plans for somebody standing, and he has no legs of his own
        var path = him.getNavigation().createPath(to, 0);
        him.getNavigation().stop();
        List<BlockPos> out = new ArrayList<>();
        if (path != null && path.canReach()) for (int i = 0; i < path.getNodeCount(); i++) out.add(path.getNodePos(i));
        return out;
    }

    /** For the game tests: what is wrong with his way from behind the bar to the customers' side and to the tables; or null. */
    public static String fault(ServerLevel level, ShopWorld.VillageEntry v) {
        Villager him = v.town.hasTavern() ? Tavern.beermanOf(level, v).orElse(null) : null;
        if (him == null) return "no beerman";
        Vec3 before = him.position();
        var looks = v.town.barLooks();
        for (BlockPos to : List.of(v.town.barSpot().relative(looks, 2), byTheTable(level, v))) {
            him.moveTo(Vec3.atBottomCenterOf(v.town.barSpot()));
            List<BlockPos> way = way(level, him, to);
            him.moveTo(before);
            if (way.isEmpty()) return "no way from the bar to " + to.toShortString();
            for (BlockPos p : way) if (Ways.isFurniture(level, p) || p.getY() > v.town.barSpot().getY()) return "over the furniture at " + p.toShortString();
        }
        return null;
    }

    /** Off his stool, by its free side. */
    static void standUp(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        if (!him.isPassenger()) return;
        BlockPos stool = him.getVehicle().blockPosition();
        Town.getUp(him);
        var looks = TavernLife.stoolAt(level, stool).orElse(v.town.beermanLooks());
        him.moveTo(Vec3.atBottomCenterOf(TavernLife.beside(level, new TavernLife.Place(stool, looks, true, -1))));
    }

    /** He gets up and walks there, round the bar and the tables. False if there is no way. */
    static boolean walk(ServerLevel level, ShopWorld.VillageEntry v, Villager him, BlockPos to, double pace, Runnable there) {
        standUp(level, v, him);
        List<BlockPos> way = way(level, him, to);
        if (way.isEmpty()) return false;
        WALKS.put(v.bell, new Walk(level, way, pace, there));
        return true;
    }

    /** The same, but he is put there if somebody has built in his way: a game that has been paid for is played. */
    static void send(ServerLevel level, ShopWorld.VillageEntry v, Villager him, BlockPos to, Runnable there) {
        if (walk(level, v, him, to, GLIDE, there)) return;
        WALKS.remove(v.bell);
        him.moveTo(Vec3.atBottomCenterOf(to));
        there.run();
    }

    /** Beside his table, to sit down at it. */
    private static BlockPos byTheTable(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos at = v.town.beermanSpot();
        return TavernLife.beside(level, new TavernLife.Place(at, v.town.beermanLooks(), TavernLife.isStool(level, at), -1));
    }

    /** Back behind the bar. */
    static void goBack(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        send(level, v, him, v.town.barSpot(), () -> Oddfolk.turn(him, v.town.barLooks().toYRot()));
    }

    private static void goBack(ServerLevel level, BlockPos bell) {
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(bell);
        if (v != null && v.town.hasTavern()) Tavern.beermanOf(level, v).ifPresent(him -> goBack(level, v, him));
    }

    private static void stepOn(ServerLevel level, ShopWorld world) {
        for (BlockPos bell : List.copyOf(WALKS.keySet())) {
            Walk w = WALKS.get(bell);
            if (w.level != level) {
                if (w.level.getServer() != level.getServer()) WALKS.remove(bell);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(bell);
            Villager him = v == null || !v.town.hasTavern() ? null : Tavern.beermanOf(level, v).orElse(null);
            if (him == null) {
                WALKS.remove(bell);
                continue;
            }
            Lives.openDoor(level, him, w.way.get(w.at));
            if (!glide(him, w.way.get(w.at), w.pace) || ++w.at < w.way.size()) continue;
            WALKS.remove(bell);
            w.there.run();
        }
    }

    /** What belongs to a world that was closed. */
    public static void clear() {
        PLAYING.clear();
        DARTS.clear();
        SHOWN.clear();
        WALKS.clear();
        ArmWrestle.clear();
        CardGame.clear();
        Barkeep.clear();
        Brawl.clear();
        BeermanHome.clear();
    }

    // ---------------------------------------------------------------- the dice

    private static final String DIE = BusyBusiness.MOD_ID + ":die";
    private static final float SIDE = 0.15f;
    private static final int FALL = 9, HIS_TURN = 32, SETTLED = 62, TAKEN_AWAY = 150;

    /** The things on the table and in the board, to take away. */
    private record Shown(Entity entity, long until) {}

    private static final List<Shown> SHOWN = new ArrayList<>();

    /** He comes to his table; two dice of the player's, two of his, and then what comes of it: only if the player is still about. */
    static void dice(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, int[] mine, int[] his, Consumer<ServerPlayer> then) {
        PLAYING.put(v.bell, player.getUUID());
        Villager him = Tavern.beermanOf(level, v).orElseThrow();
        send(level, v, him, byTheTable(level, v), () -> {
            Tavern.sitDown(level, v, him);
            roll(level, v, player, mine, his, then);
        });
    }

    private static void roll(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, int[] mine, int[] his, Consumer<ServerPlayer> then) {
        UUID who = player.getUUID();
        Vec3 table = Vec3.atBottomCenterOf(v.town.diceTable()).add(0, 1.07, 0);
        throwDice(level, table, mine, -0.16);
        Ambience.later(level, HIS_TURN, () -> {
            Tavern.beermanOf(level, v).ifPresent(x -> Gestures.play(level, x, Gesture.GIVE, 24));
            throwDice(level, table, his, 0.16);
        });
        Ambience.later(level, SETTLED, () -> {
            PLAYING.remove(v.bell);
            // Unless they play again at once, Barkeep has him back at the bar.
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
    /** Into his throw, when the dart leaves his hand. */
    public static final int RELEASE = 11;
    private static final int BETWEEN = 12, WAIT_FOR = 20 * 60;
    private static final double GLIDE = 0.13;

    private static final class Darts {
        final ServerLevel level;
        final BlockPos bell;
        final UUID player;
        int mine, his, thrown, landed, hisThrown, hisLanded;
        long next, ends;
        boolean clicked;
        /** Whether he is at the line. */
        boolean there;

        Darts(ServerLevel level, BlockPos bell, UUID player) {
            this.level = level;
            this.bell = bell;
            this.player = player;
            this.next = level.getGameTime() + 10; // the click that chose it is not a throw
            this.ends = level.getGameTime() + WAIT_FOR;
        }
    }

    private static final Map<BlockPos, Darts> DARTS = new HashMap<>();

    static boolean hasBoard(ServerLevel level, ShopWorld.VillageEntry v) {
        return level.getBlockState(v.town.dartboard()).is(Blocks.TARGET);
    }

    static void darts(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        PLAYING.put(v.bell, player.getUUID());
        Darts d = new Darts(level, v.bell, player.getUUID());
        DARTS.put(v.bell, d);
        turn(player, true);
        Tavern.beermanOf(level, v).ifPresent(him -> {
            Gestures.stop(level, him); // no drink halfway
            him.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ARROW)); // his mug is put away (client/GestureModel)
            send(level, v, him, v.town.dartsLine(), () -> {
                d.there = true;
                him.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.ARROW));
            });
        });
    }

    /** It is the player's turn to throw, or no longer: their right click is for that (client/DartsTurn). */
    private static void turn(ServerPlayer player, boolean theirs) {
        if (player.connection != null && player.connection.hasChannel(DartsPayload.TYPE)) PacketDistributor.sendToPlayer(player, new DartsPayload(theirs));
    }

    /** The player clicks to throw one. */
    public static void throwDart(ServerPlayer player) {
        for (Darts d : DARTS.values()) if (d.player.equals(player.getUUID())) d.clicked = true;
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
        stepOn(level, world);
    }

    private static void over(Darts d) {
        DARTS.remove(d.bell);
        PLAYING.remove(d.bell);
        if (d.level.getServer().getPlayerList().getPlayer(d.player) instanceof ServerPlayer player) turn(player, false);
        ShopWorld.VillageEntry v = ShopWorld.get(d.level).villages.get(d.bell);
        if (v != null && v.town.hasTavern()) Tavern.beermanOf(d.level, v).ifPresent(him -> {
            him.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            him.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        });
        goBack(d.level, d.bell);
    }

    private static void step(Darts d, ShopWorld.VillageEntry v, ServerPlayer player, Villager him) {
        ServerLevel level = d.level;
        long now = level.getGameTime();
        BlockPos board = v.town.dartboard();
        Vec3 middle = Vec3.atCenterOf(board);
        if (d.there) Oddfolk.turn(him, yawTo(him.position(), middle));
        boolean clicked = d.clicked;
        d.clicked = false;
        if (d.thrown < EACH) {
            if (now > d.ends || player.getEyePosition().distanceTo(middle) > TOO_FAR) {
                Tavern.say(player, Component.translatable("busybusiness.beerman.darts_left"));
                over(d);
                return;
            }
            if (!clicked || now < d.next) return;
            if (player.getEyePosition().distanceTo(middle) < LINE) {
                player.displayClientMessage(Component.translatable("busybusiness.beerman.darts_back"), true);
                return;
            }
            d.thrown++;
            d.next = now + BETWEEN;
            double hand = HAND + PER_DRINK * Drinks.lately(player);
            fly(level, player, player.getEyePosition().subtract(0, 0.1, 0), player.getEyePosition().add(player.getLookAngle()
                    .scale(player.getEyePosition().distanceTo(middle))), hand, board, points -> {
                d.mine += points;
                d.landed++;
                player.displayClientMessage(Component.translatable("busybusiness.beerman.darts_yours", points, d.mine, EACH - d.landed), true);
            });
            if (d.thrown == EACH) {
                d.next = now + 30;
                turn(player, false);
            }
            return;
        }
        if (d.hisThrown < EACH) {
            if (now < d.next || d.landed < EACH || !d.there) return;
            d.hisThrown++;
            d.next = now + 34;
            Gestures.play(level, him, Gesture.THROW, Gesture.THROW.ticks, Items.ARROW);
            boolean last = d.hisThrown == EACH;
            Ambience.later(level, RELEASE, () -> {
                if (last) him.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                fly(level, him, him.getEyePosition().subtract(0, 0.05, 0), middle, HIS_HAND, board, points -> {
                    d.his += points;
                    d.hisLanded++;
                    player.displayClientMessage(Component.translatable("busybusiness.beerman.darts_his", points, d.his, d.mine), true);
                    if (d.hisLanded == EACH) d.next = level.getGameTime() + 20;
                });
            });
            return;
        }
        if (d.hisLanded < EACH || now < d.next) return;
        over(d);
        Tavern.dartsOver(level, v, player, d.mine, d.his);
    }

    /** Goes there in a straight line, his legs moving. True once there. */
    static boolean glide(Villager mc, BlockPos to) { return glide(mc, to, GLIDE); }

    static boolean glide(Villager mc, BlockPos to, double pace) {
        Vec3 left = Vec3.atBottomCenterOf(to).subtract(mc.position());
        if (left.length() <= pace) {
            mc.setPos(Vec3.atBottomCenterOf(to));
            return true;
        }
        Vec3 at = mc.position().add(left.normalize().scale(pace));
        mc.setPos(at);
        Oddfolk.turn(mc, yawTo(Vec3.ZERO, left));
        return false;
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90f;
    }

    /** A dart from here to about there. What it scores is told when it lands: 10 in the middle, less further out. */
    private static void fly(ServerLevel level, Entity thrower, Vec3 from, Vec3 aim, double hand, BlockPos board, IntConsumer scored) {
        Vec3 way = aim.subtract(from).normalize();
        Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way);
        Vec3 to = aim.add(side.scale(level.random.nextGaussian() * hand)).add(up.scale(level.random.nextGaussian() * hand));
        DartEntity dart = new DartEntity(level, from, thrower, board, scored);
        Vec3 v = to.subtract(from).normalize().scale(1.4);
        dart.shoot(v.x, v.y, v.z, 1.4f, 0);
        level.addFreshEntity(dart);
        SHOWN.add(new Shown(dart, level.getGameTime() + 20 * 9));
        level.playSound(null, from.x, from.y, from.z, SoundEvents.ARROW_SHOOT, SoundSource.NEUTRAL, 0.3f, 1.7f);
    }

    /** How many points a hit here is worth, of a block of side 1 with its middle at 0. Public for the tests. */
    public static int points(double off) { return (int) Math.max(1, Math.round(10 * (1 - off / 0.55))); }

    /** For the game tests: a dart from here straight to there, thrown by nobody of the two; what it scores is told. */
    public static void flyForTest(ServerLevel level, Entity thrower, Vec3 from, Vec3 aim, BlockPos board, IntConsumer scored) {
        fly(level, thrower, from, aim, 0, board, scored);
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
