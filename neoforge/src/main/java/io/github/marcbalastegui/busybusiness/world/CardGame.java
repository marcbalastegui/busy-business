package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.saloon.CardTable;
import io.github.marcbalastegui.busybusiness.core.saloon.CardTuning;
import io.github.marcbalastegui.busybusiness.core.saloon.Tell;
import io.github.marcbalastegui.busybusiness.network.CardsPayload;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The card game of the saloon, only in the west (DESIGN.md 6, approved by Marc on 30 Dec): in the evening three
 * neighbours with money sit at the table by the door, and whoever takes the stool left plays against them. The rules are
 * {@link CardTable}'s; here is who sits, the emeralds that change hands, and the gestures that give them away. The money
 * is theirs: nobody makes any. Once a night, and nothing of it is saved but that.
 */
public final class CardGame {
    private CardGame() {}

    public static final CardTuning TUNING = CardTuning.defaults();

    /** Asked whether they play the next hand; the cards are dealt; somebody's turn; it is over, and the cards are seen. */
    public enum Phase { ASK, DEAL, TURN, SHOW }

    /** The answers when asked for a hand; in a turn, they are those of {@link CardTable.Move}. */
    public static final int PLAY = 0, LEAVE = 1;

    private static final int ANSWERS = 20 * 30, DEALS = 24, THINKS = 84, HESITATES = 20, SHOWS = 100, FOLDED = 56, TELL_AT = 18, TELLS = 56, SEEN = 32;
    // They think long enough to turn to who it is, and what gives them away comes after that: it was missed (Marc, 1 Jan).
    /** More than anybody can lose in a hand: for who plays without spending, in creative. */
    private static final int PLENTY = 64;

    /** The four stools round the table, the player's first. */
    record Seats(List<TavernLife.Place> places, BlockPos table) {}

    private static final class Game {
        final ServerLevel level;
        final BlockPos bell;
        final Seats seats;
        final UUID player;
        /** Who sits at each; the player at 0. */
        final UUID[] who = new UUID[CardTable.SEATS];
        final CardTable table = new CardTable(TUNING);
        final Random random;
        Phase phase = Phase.ASK;
        long until, tellAt = -1;
        /** What is asked, each time another number: an answer that comes late is for nothing. */
        int question, answer = -1;
        int net;
        boolean settled = true;
        Component line = Component.empty();
        /** What the last one did in this hand. */
        Component acted;

        Game(ServerLevel level, BlockPos bell, Seats seats, UUID player) {
            this.level = level;
            this.bell = bell;
            this.seats = seats;
            this.player = player;
            this.random = new Random(level.random.nextLong());
        }
    }

    /** By the village's bell. */
    private static final Map<BlockPos, Game> GAMES = new HashMap<>();
    /** Who looks at the door, and until when. */
    private static final Map<UUID, Long> GLANCES = new HashMap<>();

    static void clear() {
        GAMES.clear();
        GLANCES.clear();
    }

    /** Whether this neighbour is at a game now: they do nothing else, and do not go home halfway. */
    static boolean isPlaying(UUID id) {
        for (Game g : GAMES.values()) for (int i = 1; i < g.who.length; i++) if (id.equals(g.who[i])) return true;
        return false;
    }

    static boolean isOn(BlockPos bell) { return GAMES.containsKey(bell); }

    /** Whether they look away from the table, at the door. */
    static boolean glances(ServerLevel level, UUID id) {
        Long until = GLANCES.get(id);
        return until != null && level.getGameTime() < until;
    }

    /** Whether there is still a game to be played here tonight. */
    static boolean isDue(ShopWorld.VillageEntry v) { return v.town.cardSeats().isPresent() && v.town.cardsDay != ShopService.today(v); }

    /** Whether they have what it takes to sit down. */
    static boolean canPlay(ShopWorld.VillageEntry v, UUID id) { return purse(v, id) >= TUNING.least(); }

