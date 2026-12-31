package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Grave;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What the priest does with the village (DESIGN.md 6, "VIDA"): burials with the neighbours behind the coffin, a
 * procession before each great feast, and a short sermon once a week. All three begin in the temple; for the first two
 * he walks out and the rest go in his steps. Only for the eyes: nobody gains or loses by it. The hours, how many go and
 * the words are a proposal.
 */
public final class Rites {
    private Rites() {}

    public enum Kind { BURIAL, PROCESSION, SERMON }

    /** They come to the pews, walk behind the priest, stand round him, and he goes back by himself. */
    public enum Stage { GATHER, WALK, RITE, BACK }

    /** The hours each may begin, in ticks of the day; whatever has not begun by then is not held. */
    private static final int BURIAL_FROM = 1500, BURIAL_UNTIL = 8000, SERMON_FROM = 9000, SERMON_UNTIL = 9600,
            PROCESSION_FROM = 7600, PROCESSION_UNTIL = 9200, DUSK = 12000;
    /** The sermon is so many days after the market. */
    private static final int AFTER_MARKET = 3;
    /** With a player this near there is somebody to see it; people come from this near the temple. */
    private static final double NEAR = 96, LIVE_NEAR = 80, HEARD = 24;
    private static final int FEWEST = 2, AT_BURIAL = 10, AT_PROCESSION = 16, AT_SERMON = 20;
    /** They come in no less and no more than this, with most of them there it does not wait for the rest, and nothing lasts longer than that (ticks). */
    private static final int COME_LEAST = 100, COME_ENOUGH = 20 * 30, COME_MOST = 20 * 60, WALK_MOST = 20 * 120, BACK_MOST = 20 * 90;
    /** How he walks, and those behind when they are in their place and when they fall behind. */
    private static final double PACE = 0.42, CATCH_UP = 0.6;
    /** The first behind him, and from one row to the next; how far to each side; and the coffin's place. */
    private static final double FIRST = 2.2, ROW = 1.7, SIDE = 0.7, COFFIN = 3.6, BEARER = 1.55;
    /** The bearers take it from this near to its ends, and walk so much a tick at most. */
    private static final double TAKES = 1.6, BEARS = 0.28;
    /** The coffin is drawn this much bigger than its model: a grown-up fits in it (Marc, 25 Dec). */
    private static final float COFFIN_SIZE = 1.35f;
    /** He waits for whoever is this far from their place, but not for ever; and they give up this far (blocks). */
    private static final double WAIT_FOR = 5, LOST = 28;
    private static final int PATIENCE = 160, STUCK = 160;
    /** The words, this long after one another; and in a burial, when the stone is put. */
    private static final int LINE = 110, BURIAL_LASTS = 3 * LINE + 60, STONE_AT = 2 * LINE + 30, BLESSING_LASTS = 200;
    private static final String COFFIN_TAG = BusyBusiness.MOD_ID + ":coffin";

    private static final class Rite {
        final ServerLevel level;
        final Kind kind;
        final UUID priest;
        final boolean forced;
        final List<UUID> people = new ArrayList<>();
        /** Where each stands: a pew at first, by the grave or the fire later. */
        final Map<UUID, BlockPos> spots = new HashMap<>();
        /** Where he still has to go through. */
        final List<BlockPos> way = new ArrayList<>();
        /** His steps. */
        final List<Vec3> trail = new ArrayList<>();
        final List<Grave> dead = new ArrayList<>();
        final List<Component> words = new ArrayList<>();
        Stage stage = Stage.GATHER;
        long since;
        double nearest = Double.MAX_VALUE;
        int stuck, waited;
        Entity coffin;
        /** The two have it between them: from then on they and it keep to his steps, one at each end. */
        boolean lifted;
        BlockPos stone, look;
        Direction side;

        Rite(ServerLevel level, Kind kind, UUID priest, boolean forced) {
            this.level = level;
            this.kind = kind;
            this.priest = priest;
            this.forced = forced;
            this.since = level.getGameTime();
        }
    }

    private static final Map<BlockPos, Rite> RITES = new HashMap<>();
    /** The last day each village held each of them. */
    private static final Map<BlockPos, Map<Kind, Integer>> HELD = new HashMap<>();

    /** Whether this villager is at one of these now, goes behind the minstrels, sits at the auction, or is at the feast of the pole. */
    public static boolean isIn(UUID id) {
        for (Rite r : RITES.values()) if (r.people.contains(id)) return true;
        return Parade.isIn(id) || Auctions.isIn(id) || Poles.isIn(id);
    }

    /** What goes on in this village now, and how far it is. */
    public static Optional<Kind> now(BlockPos bell) { return Optional.ofNullable(RITES.get(bell)).map(r -> r.kind); }

    public static Optional<Stage> stage(BlockPos bell) { return Optional.ofNullable(RITES.get(bell)).map(r -> r.stage); }

    /** Those who take part, the priest aside. */
    public static List<UUID> people(BlockPos bell) {
        Rite r = RITES.get(bell);
        return r == null ? List.of() : List.copyOf(r.people);
    }

    /** The priest, while he is about this. */
    static Optional<Villager> priest(ServerLevel level, BlockPos bell) {
        Rite r = RITES.get(bell);
        return r != null && r.level == level && level.getEntity(r.priest) instanceof Villager x && x.isAlive() ? Optional.of(x) : Optional.empty();
    }

    // ---------------------------------------------------------------- the graves

    /**
     * The dead who have their stone. Whoever died last night gets it at the burial; without one (no temple, nobody to
     * see it, too late in the day), straight away.
     */
    static List<Grave> withStone(ServerLevel level, ShopWorld.VillageEntry v) {
        List<Grave> all = v.life.graves();
        if (v.town.buried < 0 || v.town.buried > all.size() || all.size() > v.town.buried && !awaits(level, v)) buried(level, v);
        return all.subList(0, v.town.buried);
    }

