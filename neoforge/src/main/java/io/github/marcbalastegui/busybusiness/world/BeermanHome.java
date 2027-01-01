package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The beerman has a house (Marc, 1 Jan: he stood in the empty tavern through the worst of a storm). A bed of the village is
 * his; he shuts late and goes to it, and when everybody is sent home by a storm so is he, running. He is back at his bar in
 * the morning, or when it is over. Without a bed to spare he stays where he always was.
 */
public final class BeermanHome {
    private BeermanHome() {}

    /** He leaves when the last of them have gone; till dawn. */
    private static final int LEAVES = 17600;
    private static final double STROLLS = 0.12;
    /** How far he finds his way, ticks until he tries again, and how near nobody may be for him to be simply there. */
    private static final int FAR = 128, AGAIN = 100, UNSEEN = 24;

    private enum Stage { GOING, THERE, COMING }

    private static final class Trip {
        final ServerLevel level;
        final UUID him;
        Stage stage = Stage.GOING;
        List<BlockPos> way = List.of();
        int at;
        long tried = Long.MIN_VALUE;

        Trip(ServerLevel level, UUID him) {
            this.level = level;
            this.him = him;
        }
    }

    /** By the village's bell: those who are not at their tavern. */
    private static final Map<BlockPos, Trip> TRIPS = new HashMap<>();

    static void clear() { TRIPS.clear(); }

    /** Whether he is at home, or on his way there or back: nobody is served. */
    public static boolean isAway(BlockPos bell) { return TRIPS.containsKey(bell); }

    /** For the tests. */
    public static boolean isHome(BlockPos bell) { return TRIPS.get(bell) instanceof Trip t && t.stage == Stage.THERE; }

    /** Him, if he is not at his tavern; else null. */
    static Villager away(ServerLevel level, ShopWorld.VillageEntry v) {
        Trip t = TRIPS.get(v.bell);
        if (t == null || t.level != level) return null;
        if (level.getEntity(t.him) instanceof Villager him && him.isAlive()) return him;
        TRIPS.remove(v.bell); // his part of the village is not there any more; he is put where he should be when it is
        return null;
    }

    private static boolean wants(ServerLevel level, ShopWorld.VillageEntry v) {
        return Downpours.keepsHome(level, v) || Math.floorMod(level.getDayTime(), 24000L) >= LEAVES && !CardGame.isOn(v.bell);
    }

    /** His bed, his from the day there is one to spare in a house; or null. */
    public static BlockPos bed(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos his = v.town.beermanBed;
        if (his != null) {
            if (!level.isLoaded(his) || level.getBlockState(his).getBlock() instanceof BedBlock) return his;
            v.town.beermanBed = null;
        }
        var poi = level.getPoiManager();
        BlockPos near = v.town.barSpot();
        BlockPos free = poi.getInRange(h -> h.is(PoiTypes.HOME), v.bell, ShopService.radius(v), PoiManager.Occupancy.HAS_SPACE).map(r -> r.getPos())
                .filter(p -> v.town.isHouse(p) && level.getBlockState(p).getBlock() instanceof BedBlock && Downpours.indoors(level, p) != null)
                .min(Comparator.comparingDouble(p -> p.distSqr(near))).map(BlockPos::immutable).orElse(null);
        if (free == null || poi.take(h -> h.is(PoiTypes.HOME), (h, p) -> p.equals(free), free, 1).isEmpty()) return null;
        v.town.beermanBed = free;
        ShopWorld.get(level).setDirty();
        return free;
    }

    /** He has just been put in the world: if he should be at home by now, there he is. */
    static void arrive(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        if (!wants(level, v) || !(bed(level, v) instanceof BlockPos bed) || !Presence.ready(level, bed) || Downpours.indoors(level, bed) == null) return;
        Trip t = new Trip(level, him.getUUID());
        TRIPS.put(v.bell, t);
        him.moveTo(Vec3.atBottomCenterOf(Downpours.indoors(level, bed)));
        there(v, t, him);
    }

