package io.github.marcbalastegui.busybusiness.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.region.Estate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * The tavern and its beerman (DESIGN.md 6, paso 8, decided by Marc on 17 Dec). The beerman never works: he sits at
 * his table by the door and does two things.
 * <ul>
 *   <li><b>Challenges</b>, for emeralds: arm wrestling ({@link ArmWrestle}), drinking
 *   (one mug after another until one of you gives in or falls) and dice.</li>
 *   <li><b>Contacts</b>: for a round, he vouches for the player at an exclusive estate, one that deals only with people
 *   it knows (and sells cheaper), and says where it is.</li>
 * </ul>
 * He also serves wine, beer and cider. Like the priest, he is not one of the villagers and is not saved.
 */
public final class Tavern {
    private Tavern() {}

    public static final String BEERMAN = BusyBusiness.MOD_ID + ":beerman";
    private static final String NAME = "busybusiness.beerman.name";
    public static final String COMMAND = BusyBusiness.MOD_ID + "_tavern";
    private static final int EVERY = 40;
    private static final int NEAR = 64;
    public static final int WINE = 2, BEER = 1, CIDER = 1, ROUND = 1;
    public static final int ARM_BET = 2, DRINK_BET = 3, DICE_BET = 1, DARTS_BET = 1;

    /** A challenge under way with a player. Not saved: a restart calls it off. */
    private static final class Contest {
        final String kind;
        final long bell;
        final int bet;
        final int his;
        int mine;

        Contest(String kind, long bell, int bet, int his) {
            this.kind = kind;
            this.bell = bell;
            this.bet = bet;
            this.his = his;
        }
    }

    private static final Map<UUID, Contest> CONTESTS = new HashMap<>();
    /** Chance that he notices the loaded dice, each throw; then no more dice that day. */
    private static final double CHEAT_CAUGHT = 0.15;
    private static final Map<UUID, Long> CHEATS = new HashMap<>();

    /** The drinking they were at is off. */
    static void forget(UUID player) { CONTESTS.remove(player); }

    private static int[] roll(Random random) { return new int[] {1 + random.nextInt(6), 1 + random.nextInt(6)}; }

