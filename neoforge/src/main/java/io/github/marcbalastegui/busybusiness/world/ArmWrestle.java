package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.network.ArmPayload;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Arm wrestling with the beerman (DESIGN.md 6, "VIDA", decided by Marc on 24 Dec): both sit with their arms on the
 * table, and the bar leans to one side or the other. The player pushes in time with him, not as fast as they can; he
 * feints now and then, and there is a moment for the last pull. The figures are a proposal.
 */
public final class ArmWrestle {
    private ArmWrestle() {}

    /** What the next beat is: a push, one he only pretends, the player's moment to finish it, and his. */
    public enum Beat { PUSH, FEINT, YOURS, HIS }

    public enum End { NONE, WON, LOST }

    /** One bout, by itself: it knows nothing of the world. The lean goes from -1 (his) to 1 (the player's). */
    public static final class Bout {
        /** Ticks from the beat: a good push, and one that counts at all. */
        public static final int GOOD = 2, LATE = 4;
        /** A feint is seen for what it is this long before the beat, less and less as the bout goes on. */
        private static final int TELL = 9, TELL_LEAST = 7;
        private static final int FIRST = 40, SLOW = 26, FAST = 14, FORCED = 16, MOST = 32;
        private static final double PUSH = 0.15, WEAK = 0.07, MISS = 0.2, TIRES = 0.07, FELL = 0.25, SAW = 0.03, STRAY = 0.05, SPENT = 0.4;
        private static final double FINISH = 0.7, FEINTS = 0.3;

        private final RandomSource random;
        /** How strong he is today. */
        private final double strength;
        private double lean;
        private long at;
        private Beat beat = Beat.PUSH;
        private boolean answered, told;
        private int beats = 1;
        private End end = End.NONE;

        public Bout(RandomSource random, long now) {
            this.random = random;
            this.strength = 0.8 + random.nextDouble() * 0.45;
            this.at = now + FIRST;
        }

        public double lean() { return lean; }

        /** When the next beat is, or the one being judged. */
        public long at() { return at; }

        public End end() { return end; }

        /** What can be seen of the beat: a feint looks like a push until its tell. */
        public Beat seen(long now) { return beat == Beat.FEINT && now < tell() ? Beat.PUSH : beat; }

        private long tell() { return at - Math.max(TELL_LEAST, TELL - beats / 8); }

        /** The player pushes, at this moment. */
        public void press(long when) {
            if (end != End.NONE) return;
            long off = Math.abs(when - at);
            if (answered || off > LATE) {
                lean(-STRAY); // out of time: only tires them
                return;
            }
            answered = true;
            switch (beat) {
                case PUSH -> lean(off <= GOOD ? PUSH : WEAK);
                case FEINT -> lean(-FELL);
                case YOURS -> {
                    if (off <= GOOD) end = End.WON;
                    else lean(-SPENT);
                }
                case HIS -> lean = -0.35;
            }
        }

        /** @param lag how many ticks later the player's pushes get here. Returns whether something changed to be seen. */
        public boolean tick(long now, int lag) {
            if (end != End.NONE) return false;
            if (now < at + LATE + 1 + lag) {
                if (beat != Beat.FEINT || told || now < tell()) return false;
                told = true;
                return true;
            }
            if (!answered) {
                switch (beat) {
                    case PUSH -> lean(-MISS * strength);
                    case FEINT -> lean(SAW);
                    case YOURS -> lean(-SPENT);
                    case HIS -> end = End.LOST;
                }
            }
            if (end != End.NONE) return true;
            lean(-TIRES * strength);
            if (beats >= MOST) {
                end = lean > 0 ? End.WON : End.LOST;
                return true;
            }
            at += Math.max(FAST, SLOW - beats * 6 / 10) + random.nextInt(4);
            at = Math.max(at, now + 8);
            boolean forced = beats >= FORCED;
            beat = lean >= FINISH || forced && lean > 0 ? Beat.YOURS : lean <= -FINISH || forced ? Beat.HIS
                    : beats > 2 && beat != Beat.FEINT && random.nextDouble() < FEINTS ? Beat.FEINT : Beat.PUSH;
            answered = told = false;
            beats++;
            return true;
        }

        private void lean(double by) { lean = Math.max(-0.99, Math.min(0.99, lean + by)); }
    }

    // ---------------------------------------------------------------- at the table

    /** Where the two of them sit, and the table between. */
    record Seats(TavernLife.Place his, TavernLife.Place yours, BlockPos table) {}

    private static final class Match {
        final ServerLevel level;
        final BlockPos bell;
        final UUID player;
        final Seats seats;
        final long since;
        Bout bout;
        /** When it was won or lost: the arm stays down a moment before he gets up. */
        long pinned = -1;

        Match(ServerLevel level, BlockPos bell, UUID player, Seats seats) {
            this.level = level;
            this.bell = bell;
            this.player = player;
            this.seats = seats;
            this.since = level.getGameTime();
        }
    }

    private static final Map<BlockPos, Match> MATCHES = new HashMap<>();
    /** They sit this much nearer the table than who only drinks. */
    static final double LEAN_IN = 0.3;
    private static final int MOST_LAG = 8, GIVES_UP = 20 * 10, PINNED = 16;

    static void clear() { MATCHES.clear(); }

