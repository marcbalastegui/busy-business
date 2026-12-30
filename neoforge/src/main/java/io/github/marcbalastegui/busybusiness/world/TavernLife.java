package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The tavern in the evening (DESIGN.md 6, "VIDA"): regulars who come in, sit down, drink, talk and raise their mugs,
 * and some nights a minstrel who sings to them. Only for the eyes and ears: nobody pays, nothing is saved. Who comes and
 * when, and the verses, are a proposal.
 */
public final class TavernLife {
    private TavernLife() {}

    /** From before dusk until they go to bed, each a little before or after; and the minstrel's hours. */
    private static final int FROM = 10500, UNTIL = 17000, LEAVE_OVER = 1500, SINGS_FROM = 12500, SINGS_UNTIL = 15800;
    /** The minstrel comes one night in so many. */
    private static final int MINSTREL_ONE_IN = 3;
    /** With a player this near there is somebody to see it; people live this near the tavern; one in so many grown-ups goes. */
    private static final double NEAR = 96, LIVE_NEAR = 80, UNSEEN = 32;
    private static final int ONE_IN = 8, AT_LEAST = 2;
    /** A new regular sets out every so often (seconds); whoever gets no nearer in so long gives it up (ticks). */
    private static final int COMES_EVERY = 4, STUCK = 400;
    private static final int FORCED_TICKS = 20 * 300, CHEERS_AGAIN = 20 * 8;
    private static final double SIT_FROM = 1.8, STOOL = 0.5;
    /** The minstrel comes from this far, and is put in his place if he has not got there by himself. */
    private static final int COME_FROM = 28, ARRIVES = 20 * 60, GONE = 20 * 90;

    /** A place to drink at. @param table whom they drink with: those of the same one */
    record Place(BlockPos at, Direction looks, boolean stool, int table) {}

    /** The table of the card game ({@link CardGame}), where the saloon has one. */
    static final int CARDS = 50;

    private static final class Regular {
        final UUID id;
        final Place place;
        final int leaves;
        boolean in;
        double nearest = Double.MAX_VALUE;
        long since;

        Regular(UUID id, Place place, int leaves, long now) {
            this.id = id;
            this.place = place;
            this.leaves = leaves;
            this.since = now;
        }
    }

    private enum Stage { COMING, SINGING, LEAVING }

    private static final class Room {
        final ServerLevel level;
        final List<Regular> regulars = new ArrayList<>();
        /** Who could not get here tonight. */
        final Set<UUID> lost = new HashSet<>();
        long forcedUntil, cheered, second;
        boolean sang;
        /** Nobody else in the village has the money to sit at the cards. */
        boolean lacksPlayers;
        // The minstrel.
        UUID minstrel;
        Stage stage;
        long stageSince, songSince;
        int song, verse;
        BlockPos away;

        Room(ServerLevel level) { this.level = level; }
    }

    private static final Map<BlockPos, Room> ROOMS = new HashMap<>();

    /** Whether this villager is at the tavern or at the eating house, or on their way. */
    public static boolean isHere(UUID id) {
        for (Room r : ROOMS.values()) for (Regular x : r.regulars) if (x.id.equals(id)) return true;
        return Diners.isHere(id);
    }

    /** How many regulars are in their place now. */
    public static int inside(BlockPos bell) {
        Room r = ROOMS.get(bell);
        return r == null ? 0 : (int) r.regulars.stream().filter(x -> x.in).count();
    }

    /** Who sits on this stool now, of the regulars; or null. */
    static UUID sitsAt(BlockPos bell, BlockPos stool) {
        Room r = ROOMS.get(bell);
        if (r == null) return null;
        for (Regular x : r.regulars) if (x.in && x.place.at.equals(stool)) return x.id;
        return null;
    }

    /** Whether it is not the hour to begin a hand of cards. */
    static boolean isLate(ServerLevel level, BlockPos bell) {
        Room r = ROOMS.get(bell);
        int hour = (int) Math.floorMod(level.getDayTime(), 24000L);
        return r == null || level.getGameTime() >= r.forcedUntil && (hour < FROM || hour >= UNTIL);
    }