    /** In whole emeralds. */
    private static int purse(ShopWorld.VillageEntry v, UUID id) {
        return (int) (v.village.villager(id).map(x -> x.purse()).orElse(0L) / Money.SCALE);
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime();
        GLANCES.values().removeIf(t -> t < now - 100 || t > now + 24000);
        for (Game g : List.copyOf(GAMES.values())) {
            if (g.level != level) {
                if (g.level.getServer() != level.getServer()) GAMES.remove(g.bell);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(g.bell);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(g.player);
            if (v == null || !v.town.hasTavern() || !areAllThere(g)) callOff(g, v, player);
            else if (player == null || !sits(player, level, g.seats)) quit(g, v, player);
            else step(g, v, player, now);
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isPassenger() || player.isSpectator()) continue;
            for (ShopWorld.VillageEntry v : world.villages.values()) {
                Seats s = v.life == null || !v.town.hasTavern() ? null : v.town.cardSeats().orElse(null);
                if (s != null && !GAMES.containsKey(v.bell) && sits(player, level, s)) welcome(level, v, s, player);
            }
        }
    }

    private static boolean sits(ServerPlayer player, ServerLevel level, Seats s) {
        return player.isAlive() && player.level() == level && player.isPassenger() && player.getVehicle().blockPosition().equals(s.places.get(0).at());
    }

    private static boolean areAllThere(Game g) {
        for (int i = 1; i < g.who.length; i++) {
            if (!g.who[i].equals(TavernLife.sitsAt(g.bell, g.seats.places.get(i).at())) || villager(g, i) == null) return false;
        }
        return true;
    }

    private static Villager villager(Game g, int seat) {
        return g.level.getEntity(g.who[seat]) instanceof Villager mc && mc.isAlive() ? mc : null;
    }

    /** Somebody has taken the free stool: they play if the three are there; if not, they are told why. */
    private static void welcome(ServerLevel level, ShopWorld.VillageEntry v, Seats s, ServerPlayer player) {
        Game g = new Game(level, v.bell, s, player.getUUID());
        g.who[CardTable.PLAYER] = player.getUUID();
        int in = 0;
        for (int i = 1; i < g.who.length; i++) if ((g.who[i] = TavernLife.sitsAt(v.bell, s.places.get(i).at())) != null) in++;
        if (isDue(v) && in == CardTable.SEATS - 1 && !TavernLife.isLate(level, v.bell)) {
            // They may have been here since before the table was theirs, or have spent it meanwhile.
            boolean money = true;
            for (int i = 1; i < g.who.length; i++) money &= canPlay(v, g.who[i]);
            if (money) {
                GAMES.put(v.bell, g);
                face(player, s);
                player.displayClientMessage(Component.empty(), true); // they are no longer missing
                ask(g, player);
                return;
            }
        }
        if (level.getGameTime() % 40 != 0) return;
        String why = !isDue(v) ? "played" : TavernLife.isLate(level, v.bell) ? "closed" : TavernLife.lacksPlayers(v.bell) ? "nobody" : "coming";
        player.displayClientMessage(Component.translatable("busybusiness.cards." + why), true);
    }

    private static void step(Game g, ShopWorld.VillageEntry v, ServerPlayer player, long now) {
        int answer = g.answer;
        g.answer = -1;
        switch (g.phase) {
            case ASK -> {
                if (answer == PLAY) deal(g, v, player);
                else if (answer == LEAVE || now >= g.until) over(g, v, player);
            }
            case DEAL -> {
                if (now >= g.until) turn(g, v, player);
            }
            case TURN -> {
                if (g.table.turn() == CardTable.PLAYER) {
                    if (answer < 0 && now < g.until) return;
                    int have = have(player);
                    CardTable.Move move = answer < 0 ? CardTable.Move.FOLD : CardTable.Move.values()[answer];
                    // They may have dropped them meanwhile.
                    if (g.table.owed() > have) move = CardTable.Move.FOLD;
                    act(g, v, player, move);
                    return;
                }
                if (g.tellAt >= 0 && now >= g.tellAt) {
                    g.tellAt = -1;
                    tell(g, g.table.turn());
                }
                if (now >= g.until) act(g, v, player, g.table.decide());
            }
            case SHOW -> {
                if (now < g.until) return;
                g.table.setStack(CardTable.PLAYER, have(player));
                purses(g, v);
                if (TavernLife.isLate(g.level, g.bell) || !g.table.canDeal()) over(g, v, player);
                else ask(g, player);
            }
        }
    }

    // ---------------------------------------------------------------- the game

    /** What the player can put on the table: real emeralds, no others are taken here. */
    private static int have(ServerPlayer player) {
        return player.getAbilities().instabuild ? PLENTY : Math.min(PLENTY, player.getInventory().countItem(Items.EMERALD));
    }

