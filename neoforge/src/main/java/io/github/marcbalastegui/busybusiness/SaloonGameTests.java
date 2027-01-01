package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.core.saloon.CardTable;
import io.github.marcbalastegui.busybusiness.world.Analyst;
import io.github.marcbalastegui.busybusiness.world.CardGame;
import io.github.marcbalastegui.busybusiness.world.Neighbours;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import io.github.marcbalastegui.busybusiness.world.TavernLife;
import io.github.marcbalastegui.busybusiness.world.TownStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The card game of the saloon (approved by Marc on 30 Dec) in a real world without a head: a whole evening at the table. */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SaloonGameTests {
    private SaloonGameTests() {}

    private static int emeralds(ServerPlayer player) { return player.getInventory().countItem(Items.EMERALD); }

    private static long purses(ShopWorld.VillageEntry v, List<UUID> who) {
        return who.stream().mapToLong(id -> v.village.villager(id).orElseThrow().purse()).sum();
    }

    /**
     * Nobody without money sits down. With it, three come to the table; the player plays every hand there is, and what
     * they win or lose is what the others lose or win. Then it is over until tomorrow. The next time they get up in the
     * middle of a hand, and lose what they had in it and no more.
     */
    @GameTest(template = "floor", batch = "busybusiness_saloon_cards", timeoutTicks = 16000)
    public static void theSaloonPlaysCardsAtDusk(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new ChunkPos(2240, 1800);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 3000);
        long began = level.getGameTime();
        var step = new Object() { int n, had, hands, last = -1, staked; long since, owned; BlockPos bell; ShopWorld.VillageEntry v; List<UUID> who; };
        helper.onEachTick(() -> {
            long now = level.getGameTime(), t = now - began;
            // The same hour for as long as it takes.
            if (step.n >= 2 && level.getDayTime() % 24000 > 13000) level.setDayTime(level.getDayTime() - 1000);
            var asked = CardGame.asked(player);
            switch (step.n) {
                case 0 -> {
                    if (t <= 60) return;
                    level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(150, 60, 150), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                    world.villages().keySet().stream().filter(b -> b.closerThan(middle, 200)).toList().forEach(world::forgetVillage);
                    step.bell = TownStructure.layOut(level, "west_main", "west", 0, middle);
                    step.n = 1;
                }
                case 1 -> {
                    if (t <= 120) return;
                    player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 3.5);
                    Analyst.follow(player, UUID.randomUUID());
                    step.v = world.villages().get(step.bell);
                    if (step.v == null) return;
                    Neighbours.start(level, step.v);
                    if (t < 500 || !step.v.town.hasTavern()) return;
                    step.v.village.villagers().forEach(x -> step.v.village.takeFromPurse(x.id(), x.purse()));
                    player.setGameMode(GameType.SURVIVAL);
                    player.getInventory().clearContent();
                    player.getInventory().add(new ItemStack(Items.EMERALD, 40));
                    level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 11000);
                    helper.assertTrue(TavernLife.force(level, step.v), "it opens");
                    helper.assertTrue(CardGame.sit(level, step.v, player), "there is a stool for the player");
                    step.since = now;
                    step.n = 2;
                }
                case 2 -> { // nobody has a coin
                    helper.assertTrue(asked == null, "nobody plays with an empty purse");
                    if (now - step.since < 200) return;
                    step.v.village.villagers().forEach(x -> step.v.village.pocket(x.id(), 2000));
                    step.since = now;
                    step.n = 3;
                }
                case 3 -> { // three come and sit
                    helper.assertTrue(now - step.since < 3000, "three come to the table: " + TavernLife.inside(step.bell));
                    if (asked == null) return;
                    step.who = CardGame.rivals(player);
                    helper.assertTrue(step.who.size() == 3 && step.who.stream().distinct().count() == 3
                            && step.who.stream().allMatch(id -> level.getEntity(id) instanceof Villager x && x.isPassenger()), "three, sitting: " + step.who);
                    helper.assertTrue(asked.phase() == CardGame.Phase.ASK && emeralds(player) == 40, "and nothing is paid until one says so");
                    step.had = emeralds(player);
                    step.owned = purses(step.v, step.who);
                    step.since = now;
                    step.n = 4;
                }
                case 4 -> { // every hand there is
                    helper.assertTrue(now - step.since < 9000, "the game ends: hand " + step.hands);
                    if (CardGame.rivals(player).isEmpty()) {
                        int won = emeralds(player) - step.had;
                        long lost = step.owned - purses(step.v, step.who);
                        helper.assertTrue(step.hands >= 2 && step.hands <= CardGame.TUNING.hands(), "hands: " + step.hands);
                        helper.assertTrue(won * 100L == lost, "what one wins the others lose: " + won + ", " + lost / 100.0);
                        helper.assertTrue(won <= 15, "they brought five each: " + won);
                        helper.assertTrue(!player.isPassenger(), "and gets up");
                        BusyBusiness.LOGGER.info("The cards: {} hands in {} ticks, {} won", step.hands, now - step.since, won);
                        helper.assertTrue(CardGame.sit(level, step.v, player), "they sit down again");
                        step.since = now;
                        step.n = 5;
                        return;
                    }
                    if (asked == null || asked.question() == step.last) return;
                    step.last = asked.question();
                    step.hands = Math.max(step.hands, asked.hand());
                    if (asked.phase() == CardGame.Phase.ASK && asked.hand() > 0) for (UUID id : step.who) { // nothing gives them away now
                        if (!(level.getEntity(id) instanceof Villager x) || x.getVehicle() == null) continue;
                        float aside = net.minecraft.util.Mth.wrapDegrees(x.getYHeadRot() - x.getVehicle().getYRot());
                        helper.assertTrue(Math.abs(aside) < 30, "they look at the table: " + x.getName().getString() + " " + aside);
                    }
                    CardGame.answer(player, asked.question() - 1, 0); // too late for that one
                    CardGame.answer(player, asked.question(), 7);
                    if (asked.phase() == CardGame.Phase.ASK) CardGame.answer(player, asked.question(), CardGame.PLAY);
                    else {
                        boolean raise = (asked.options() & 1) != 0 && level.random.nextInt(3) == 0;
                        CardGame.answer(player, asked.question(), (raise ? CardTable.Move.RAISE : CardTable.Move.CALL).ordinal());
                    }
                }
                case 5 -> { // once a night
                    helper.assertTrue(asked == null, "no more today");
                    long hour = level.getDayTime();
                    level.setDayTime(Math.floorDiv(hour, 24000L) * 24000L + 15000);
                    boolean opens = io.github.marcbalastegui.busybusiness.world.Keys.mayOpen(level, player, step.v, step.v.town.tavernDoor());
                    level.setDayTime(hour);
                    helper.assertTrue(opens, "the door of the saloon is nobody's house, at night neither");
                    if (now - step.since < 100) return;
                    step.v.village.villagers().forEach(x -> step.v.village.pocket(x.id(), 2000));
                    helper.assertTrue(TavernLife.force(level, step.v), "as if it were another day");
                    step.since = now;
                    step.n = 6;
                }
                case 6 -> { // in the middle of a hand, up
                    helper.assertTrue(now - step.since < 3000, "they play again");
                    if (asked == null) return;
                    if (asked.phase() == CardGame.Phase.ASK) {
                        if (asked.hand() == 0) {
                            step.who = CardGame.rivals(player);
                            step.had = emeralds(player);
                            step.owned = purses(step.v, step.who);
                        }
                        CardGame.answer(player, asked.question(), CardGame.PLAY);
                        return;
                    }
                    step.staked = step.had - emeralds(player);
                    helper.assertTrue(step.staked >= 1, "the ante is paid");
                    player.stopRiding();
                    step.since = now;
                    step.n = 7;
                }
                case 7 -> {
                    if (now - step.since < 5) return;
                    helper.assertTrue(CardGame.rivals(player).isEmpty(), "the game is over");
                    helper.assertTrue(emeralds(player) == step.had - step.staked, "and what was on the table stays there: " + step.staked);
                    helper.assertTrue(purses(step.v, step.who) - step.owned == step.staked * 100L, "for the others");
                    level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(150, 60, 150), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                    world.forgetVillage(step.bell);
                    chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
                    helper.succeed();
                    step.n = 8;
                }
                default -> {}
            }
        });
    }
}