    static boolean lacksPlayers(BlockPos bell) {
        Room r = ROOMS.get(bell);
        return r != null && r.lacksPlayers;
    }

    public static boolean isSinging(BlockPos bell) {
        Room r = ROOMS.get(bell);
        return r != null && r.stage == Stage.SINGING;
    }

    /** It opens now for five minutes, whatever the hour, and the minstrel comes ({@code /busybusiness tavern}). */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v) {
        if (!v.town.hasTavern()) return false;
        Room r = room(level, v);
        r.forcedUntil = level.getGameTime() + FORCED_TICKS;
        r.lost.clear();
        r.sang = false;
        v.town.cardsDay = -1; // and another game, if there has been one
        return true;
    }

    private static Room room(ServerLevel level, ShopWorld.VillageEntry v) {
        Room r = ROOMS.get(v.bell);
        if (r == null || r.level != level) ROOMS.put(v.bell, r = new Room(level));
        return r;
    }

    // ---------------------------------------------------------------- once a second: who comes and what they do

    static void tick(ServerLevel level, ShopWorld world) {
        ROOMS.values().removeIf(r -> r.level.getServer() != level.getServer());
        long now = level.getGameTime();
        int hour = (int) Math.floorMod(level.getDayTime(), 24000L);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !v.town.hasTavern()) continue;
            BlockPos spot = v.town.beermanSpot();
            if (!Presence.ready(level, spot, 1) || !near(level, spot, NEAR)) {
                Room gone = ROOMS.get(v.bell);
                if (gone != null && gone.level == level) close(gone);
                continue;
            }
            if (v.town.tavernFurnished < Town.Places.TAVERN_FURNITURE) Town.furnishTavern(level, v);
            Room r = room(level, v);
            r.second++;
            boolean forced = now < r.forcedUntil;
            boolean open = !Pillagers.occupied(v) && !Downpours.keepsHome(level, v) && !Firefighters.burnsIn(v, v.town::isTavern) && (forced || hour >= FROM && hour < UNTIL && !Feasts.isToday(level, v)
                    || CardGame.isOn(v.bell)); // the hand is finished
            if (!open) {
                close(r);
                r.lost.clear();
                r.sang = false;
                continue;
            }
            fill(r, v, spot, hour, forced);
            Map<UUID, Place> inside = new java.util.LinkedHashMap<>(Travellers.inside(v.bell));
            r.regulars.stream().filter(x -> x.in && !CardGame.isPlaying(x.id)).forEach(x -> inside.put(x.id, x.place)); // a sip may be a tell
            Barkeep.tick(level, v, inside);
            r.regulars.stream().filter(x -> x.in).toList().forEach(x -> evening(r, x));
            boolean night = Math.floorMod(level.getDayTime() / 24000L * 7 + v.bell.asLong() * 31, MINSTREL_ONE_IN) == 0
                    && hour >= SINGS_FROM && hour < SINGS_UNTIL;
            if (r.minstrel == null && !r.sang && (forced || night)) come(r, v);
            else if (r.stage == Stage.SINGING && !forced && !night) leave(r);
        }
    }

    private static boolean near(ServerLevel level, BlockPos at, double reach) {
        return level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), reach, false) != null;
    }

    private static void fill(Room r, ShopWorld.VillageEntry v, BlockPos spot, int hour, boolean forced) {
        // Those of the cards first, and they are not counted with the rest.
        if (CardGame.isDue(v) && fillCards(r, v, spot, hour, forced)) return;
        List<Place> places = v.town.tavernPlaces();
        int grown = (int) v.life.people().stream().filter(p -> !p.isChild()).count();
        if (r.regulars.stream().filter(x -> x.place.table != CARDS).count() >= Math.min(places.size(), Math.max(AT_LEAST, grown / ONE_IN))) return;
        boolean unseen = !near(r.level, spot, UNSEEN);
        if (!unseen && r.second % COMES_EVERY != 0) return;
        // Beside somebody who is already there, if they can.
        Set<Integer> tables = new HashSet<>();
        r.regulars.forEach(x -> tables.add(x.place.table));
        Optional<Place> place = places.stream().filter(p -> r.regulars.stream().noneMatch(x -> x.place.at.equals(p.at)))
                .filter(p -> !p.stool || isStool(r.level, p.at) && !Town.isTaken(r.level, p.at) && !ArmWrestle.uses(p.at))
                .filter(p -> !Travellers.has(p.at))
                .min(Comparator.comparingInt(p -> tables.contains(p.table) ? 0 : 1));
        if (place.isEmpty()) return;
        invite(r, v, spot, hour, forced, unseen, place.get());
    }

    /** Somebody with money for the cards sets out for their table. False if there is nobody to call, or nobody is missing. */
    private static boolean fillCards(Room r, ShopWorld.VillageEntry v, BlockPos spot, int hour, boolean forced) {
        List<Place> places = v.town.cardSeats().orElseThrow().places();
        Optional<Place> place = places.stream().skip(1).filter(p -> r.regulars.stream().noneMatch(x -> x.place.at.equals(p.at)))
                .filter(p -> isStool(r.level, p.at) && !Town.isTaken(r.level, p.at)).findFirst();
        if (place.isEmpty()) {
            r.lacksPlayers = false;
            return false;
        }
        boolean unseen = !near(r.level, spot, UNSEEN);
        if (!unseen && r.second % COMES_EVERY != 0) return true;
        r.lacksPlayers = !invite(r, v, spot, hour, forced, unseen, place.get());
        return !r.lacksPlayers;
    }

    /** Whoever would like it most sets out for this place. False if nobody can come. */
    private static boolean invite(Room r, ShopWorld.VillageEntry v, BlockPos spot, int hour, boolean forced, boolean unseen, Place place) {
        boolean cards = place.table == CARDS;
        // The same ones most evenings: some have it nearer, some like it more.
        Villager who = null;
        double best = Double.MAX_VALUE;
        for (Person p : v.life.people()) {
            if (p.isChild() || r.lost.contains(p.id()) || cards && !CardGame.canPlay(v, p.id()) || !(r.level.getEntity(p.id()) instanceof Villager mc)
                    || !mc.blockPosition().closerThan(spot, LIVE_NEAR)) continue;
            boolean asleep = unseen && mc.isSleeping() && !near(r.level, mc.blockPosition(), UNSEEN);
            if (!asleep && !Rounds.isFree(v, mc) || Neighbours.isTeen(v, mc.getUUID())) continue;
            // For the cards somebody may be waiting: the nearest one.
            double score = Math.floorMod(p.id().hashCode() * 31, 64) / (cards ? 8.0 : 1) + Math.sqrt(mc.blockPosition().distSqr(spot)) / (cards ? 1 : 2);
            if (score < best) {
                best = score;
                who = mc;
            }
        }
        if (who == null) return false;
        int leaves = forced ? Integer.MAX_VALUE : cards ? UNTIL : UNTIL - Math.floorMod(who.getUUID().hashCode(), LEAVE_OVER);
        if (!forced && hour >= leaves) {
            r.lost.add(who.getUUID());
            return true;
        }
        Regular x = new Regular(who.getUUID(), place, leaves, r.level.getGameTime());
        r.regulars.add(x);
        // Nobody is looking: they have been here a while.
        if (unseen && !near(r.level, who.blockPosition(), UNSEEN)) {
            if (who.isSleeping()) who.stopSleeping();
            BlockPos at = beside(r.level, x.place);
            who.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
        return true;
    }

    /** Where one stands to sit down on this stool: beside it, not at the table; at the bar, the place itself. */
    static BlockPos beside(ServerLevel level, Place p) {
        if (!p.stool) return p.at;
        for (Direction d : new Direction[] {p.looks.getClockWise(), p.looks.getCounterClockWise(), p.looks.getOpposite()}) {
            BlockPos at = p.at.relative(d);
            if (level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                    && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) return at;
        }
        return p.at;
    }

    /** Gets up by the free side of the stool: on the side of the table they would be left inside it, unable to walk. */
    static void rise(ServerLevel level, Villager mc, Place p) {
        boolean sat = p.stool && mc.isPassenger();
        Town.getUp(mc);
        if (sat) mc.moveTo(Vec3.atBottomCenterOf(beside(level, p)));
    }

    /** One second of somebody's evening. */
    private static void evening(Room r, Regular x) {
        if (!(r.level.getEntity(x.id) instanceof Villager mc) || Gestures.of(mc).isPresent() || CardGame.isPlaying(x.id)) return;
        var random = r.level.random;
        int n = random.nextInt(100);
        Villager mate = mate(r, x);
        boolean music = r.stage == Stage.SINGING && r.level.getGameTime() >= r.songSince;
        if (n < 9) {
            if (Barkeep.hasDrink(r.level, x.id)) Gestures.play(r.level, mc, Gesture.DRINK);
        } else if (n < 12) Gestures.play(r.level, mc, Gesture.LAUGH);
        else if (mate != null && n < 14) toast(r.level, List.of(mc, mate));
        else if (mate != null && !music && n < 28) { // they listen to a song
            Gestures.play(r.level, mc, Gesture.TALK, 60, ModContent.BEER.get());
            Ambience.say(r.level, mc, 0.4f);
        }
    }

    /** Somebody free at the same table. */
    private static Villager mate(Room r, Regular x) {
        for (Regular y : r.regulars) {
            if (y != x && y.in && y.place.table == x.place.table && r.level.getEntity(y.id) instanceof Villager mc
                    && Gestures.of(mc).isEmpty()) return mc;
        }
        return null;
    }

    /** They raise their mugs together, and drink. */
    private static void toast(ServerLevel level, List<Villager> who) {
        if (who.isEmpty()) return;
        who.forEach(mc -> Gestures.play(level, mc, Gesture.TOAST));
        Vec3 at = who.get(0).getEyePosition();
        Ambience.later(level, 14, () -> Ambience.mugs(level, at));
    }

    /** A player drinks, or wins a challenge: the whole tavern drinks to it, the beerman too. */
    public static void cheers(ServerLevel level, BlockPos near) {
        for (var e : ROOMS.entrySet()) {
            Room r = e.getValue();
            ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(e.getKey());
            if (r.level != level || v == null || !v.town.isTavern(near) || level.getGameTime() - r.cheered < CHEERS_AGAIN) continue;
            r.cheered = level.getGameTime();
            all(r, v);
        }
    }

    private static void all(Room r, ShopWorld.VillageEntry v) {
        List<Villager> who = new ArrayList<>();
        for (Regular x : r.regulars) if (x.in && !CardGame.isPlaying(x.id) && r.level.getEntity(x.id) instanceof Villager mc) who.add(mc);
        if (who.isEmpty()) return;
        Tavern.beermanOf(r.level, v).filter(b -> !TavernGames.isPlaying(v.bell)).ifPresent(who::add);
        toast(r.level, who);
    }

    /** One of those inside with nothing in their hands, to laugh. */
    static Optional<Villager> somebody(ServerLevel level, BlockPos bell) {
        Room r = ROOMS.get(bell);
        if (r == null || r.level != level) return Optional.empty();
        List<Villager> free = new ArrayList<>();
        for (Regular x : r.regulars) {
            if (x.in && !CardGame.isPlaying(x.id) && level.getEntity(x.id) instanceof Villager mc && Gestures.of(mc).isEmpty() && !Mourning.isMourning(mc)) free.add(mc);
        }
        return free.isEmpty() ? Optional.empty() : Optional.of(free.get(level.random.nextInt(free.size())));
    }

    // ---------------------------------------------------------------- every tick: on the way, and in their place

    static void steer(ServerLevel level, ShopWorld world) {
        int hour = (int) Math.floorMod(level.getDayTime(), 24000L);
        for (var e : List.copyOf(ROOMS.entrySet())) {
            Room r = e.getValue();
            if (r.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            if (v == null || !v.town.hasTavern()) {
                close(r);
                ROOMS.remove(e.getKey());
                continue;
            }
            for (Regular x : List.copyOf(r.regulars)) {
                if (!stays(r, v, x, hour)) goHome(r, x);
            }
            if (r.minstrel != null) sing(r, v);
        }
    }

    /** One tick of one of them. False: they go. */
    private static boolean stays(Room r, ShopWorld.VillageEntry v, Regular x, int hour) {
        if (!(r.level.getEntity(x.id) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping() || hour >= x.leaves && !CardGame.isPlaying(x.id)) return false;
        var brain = mc.getBrain();
        if (Hazards.isFleeing(x.id) || brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID)) return false;
        if (x.place.stool && !isStool(r.level, x.place.at)) return false; // broken
        BlockPos table = x.place.at.relative(x.place.looks);
        if (mc.isPassenger()) {
            x.in = true;
            CustomerVisits.look(mc, CardGame.glances(r.level, x.id) ? v.town.tavernDoor().above() : table.above());
            return true;
        }
        Vec3 at = Vec3.atBottomCenterOf(x.place.at);
        if (!x.place.stool) {
            CustomerVisits.hold(mc, x.place.at, table.above());
            x.in = mc.position().closerThan(at, 0.8);
        } else if (mc.position().closerThan(at, SIT_FROM)) {
            return Town.sit(r.level, mc, x.place.at, x.place.looks, STOOL, x.place.table == CARDS ? CardGame.BACK : 0);
        } else {
            x.in = false;
            Rounds.walk(mc, beside(r.level, x.place), 0);
        }
        if (x.in) return true;
        double left = mc.position().distanceTo(at);
        long now = r.level.getGameTime();
        if (left < x.nearest - 1) {
            x.nearest = left;
            x.since = now;
        }
        if (now - x.since <= STUCK) return true;
        r.lost.add(x.id);
        return false;
    }

    /** Whoever drinks here gets up: the beerman needs the stool. */
    static boolean clear(BlockPos stool) {
        boolean any = false;
        for (Room r : ROOMS.values()) {
            for (Regular x : List.copyOf(r.regulars)) {
                if (!x.place.at.equals(stool)) continue;
                goHome(r, x);
                any = true;
            }
        }
        return any;
    }

    /** Whether somebody is there, or on their way. */
    static boolean isTaken(ServerLevel level, BlockPos at) {
        return Town.isTaken(level, at) || ROOMS.values().stream().anyMatch(r -> r.regulars.stream().anyMatch(x -> x.place.at.equals(at)));
    }

    static boolean isStool(ServerLevel level, BlockPos at) { return level.getBlockState(at).getBlock() instanceof StairBlock; }

    /** The stool here, if it is one of a tavern's; also the one across the beerman, which is for players. */
    static Optional<Direction> stoolAt(ServerLevel level, BlockPos at) {
        if (!isStool(level, at)) return Optional.empty();
        for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
            if (!v.town.isTavern(at)) continue;
            for (Place p : v.town.tavernPlaces()) if (p.stool && p.at.equals(at)) return Optional.of(p.looks);
            for (Place p : v.town.cardSeats().map(CardGame.Seats::places).orElse(List.of())) if (p.at.equals(at)) return Optional.of(p.looks);
            if (v.town.guestStool().filter(p -> p.at.equals(at)).isPresent()) return v.town.guestStool().map(Place::looks);
        }
        return Diners.stoolAt(level, at);
    }

    private static void goHome(Room r, Regular x) {
        r.regulars.remove(x);
        if (!(r.level.getEntity(x.id) instanceof Villager mc)) return;
        rise(r.level, mc, x.place);
        if (!mc.isSleeping()) CustomerVisits.release(mc);
    }

    private static void close(Room r) {
        List.copyOf(r.regulars).forEach(x -> goHome(r, x));
        if (r.minstrel != null && r.stage != Stage.LEAVING) leave(r);
    }

    // ---------------------------------------------------------------- the minstrel

    /** Three tunes of the mod's own, in steps of the village's scale; R is a rest. Six to a bar. */
    private static final int R = -1;
    private static final int[][] TUNES = {
            {4, R, 2, 4, R, 5, 4, R, 2, 0, R, R, 1, R, 2, 3, R, 1, 2, R, R, R, R, R,
             4, R, 2, 4, R, 5, 7, R, 5, 4, R, R, 3, R, 1, 2, R, 1, 0, R, R, R, R, R},
            {0, 1, 2, 4, R, 4, 5, R, 4, 2, R, R, 3, 2, 1, 3, R, 5, 4, R, R, R, R, R,
             7, R, 5, 4, R, 2, 3, R, 5, 4, R, 2, 1, R, 2, 1, R, 1, 0, R, R, R, R, R},
            {4, 4, 4, 2, R, 4, 5, 5, 5, 4, R, R, 3, 3, 3, 1, R, 3, 4, R, 2, 0, R, R,
             4, 4, 4, 2, R, 4, 7, R, 6, 5, R, R, 4, R, 3, 2, R, 1, 0, R, R, R, R, R}};
    /** The chord under each bar, by its lowest step. */
    private static final int[][] CHORDS = {{0, 0, 1, 0, 0, 0, 1, 0}, {0, 3, 1, 0, 0, 3, 4, 0}, {0, 3, 1, 0, 0, 3, 4, 0}};
    private static final int NOTE = 4, TIMES = 3, VERSES = 6;
    /** From the verse to the first note, and from the last note to the next verse (ticks). */
    private static final int BREATH = 100, APPLAUSE = 140;

    private static void come(Room r, ShopWorld.VillageEntry v) {
        BlockPos spot = v.town.minstrelSpot(), look = v.town.beermanSpot();
        BlockPos from = near(r.level, spot, UNSEEN) ? outside(r.level, v.town.tavernDoor()) : null;
        Villager x = Feasts.minstrel(r.level, v, from == null ? spot : from, look, Items.AIR);
        if (x == null) return;
        r.sang = true;
        r.minstrel = x.getUUID();
        r.away = from;
        r.song = r.level.random.nextInt(TUNES.length);
        stage(r, Stage.COMING);
        if (from != null) legs(x);
    }

    private static void stage(Room r, Stage stage) {
        r.stage = stage;
        r.stageSince = r.level.getGameTime();
    }

    /** He walks by himself, with nothing of a villager's own mind: he would look for a bed and keep it. */
    private static void legs(Villager x) {
        x.setNoAi(false);
        x.removeFreeWill();
    }

    /** On the ground, away from the nearest player, or null if that ground is not there. */
    private static BlockPos outside(ServerLevel level, BlockPos from) {
        var player = level.getNearestPlayer(from.getX(), from.getY(), from.getZ(), 96, false);
        double a = player == null ? 0 : Math.atan2(from.getZ() - player.getZ(), from.getX() - player.getX());
        for (int i = 0; i < 8; i++, a += Math.PI / 4) {
            BlockPos at = from.offset((int) (Math.cos(a) * COME_FROM), 0, (int) (Math.sin(a) * COME_FROM));
            if (!level.isLoaded(at)) continue;
            at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            if (Math.abs(at.getY() - from.getY()) <= 3) return at; // not on a roof
        }
        return null;
    }

    private static void leave(Room r) {
        if (r.minstrel == null) return;
        if (!(r.level.getEntity(r.minstrel) instanceof Villager x)) {
            r.minstrel = null;
            r.stage = null;
            return;
        }
        stage(r, Stage.LEAVING);
        if (r.away == null) r.away = outside(r.level, x.blockPosition());
        legs(x);
    }

    /** One tick of the minstrel. */
    private static void sing(Room r, ShopWorld.VillageEntry v) {
        ServerLevel level = r.level;
        if (!(level.getEntity(r.minstrel) instanceof Villager x) || !x.isAlive()) {
            r.minstrel = null;
            r.stage = null;
            return;
        }
        long now = level.getGameTime(), t = now - r.stageSince;
        BlockPos spot = v.town.minstrelSpot();
        switch (r.stage) {
            case COMING -> {
                if (x.position().closerThan(Vec3.atBottomCenterOf(spot), 1.2) || t > ARRIVES) {
                    BlockPos look = v.town.tavernMiddle();
                    x.getNavigation().stop();
                    x.setNoAi(true);
                    x.setDeltaMovement(Vec3.ZERO);
                    x.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                    Oddfolk.turn(x, (float) Math.toDegrees(Math.atan2(look.getZ() - spot.getZ(), look.getX() - spot.getX())) - 90f);
                    stage(r, Stage.SINGING);
                    verse(r, v, x);
                } else go(level, v, x, spot, t);
            }
            case SINGING -> {
                long at = now - r.songSince;
                int[] tune = TUNES[r.song % TUNES.length];
                int length = tune.length * NOTE * TIMES;
                if (at < 0) return;
                if (at < length) {
                    Gestures.hold(level, x, Gesture.LUTE);
                    if (at % NOTE == 0) note(level, v, x, tune, CHORDS[r.song % TUNES.length], (int) (at / NOTE % tune.length));
                } else if (at == length + 10) {
                    all(r, v);
                } else if (at >= length + APPLAUSE) {
                    r.song++;
                    verse(r, v, x);
                }
            }
            case LEAVING -> {
                boolean out = r.away == null || x.blockPosition().closerThan(r.away, 3);
                if (out && !near(level, x.blockPosition(), 16) || t > GONE || r.away == null) {
                    x.discard();
                    r.minstrel = null;
                    r.stage = null;
                } else if (!out) go(level, v, x, r.away, t);
            }
        }
    }

    /** On his way in or out: he opens the door himself, and shuts it. */
    private static void go(ServerLevel level, ShopWorld.VillageEntry v, Villager x, BlockPos to, long t) {
        if (t % 10 == 0) x.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.6);
        BlockPos door = v.town.tavernDoor();
        var state = level.getBlockState(door);
        if (!(state.getBlock() instanceof DoorBlock d) || !x.blockPosition().closerThan(door, 5)) return;
        boolean open = x.position().closerThan(Vec3.atBottomCenterOf(door), 2);
        if (open != d.isOpen(state)) d.setOpen(x, level, state, door, open);
    }

    /** He says a verse, and then plays. Of a neighbour now and then, and of a player the village thinks well of. */
    private static void verse(Room r, ShopWorld.VillageEntry v, Villager x) {
        ServerLevel level = r.level;
        r.songSince = level.getGameTime() + BREATH;
        List<ServerPlayer> hear = level.players().stream().filter(p -> !p.isSpectator() && p.distanceTo(x) < 20).toList();
        if (hear.isEmpty()) return;
        Component what;
        Optional<ServerPlayer> liked = hear.stream().filter(p -> v.life.standing().level(p.getUUID())
                != io.github.marcbalastegui.busybusiness.core.life.Standing.Level.STRANGER).findFirst();
        if (liked.isPresent() && level.random.nextInt(4) == 0) {
            what = Component.translatable("busybusiness.minstrel.player", liked.get().getGameProfile().getName());
        } else {
            r.verse = (r.verse + 1 + level.random.nextInt(VERSES - 1)) % VERSES; // never the same one twice running
            List<Person> grown = v.life.people().stream().filter(p -> !p.isChild()).toList();
            String name = grown.isEmpty() ? "?" : grown.get(level.random.nextInt(grown.size())).name();
            what = Component.translatable("busybusiness.minstrel.verse." + (r.verse + 1), name);
        }
        Gestures.play(level, x, Gesture.TALK, BREATH - 10);
        Ambience.say(level, x, 0.8f);
        hear.forEach(p -> Oddfolk.say(p, Component.translatable("busybusiness.minstrel.name"), what));
    }

    private static void note(ServerLevel level, ShopWorld.VillageEntry v, Villager x, int[] tune, int[] chords, int i) {
        int[] scale = Feasts.scale(v.life.culture());
        if (tune[i] != R) {
            pluck(level, x, SoundEvents.NOTE_BLOCK_GUITAR.value(), 5 + scale[tune[i]], 1);
            level.sendParticles(ParticleTypes.NOTE, x.getX(), x.getY() + 2.2, x.getZ(), 0, tune[i] / 8.0, 0, 0, 1);
        }
        int root = chords[i / 6];
        // The low string on the beat, the chord after it.
        if (i % 6 == 0) pluck(level, x, SoundEvents.NOTE_BLOCK_BASS.value(), 5 + scale[root], 0.7f);
        else if (i % 6 == 3) for (int step : new int[] {root, root + 2}) pluck(level, x, SoundEvents.NOTE_BLOCK_HARP.value(), 5 + scale[step], 0.35f);
    }

    private static void pluck(ServerLevel level, Villager x, SoundEvent sound, int note, float volume) {
        level.playSound(null, x.getX(), x.getY() + 1, x.getZ(), sound, SoundSource.RECORDS, volume, (float) Math.pow(2, (note - 12) / 12.0));
    }
}