    /** No neighbour plays with more than there is in their purse. */
    private static void purses(Game g, ShopWorld.VillageEntry v) {
        for (int i = 1; i < g.who.length; i++) g.table.setStack(i, Math.min(g.table.stack(i), purse(v, g.who[i])));
    }

    private static void ask(Game g, ServerPlayer player) {
        phase(g, Phase.ASK, ANSWERS);
        g.line = Component.translatable(g.table.hand() == 0 ? "busybusiness.cards.rules" : "busybusiness.cards.again");
        send(g, false);
    }

    private static void phase(Game g, Phase phase, int ticks) {
        g.phase = phase;
        g.until = g.level.getGameTime() + ticks;
        g.question++;
        g.answer = -1;
        g.tellAt = -1;
    }

    private static void deal(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        g.table.setStack(CardTable.PLAYER, have(player));
        purses(g, v);
        if (!g.table.canDeal()) {
            player.displayClientMessage(Component.translatable("busybusiness.estate.no_money", TUNING.ante()), true);
            over(g, v, player);
            return;
        }
        v.town.cardsDay = ShopService.today(v);
        ShopWorld.get(g.level).setDirty();
        g.table.deal(g.random);
        g.settled = false;
        take(player, g.table.staked(CardTable.PLAYER));
        phase(g, Phase.DEAL, DEALS);
        g.line = Component.translatable("busybusiness.cards.dealt");
        g.acted = null;
        for (int i = 0; i < CardTable.SEATS; i++) Ambience.later(g.level, 2 + i * 5, () -> sound(g, SoundEvents.BOOK_PAGE_TURN, 0.6f, 1.5f));
        send(g, false);
    }

    private static void turn(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        g.table.setStack(CardTable.PLAYER, have(player));
        if (g.table.turn() == CardTable.PLAYER) phase(g, Phase.TURN, ANSWERS);
        else {
            phase(g, Phase.TURN, THINKS + g.random.nextInt(HESITATES));
            Component who = Component.translatable("busybusiness.cards.thinks", name(v, g.who[g.table.turn()]));
            g.line = g.acted == null ? who : g.acted.copy().append(". ").append(who);
            if (g.table.tells(g.random)) g.tellAt = g.level.getGameTime() + TELL_AT;
        }
        send(g, false);
    }

    private static void act(Game g, ShopWorld.VillageEntry v, ServerPlayer player, CardTable.Move move) {
        g.table.setStack(CardTable.PLAYER, have(player));
        int seat = g.table.turn(), before = g.table.staked(seat);
        boolean raises = move == CardTable.Move.RAISE && g.table.canRaise();
        g.table.act(move);
        int paid = g.table.staked(seat) - before;
        if (seat == CardTable.PLAYER) take(player, paid);
        else {
            Villager mc = villager(g, seat);
            if (move == CardTable.Move.FOLD) Gestures.play(g.level, mc, Gesture.SHRUG, 24);
            else Gestures.play(g.level, mc, Gesture.GIVE, 18, paid > 0 ? Items.EMERALD : Items.AIR);
        }
        String did = move == CardTable.Move.FOLD ? "folds" : raises ? "raises" : paid > 0 ? "calls" : "checks";
        g.line = seat == CardTable.PLAYER ? Component.translatable("busybusiness.cards.you_" + did)
                : Component.translatable("busybusiness.cards." + did, name(v, g.who[seat]));
        g.acted = g.line;
        if (paid > 0) sound(g, SoundEvents.AMETHYST_BLOCK_PLACE, 0.6f, 1.3f);
        else sound(g, move == CardTable.Move.FOLD ? SoundEvents.BOOK_PAGE_TURN : SoundEvents.WOOD_HIT, 0.5f, 1.1f);
        if (g.table.isOver()) show(g, v, player);
        else turn(g, v, player);
    }

    /** What gives them away, if they are bluffing; and now and then if they are not. */
    private static void tell(Game g, int seat) {
        Villager mc = villager(g, seat);
        switch (Tell.of(g.who[seat])) {
            case DOOR -> {
                GLANCES.put(g.who[seat], g.level.getGameTime() + TELLS);
                g.level.playSound(null, mc.blockPosition(), SoundEvents.LADDER_STEP, SoundSource.NEUTRAL, 0.5f, 0.6f); // the chair
            }
            case SCRATCH -> Gestures.play(g.level, mc, Gesture.SCRATCH, TELLS);
            case SIP -> Gestures.play(g.level, mc, Gesture.DRINK, TELLS);
            case DRUM -> Gestures.play(g.level, mc, Gesture.DRUM, TELLS);
        }
    }