    private static int sum(int[] dice) { return dice[0] + dice[1]; }

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !v.town.hasTavern() || !Presence.ready(level, v.town.beermanSpot(), 1)) continue;
            if (level.getNearestPlayer(v.bell.getX(), v.bell.getY(), v.bell.getZ(), NEAR, false) == null) continue;
            if (Presence.only(beermen(level, v), v.town.beermanSpot()).isEmpty()) BeermanHome.arrive(level, v, stand(level, v));
            beermanOf(level, v).ifPresent(x -> {
                BeermanHome.mind(level, v, x);
                if (!BeermanHome.isAway(v.bell)) Barkeep.mind(level, v, x);
            });
        }
    }

    public static Optional<Villager> beermanOf(ServerLevel level, ShopWorld.VillageEntry v) {
        return beermen(level, v).stream().findFirst();
    }

    private static java.util.List<Villager> beermen(ServerLevel level, ShopWorld.VillageEntry v) {
        Villager abroad = Brawl.abroad(level, v);
        if (abroad == null) abroad = BeermanHome.away(level, v);
        if (abroad != null) return java.util.List.of(abroad);
        return level.getEntitiesOfClass(Villager.class, new AABB(v.town.beermanSpot()).inflate(16),
                x -> x.isAlive() && x.getPersistentData().contains(BEERMAN));
    }

    public static Villager stand(ServerLevel level, ShopWorld.VillageEntry v) {
        Villager x = EntityType.VILLAGER.create(level);
        BlockPos at = v.town.barSpot();
        x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
        x.setCustomName(Component.translatable(NAME));
        x.setNoAi(true);
        x.setInvulnerable(true);
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        Oddfolk.turn(x, v.town.barLooks().toYRot());
        x.getPersistentData().putLong(BEERMAN, v.bell.asLong());
        level.addFreshEntity(x);
        return x;
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(BEERMAN)) event.setCanceled(true);
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        // On the client's side only the name tells who he is.
        boolean him = target.getPersistentData().contains(BEERMAN) || target.getCustomName() != null
                && target.getCustomName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().equals(NAME);
        if (him && event.getItemStack().getItem() instanceof io.github.marcbalastegui.busybusiness.item.DrinkItem) {
            // With a drink in hand one drinks it, looking at him or not: else the click held down only asks him again and again.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.PASS);
            return;
        }
        if (!target.getPersistentData().contains(BEERMAN)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player.isSpectator()) return;
        long bell = target.getPersistentData().getLong(BEERMAN);
        if (Brawl.isOn(BlockPos.of(bell))) return; // he is in no mood to talk
        if (BeermanHome.isAway(BlockPos.of(bell))) {
            say(player, BeermanHome.says());
            return;
        }
        Contest c = CONTESTS.get(player.getUUID());
        if (c != null && c.kind.equals("drink")) {
            drinkMenu(player, bell, c);
            return;
        }
        say(player, Component.translatable("busybusiness.beerman.hello"));
        player.sendSystemMessage(Component.literal(" ")
                .append(option(bell, "wine", Component.translatable("busybusiness.beerman.wine", WINE))).append(" ")
                .append(option(bell, "beer", Component.translatable("busybusiness.beerman.beer", BEER))).append(" ")
                .append(option(bell, "cider", Component.translatable("busybusiness.beerman.cider", CIDER))));
        player.sendSystemMessage(Component.literal(" ")
                .append(option(bell, "arm", Component.translatable("busybusiness.beerman.arm", ARM_BET))).append(" ")
                .append(option(bell, "drink", Component.translatable("busybusiness.beerman.drink", DRINK_BET))).append(" ")
                .append(option(bell, "dice", Component.translatable("busybusiness.beerman.dice", DICE_BET))).append(" ")
                .append(option(bell, "darts", Component.translatable("busybusiness.beerman.darts", DARTS_BET))));
        player.sendSystemMessage(Component.literal(" ")
                .append(option(bell, "contact", Component.translatable("busybusiness.beerman.contact", ROUND))));
    }

    static void say(ServerPlayer player, Component what) {
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says",
                Component.translatable(NAME), what));
    }

    private static Component option(long bell, String what, Component text) {
        return Component.literal("[").append(text).append("]").withStyle(s -> s.withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + bell + " " + what))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, text)));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(COMMAND)
                .then(Commands.argument("bell", LongArgumentType.longArg())
                        .then(Commands.argument("what", StringArgumentType.word())
                                .executes(ctx -> act(ctx.getSource().getPlayerOrException(),
                                        LongArgumentType.getLong(ctx, "bell"), StringArgumentType.getString(ctx, "what"))))));
    }

    /** What the player asks the beerman for, standing near him. Public for the tests. */
    public static int act(ServerPlayer player, long bell, String what) {
        ServerLevel level = player.serverLevel();
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.VillageEntry v = world.villages.get(BlockPos.of(bell));
        Optional<Villager> him = v == null ? Optional.empty() : beermanOf(level, v);
        if (him.isEmpty() || him.get().distanceTo(player) > 8 || Barkeep.isOut(v.bell) || BeermanHome.isAway(v.bell) || Brawl.isOn(v.bell)) return 0;
        Random random = new Random(player.getUUID().getLeastSignificantBits() ^ level.getGameTime());
        Contest c = CONTESTS.get(player.getUUID());
        if (java.util.Set.of("arm", "drink", "dice", "darts").contains(what) && (TavernGames.isPlaying(v.bell) || TavernGames.isPlaying(player.getUUID()))) {
            say(player, Component.translatable("busybusiness.beerman.busy"));
            return 0;
        }
        if (java.util.Set.of("arm", "drink", "dice", "darts").contains(what) && Barkeep.isServing(v.bell)) Barkeep.recall(level, v, him.get());
        switch (what) {
            case "wine", "beer", "cider" -> {
                int price = what.equals("wine") ? WINE : what.equals("beer") ? BEER : CIDER;
                Item drink = what.equals("wine") ? ModContent.WINE.get() : what.equals("beer") ? ModContent.BEER.get() : ModContent.CIDER.get();
                if (!charge(v, player, price)) return 0;
                give(player, new ItemStack(drink));
                v.village.addToTreasury(io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(price) / 10);
            }
            case "arm" -> {
                if (!ArmWrestle.canStart(level, v, player)) {
                    say(player, Component.translatable("busybusiness.beerman.arm_no_table"));
                    return 0;
                }
                if (c != null || !charge(v, player, ARM_BET)) return 0;
                ArmWrestle.start(level, v, player, him.get());
                say(player, Component.translatable("busybusiness.beerman.arm_go", Component.keybind("key.jump")));
                level.playSound(null, him.get().blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1f, 0.7f);
            }
            case "drink" -> {
                if (c != null || !charge(v, player, DRINK_BET)) return 0;
                Contest drink = new Contest("drink", bell, DRINK_BET, 3 + random.nextInt(5));
                CONTESTS.put(player.getUUID(), drink);
                say(player, Component.translatable("busybusiness.beerman.drink_go"));
                drinkMenu(player, bell, drink);
            }
            case "another" -> {
                if (c == null || !c.kind.equals("drink")) return 0;
                c.mine++;
                Gestures.play(level, him.get(), Gesture.DRINK);
                int lately = Drinks.drank(player);
                level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 1f, 1f);
                if (lately >= Drinks.FALL_AT) {
                    CONTESTS.remove(player.getUUID());
                    say(player, Component.translatable("busybusiness.beerman.drink_fell"));
                    return 1;
                }
                if (c.mine > c.his) {
                    CONTESTS.remove(player.getUUID());
                    win(level, v, player, c.bet, Component.translatable("busybusiness.beerman.drink_won", c.his));
                    return 1;
                }
                say(player, Component.translatable("busybusiness.beerman.drink_more", c.mine));
                drinkMenu(player, bell, c);
            }
            case "giveup" -> {
                if (c == null || !c.kind.equals("drink")) return 0;
                CONTESTS.remove(player.getUUID());
                Gestures.play(level, him.get(), Gesture.LAUGH);
                say(player, Component.translatable("busybusiness.beerman.drink_lost"));
            }
            case "dice" -> {
                if (Long.valueOf(level.getDayTime() / 24000L).equals(CHEATS.get(player.getUUID()))) {
                    say(player, Component.translatable("busybusiness.beerman.dice_no"));
                    return 0;
                }
                if (c != null || !charge(v, player, DICE_BET)) return 0;
                int[] mine = roll(random), his = roll(random);
                if (player.getInventory().countItem(ModContent.LOADED_DICE.get()) > 0) {
                    if (random.nextDouble() < CHEAT_CAUGHT) {
                        CHEATS.put(player.getUUID(), level.getDayTime() / 24000L);
                        say(player, Component.translatable("busybusiness.beerman.dice_cheat"));
                        v.life.standing().hearFromAfar(player.getUUID(), -3, false);
                        if (Crimes.counts(player)) Crimes.caught(level, player, v, io.github.marcbalastegui.busybusiness.core.crime.Crime.CONTRABAND);
                        else Contraband.seize(player);
                        return 1;
                    }
                    for (int i = 0; i < 2; i++) {
                        int[] again = roll(random);
                        if (sum(again) > sum(mine)) mine = again;
                    }
                }
                // What it comes to is told once the dice have stopped.
                int a = sum(mine), b = sum(his);
                TavernGames.dice(level, v, player, mine, his, p -> {
                    if (a > b) win(level, v, p, DICE_BET, Component.translatable("busybusiness.beerman.dice_won", a, b));
                    else if (a == b) {
                        give(p, new ItemStack(Items.EMERALD, DICE_BET));
                        say(p, Component.translatable("busybusiness.beerman.dice_tie", a));
                    } else {
                        beermanOf(level, v).ifPresent(x -> Gestures.play(level, x, Gesture.LAUGH));
                        say(p, Component.translatable("busybusiness.beerman.dice_lost", a, b));
                    }
                });
            }
            case "darts" -> {
                if (!TavernGames.hasBoard(level, v)) {
                    say(player, Component.translatable("busybusiness.beerman.darts_no_board"));
                    return 0;
                }
                if (c != null || !charge(v, player, DARTS_BET)) return 0;
                say(player, Component.translatable("busybusiness.beerman.darts_go", TavernGames.EACH));
                TavernGames.darts(level, v, player);
            }
            case "contact" -> {
                // Whom he spoke of and nobody has found yet, he tells of again, and for nothing.
                Optional<Estates.Entry> told = unfound(world, v, player.getUUID());
                Optional<Estates.Entry> estate = told.isPresent() ? told : nearestStranger(world, v, player.getUUID());
                if (estate.isEmpty()) {
                    say(player, Component.translatable("busybusiness.beerman.no_contact"));
                    return 0;
                }
                if (told.isEmpty() && !charge(v, player, ROUND)) return 0;
                Estate x = estate.get().estate;
                x.introduce(player.getUUID());
                world.setDirty();
                BlockPos built = estate.get().origin;
                int tx = built != null ? built.getX() : x.x(), tz = built != null ? built.getZ() : x.z();
                int dx = tx - v.bell.getX(), dz = tz - v.bell.getZ();
                int far = (int) Math.round(Math.hypot(dx, dz) / 50.0) * 50;
                say(player, Component.translatable("busybusiness.beerman.contact_given", x.name(),
                        Component.translatable("busybusiness.towards." + towards(dx, dz)), far, tx, tz,
                        new ItemStack(ShopService.item(x.kind().good)).getHoverName()));
            }
            default -> {
                return 0;
            }
        }
        return 1;
    }

    private static void drinkMenu(ServerPlayer player, long bell, Contest c) {
        player.sendSystemMessage(Component.literal(" ")
                .append(option(bell, "another", Component.translatable("busybusiness.beerman.another"))).append(" ")
                .append(option(bell, "giveup", Component.translatable("busybusiness.beerman.giveup"))));
    }

    /** The arm wrestling has ended. @param left whether the player got up halfway */
    static void armOver(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, boolean won, boolean left) {
        if (won) win(level, v, player, ARM_BET, Component.translatable("busybusiness.beerman.arm_won"));
        else {
            beermanOf(level, v).ifPresent(x -> Gestures.play(level, x, Gesture.LAUGH));
            say(player, Component.translatable(left ? "busybusiness.beerman.arm_left" : "busybusiness.beerman.arm_lost"));
        }
    }

    /** At his table he sits, if his stool is there. */
    static void sitDown(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        BlockPos at = v.town.beermanSpot();
        if (!him.isPassenger() && TavernLife.isStool(level, at)) Town.sit(level, him, at, v.town.beermanLooks(), 0.5);
        else Oddfolk.turn(him, v.town.beermanLooks().toYRot());
    }

    /** The darts are thrown: more points wins, and a draw is nobody's. */
    static void dartsOver(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, int mine, int his) {
        if (mine > his) win(level, v, player, DARTS_BET, Component.translatable("busybusiness.beerman.darts_won", mine, his));
        else if (mine == his) {
            give(player, new ItemStack(Items.EMERALD, DARTS_BET));
            say(player, Component.translatable("busybusiness.beerman.dice_tie", mine));
        } else {
            beermanOf(level, v).ifPresent(x -> Gestures.play(level, x, Gesture.LAUGH));
            say(player, Component.translatable("busybusiness.beerman.darts_lost", mine, his));
        }
    }

    /** A challenge won: the bet back twice, and a little fame in the village (the tavern talks). */
    private static void win(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, int bet, Component how) {
        give(player, new ItemStack(Items.EMERALD, bet * 2));
        beermanOf(level, v).ifPresent(x -> Gestures.play(level, x, Gesture.SHRUG));
        say(player, how);
        v.life.standing().hearFromAfar(player.getUUID(), 1, false);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.2f);
        TavernLife.cheers(level, player.blockPosition());
        ShopWorld.get(level).setDirty();
    }

    /** Which of the eight winds it lies to, from 0, the north, round by the east: with only four one went past it (Marc, 28 Dec). */
    public static int towards(double dx, double dz) {
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45), 8);
    }

    /** The estate he has already sent this player to, if nobody has been there: it is built when somebody comes near. */
    private static Optional<Estates.Entry> unfound(ShopWorld world, ShopWorld.VillageEntry v, UUID player) {
        return world.estates.values().stream()
                .filter(e -> e.estate.exclusive() && e.estate.knows(player) && e.origin == null)
                .filter(e -> Math.hypot(e.estate.x() - v.bell.getX(), e.estate.z() - v.bell.getZ()) <= 1500)
                .min(Comparator.comparingDouble(e -> Math.hypot(e.estate.x() - v.bell.getX(), e.estate.z() - v.bell.getZ())));
    }

    /** The nearest exclusive estate that does not know the player yet, within the region's reach. */
    private static Optional<Estates.Entry> nearestStranger(ShopWorld world, ShopWorld.VillageEntry v, UUID player) {
        return world.estates.values().stream()
                .filter(e -> e.estate.exclusive() && !e.estate.knows(player))
                .filter(e -> Math.hypot(e.estate.x() - v.bell.getX(), e.estate.z() - v.bell.getZ()) <= 1500)
                .min(Comparator.comparingDouble(e -> Math.hypot(e.estate.x() - v.bell.getX(), e.estate.z() - v.bell.getZ())));
    }

    /** Pays him: with fake emeralds in hand, with those first (world/Contraband). */
    private static boolean charge(ShopWorld.VillageEntry v, ServerPlayer player, int emeralds) {
        return player.getAbilities().instabuild || Contraband.pay(player, emeralds, v);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    /** Test hook: an arm wrestle paid for, that ends like this. */
    public static void armForTest(ServerPlayer player, long bell, boolean won) {
        ShopWorld.VillageEntry v = ShopWorld.get(player.serverLevel()).villages.get(BlockPos.of(bell));
        armOver(player.serverLevel(), v, player, won, false);
    }
}