    /** Every two seconds: whether it is time to go, or to be back. */
    static void mind(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        Trip t = TRIPS.get(v.bell);
        boolean home = wants(level, v);
        if (t == null) {
            if (!home || TavernGames.isPlaying(v.bell) || Brawl.isOn(v.bell) || Barkeep.isOut(v.bell) || bed(level, v) == null) return;
            if (Barkeep.isServing(v.bell)) Barkeep.recall(level, v, him);
            TavernGames.halt(v.bell);
            TavernGames.standUp(level, v, him);
            TRIPS.put(v.bell, t = new Trip(level, him.getUUID()));
        } else if (home == (t.stage != Stage.COMING)) return;
        t.stage = home ? Stage.GOING : Stage.COMING;
        t.way = List.of();
        t.tried = Long.MIN_VALUE;
        if (him.isSleeping()) {
            him.stopSleeping();
            if (Downpours.indoors(level, v.town.beermanBed) instanceof BlockPos in) him.moveTo(Vec3.atBottomCenterOf(in));
        }
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        for (BlockPos bell : List.copyOf(TRIPS.keySet())) {
            Trip t = TRIPS.get(bell);
            if (t.level != level) {
                if (t.level.getServer() != level.getServer()) TRIPS.remove(bell);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(bell);
            Villager him = v == null || !v.town.hasTavern() ? null : away(level, v);
            if (him == null) TRIPS.remove(bell);
            else if (t.stage == Stage.THERE) {
                // Woken by somebody: back to bed.
                if (!him.isSleeping() && level.getGameTime() % 40 == 0 && v.town.beermanBed != null) Oddfolk.sleep(him, v.town.beermanBed, true);
            } else step(level, v, t, him);
        }
    }

    private static void step(ServerLevel level, ShopWorld.VillageEntry v, Trip t, Villager him) {
        BlockPos bed = bed(level, v), to = t.stage == Stage.COMING ? v.town.barSpot() : bed == null || !level.isLoaded(bed) ? null : Downpours.indoors(level, bed);
        if (to == null) { // somebody has taken his bed away
            t.stage = Stage.COMING;
            return;
        }
        long now = level.getGameTime();
        if (t.way.isEmpty()) {
            if (t.tried != Long.MIN_VALUE && now - t.tried < AGAIN) return;
            boolean again = t.tried != Long.MIN_VALUE;
            t.tried = now;
            t.way = way(level, him, to);
            t.at = 0;
            if (t.way.isEmpty()) {
                // No way there: once nobody looks, or after trying, he is there all the same.
                if (!again && level.getNearestPlayer(him, UNSEEN) != null) return;
                him.moveTo(Vec3.atBottomCenterOf(to));
                arrived(level, v, t, him);
                return;
            }
        }
        boolean storm = Downpours.keepsHome(level, v);
        BlockPos next = t.way.get(t.at);
        Lives.openDoor(level, him, next);
        if (storm && level.canSeeSky(him.blockPosition().above())) Gestures.hold(level, him, Gesture.COVER);
        if (!TavernGames.glide(him, next, storm ? TavernGames.RUNS : STROLLS) || ++t.at < t.way.size()) return;
        arrived(level, v, t, him);
    }

    private static List<BlockPos> way(ServerLevel level, Villager him, BlockPos to) {
        him.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(FAR);
        him.getNavigation().setMaxVisitedNodesMultiplier(6);
        return TavernGames.way(level, him, to);
    }

    private static void arrived(ServerLevel level, ShopWorld.VillageEntry v, Trip t, Villager him) {
        Gestures.stop(level, him);
        if (t.stage == Stage.GOING) there(v, t, him);
        else {
            TRIPS.remove(v.bell);
            Oddfolk.turn(him, v.town.barLooks().toYRot());
        }
    }

    private static void there(ShopWorld.VillageEntry v, Trip t, Villager him) {
        t.stage = Stage.THERE;
        Oddfolk.sleep(him, v.town.beermanBed, true);
    }

    static Component says() { return Component.translatable("busybusiness.beerman.shut"); }
}