    /** Whether they need this stool now. */
    static boolean uses(BlockPos stool) {
        return MATCHES.values().stream().anyMatch(m -> m.seats.his.at().equals(stool) || m.seats.yours.at().equals(stool));
    }

    /** Whether there are two stools and nobody else's player on them. */
    static boolean canStart(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        Seats s = v.town.armSeats().orElse(null);
        if (s == null || !TavernLife.isStool(level, s.his.at()) || !TavernLife.isStool(level, s.yours.at())) return false;
        return level.players().stream().noneMatch(p -> p != player && p.isPassenger()
                && (p.getVehicle().blockPosition().equals(s.his.at()) || p.getVehicle().blockPosition().equals(s.yours.at())));
    }

    static void start(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player, Villager him) {
        Seats s = v.town.armSeats().orElseThrow();
        TavernGames.begin(v.bell, player);
        MATCHES.put(v.bell, new Match(level, v.bell, player.getUUID(), s));
        // The regulars leave them the table.
        TavernLife.clear(s.his.at());
        TavernLife.clear(s.yours.at());
        player.stopRiding();
        TavernGames.send(level, v, him, TavernLife.beside(level, s.his), () -> { });
    }

    /** The bout of this player, for the tests. */
    public static Bout bout(ServerPlayer player) {
        for (Match m : MATCHES.values()) if (m.player.equals(player.getUUID())) return m.bout; // null until both sit
        return null;
    }

    /** The player's push has arrived: it is judged when they made it, by how far away their game is. */
    public static void push(ServerPlayer player) {
        for (Match m : MATCHES.values()) {
            if (!m.player.equals(player.getUUID()) || m.bout == null || m.level != player.level()) continue;
            m.bout.press(m.level.getGameTime() - lag(player));
            send(m, player);
            return;
        }
    }

    private static int lag(ServerPlayer player) { return Math.min(MOST_LAG, Math.round(player.connection.latency() / 50f)); }

    static void steer(ServerLevel level, ShopWorld world) {
        for (Match m : List.copyOf(MATCHES.values())) {
            if (m.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(m.bell);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(m.player);
            Villager him = v == null || !v.town.hasTavern() ? null : Tavern.beermanOf(level, v).orElse(null);
            if (him == null || player == null || player.level() != level || !player.isAlive()) {
                over(m, him, player);
                continue;
            }
            if (m.bout == null) {
                sitDown(m, v, him, player);
                continue;
            }
            // Getting up is giving up.
            if (!player.isPassenger()) {
                over(m, him, player);
                Tavern.armOver(level, v, player, false, true);
                continue;
            }
            Gestures.hold(level, him, Gesture.ARM);
            boolean changed = m.bout.tick(level.getGameTime(), lag(player));
            if (m.bout.end() != End.NONE) {
                if (m.pinned < 0) {
                    m.pinned = level.getGameTime();
                    send(m, player);
                }
                if (level.getGameTime() - m.pinned < PINNED) continue;
                boolean won = m.bout.end() == End.WON;
                over(m, him, player);
                Tavern.armOver(level, v, player, won, false);
            } else if (changed) send(m, player);
        }
    }

    private static void sitDown(Match m, ShopWorld.VillageEntry v, Villager him, ServerPlayer player) {
        ServerLevel level = m.level;
        if (level.getGameTime() - m.since > GIVES_UP) { // something is in the way
            over(m, him, player);
            Tavern.armOver(level, v, player, false, true);
            return;
        }
        if (TavernGames.isWalking(m.bell)) return;
        if (!him.isPassenger()) {
            if (!Town.sit(level, him, m.seats.his.at(), m.seats.his.looks(), 0.5, LEAN_IN)) return;
            Oddfolk.turn(him, m.seats.his.looks().toYRot());
        }
        if (!player.isPassenger() && !Town.sit(level, player, m.seats.yours.at(), m.seats.yours.looks(), 0.5, LEAN_IN)) return;
        Vec3 hands = Vec3.atBottomCenterOf(m.seats.table).add(0, 1.3, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, hands);
        m.bout = new Bout(level.random, level.getGameTime());
        Gestures.hold(level, him, Gesture.ARM);
        send(m, player);
    }

    private static void over(Match m, Villager him, ServerPlayer player) {
        MATCHES.remove(m.bell);
        TavernGames.done(m.bell);
        if (him != null) {
            tell(m, him, player, true);
            ShopWorld.VillageEntry v = ShopWorld.get(m.level).villages.get(m.bell);
            if (v != null && v.town.hasTavern()) TavernGames.goBack(m.level, v, him);
            else Town.getUp(him);
        }
    }

    private static void send(Match m, ServerPlayer player) {
        ShopWorld.VillageEntry v = ShopWorld.get(m.level).villages.get(m.bell);
        if (v != null) Tavern.beermanOf(m.level, v).ifPresent(him -> tell(m, him, player, false));
    }

    private static void tell(Match m, Villager him, ServerPlayer player, boolean over) {
        if (m.bout == null) return;
        PacketDistributor.sendToPlayersTrackingEntity(him, new ArmPayload(him.getId(), player == null ? -1 : player.getId(),
                m.seats.table, m.seats.yours.looks(), (float) (m.bout.end() == End.WON ? 1 : m.bout.end() == End.LOST ? -1 : m.bout.lean()),
                m.bout.at(), m.bout.seen(m.level.getGameTime()), over));
    }
}
