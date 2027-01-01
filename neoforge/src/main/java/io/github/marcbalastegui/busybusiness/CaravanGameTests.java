package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.core.caravan.Caravan;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.region.FarVillage;
import io.github.marcbalastegui.busybusiness.world.Analyst;
import io.github.marcbalastegui.busybusiness.world.Caravans;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The caravan of the desert (world/Caravans). */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaravanGameTests {
    private CaravanGameTests() {}

    /** Two meadows, one beside the other, a village in the first one and another heard of 200 blocks from it. */
    private static final class Road {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos bell, other;
        final List<Villager> people;
        final ServerPlayer player;
        final ShopWorld world;
        final String far;
        int n;
        long at;
        boolean led;

        Road(GameTestHelper helper, int x, int z) {
            this.helper = helper;
            level = helper.getLevel();
            other = ShopGameTests.meadow(level, x + 112, z);
            level.setBlockAndUpdate(other, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            bell = ShopGameTests.meadow(level, x, z);
            people = ShopGameTests.hamlet(helper, bell, 5, 12000);
            force(true);
            world = ShopWorld.get(level);
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.EASY, true); // others leave it peaceful, and there are no bandits then
            player = helper.makeMockServerPlayerInLevel();
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
            far = "far:caravan" + x;
            world.far.put(far, FarVillage.heardOf(far, "Pozoseco", x + 200, z, "desert", 9, 77, 0, BusyBusiness.CATALOG, BusyBusiness.TUNING, LifeTuning.defaults()));
            var t = Caravan.Tuning.defaults();
            Caravans.tuning = new Caravan.Tuning(t.camels(), t.each(), t.perBale(), t.whole(), t.late(), 150, 250, t.everyDays(), t.strays(), t.led());
        }

        void force(boolean on) {
            for (int cx = -4; cx <= 4; cx++) for (int cz = -4; cz <= 4; cz++) level.setChunkForced((other.getX() >> 4) + cx, (other.getZ() >> 4) + cz, on);
        }

        void end() {
            Caravans.tuning = Caravan.Tuning.defaults();
            world.far.remove(far);
            world.odd.caravans.clear();
            force(false);
            ShopGameTests.raze(helper, bell);
        }

        void next(int step) {
            n = step;
            at = level.getGameTime();
        }

        void hour(int hour) { level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + hour); }

        int emeralds() { return player.getInventory().countItem(Items.EMERALD); }

        int bales() { return Caravans.trip(level, bell).map(t -> Caravan.left(t.load)).orElse(-1); }

        void walk(double x) {
            player.setPos(player.getX() + x, bell.getY(), player.getZ());
            player.setOnGround(true);
        }

        /** It comes, somebody takes the job in the afternoon, and at nightfall they set off. */
        void begin() {
            if (n == 0) {
                Analyst.follow(player, people.get(0).getUUID());
                var v = world.villages().get(bell);
                helper.assertTrue(v != null, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(Caravans.come(level, world, v), "it comes");
                helper.assertTrue(!Caravans.come(level, world, v), "one at a time");
                next(1);
            }
            if (n == 1) {
                var camels = Caravans.camels(bell);
                helper.assertTrue(camels.size() == 3 && camels.stream().allMatch(Camel::isCamelSitting), "three camels sitting: " + camels);
                helper.assertTrue(camels.stream().allMatch(c -> c.getMainHandItem().getCount() == 4), "four bales on each");
                var him = Caravans.him(bell).orElse(null);
                helper.assertTrue(him != null, "and the caravaneer");
                helper.assertTrue(Caravans.trip(level, bell).orElseThrow().place.equals("Pozoseco"), "to the village heard of");
                player.setPos(him.getX() + 1, him.getY(), him.getZ() + 1);
                helper.assertTrue(Caravans.take(player, bell.asLong(), led) == 1, "the job is taken");
                helper.assertTrue(Caravans.take(player, bell.asLong()) == 0, "only once");
                helper.assertTrue(!Caravans.trip(level, bell).orElseThrow().going, "not before nightfall");
                hour(12700);
                next(2);
            }
            if (n == 2) {
                helper.assertTrue(Caravans.trip(level, bell).orElseThrow().going, "at nightfall they set off");
                helper.assertTrue(Caravans.him(bell).orElseThrow().getVehicle() == Caravans.camels(bell).get(0), "he rides the first camel");
                helper.assertTrue(level.getGameTime() > at + 70, "they get up");
                next(3);
            }
        }
    }

    /** They walk behind the player in a line, wait if the player goes too far, and pay for all that gets there. */
    @GameTest(template = "floor", batch = "busybusiness_caravan_walk", timeoutTicks = 3000)
    public static void theCaravanFollowsThePlayerThroughTheNight(GameTestHelper helper) {
        Road r = new Road(helper, 160600, 12600);
        var seen = new Object() { double gap, line, from; long since; boolean waited; };
        helper.onEachTick(() -> {
            if (r.n != 3 && r.n != 6) return;
            r.walk(0.2);
            var c = Caravans.camels(r.bell);
            if (c.size() < 3 || r.level.getGameTime() < r.at + 60) return;
            seen.gap = Math.max(seen.gap, c.get(0).distanceTo(r.player));
            seen.line = Math.max(seen.line, Math.max(c.get(0).distanceTo(c.get(1)), c.get(1).distanceTo(c.get(2))));
        });
        helper.succeedWhen(() -> {
            r.begin();
            helper.assertTrue(r.n >= 3, "ready");
            if (r.n == 3) {
                Caravans.trip(r.level, r.bell).ifPresent(t -> t.ambush = 0);
                helper.assertTrue(r.player.getX() > r.bell.getX() + 50, "on the way");
                BusyBusiness.LOGGER.info("Caravan: {} from the player and {} from each other at most", seen.gap, seen.line);
                helper.assertTrue(seen.gap < 16 && seen.line < 14, "they keep up: " + seen.gap + ", in a line: " + seen.line);
                r.walk(48);
                r.next(4);
            }
            if (r.n == 4) {
                helper.assertTrue(r.level.getGameTime() > r.at + 60, "a moment");
                seen.from = Caravans.camels(r.bell).get(0).getX();
                r.next(5);
            }
            if (r.n == 5) {
                helper.assertTrue(r.level.getGameTime() > r.at + 60, "a moment");
                helper.assertTrue(Math.abs(Caravans.camels(r.bell).get(0).getX() - seen.from) < 0.5, "too far ahead: they wait");
                r.walk(-38);
                r.next(6);
            }
            helper.assertTrue(Caravans.trip(r.level, r.bell).isEmpty(), "not there yet: " + (r.player.getX() - r.bell.getX()) + ", the first one at "
                    + Caravans.camels(r.bell).stream().map(c -> (int) (c.getX() - r.bell.getX())).toList());
            helper.assertTrue(r.emeralds() == 15, "paid for all of it: " + r.emeralds());
            r.end();
        });
    }

    /** He leads and the player rides the second camel, without steering it: round a wall, they stop for who gets down, and half is paid. */
    @GameTest(template = "floor", batch = "busybusiness_caravan_led", timeoutTicks = 4000)
    public static void theCaravaneerLeadsAndThePlayerRides(GameTestHelper helper) {
        Road r = new Road(helper, 168600, 12600);
        r.led = true;
        for (BlockPos p : BlockPos.betweenClosed(r.bell.offset(45, 0, -14), r.bell.offset(45, 3, 14))) r.level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.SANDSTONE.defaultBlockState());
        var seen = new Object() { double line, from, aside; };
        helper.onEachTick(() -> {
            var c = Caravans.camels(r.bell);
            if (r.n < 3 || c.size() < 3 || r.level.getGameTime() < r.at + 60) return;
            seen.line = Math.max(seen.line, Math.max(c.get(0).distanceTo(c.get(1)), c.get(1).distanceTo(c.get(2))));
            seen.aside = Math.max(seen.aside, Math.abs(c.get(0).getZ() - r.bell.getZ()));
        });
        helper.succeedWhen(() -> {
            r.begin();
            helper.assertTrue(r.n >= 3, "ready");
            var camels = Caravans.camels(r.bell);
            if (r.n == 3) {
                Caravans.trip(r.level, r.bell).ifPresent(t -> t.ambush = 0);
                r.player.setPos(camels.get(1).position().add(2, 0, 0));
                helper.assertTrue(Caravans.mount(r.player, r.bell), "on the second one");
                helper.assertTrue(r.player.getVehicle() == camels.get(1) && camels.get(1).getControllingPassenger() == null, "and does not steer it");
                r.next(4);
            }
            if (r.n == 4) {
                helper.assertTrue(camels.get(0).getX() > r.bell.getX() + 55, "past the wall: " + camels.stream().map(c -> c.blockPosition().subtract(r.bell).toShortString()).toList());
                helper.assertTrue(r.player.getVehicle() == camels.get(1), "still on it");
                helper.assertTrue(seen.aside > 13, "round it and not through: " + seen.aside);
                r.player.stopRiding();
                r.player.setPos(r.player.getX() - 50, r.bell.getY(), r.player.getZ());
                r.next(5);
            }
            if (r.n == 5) {
                helper.assertTrue(r.level.getGameTime() > r.at + 60, "a moment");
                seen.from = camels.get(0).getX();
                r.next(6);
            }
            if (r.n == 6) {
                helper.assertTrue(r.level.getGameTime() > r.at + 60, "a moment");
                helper.assertTrue(Math.abs(camels.get(0).getX() - seen.from) < 0.5, "they wait for whoever stays behind");
                r.player.setPos(camels.get(1).position().add(2, 0, 0));
                helper.assertTrue(Caravans.mount(r.player, r.bell), "and up again");
                r.next(7);
            }
            helper.assertTrue(Caravans.trip(r.level, r.bell).isEmpty(), "not there yet: " + camels.stream().map(c -> c.blockPosition().subtract(r.bell).toShortString()).toList());
            BusyBusiness.LOGGER.info("Caravan led: in {} ticks, {} from each other at most", r.level.getGameTime() - r.at, seen.line);
            helper.assertTrue(seen.line < 18, "in a line: " + seen.line);
            helper.assertTrue(!r.player.isPassenger(), "and gets down");
            helper.assertTrue(r.emeralds() == 7, "half of it: " + r.emeralds());
            r.end();
        });
    }

    /** The bandits go for the bales and not for the player; what is picked up goes back, what they run off with is lost, and at dawn half is paid. */
    @GameTest(template = "floor", batch = "busybusiness_caravan_bandits", timeoutTicks = 3600)
    public static void theBanditsGoForTheBales(GameTestHelper helper) {
        Road r = new Road(helper, 164600, 12600);
        var seen = new Object() { boolean fell, back, killed; int before; };
        helper.succeedWhen(() -> {
            r.begin();
            helper.assertTrue(r.n >= 3, "ready");
            if (r.n == 3) {
                helper.assertTrue(Caravans.soon(r.player), "they are on the way");
                r.next(4);
            }
            if (r.n == 4) {
                helper.assertTrue(Caravans.bandits(r.level, r.bell).size() == 3, "three bandits");
                r.next(5);
            }
            if (r.n == 5) { // the first one that falls is picked up by the player
                var fallen = Caravans.fallen(r.level, r.bell);
                helper.assertTrue(!fallen.isEmpty(), "a bale falls");
                seen.before = r.bales();
                helper.assertTrue(seen.before < 12, "and is not on the camel: " + seen.before);
                var b = fallen.get(0).position();
                r.player.setPos(b.x, b.y, b.z);
                r.next(6);
            }
            if (r.n == 6) {
                helper.assertTrue(r.level.getGameTime() > r.at + 2, "a moment");
                helper.assertTrue(r.bales() >= seen.before, "back on a camel: " + r.bales());
                r.player.setPos(r.player.getX(), r.player.getY(), r.player.getZ() + 12);
                r.next(7);
            }
            if (r.n == 7) { // one who carries his is killed: it falls again
                var thief = Caravans.bandits(r.level, r.bell).stream().filter(x -> x.getMainHandItem().is(Caravans.BALE)).findFirst().orElse(null);
                helper.assertTrue(thief != null, "one gets hold of a bale");
                int down = Caravans.fallen(r.level, r.bell).size();
                thief.kill();
                seen.before = down;
                r.next(8);
            }
            if (r.n == 8) {
                helper.assertTrue(r.level.getGameTime() > r.at + 2, "a moment");
                r.next(9);
            }
            helper.assertTrue(r.player.getHealth() == r.player.getMaxHealth(), "nobody touches the player");
            if (r.n == 9) {
                helper.assertTrue(Caravans.bandits(r.level, r.bell).isEmpty(), "they go away in the end: " + Caravans.bandits(r.level, r.bell).size());
                helper.assertTrue(!Caravans.fallen(r.level, r.bell).isEmpty(), "what the dead one carried is on the ground");
                seen.before = r.bales();
                BusyBusiness.LOGGER.info("Caravan: {} bales left after the bandits", seen.before);
                helper.assertTrue(seen.before >= 7 && seen.before < 12, "some are lost: " + seen.before);
                r.hour(23600);
                r.next(10);
            }
            helper.assertTrue(Caravans.trip(r.level, r.bell).isEmpty() && Caravans.camels(r.bell).isEmpty(), "at dawn they go home");
            helper.assertTrue(r.emeralds() == seen.before / 2, "half of what is left: " + r.emeralds() + " for " + seen.before);
            r.end();
        });
    }
}
