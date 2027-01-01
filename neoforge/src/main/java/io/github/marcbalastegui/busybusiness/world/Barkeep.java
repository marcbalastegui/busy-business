package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The beerman waits on his customers from behind the bar: whoever has just sat down, those from outside first, is
 * brought a mug that he fills there, and another one later on. With a player who wants to play he goes to his table;
 * from a fire or lava in the tavern he runs out, and comes back when it is over. Only for the eyes: the drinks of the
 * neighbours are not paid for. The figures are a proposal.
 */
public final class Barkeep {
    private Barkeep() {}

    /** Another one after this long; this near he can hand it over; and he has this long to get there. */
    private static final int ANOTHER = 20 * 150, HANDS_OVER = 45, FILLS = 36, TOO_LONG = 20 * 40;

    private static final class Job {
        final ServerLevel level;
        final UUID whom;
        final List<BlockPos> way;
        final long since;
        int at;
        /** When he got there; -1 on the way. */
        long there = -1;
        boolean back;

        Job(ServerLevel level, UUID whom, List<BlockPos> way) {
            this.level = level;
            this.whom = whom;
            this.way = way;
            this.since = level.getGameTime();
        }
    }

    /** What he is at, by the village's bell; and when each was last served. */
    private static final Map<BlockPos, Job> JOBS = new HashMap<>();
    private static final Map<UUID, Long> SERVED = new HashMap<>();
    /** The villages whose beerman is out in the street until his tavern can be gone into. */
    private static final Set<BlockPos> OUT = new HashSet<>();

    /** Whether they have something in their mug: until he has come nobody drinks. */
    static boolean hasDrink(ServerLevel level, UUID id) {
        Long t = SERVED.get(id);
        return t != null && level.getGameTime() >= t && level.getGameTime() - t < 2 * ANOTHER;
    }

    /** Whether he is up and about (for the game tests too). */
    public static boolean isServing(BlockPos bell) { return JOBS.containsKey(bell); }

    /** Whether they have been served (for the game tests). */
    public static boolean served(ServerLevel level, UUID id) { return hasDrink(level, id); }

    static void clear() {
        JOBS.clear();
        SERVED.clear();
        OUT.clear();
    }

    /** Whether he has run out of the tavern (for the game tests too). */
    public static boolean isOut(BlockPos bell) { return OUT.contains(bell); }

    /** Every second: he keeps to the bar, unless it burns. */
    static void mind(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        if (TavernGames.isPlaying(v.bell)) return;
        if (Firefighters.burnsIn(v, v.town::isTavern)) {
            if (OUT.contains(v.bell)) return;
            JOBS.remove(v.bell);
            Gestures.stop(level, him);
            BlockPos street = street(level, v);
            if (street == null || !TavernGames.walk(level, v, him, street, TavernGames.RUNS,
                    () -> Oddfolk.turn(him, (float) Math.toDegrees(Math.atan2(v.town.tavernDoor().getZ() + 0.5 - him.getZ(), v.town.tavernDoor().getX() + 0.5 - him.getX())) - 90))) return;
            OUT.add(v.bell);
            level.playSound(null, him.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1f, 0.8f);
        } else if (OUT.remove(v.bell) || !JOBS.containsKey(v.bell) && !TavernGames.isWalking(v.bell) && !isAtTheBar(v, him)) {
            TavernGames.goBack(level, v, him);
        }
    }