    private static void show(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        settle(g, v, player);
        int winner = g.table.winner(), pot = g.table.pot();
        phase(g, Phase.SHOW, g.table.isShown() ? SHOWS : FOLDED);
        g.line = winner == CardTable.PLAYER ? Component.translatable("busybusiness.cards.you_win", pot)
                : Component.translatable("busybusiness.cards.wins", name(v, g.who[winner]), pot);
        if (g.table.isShown()) sound(g, SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.1f);
        if (winner == CardTable.PLAYER) sound(g, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4f, 0.8f);
        else Ambience.later(g.level, 20, () -> {
            if (villager(g, winner) != null) Gestures.play(g.level, villager(g, winner), Gesture.LAUGH, 40);
        });
        send(g, false);
    }

    /** The hand is over: what each has lost goes to who won it. */
    private static void settle(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        if (g.settled) return;
        g.settled = true;
        for (int i = 1; i < g.who.length; i++) {
            long change = g.table.change(i) * Money.SCALE;
            if (change < 0) v.village.takeFromPurse(g.who[i], -change);
            else v.village.pocket(g.who[i], change);
        }
        g.net += g.table.change(CardTable.PLAYER);
        if (g.table.winner() == CardTable.PLAYER && player != null) give(player, g.table.pot());
        ShopWorld.get(g.level).setDirty();
    }

    /** They get up, or are gone: what they had on the table stays there. */
    private static void quit(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        if (!g.settled) {
            g.table.leave(g.random);
            settle(g, v, player);
        }
        over(g, v, player);
    }

    /** One of the others has had to go: nobody wins, and each takes back their own. */
    private static void callOff(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        if (player != null) {
            if (!g.settled) give(player, player.getAbilities().instabuild ? 0 : g.table.staked(CardTable.PLAYER));
            player.sendSystemMessage(Component.translatable("busybusiness.cards.called_off"));
        }
        close(g);
    }