    private static boolean awaits(ServerLevel level, ShopWorld.VillageEntry v) {
        Rite r = RITES.get(v.bell);
        if (r != null && r.level == level && r.kind == Kind.BURIAL) return true;
        if (!v.town.hasTemple() || v.town.cemetery == null || Pillagers.occupied(v)) return false;
        Grave last = v.life.graves().get(v.life.graves().size() - 1);
        int since = v.life.calendarDay(ShopService.today(v)) - last.died();
        return last.killed() && since == 0 || since <= 1 && hour(level) < BURIAL_UNTIL;
    }

    /** Whether somebody waits to be buried: whoever is killed by day, until the next morning. */
    private static boolean isReady(ShopWorld.VillageEntry v) {
        int today = v.life.calendarDay(ShopService.today(v));
        return waiting(v).stream().anyMatch(g -> !g.killed() || g.died() < today);
    }

    private static void buried(ServerLevel level, ShopWorld.VillageEntry v) {
        v.town.buried = v.life.graves().size();
        ShopWorld.get(level).setDirty();
    }

    /** Those of this burial have their stone; whoever was killed meanwhile waits for their own. */
    private static void buried(Rite r, ShopWorld.VillageEntry v) {
        int last = r.dead.isEmpty() ? -1 : v.life.graves().indexOf(r.dead.get(r.dead.size() - 1));
        v.town.buried = Math.max(v.town.buried, last + 1);
        ShopWorld.get(r.level).setDirty();
    }

    // ---------------------------------------------------------------- once a second: is it time?

    private static int hour(ServerLevel level) { return (int) Math.floorMod(level.getDayTime(), 24000L); }