    /** Out of the door and some steps from it. */
    static BlockPos street(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos door = v.town.tavernDoor();
        for (int far = 7; far >= 2; far--) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos p = CustomerVisits.standable(level, door.relative(d, far));
                if (p != null && !v.town.isTavern(p) && level.canSeeSky(p) && level.getFluidState(p).isEmpty()) return p;
            }
        }
        return null;
    }

    private static boolean isAtTheBar(ShopWorld.VillageEntry v, Villager him) {
        return him.position().distanceTo(Vec3.atBottomCenterOf(v.town.barSpot())) < 1;
    }

    /** Once a second while the tavern is open. @param inside who is in their place, and where */
    static void tick(ServerLevel level, ShopWorld.VillageEntry v, Map<UUID, TavernLife.Place> inside) {
        if (JOBS.containsKey(v.bell) || TavernGames.isBusy(v.bell) || OUT.contains(v.bell) || BeermanHome.isAway(v.bell)) return;
        Villager him = Tavern.beermanOf(level, v).orElse(null);
        if (him == null || !isAtTheBar(v, him)) return;
        long now = level.getGameTime();
        SERVED.values().removeIf(t -> t > now || now - t > 4 * ANOTHER);
        // The first is whoever has waited longest; the map has those from outside before the regulars.
        UUID whom = null;
        long longest = 0;
        for (UUID id : inside.keySet()) {
            long waits = SERVED.containsKey(id) ? now - SERVED.get(id) : Long.MAX_VALUE;
            if (waits >= ANOTHER && waits > longest) {
                whom = id;
                longest = waits;
            }
        }
        if (whom == null || !(level.getEntity(whom) instanceof Villager guest)) return;
        List<BlockPos> way = way(level, v, him, inside.get(whom), inside);
        if (way.isEmpty()) { // nobody can get there: not tried again for a while
            SERVED.put(whom, now);
            return;
        }
        JOBS.put(v.bell, new Job(level, guest.getUUID(), way));
    }

    /** The blocks he goes through to somebody's side, or none. */
    private static List<BlockPos> way(ServerLevel level, ShopWorld.VillageEntry v, Villager him, TavernLife.Place place,
            Map<UUID, TavernLife.Place> inside) {
        List<BlockPos> best = List.of();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos p = place.at().offset(x, 0, z);
                if (x == 0 && z == 0 || !v.town.isTavern(p) || TavernLife.isStool(level, p)
                        || inside.values().stream().anyMatch(o -> o.at().equals(p)) || !p.equals(CustomerVisits.standable(level, p))) continue;
                List<BlockPos> way = TavernGames.way(level, him, p);
                if (way.isEmpty()) continue;
                if (best.isEmpty() || way.size() < best.size()) best = way;
            }
        }
        return best;
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        for (BlockPos bell : List.copyOf(JOBS.keySet())) {
            Job j = JOBS.get(bell);
            if (j.level != level) {
                if (j.level.getServer() != level.getServer()) JOBS.remove(bell);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(bell);
            Villager him = v == null || !v.town.hasTavern() ? null : Tavern.beermanOf(level, v).orElse(null);
            if (him == null) {
                JOBS.remove(bell);
                continue;
            }
            if (TavernGames.isBusy(bell) || level.getGameTime() - j.since > TOO_LONG) recall(level, v, him);
            else step(level, v, j, him);
        }
    }

    private static void step(ServerLevel level, ShopWorld.VillageEntry v, Job j, Villager him) {
        if (j.back) {
            if (j.at >= 0) {
                if (TavernGames.glide(him, j.way.get(j.at))) j.at--;
            } else recall(level, v, him);
            return;
        }
        long filling = level.getGameTime() - j.since;
        if (filling < FILLS) { // from the barrels at his back
            Oddfolk.turn(him, v.town.barLooks().getOpposite().toYRot());
            Gestures.hold(level, him, Gesture.HOLD, ModContent.BEER.get());
            if (filling == 8) level.playSound(null, him.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.NEUTRAL, 0.7f, 0.7f);
            return;
        }
        if (j.at < j.way.size()) {
            Gestures.hold(level, him, Gesture.HOLD, ModContent.BEER.get());
            if (TavernGames.glide(him, j.way.get(j.at))) j.at++;
            return;
        }
        long now = level.getGameTime();
        Villager guest = level.getEntity(j.whom) instanceof Villager x && x.isAlive() && x.distanceTo(him) < 3 ? x : null;
        if (guest != null) Oddfolk.turn(him, (float) Math.toDegrees(Math.atan2(guest.getZ() - him.getZ(), guest.getX() - him.getX())) - 90);
        if (j.there < 0) {
            j.there = now;
            if (guest == null) { // gone meanwhile
                j.there = now - HANDS_OVER;
                return;
            }
            Gestures.play(level, him, Gesture.GIVE, 30, ModContent.BEER.get());
            Ambience.say(level, him, 0.6f);
            SERVED.put(j.whom, now);
            Ambience.later(level, 20, () -> {
                if (!guest.isAlive()) return;
                level.playSound(null, guest.blockPosition(), SoundEvents.WOOD_PLACE, SoundSource.NEUTRAL, 0.5f, 1.3f);
                Gestures.play(level, guest, Gesture.DRINK);
            });
        } else if (now - j.there >= HANDS_OVER) {
            j.back = true;
            j.at = j.way.size() - 1;
        }
    }

    /** He leaves what he was at, and goes back to the bar unless a game calls him. */
    static void recall(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        JOBS.remove(v.bell);
        Gestures.stop(level, him);
        if (!TavernGames.isBusy(v.bell)) TavernGames.goBack(level, v, him);
    }
}