    private static void over(Game g, ShopWorld.VillageEntry v, ServerPlayer player) {
        close(g);
        if (player == null) return;
        if (sits(player, g.level, g.seats)) player.stopRiding();
        if (g.table.hand() == 0) return;
        player.sendSystemMessage(g.net == 0 ? Component.translatable("busybusiness.cards.over_even")
                : Component.translatable((g.net > 0 ? "busybusiness.cards.over_won" : "busybusiness.cards.over_lost") + (Math.abs(g.net) == 1 ? ".one" : ""), Math.abs(g.net)));
        if (g.net <= 0) return;
        // As with the beerman's challenges: the saloon talks.
        v.life.standing().hearFromAfar(player.getUUID(), 1, false);
        g.level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.2f);
        TavernLife.cheers(g.level, g.seats.table);
        ShopWorld.get(g.level).setDirty();
    }

    private static void close(Game g) {
        GAMES.remove(g.bell);
        send(g, true);
    }

    private static void take(ServerPlayer player, int emeralds) {
        if (!player.getAbilities().instabuild) Contraband.takeGood(player, emeralds);
    }

    private static void give(ServerPlayer player, int emeralds) {
        if (emeralds <= 0) return;
        ItemStack stack = new ItemStack(Items.EMERALD, emeralds);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static String name(ShopWorld.VillageEntry v, UUID id) { return v.life.person(id).map(Person::given).orElse("?"); }

    private static void sound(Game g, SoundEvent what, float volume, float pitch) {
        g.level.playSound(null, g.seats.table.above(), what, SoundSource.NEUTRAL, volume, pitch);
    }

    /** Whoever leaves the world in the middle of a hand loses what they had in it: before they are saved. */
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (Game g : List.copyOf(GAMES.values())) {
            ShopWorld.VillageEntry v = ShopWorld.get(g.level).villages.get(g.bell);
            if (g.player.equals(player.getUUID()) && v != null) quit(g, v, player);
        }
    }

    // ---------------------------------------------------------------- what the players see and answer

    /** The player's answer to what they were asked. */
    public static void answer(ServerPlayer player, int question, int answer) {
        for (Game g : GAMES.values()) {
            if (!g.player.equals(player.getUUID()) || g.question != question || answer < 0 || answer > 2 || (options(g) >> answer & 1) == 0) continue;
            g.answer = answer;
        }
    }

    /** What can be answered now, a bit for each. */
    private static int options(Game g) {
        if (g.phase == Phase.ASK) return 1 << PLAY | 1 << LEAVE;
        if (g.phase != Phase.TURN || g.table.turn() != CardTable.PLAYER) return 0;
        int out = 1 << CardTable.Move.FOLD.ordinal();
        if (g.table.stack(CardTable.PLAYER) >= g.table.owed()) out |= 1 << CardTable.Move.CALL.ordinal();
        if (g.table.canRaise()) out |= 1 << CardTable.Move.RAISE.ordinal();
        return out;
    }

    /** What this player sees of it: of the cards face down, only their own. */
    private static CardsPayload seen(Game g, ServerPlayer by, boolean over) {
        CardTable t = g.table;
        boolean theirs = by.getUUID().equals(g.player), dealt = g.phase != Phase.ASK;
        int[] cards = new int[CardTable.SEATS];
        int live = 0;
        for (int i = 0; i < cards.length; i++) {
            if (!dealt || !t.isLive(i)) continue;
            live |= 1 << i;
            if (g.phase == Phase.SHOW && t.isShown()) cards[i] = t.card(i);
        }
        return new CardsPayload(g.seats.table, g.seats.places.get(0).looks(), theirs, g.phase, g.question, theirs ? options(g) : 0,
                g.until, dealt ? t.pot() : 0, g.phase == Phase.TURN ? t.owed() : 0, theirs && dealt ? t.card(CardTable.PLAYER) : 0,
                g.phase == Phase.ASK ? Math.min(TUNING.hands(), t.hand() + 1) : t.hand(), live, cards, g.phase == Phase.TURN ? t.turn() : -1, g.line, over);
    }

    private static void send(Game g, boolean over) {
        for (ServerPlayer p : g.level.players()) {
            if (p.connection == null || !p.connection.hasChannel(CardsPayload.TYPE)) continue;
            if (p.getUUID().equals(g.player) || p.blockPosition().closerThan(g.seats.table, SEEN)) PacketDistributor.sendToPlayer(p, seen(g, p, over));
        }
    }

    /** They play now, whatever the hour, and with money: those of a new village have too little for days ({@code /busybusiness cards}). */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.cardSeats().isEmpty() || !TavernLife.force(level, v)) return false;
        v.village.villagers().forEach(x -> v.village.pocket(x.id(), TUNING.least() * Money.SCALE - x.purse()));
        ShopWorld.get(level).setDirty();
        return true;
    }

    // ---------------------------------------------------------------- for the game tests

    /** What the player at a game is asked now, or null if they are asked nothing. */
    public record Asked(Phase phase, int question, int options, int hand, int pot, int owed) {}

    public static Asked asked(ServerPlayer player) {
        for (Game g : GAMES.values()) {
            if (g.player.equals(player.getUUID()) && options(g) != 0) return new Asked(g.phase, g.question, options(g), g.table.hand(), g.table.pot(), g.table.owed());
        }
        return null;
    }

    /** How far back those of the cards sit: there are four around one block, and each has to see the faces of the others. */
    static final double BACK = -0.22;

    static boolean isSeat(ServerLevel level, BlockPos at) {
        return ShopWorld.get(level).villages.values().stream().anyMatch(v -> v.town.isTavern(at) && v.town.cardSeats().filter(s -> s.places.stream().anyMatch(p -> p.at().equals(at))).isPresent());
    }

    private static void face(ServerPlayer player, Seats s) { player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atBottomCenterOf(s.table).add(0, 1.3, 0)); }

    /** On the stool that is left for them. */
    public static boolean sit(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        Seats s = v.town.cardSeats().orElse(null);
        if (s == null || !TavernLife.isStool(level, s.places.get(0).at()) || !Town.sit(level, player, s.places.get(0).at(), s.places.get(0).looks(), 0.5, BACK)) return false;
        face(player, s);
        return true;
    }

    /** The three they play against; empty if they are at no game. */
    public static List<UUID> rivals(ServerPlayer player) {
        for (Game g : GAMES.values()) if (g.player.equals(player.getUUID())) return List.of(g.who[1], g.who[2], g.who[3]);
        return List.of();
    }
}