    static void tick(ServerLevel level, ShopWorld world) {
        RITES.values().removeIf(r -> r.level.getServer() != level.getServer());
        int hour = hour(level);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !v.town.hasTemple() || RITES.containsKey(v.bell) || Parade.stage(v.bell).isPresent() || Pillagers.occupied(v)) continue;
            Kind kind;
            if (hour >= BURIAL_FROM && hour < BURIAL_UNTIL && v.town.buried >= 0 && isReady(v)) kind = Kind.BURIAL;
            else if (hour >= SERMON_FROM && hour < SERMON_UNTIL && isSermonDay(level, v)) kind = Kind.SERMON;
            else if (hour >= PROCESSION_FROM && hour < PROCESSION_UNTIL && v.town.fire != null && Feasts.isToday(level, v)) kind = Kind.PROCESSION;
            else continue;
            int today = ShopService.today(v);
            var held = HELD.computeIfAbsent(v.bell, k -> new HashMap<>());
            if (held.getOrDefault(kind, Integer.MIN_VALUE) == today) continue;
            // Their bodies leave the world first.
            if (kind == Kind.BURIAL && waiting(v).stream().anyMatch(g -> v.moves.containsKey(g.who())) && hour < 2 * BURIAL_FROM) continue;
            if (start(level, v, kind, false)) held.put(kind, today);
        }
    }

    private static boolean isSermonDay(ServerLevel level, ShopWorld.VillageEntry v) {
        return Calendar.weekday(v.life.calendarDay(ShopService.today(v))) == (v.life.marketWeekday() + AFTER_MARKET) % Calendar.WEEK
                && !Feasts.isToday(level, v);
    }

    private static List<Grave> waiting(ShopWorld.VillageEntry v) {
        List<Grave> all = v.life.graves();
        return all.subList(Mth.clamp(v.town.buried, 0, all.size()), all.size());
    }

    /** Held now, whatever the day and the hour ({@code /busybusiness priest}); a burial without dead is of the last one, or of those of long ago. */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v, Kind kind) {
        if (v.life == null || !v.town.hasTemple()) return false;
        Rite r = RITES.get(v.bell);
        if (r != null) end(r, v);
        return start(level, v, kind, true);
    }

    private static boolean start(ServerLevel level, ShopWorld.VillageEntry v, Kind kind, boolean forced) {
        BlockPos altar = v.town.priestSpot();
        if (!Presence.ready(level, altar, 1) || level.getNearestPlayer(altar.getX(), altar.getY(), altar.getZ(), NEAR, false) == null) return false;
        if (kind == Kind.BURIAL && v.town.cemetery == null || kind == Kind.PROCESSION && v.town.fire == null) return false;
        Villager priest = Temple.priestOf(level, v).orElse(null);
        if (priest == null) return false;
        Rite r = new Rite(level, kind, priest.getUUID(), forced);
        if (kind == Kind.BURIAL) {
            List<Grave> all = v.life.graves(), dead = waiting(v);
            r.dead.addAll(dead);
            if (dead.isEmpty() && !all.isEmpty()) r.dead.add(all.get(all.size() - 1));
        }
        List<BlockPos> pews = v.town.pews();
        int most = Math.min(pews.size(), kind == Kind.BURIAL ? AT_BURIAL : kind == Kind.PROCESSION ? AT_PROCESSION : AT_SERMON);
        Set<String> family = new HashSet<>();
        r.dead.forEach(g -> family.add(g.name().substring(g.name().lastIndexOf(' ') + 1)));
        List<Villager> free = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (level.getEntity(p.id()) instanceof Villager mc && mc.blockPosition().closerThan(altar, LIVE_NEAR) && Rounds.isAvailable(v, mc)) free.add(mc);
        }
        // Those of the same name first, then whoever lives nearest.
        free.sort(Comparator.<Villager>comparingInt(mc -> v.life.person(mc.getUUID()).filter(p -> family.contains(p.surname())).isPresent() ? 0 : 1)
                .thenComparingDouble(mc -> mc.blockPosition().distSqr(altar)));
        if (free.size() < FEWEST) return false;
        for (Villager mc : free.subList(0, Math.min(most, free.size()))) {
            Rounds.callAway(mc);
            r.spots.put(mc.getUUID(), pews.get(r.people.size()));
            r.people.add(mc.getUUID());
        }
        r.look = altar.above();
        RITES.put(v.bell, r);
        switch (kind) {
            case BURIAL -> {
                for (UUID id : r.people) if (level.getEntity(id) instanceof Villager mc) Mourning.begin(level, mc, Mourning.GUEST);
                for (Person p : v.life.people()) {
                    if (family.contains(p.surname()) && level.getEntity(p.id()) instanceof Villager mc) Mourning.begin(level, mc, Mourning.FAMILY);
                }
                grave(r, v);
                // Beside the altar, on the floor.
                Direction out = outwards(v);
                Vec3 at = Vec3.atBottomCenterOf(altar).add(Vec3.atLowerCornerOf(out.getNormal())).add(Vec3.atLowerCornerOf(out.getClockWise().getNormal()).scale(1.5));
                r.coffin = coffin(level, at, out.toYRot());
                Ambience.strike(level, v.bell, 3);
                tell(r, v, r.dead.isEmpty() ? Component.translatable("busybusiness.rite.burial.old") : Component.translatable("busybusiness.rite.burial", names(r)));
                burialWords(r);
            }
            case PROCESSION -> {
                r.way.addAll(route(level, ground(level, v.town.templeDoor().relative(outwards(v), 3)), doors(v), v.town.fire, 130));
                Ambience.strike(level, v.bell, 2);
                tell(r, v, Component.translatable("busybusiness.rite.procession", Feasts.name(v)));
                r.words.add(Component.translatable("busybusiness.priest.blessing", Feasts.name(v), Regions.name(v)));
            }
            case SERMON -> {
                Ambience.strike(level, v.bell, 2);
                tell(r, v, Component.translatable("busybusiness.rite.sermon"));
                sermonWords(r, v);
            }
        }
        return true;
    }

    /** Which way one leaves the temple. */
    static Direction outwards(ShopWorld.VillageEntry v) {
        BlockPos d = v.town.templeDoor().subtract(v.town.priestSpot());
        return Direction.getNearest(d.getX(), 0, d.getZ());
    }

    static BlockPos ground(ServerLevel level, BlockPos at) {
        for (int dy : new int[] {0, -1, 1, -2, 2, -3, 3}) {
            BlockPos p = CustomerVisits.standable(level, at.above(dy));
            if (p != null) return p;
        }
        return at;
    }

    /** Out of the temple and to the stone where the last of the dead goes. */
    private static void grave(Rite r, ShopWorld.VillageEntry v) {
        Town.Plot plot = Town.plot(v, Math.max(1, v.life.graves().size()));
        r.stone = plot.stone();
        r.side = plot.side();
        r.way.add(ground(r.level, v.town.templeDoor().relative(outwards(v), 3)));
        r.way.add(ground(r.level, plot.gate()));
        r.way.add(plot.path());
    }

    /** Before the doors of the town hall and the tavern. */
    static List<BlockPos> doors(ShopWorld.VillageEntry v) {
        List<BlockPos> by = new ArrayList<>();
        if (v.town.hasHall()) by.add(v.town.hallDoor());
        if (v.town.hasTavern()) {
            BlockPos door = v.town.tavernDoor(), middle = v.town.tavernMiddle();
            by.add(door.relative(Direction.getNearest(door.getX() - middle.getX(), 0, door.getZ() - middle.getZ()), 2));
        }
        return by;
    }

    /** From there by these places to the fire, the nearest first, as many as fit in so many blocks. */
    static List<BlockPos> route(ServerLevel level, BlockPos from, List<BlockPos> through, BlockPos fire, int most) {
        List<BlockPos> out = new ArrayList<>(List.of(from)), by = new ArrayList<>(through);
        while (!by.isEmpty()) {
            BlockPos here = out.get(out.size() - 1);
            BlockPos next = by.stream().min(Comparator.comparingDouble(p -> p.distSqr(here))).orElseThrow();
            by.remove(next);
            out.add(ground(level, next));
        }
        while (out.size() > 1 && length(out, fire) > most) out.remove(out.size() - 1);
        BlockPos last = out.get(out.size() - 1);
        Vec3 back = Vec3.atLowerCornerOf(last.subtract(fire)).multiply(1, 0, 1).normalize().scale(4);
        out.add(ground(level, fire.offset((int) Math.round(back.x), 0, (int) Math.round(back.z))));
        return out;
    }

    private static double length(List<BlockPos> way, BlockPos end) {
        double n = Math.sqrt(way.get(way.size() - 1).distSqr(end));
        for (int i = 1; i < way.size(); i++) n += Math.sqrt(way.get(i).distSqr(way.get(i - 1)));
        return n;
    }

    // ---------------------------------------------------------------- the words

    private static String names(Rite r) { return String.join(", ", r.dead.stream().map(Grave::name).toList()); }

    private static void burialWords(Rite r) {
        String p = "busybusiness.priest.burial.";
        r.words.add(r.dead.isEmpty() ? Component.translatable(p + "old") : Component.translatable(p + "names", names(r)));
        if (r.dead.size() > 1) r.words.add(Component.translatable(p + "many"));
        else if (r.dead.size() == 1) {
            Grave g = r.dead.get(0);
            boolean trade = !g.trade().equals(Village.JOBLESS) && !g.trade().endsWith(":nitwit") && !g.trade().endsWith(":none");
            String how = g.killed() ? "killed" : g.old() ? "aged" : "hunger";
            r.words.add(trade ? Component.translatable(p + how + ".trade", Town.trade(g.trade())) : Component.translatable(p + how));
        } else r.words.add(Component.translatable(p + "aged"));
        r.words.add(Component.translatable(p + "rest"));
    }

    /** A greeting, something of what the village has lived this week, some advice and a farewell. */
    private static void sermonWords(Rite r, ShopWorld.VillageEntry v) {
        var random = r.level.random;
        int today = ShopService.today(v), date = v.life.calendarDay(today);
        String p = "busybusiness.priest.sermon.";
        r.words.add(Component.translatable(p + "hello", Regions.name(v)));
        List<Component> about = new ArrayList<>();
        for (Chronicle.Entry e : v.life.chronicle().entries()) {
            if (date - e.day() > Calendar.WEEK || e.day() > date) continue;
            switch (e.kind()) {
                case DIED, DIED_OF_OLD_AGE, KILLED -> about.add(Component.translatable(p + "died", e.name()));
                case BORN -> about.add(Component.translatable(p + "born", e.name()));
                case COUPLE -> { if (!e.other().isEmpty()) about.add(Component.translatable(p + "couple", e.name(), e.other())); }
                case CAME_TO_LIVE -> about.add(Component.translatable(p + "came", e.name()));
                case RAID_REPELLED, RAID_LOST, ASSAULT_REPELLED, ASSAULT_LOST -> about.add(Component.translatable(p + "raid"));
                case THIEF_CAUGHT -> about.add(Component.translatable(p + "thief"));
                default -> { }
            }
        }
        for (int i = 1; i <= Calendar.WEEK; i++) {
            if (v.life.isFeast(today + i)) about.add(Component.translatable(p + "feast", Feasts.name(v.life.feastName(today + i)), i));
        }
        if (v.life.hardTimes()) r.words.add(Component.translatable(p + "hunger"));
        else if (about.isEmpty()) r.words.add(Component.translatable(p + "quiet"));
        else r.words.add(about.get(random.nextInt(about.size())));
        r.words.add(Component.translatable(p + "advice." + (1 + random.nextInt(5))));
        r.words.add(Component.translatable(p + "bye"));
    }

    private static void tell(Rite r, ShopWorld.VillageEntry v, Component what) {
        for (ServerPlayer p : r.level.players()) if (!p.isSpectator() && p.blockPosition().closerThan(v.bell, NEAR)) p.sendSystemMessage(what);
    }

    private static void says(Rite r, Villager priest, int line) {
        if (line >= r.words.size()) return;
        Gestures.play(r.level, priest, Gesture.TALK, LINE - 25);
        Ambience.say(r.level, priest, 0.8f);
        for (ServerPlayer p : r.level.players()) {
            if (!p.isSpectator() && p.distanceTo(priest) < HEARD) Oddfolk.say(p, priest.getCustomName(), r.words.get(line));
        }
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (var e : List.copyOf(RITES.entrySet())) {
            Rite r = e.getValue();
            if (r.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            if (v == null || v.life == null || !v.town.hasTemple()) {
                letGo(r);
                RITES.remove(e.getKey());
                continue;
            }
            if (!(level.getEntity(r.priest) instanceof Villager priest) || !priest.isAlive() || r.stage != Stage.BACK && interrupted(r, v)) {
                end(r, v);
                continue;
            }
            switch (r.stage) {
                case GATHER -> gather(r, v, priest);
                case WALK -> walk(r, v, priest);
                case RITE -> rite(r, v, priest);
                case BACK -> back(r, v, priest);
            }
        }
    }

    /** Pillagers, somebody hurt, or somebody slept the day away. */
    private static boolean interrupted(Rite r, ShopWorld.VillageEntry v) {
        if (Pillagers.occupied(v) || r.level.isRaided(v.bell) || !r.forced && hour(r.level) >= DUSK) return true;
        r.people.removeIf(id -> !(r.level.getEntity(id) instanceof Villager mc) || !mc.isAlive());
        return r.people.isEmpty() || r.people.stream().anyMatch(id -> r.level.getEntity(id) instanceof Villager mc && mc.hurtTime > 0 && mc.getLastHurtByMob() != null);
    }

    private static void next(Rite r, Stage stage) {
        r.stage = stage;
        r.since = r.level.getGameTime();
        r.nearest = Double.MAX_VALUE;
        r.stuck = r.waited = 0;
    }

    /** Into the pews, looking at the altar. */
    private static void gather(Rite r, ShopWorld.VillageEntry v, Villager priest) {
        long t = r.level.getGameTime() - r.since;
        int there = 0;
        BlockPos door = v.town.templeDoor();
        for (UUID id : r.people) {
            if (!(r.level.getEntity(id) instanceof Villager mc)) continue;
            // By the door: straight to the pew, they ended up against the wall outside.
            if (!v.town.templeInside().isInside(mc.blockPosition()) && !mc.blockPosition().closerThan(door, 2)) {
                own(r.level, mc);
                go(r.level, mc, Vec3.atBottomCenterOf(door), 0.55, 100);
            } else if (stand(r, mc, r.spots.get(id))) there++;
        }
        if (t < COME_LEAST || there < r.people.size() && t < (there * 4 >= r.people.size() * 3 ? COME_ENOUGH : COME_MOST)) return;
        // Whoever has not come by now goes back to their own.
        for (UUID id : List.copyOf(r.people)) {
            if (r.level.getEntity(id) instanceof Villager mc && !mc.position().closerThan(Vec3.atBottomCenterOf(r.spots.get(id)), 3)) leave(r, mc);
        }
        if (r.people.size() < FEWEST) {
            end(r, v);
        } else if (r.kind == Kind.SERMON) {
            next(r, Stage.RITE);
        } else {
            legs(priest);
            if (r.kind == Kind.BURIAL) gate(r, v, true);
            next(r, Stage.WALK);
        }
    }

    /** Goes to a place and stays there looking at what everybody looks at. Whether they are there. */
    private static boolean stand(Rite r, Villager mc, BlockPos spot) {
        own(r.level, mc);
        Vec3 at = Vec3.atBottomCenterOf(spot);
        Vec3 off = at.subtract(mc.position());
        if (off.horizontalDistance() < 0.5 && Math.abs(off.y) < 1.2) {
            mc.getNavigation().stop();
            mc.getLookControl().setLookAt(r.look.getX() + 0.5, r.look.getY() + 0.6, r.look.getZ() + 0.5);
            return true;
        }
        go(r.level, mc, at, off.length() > 6 ? 0.55 : 0.45, 40);
        return false;
    }

    /** Their own ways are put aside while it lasts, as those of who walks the roads. */
    static void own(ServerLevel level, Villager mc) {
        var brain = mc.getBrain();
        if (mc.isSleeping()) mc.stopSleeping();
        if (mc.isPassenger()) mc.stopRiding();
        if (!brain.getRunningBehaviors().isEmpty() || brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
            brain.stopAll(level, mc);
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        }
        brain.removeAllBehaviors();
        Lives.openDoors(level, mc);
    }

    static void go(ServerLevel level, Villager mc, Vec3 to, double speed, int every) {
        var nav = mc.getNavigation();
        long turn = level.getGameTime() + mc.getId();
        if (turn % every == 0 || nav.isDone() && turn % Math.min(every, 20) == 0) {
            nav.setMaxVisitedNodesMultiplier(4); // through a whole village
            nav.moveTo(to.x, to.y, to.z, 0, speed);
        }
        nav.setSpeedModifier(speed);
    }

    /** He walks by himself, with nothing of a villager's own mind, and finds his way through a whole village. */
    static void legs(Villager x) {
        x.setNoAi(false);
        x.removeFreeWill();
        var far = x.getAttribute(Attributes.FOLLOW_RANGE);
        if (far != null) far.setBaseValue(96);
    }

    /** Whoever is in front of the priest (or of a traveller) and does not go with them steps back and aside: in a doorway neither got through. */
    static void makeWay(ServerLevel level, Villager priest, java.util.function.Predicate<UUID> with) {
        var path = priest.getNavigation().getPath();
        if (path == null || path.isDone()) return;
        Vec3 ahead = path.getNextEntityPos(priest).subtract(priest.position()).multiply(1, 0, 1);
        if (ahead.lengthSqr() < 0.01) return;
        Vec3 dir = ahead.normalize(), side = new Vec3(-dir.z, 0, dir.x);
        for (Villager x : level.getEntitiesOfClass(Villager.class, priest.getBoundingBox().inflate(1.2, 0.5, 1.2))) {
            if (x == priest || with.test(x.getUUID()) || x.isNoAi() || x.isSleeping() || x.isPassenger()) continue;
            Vec3 off = x.position().subtract(priest.position());
            if (off.dot(dir) <= 0) continue;
            x.getNavigation().stop();
            Vec3 back = dir.scale(0.12).add(side.scale(off.dot(side) >= 0 ? 0.08 : -0.08));
            x.setDeltaMovement(back.x, x.getDeltaMovement().y, back.z);
        }
    }

    private static void walk(Rite r, ShopWorld.VillageEntry v, Villager priest) {
        ServerLevel level = r.level;
        long t = level.getGameTime() - r.since;
        own(level, priest);
        Vec3 here = priest.position();
        if (r.trail.isEmpty() || r.trail.get(r.trail.size() - 1).distanceTo(here) > 0.3) r.trail.add(here);
        BlockPos to = r.way.get(0);
        double left = here.distanceTo(Vec3.atBottomCenterOf(to));
        if (left < r.nearest - 0.3) {
            r.nearest = left;
            r.stuck = 0;
        }
        boolean last = r.way.size() == 1, late = t > WALK_MOST || !r.forced && hour(level) >= DUSK - 2 * BLESSING_LASTS;
        if (left < (last ? r.stuck > 40 ? 1.8 : 0.8 : 2) || r.stuck > STUCK || late) {
            // What he cannot reach is left out; and where he cannot go on, there it is held.
            if (!last && !late) {
                r.way.remove(0);
                r.nearest = Double.MAX_VALUE;
                r.stuck = 0;
                priest.getNavigation().stop();
                return;
            }
            if (!last || left > 3) {
                BusyBusiness.LOGGER.info("The {} is held {} blocks short, with {} places to go: {} ticks on the way, {} without getting nearer, {} waiting",
                        r.kind, Math.round(left), r.way.size(), t, r.stuck, r.waited);
            }
            priest.getNavigation().stop();
            around(r, v, priest);
            next(r, Stage.RITE);
            return;
        }
        double behind = follow(r, here);
        if (behind > WAIT_FOR && r.waited < PATIENCE) {
            r.waited++;
            priest.getNavigation().stop();
        } else {
            if (behind <= WAIT_FOR) r.waited = Math.max(0, r.waited - 1);
            r.stuck++;
            go(level, priest, Vec3.atBottomCenterOf(to), PACE, 100);
            makeWay(r.level, priest, r.people::contains);
        }
        Gestures.hold(level, priest, Gesture.HOLD, r.kind == Kind.BURIAL ? Items.BOOK : Items.LANTERN);
        if (r.kind == Kind.BURIAL) {
            carry(r);
            if (t % 100 == 0) Ambience.strike(level, v.bell, 1);
        } else {
            hymn(r, v, priest, t);
        }
    }

    /** Everybody in his steps, two and two; at a burial, the coffin between the first two. The furthest anybody is from their place. */
    private static double follow(Rite r, Vec3 priest) {
        double worst = 0, length = length(r.trail);
        for (int i = 0; i < r.people.size(); i++) {
            if (!(r.level.getEntity(r.people.get(i)) instanceof Villager mc)) continue;
            own(r.level, mc);
            boolean burial = r.kind == Kind.BURIAL, bearer = burial && i < 2;
            if (bearer && r.lifted) {
                Gestures.hold(r.level, mc, i == 0 ? Gesture.BEAR : Gesture.HOLD, Items.AIR);
                worst = Math.max(worst, bear(mc, ends(r.trail)[i], ends(r.trail)[1 - i], i == 0));
                continue;
            }
            int n = burial ? i - 2 : i;
            double back = bearer ? COFFIN + (i == 0 ? -BEARER : BEARER) : (burial ? COFFIN + BEARER + ROW : FIRST) + n / 2 * ROW;
            // The one in front goes backwards, facing it: their hands are before them, not behind.
            Gestures.hold(r.level, mc, bearer && i == 0 ? Gesture.BEAR : Gesture.HOLD, bearer ? Items.AIR : carries(r.kind, i));
            if (back > length) { // he has not gone that far yet
                mc.getNavigation().stop();
                mc.getLookControl().setLookAt(priest.x, priest.y + 1.6, priest.z);
                continue;
            }
            Vec3[] at = along(r.trail, back);
            Vec3 aside = new Vec3(-at[1].z, 0, at[1].x).scale(bearer ? 0 : n % 2 == 0 ? SIDE : -SIDE), to = at[0].add(aside);
            BlockPos cell = BlockPos.containing(to);
            if (!cell.equals(CustomerVisits.standable(r.level, cell))) to = at[0]; // a narrow way: one behind another
            double gap = mc.position().distanceTo(to);
            if (gap > LOST) {
                leave(r, mc);
                return worst;
            }
            worst = Math.max(worst, gap);
            if (gap < 0.4) mc.getNavigation().stop();
            else go(r.level, mc, to, gap > 2.5 ? CATCH_UP : gap > 1 ? PACE * 1.12 : PACE * 0.95, 6);
            Vec3 look = mc.position().add(at[1].scale(4));
            mc.getLookControl().setLookAt(look.x, mc.getEyeY(), look.z);
        }
        return worst;
    }

    private static Item carries(Kind kind, int i) {
        if (kind == Kind.PROCESSION) return i < 2 ? Items.LANTERN : Items.CANDLE;
        return i % 3 == 0 ? Items.POPPY : i % 3 == 1 ? Items.OXEYE_DAISY : Items.CORNFLOWER;
    }

    static double length(List<Vec3> trail) {
        double n = 0;
        for (int i = 1; i < trail.size(); i++) n += trail.get(i).distanceTo(trail.get(i - 1));
        return n;
    }

    /** The point of his way this far behind him, and which way it goes there. */
    static Vec3[] along(List<Vec3> trail, double back) {
        for (int i = trail.size() - 1; i > 0; i--) {
            Vec3 a = trail.get(i), b = trail.get(i - 1);
            double d = a.distanceTo(b);
            if (back <= d || i == 1) {
                Vec3 way = trail.get(Math.min(trail.size() - 1, i + 2)).subtract(trail.get(Math.max(0, i - 3))).multiply(1, 0, 1).normalize();
                return new Vec3[] {a.lerp(b, d == 0 ? 0 : Math.min(1, back / d)), way};
            }
            back -= d;
        }
        return new Vec3[] {trail.get(0), Vec3.ZERO};
    }

    /** They have got there: everybody finds a place round him. */
    private static void around(Rite r, ShopWorld.VillageEntry v, Villager priest) {
        BlockPos middle = priest.blockPosition();
        r.look = r.kind == Kind.BURIAL ? r.stone : v.town.fire;
        List<BlockPos> free = new ArrayList<>();
        BlockPos bed = r.kind == Kind.BURIAL ? r.stone.relative(r.side) : null;
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-6, 0, -6), middle.offset(6, 0, 6))) {
            BlockPos at = p.immutable();
            if (r.kind == Kind.BURIAL ? !v.town.isCemetery(at) || !at.equals(CustomerVisits.standable(r.level, at)) || at.equals(bed) || at.equals(r.stone)
                    : (at = CustomerVisits.standable(r.level, at)) == null || at.closerThan(v.town.fire, 2.9) || v.town.isBuilding(at)
                    || r.level.getBlockState(at.below()).is(BlockTags.LOGS)) continue; // not up on the benches
            if (!at.closerThan(middle, 1.3)) free.add(at);
        }
        r.spots.clear();
        // The nearest place to each, those in front first; and a little room between them where there is some.
        for (UUID id : r.people) {
            if (!(r.level.getEntity(id) instanceof Villager mc)) continue;
            BlockPos best = null;
            double least = Double.MAX_VALUE;
            for (BlockPos p : free) {
                double score = p.distSqr(r.look) + mc.blockPosition().distSqr(p) * 0.5;
                for (BlockPos o : r.spots.values()) if (o.distManhattan(p) == 1) score += 4;
                if (score < least) {
                    least = score;
                    best = p;
                }
            }
            r.spots.put(id, best == null ? mc.blockPosition() : best);
            free.remove(best);
        }
        if (r.coffin != null) lay(r, Vec3.atBottomCenterOf(bed), r.side.getClockWise().toYRot(), 20);
    }

    private static void rite(Rite r, ShopWorld.VillageEntry v, Villager priest) {
        ServerLevel level = r.level;
        int t = (int) (level.getGameTime() - r.since) - 40; // time to take their places
        int lasts = switch (r.kind) {
            case BURIAL -> BURIAL_LASTS;
            case PROCESSION -> BLESSING_LASTS;
            case SERMON -> r.words.size() * LINE + 40;
        };
        boolean pray = r.kind == Kind.SERMON ? t > (r.words.size() - 1) * LINE : r.kind == Kind.BURIAL ? t > 20 : t > 60;
        for (UUID id : r.people) {
            if (!(level.getEntity(id) instanceof Villager mc)) continue;
            boolean there = stand(r, mc, r.spots.get(id));
            // Squeezed by the others, near enough is there; but not up on a bench.
            if ((there || t > 80 && !level.getBlockState(mc.getOnPos()).is(BlockTags.LOGS) && mc.position().closerThan(Vec3.atBottomCenterOf(r.spots.get(id)), 1.5)) && pray) Gestures.hold(level, mc, Gesture.PRAY);
        }
        if (r.kind != Kind.SERMON) {
            own(level, priest);
            priest.getNavigation().stop();
            priest.getLookControl().setLookAt(r.look.getX() + 0.5, r.look.getY() + 0.8, r.look.getZ() + 0.5);
        }
        if (t >= 0 && t % LINE == 0) says(r, priest, t / LINE);
        if (r.kind == Kind.BURIAL) {
            if (t == LINE + 20 && r.coffin != null) {
                Vec3 at = Vec3.atBottomCenterOf(r.stone.relative(r.side));
                lay(r, at.add(0, -0.75, 0), r.side.getClockWise().toYRot(), 60);
                level.playSound(null, r.stone, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 1, 0.7f);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()), at.x, at.y + 0.1, at.z, 30, 0.5, 0.05, 0.5, 0);
            }
            if (t == STONE_AT) {
                if (r.coffin != null) r.coffin.discard();
                buried(r, v);
                Town.showGraves(level, v);
                level.playSound(null, r.stone, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1, 0.7f);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE_BRICKS.defaultBlockState()),
                        r.stone.getX() + 0.5, r.stone.getY() + 0.6, r.stone.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0);
            }
        }
        if (t < lasts) return;
        if (r.kind == Kind.SERMON) {
            end(r, v);
            return;
        }
        letGo(r);
        next(r, Stage.BACK);
    }

    /** By himself to the altar; if nobody is looking, he is there already. */
    private static void back(Rite r, ShopWorld.VillageEntry v, Villager priest) {
        own(r.level, priest);
        Vec3 altar = Vec3.atBottomCenterOf(v.town.priestSpot());
        long t = r.level.getGameTime() - r.since;
        boolean seen = r.level.getNearestPlayer(priest, 32) != null || r.level.getNearestPlayer(altar.x, altar.y, altar.z, 24, false) != null;
        if (priest.position().closerThan(altar, 1.5) || !seen || t > BACK_MOST) {
            end(r, v);
            return;
        }
        BlockPos door = v.town.templeDoor();
        boolean in = v.town.templeInside().isInside(priest.blockPosition()) || priest.blockPosition().closerThan(door, 2);
        Vec3 to = in ? altar : Vec3.atBottomCenterOf(door);
        double left = priest.position().distanceTo(to);
        if (left < r.nearest - 0.5) {
            r.nearest = left;
            r.stuck = 0;
        }
        // No way through: back the way he came, in his own steps.
        if (!in && ++r.stuck > STUCK / 2 && r.trail.size() > 1) {
            Vec3 step = r.trail.get(r.trail.size() - 1);
            if (priest.position().closerThan(step, 1.5)) r.trail.remove(r.trail.size() - 1);
            to = r.trail.get(Math.max(0, r.trail.size() - 6));
            if (priest.position().closerThan(to, 3)) r.trail.remove(r.trail.size() - 1);
            go(r.level, priest, to, 0.5, 10);
        } else go(r.level, priest, to, 0.5, 100);
        makeWay(r.level, priest, r.people::contains);
    }

    // ---------------------------------------------------------------- the end

    private static void leave(Rite r, Villager mc) {
        r.people.remove(mc.getUUID());
        free(r.level, mc);
    }

    /** To their own ways again. */
    static void free(ServerLevel level, Villager mc) {
        mc.getNavigation().stop();
        mc.getNavigation().resetMaxVisitedNodesMultiplier();
        if (mc.isAlive()) mc.refreshBrain(level);
    }

    private static void letGo(Rite r) {
        for (UUID id : List.copyOf(r.people)) if (r.level.getEntity(id) instanceof Villager mc) leave(r, mc);
        r.people.clear();
        if (r.coffin != null) r.coffin.discard();
        r.coffin = null;
    }

    /** However it ends: everybody to their own, he before the altar, and the dead with their stone. */
    private static void end(Rite r, ShopWorld.VillageEntry v) {
        RITES.remove(v.bell);
        letGo(r);
        if (r.kind == Kind.BURIAL) {
            gate(r, v, false);
            buried(r, v);
        }
        if (r.level.getEntity(r.priest) instanceof Villager x && !x.isNoAi()) {
            x.discard();
            if (r.level.isLoaded(v.town.priestSpot())) Temple.stand(r.level, v);
        }
    }

    /** The cemetery's gate, if it has one: villagers do not know how to open it. */
    private static void gate(Rite r, ShopWorld.VillageEntry v, boolean open) {
        if (v.town.cemetery == null) return;
        BlockPos at = Town.plot(v, 1).gate();
        if (!r.level.isLoaded(at)) return;
        var s = r.level.getBlockState(at);
        if (!(s.getBlock() instanceof FenceGateBlock) || s.getValue(FenceGateBlock.OPEN) == open) return;
        r.level.setBlock(at, s.setValue(FenceGateBlock.OPEN, open), Block.UPDATE_ALL);
        r.level.playSound(null, at, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1, 0.9f);
    }

    // ---------------------------------------------------------------- the coffin

    /** On the ground, seen and not touched. It is not saved. Its drawing hangs from its middle, four pixels up. */
    private static Entity coffin(ServerLevel level, Vec3 at, float yaw) {
        CompoundTag tag = new CompoundTag(), t = new CompoundTag();
        tag.putString("id", "minecraft:item_display");
        tag.put("item", new ItemStack(ModContent.COFFIN.get()).save(level.registryAccess()));
        t.put("left_rotation", floats(0, 0, 0, 1));
        t.put("right_rotation", floats(0, 0, 0, 1));
        t.put("translation", floats(0, 0.25f * COFFIN_SIZE, 0));
        t.put("scale", floats(COFFIN_SIZE, COFFIN_SIZE, COFFIN_SIZE));
        tag.put("transformation", t);
        Entity e = EntityType.loadEntityRecursive(tag, level, x -> x);
        if (e == null) return null;
        e.moveTo(at.x, at.y, at.z, yaw, 0);
        e.getPersistentData().putBoolean(COFFIN_TAG, true);
        level.addFreshEntity(e);
        return e;
    }

    private static ListTag floats(float... n) {
        ListTag out = new ListTag();
        for (float f : n) out.add(FloatTag.valueOf(f));
        return out;
    }

    /** Moves it there smoothly, in so many ticks. */
    private static void lay(Rite r, Vec3 at, float yaw, int ticks) {
        var tag = r.coffin.saveWithoutId(new CompoundTag());
        if (tag.getInt("teleport_duration") != ticks) {
            tag.putInt("teleport_duration", ticks);
            r.coffin.load(tag);
        }
        r.coffin.moveTo(at.x, at.y, at.z, yaw, 0);
    }

    /**
     * Where its two ends are on his way: the front one so far behind him, and the other as far from that as it is long,
     * in a straight line, so that they do not bunch up where the way turns.
     */
    private static Vec3[] ends(List<Vec3> trail) {
        Vec3 front = along(trail, COFFIN - BEARER)[0], back = front;
        double all = length(trail);
        for (double d = COFFIN; d <= Math.min(all, COFFIN + 4 * BEARER); d += 0.1) {
            back = along(trail, d)[0];
            if (back.subtract(front).horizontalDistance() >= 2 * BEARER) break;
        }
        return new Vec3[] {front, back};
    }

    /** A step of who carries it, to their end and no other way: finding their own, both came to the same end (Marc, 28 Dec). How far they still are. */
    private static double bear(Villager mc, Vec3 end, Vec3 other, boolean first) {
        mc.getNavigation().stop();
        mc.setDeltaMovement(Vec3.ZERO);
        Vec3 left = end.subtract(mc.position());
        double far = left.length();
        mc.setPos(far <= BEARS ? end : mc.position().add(left.scale(BEARS / far)));
        Vec3 way = first ? end.subtract(other) : other.subtract(end);
        if (way.horizontalDistance() > 0.1) Oddfolk.turn(mc, (float) Math.toDegrees(Math.atan2(-way.x, way.z)));
        return Math.max(0, far - BEARS);
    }

    /** Between its two ends, at the height of their hands. */
    private static void carry(Rite r) {
        if (r.coffin == null || r.people.size() < 2 || !(r.level.getEntity(r.people.get(0)) instanceof Villager a)
                || !(r.level.getEntity(r.people.get(1)) instanceof Villager b)) return;
        Vec3[] ends = ends(r.trail);
        if (!r.lifted) {
            // It leaves the floor when each of them has an end of it.
            if (ends[0].distanceTo(ends[1]) < 2 * BEARER - 0.2 || a.position().distanceTo(ends[0]) > TAKES || b.position().distanceTo(ends[1]) > TAKES) return;
            r.lifted = true;
        }
        Vec3 way = a.position().subtract(b.position());
        if (way.horizontalDistance() < 1) return; // the first steps, each to their end
        lay(r, a.position().lerp(b.position(), 0.5).add(0, 0.75, 0), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 3);
    }

    /** One left behind when the game was closed. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().contains(COFFIN_TAG)) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- the hymn

    /** A slow tune of the mod's own, in steps of the village's scale; R is a rest. Four to a bar. */
    private static final int R = -1;
    private static final int[] HYMN = {0, R, 2, R, 4, R, 4, 3, 2, R, 3, R, 1, R, R, R, 2, R, 4, R, 5, R, 5, 4, 3, R, 2, 1, 0, R, R, R,
            4, R, 5, R, 7, R, 6, 5, 4, R, 5, R, 3, R, R, R, 2, R, 4, R, 3, R, 2, 1, 2, R, 1, R, 0, R, R, R};
    private static final int[] GROUND = {0, 0, 1, 1, 3, 3, 1, 0, 0, 2, 3, 3, 0, 1, 1, 0};
    private static final int NOTE = 8;

    private static void hymn(Rite r, ShopWorld.VillageEntry v, Villager priest, long t) {
        if (t % NOTE != 0) return;
        int i = (int) (t / NOTE % HYMN.length);
        int[] scale = Feasts.scale(v.life.culture());
        if (HYMN[i] != R) note(r.level, priest, SoundEvents.NOTE_BLOCK_FLUTE.value(), 5 + scale[HYMN[i]], 0.9f);
        if (i % 4 == 0) {
            note(r.level, priest, SoundEvents.NOTE_BLOCK_BASS.value(), 5 + scale[GROUND[i / 4]], 0.8f);
            note(r.level, priest, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 6, 0.7f);
        }
        if (i % 16 == 0) note(r.level, priest, SoundEvents.NOTE_BLOCK_BELL.value(), 5 + scale[4], 0.5f);
    }

    private static void note(ServerLevel level, Villager x, SoundEvent sound, int note, float volume) {
        level.playSound(null, x.getX(), x.getY() + 1, x.getZ(), sound, SoundSource.RECORDS, volume * 1.5f, (float) Math.pow(2, (note - 12) / 12.0));
    }
}
