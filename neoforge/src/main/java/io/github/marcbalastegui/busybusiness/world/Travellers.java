package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.Standing;
import io.github.marcbalastegui.busybusiness.core.region.Camp;
import io.github.marcbalastegui.busybusiness.core.region.Region;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * People on the road (DESIGN.md 6, "VIDA"): some afternoons somebody comes along it, on foot or with a cart, has supper
 * at the tavern and tells what goes on where they come from, sleeps there and goes on in the morning. What they tell is
 * true: it is what the villages of the region live. Only for the eyes and ears: they buy and sell nothing, and are not
 * saved; who comes each day is always the same, so that a night begun goes on when the game is opened again. Who comes,
 * how often and when are a proposal.
 */
public final class Travellers {
    private Travellers() {}

    static final String TAG = BusyBusiness.MOD_ID + ":traveller";

    public enum Trade { PILGRIM, JOURNEYMAN, MESSENGER, MERCHANT }

    /** Looking for a way in, unseen; on the road; at the table; to bed; asleep; and on the road again. */
    public enum Stage { SCOUTING, COMING, EVENING, TO_BED, ASLEEP, LEAVING }

    /** The hours, in ticks of the day: they come in the afternoon, go to bed when the tavern empties, leave early. */
    private static final int COMES_FROM = 9000, COMES_OVER = 1500, LATE = 2400, BED = 17200, BED_OVER = 500, LEAVES = 300, LEAVES_OVER = 500, NOON = 6000;
    /** Days with somebody, out of so many. */
    private static final int DAYS = 3, OUT_OF = 5;
    /** With a player this near the tavern there is somebody to see it; nobody appears or is taken away this near one. */
    private static final double NEAR = 96, UNSEEN = 30, HEARD = 12;
    private static final int[] FROM = {58, 50, 42, 34};
    private static final double WALK = 0.5;
    /** No nearer in so long: put where they were going (ticks); and the longest they take to be gone. */
    private static final int STUCK = 300, CAUGHT = 60, TOO_LONG = 1800, GONE = 20 * 120, SPEAKS_EVERY = 25, SPEAKS_OVER = 20;
    private static final double SIT_FROM = 1.8, STOOL = 0.5;
    private static final int SMALL = 6;

    private static final class Guest {
        final UUID id;
        final Trade trade;
        final String name;
        final List<Component> lines = new ArrayList<>();
        final Map<UUID, Integer> told = new HashMap<>();
        Stage stage = Stage.SCOUTING;
        long since, moved, speaks, stood;
        Vec3 stands = Vec3.ZERO;
        TavernLife.Place place;
        BlockPos bed, mat;
        int aloud, over;

        Guest(UUID id, Trade trade, String name) {
            this.id = id;
            this.trade = trade;
            this.name = name;
        }
    }

    private static final class Party {
        final ServerLevel level;
        final int day;
        final List<Guest> guests = new ArrayList<>();
        final List<BlockPos> starts = new ArrayList<>();
        String from = "";
        BlockPos start, exit, park;
        Mule mule;
        Cart cart;
        boolean parked, cameBack;
        long scouted;
        int behind;

        Party(ServerLevel level, int day) {
            this.level = level;
            this.day = day;
        }
    }

    private static final Map<BlockPos, Party> PARTIES = new HashMap<>();
    /** The day of the last ones who came and went, by bell. */
    private static final Map<BlockPos, Integer> GONE_ON = new HashMap<>();
    private static net.minecraft.server.MinecraftServer server;
    /** For the game tests: nobody comes by themselves. */
    public static boolean automatic = true;

    // ---------------------------------------------------------------- asked by others

    public static boolean is(Entity e) { return e.getPersistentData().contains(TAG); }

    /** Whether one of them has this place at the tavern. */
    /** Those from outside who have sat down in this village's tavern, and where. */
    static Map<UUID, TavernLife.Place> inside(BlockPos bell) {
        Map<UUID, TavernLife.Place> out = new java.util.LinkedHashMap<>();
        Party p = PARTIES.get(bell);
        if (p != null) for (Guest g : p.guests) if (g.stage == Stage.EVENING && g.place != null) out.put(g.id, g.place);
        return out;
    }

    static boolean has(BlockPos at) {
        return PARTIES.values().stream().flatMap(p -> p.guests.stream()).anyMatch(g -> g.place != null && g.place.at().equals(at));
    }

    /** Whether the straw bed of this one is still in use. */
    static boolean sleepsHere(String id) {
        return PARTIES.values().stream().flatMap(p -> p.guests.stream()).anyMatch(g -> g.mat != null && g.id.toString().equals(id));
    }

    /** What each of those here is doing. */
    public static List<Stage> stages(BlockPos bell) {
        Party p = PARTIES.get(bell);
        return p == null ? List.of() : p.guests.stream().map(g -> g.stage).toList();
    }

    public static List<UUID> people(BlockPos bell) {
        Party p = PARTIES.get(bell);
        return p == null ? List.of() : p.guests.stream().map(g -> g.id).toList();
    }

    public static boolean hasCart(BlockPos bell) {
        Party p = PARTIES.get(bell);
        return p != null && p.cart != null;
    }

    /** How many things they have to tell, for the game tests. */
    public static int lines(BlockPos bell) {
        Party p = PARTIES.get(bell);
        return p == null ? 0 : p.guests.stream().mapToInt(g -> g.lines.size()).sum();
    }

    /** Somebody comes now, whatever the hour ({@code /busybusiness travellers}). */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v, boolean cart) {
        if (v.life == null || !v.town.hasTavern() || !Presence.ready(level, v.town.tavernDoor(), 1)) return false;
        Party old = PARTIES.remove(v.bell);
        if (old != null) dissolve(old);
        Random random = new Random(level.random.nextLong());
        Party p = party(level, v, day(level), cart ? List.of(Trade.MERCHANT) : onFoot(random), random);
        PARTIES.put(v.bell, p);
        return arrive(p, v, false);
    }

    // ---------------------------------------------------------------- who comes

    private static int day(ServerLevel level) { return (int) (level.getDayTime() / 24000L); }

    private static int hour(ServerLevel level) { return (int) Math.floorMod(level.getDayTime(), 24000L); }

    static void tick(ServerLevel level, ShopWorld world) {
        if (server != level.getServer()) { // another world
            server = level.getServer();
            PARTIES.clear();
            GONE_ON.clear();
        }
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !v.town.hasTavern()) continue;
            Party p = PARTIES.get(v.bell);
            if (p != null && p.level != level) continue;
            BlockPos door = v.town.tavernDoor();
            boolean seen = Presence.ready(level, door, 1) && near(level, door, NEAR);
            if (!seen) {
                if (p != null) {
                    dissolve(p);
                    PARTIES.remove(v.bell);
                }
                continue;
            }
            if (p != null) {
                if (Pillagers.occupied(v) || Firefighters.burnsIn(v, v.town::isTavern)) p.guests.forEach(g -> leave(p, g));
                continue;
            }
            int hour = hour(level), day = hour < LEAVES ? day(level) - 1 : day(level);
            if (!automatic || hour >= LEAVES && hour < COMES_FROM || Pillagers.occupied(v) || GONE_ON.getOrDefault(v.bell, Integer.MIN_VALUE) == day) continue;
            Random random = new Random(level.getSeed() ^ v.bell.asLong() * 31 ^ day * 0x9E3779B97F4A7C15L);
            if (random.nextInt(OUT_OF) >= DAYS) continue;
            int comes = COMES_FROM + random.nextInt(COMES_OVER);
            if (hour >= LEAVES && hour < comes) continue;
            Party now = party(level, v, day, random.nextInt(10) < 4 ? List.of(Trade.MERCHANT) : onFoot(random), random);
            PARTIES.put(v.bell, now);
            // If it is late, they have been here for a while.
            if (!arrive(now, v, hour < LEAVES || hour > comes + LATE)) {
                PARTIES.remove(v.bell);
                GONE_ON.put(v.bell, day);
            }
        }
    }

    private static List<Trade> onFoot(Random random) {
        List<Trade> all = new ArrayList<>(List.of(Trade.PILGRIM, Trade.JOURNEYMAN, Trade.MESSENGER));
        Collections.shuffle(all, random);
        return all.subList(0, random.nextInt(3) == 0 ? 2 : 1);
    }

    private static boolean near(ServerLevel level, BlockPos at, double reach) { return Oddfolk.playerNear(level, at, reach); }

    /** Where they come from and go, and what they have to tell. */
    private static Party party(ServerLevel level, ShopWorld.VillageEntry v, int day, List<Trade> trades, Random random) {
        Party p = new Party(level, day);
        Region region = ShopWorld.get(level).region;
        List<Region.Member> around = new ArrayList<>(region.neighbours(Regions.id(v)));
        Collections.shuffle(around, random);
        Region.Member from = around.isEmpty() ? null : around.get(0), to = around.size() < 2 ? null : around.get(1);
        String culture = from == null ? v.life.culture() : from.life().culture();
        p.from = from == null ? "" : from.name();
        for (Trade trade : trades) {
            Guest g = new Guest(UUID.randomUUID(), trade, Names.given(culture, random) + " " + Names.surname(culture, random));
            g.over = random.nextInt(BED_OVER);
            words(level, v, region, g, from, to, random);
            p.guests.add(g);
        }
        if (p.guests.size() > 1) share(p.guests.get(0), p.guests.get(1));
        return p;
    }

    /** Two on the road together do not tell the same: what both know is told by one or the other. */
    private static void share(Guest a, Guest b) {
        b.lines.set(0, Component.translatable("busybusiness.traveller.hello.together", a.name));
        boolean first = false;
        for (Component line : List.copyOf(a.lines)) {
            if (!b.lines.contains(line)) continue;
            (first ? b : a).lines.remove(line);
            first = !first;
        }
    }

    private static final Set<Chronicle.Kind> WORTH_TELLING = EnumSet.of(Chronicle.Kind.BORN, Chronicle.Kind.COUPLE, Chronicle.Kind.CAME_TO_LIVE,
            Chronicle.Kind.LEFT, Chronicle.Kind.DIED, Chronicle.Kind.DIED_OF_OLD_AGE, Chronicle.Kind.KILLED, Chronicle.Kind.HOMELESS, Chronicle.Kind.STORE_OPENED,
            Chronicle.Kind.STORE_BROKE, Chronicle.Kind.HARD_TIMES, Chronicle.Kind.HARD_TIMES_OVER, Chronicle.Kind.RAID_REPELLED,
            Chronicle.Kind.RAID_LOST, Chronicle.Kind.OCCUPIED, Chronicle.Kind.LIBERATED, Chronicle.Kind.ASSAULT_REPELLED,
            Chronicle.Kind.ASSAULT_LOST, Chronicle.Kind.GREW, Chronicle.Kind.SHRANK, Chronicle.Kind.COMMANDER_FELL, Chronicle.Kind.THIEF_CAUGHT,
            Chronicle.Kind.PLAYER_JAILED, Chronicle.Kind.PLAYER_ESCAPED, Chronicle.Kind.PLAYER_WEDDING, Chronicle.Kind.PLAYER_RACE_WON);

    private static void words(ServerLevel level, ShopWorld.VillageEntry v, Region region, Guest g, Region.Member from, Region.Member to, Random random) {
        String k = "busybusiness.traveller.";
        if (from == null) {
            g.lines.add(Component.translatable(k + "hello.far"));
        } else {
            int days = region.member(Regions.id(v)).map(me -> region.travelDays(me, from)).orElse(1);
            g.lines.add(Component.translatable(k + (days == 1 ? "hello.day" : "hello"), from.name(), days));
            g.lines.add(Component.translatable(k + "news." + Camp.kindOf(region, from).name().toLowerCase(java.util.Locale.ROOT), from.name()));
            // The last things written there, one of each kind.
            List<Chronicle.Entry> all = from.life().chronicle().entries();
            Set<Chronicle.Kind> kinds = EnumSet.noneOf(Chronicle.Kind.class);
            for (int i = all.size() - 1; i >= 0 && kinds.size() < 3; i--) {
                Chronicle.Entry e = all.get(i);
                if (all.get(all.size() - 1).day() - e.day() > 14) break;
                if (WORTH_TELLING.contains(e.kind()) && kinds.add(e.kind())) {
                    g.lines.add(Component.translatable(k + "heard", from.name(), Town.line(level, e)));
                }
            }
        }
        // The nearest of the big villages nobody here has seen, and how to get there.
        FarVillages.townToTellOf(ShopWorld.get(level), v.bell).ifPresent(t -> g.lines.add(Math.min(2, g.lines.size()), Component.translatable(k + "town", t.name(),
                steps(t.z() - v.bell.getZ()), way(t.z() >= v.bell.getZ() ? "south" : "north"),
                steps(t.x() - v.bell.getX()), way(t.x() >= v.bell.getX() ? "east" : "west"))));
        String trade = k + g.trade.name().toLowerCase(java.util.Locale.ROOT);
        g.lines.add(Component.translatable(trade + "." + (1 + random.nextInt(2))));
        g.lines.add(to == null ? Component.translatable(k + "goes.far") : Component.translatable(k + "goes", to.name()));
        g.lines.add(Component.translatable(k + "small." + (1 + random.nextInt(SMALL))));
    }

    private static int steps(int blocks) { return Math.round(Math.abs(blocks) / 50f) * 50; }

    private static Component way(String side) { return Component.translatable("busybusiness.gibberish.way." + side); }

    // ---------------------------------------------------------------- they come

    /** @param already they are in the tavern since before, and nobody saw them come */
    private static boolean arrive(Party p, ShopWorld.VillageEntry v, boolean already) {
        if (p.guests.get(0).trade == Trade.MERCHANT) p.park = park(p.level, v);
        long now = p.level.getGameTime();
        for (Guest g : p.guests) {
            g.place = place(p.level, v);
            g.since = g.moved = now;
        }
        if (!already) {
            p.starts.addAll(starts(p.level, v));
            if (p.starts.isEmpty()) return false;
            p.start = p.starts.get(0);
            Guest first = p.guests.get(0);
            Villager mc = appear(p, v, first, Vec3.atBottomCenterOf(p.start));
            mc.setInvisible(true); // until there is a way from there
            mc.setSilent(true);
            p.scouted = now;
            return true;
        }
        p.start = starts(p.level, v).stream().findFirst().orElse(null);
        for (Guest g : p.guests) {
            Villager mc = appear(p, v, g, Vec3.atBottomCenterOf(seat(p, v, g)));
            stage(p, g, Stage.EVENING);
            if (hour(p.level) >= BED || hour(p.level) < LEAVES) lieDown(p, v, g, mc);
        }
        if (p.park != null) {
            hitch(p, Vec3.atBottomCenterOf(p.park), Vec3.atBottomCenterOf(v.town.tavernDoor()));
            halt(p);
        }
        return true;
    }

    private static Villager appear(Party p, ShopWorld.VillageEntry v, Guest g, Vec3 at) {
        ServerLevel level = p.level;
        Villager mc = EntityType.VILLAGER.create(level);
        mc.setUUID(g.id);
        String culture = ShopWorld.get(level).region.members().stream().filter(m -> m.name().equals(p.from)).findFirst()
                .map(m -> m.life().culture()).orElse(v.life.culture());
        VillagerProfession looks = switch (g.trade) {
            case PILGRIM -> VillagerProfession.NITWIT;
            case JOURNEYMAN -> VillagerProfession.MASON;
            case MESSENGER -> VillagerProfession.CARTOGRAPHER;
            case MERCHANT -> VillagerProfession.LEATHERWORKER;
        };
        var type = BuiltInRegistries.VILLAGER_TYPE.getOptional(ResourceLocation.withDefaultNamespace(culture))
                .orElse(net.minecraft.world.entity.npc.VillagerType.PLAINS);
        mc.setVillagerData(mc.getVillagerData().setType(type).setProfession(looks).setLevel(2));
        mc.setCustomName(Component.translatable("busybusiness.traveller.name." + g.trade.name().toLowerCase(java.util.Locale.ROOT), g.name));
        mc.setInvulnerable(true);
        mc.setPersistenceRequired();
        mc.getPersistentData().putLong(TAG, v.bell.asLong());
        mc.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360, 0);
        Rites.legs(mc);
        level.addFreshEntity(mc);
        return mc;
    }

    /**
     * Where the road may bring them from, best first: on the ground some way off, on a road if there is one there, and
     * out of the players' sight.
     */
    private static List<BlockPos> starts(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos door = v.town.tavernDoor();
        List<BlockPos> road = new ArrayList<>(), other = new ArrayList<>();
        double turn = level.random.nextDouble() * Math.PI * 2;
        for (int far : FROM) {
            for (int i = 0; i < 40; i++) {
                double a = turn + i * Math.PI / 20;
                BlockPos at = door.offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far));
                if (!level.isLoaded(at) || !level.isPositionEntityTicking(at)) continue;
                at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
                if (Math.abs(at.getY() - door.getY()) > 5 || v.town.isBuilding(at) || v.town.isHouse(at) || near(level, at, UNSEEN)
                        || !level.getFluidState(at.below()).isEmpty() || !Carters.roomForTheCart(level, at)) continue;
                (isRoad(level, at) ? road : other).add(at);
            }
        }
        // Not all from the same side.
        Collections.shuffle(road, new Random(level.random.nextLong()));
        List<BlockPos> out = new ArrayList<>(road.subList(0, Math.min(8, road.size())));
        other.stream().filter(x -> out.stream().noneMatch(o -> o.closerThan(x, 12))).limit(8).forEach(out::add);
        return out;
    }

    private static boolean isRoad(ServerLevel level, BlockPos at) {
        var s = level.getBlockState(at.below());
        return s.is(Blocks.DIRT_PATH) || s.is(Blocks.GRAVEL) || s.is(Blocks.COARSE_DIRT) || level.getBlockState(at).is(Blocks.DIRT_PATH);
    }

    /** Where the cart waits: near the door and not before it, on the road rather than anywhere else. */
    private static BlockPos park(ServerLevel level, ShopWorld.VillageEntry v) {
        BlockPos door = v.town.tavernDoor();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(door.offset(-11, 0, -11), door.offset(11, 0, 11))) {
            BlockPos at = null;
            for (int dy : new int[] {0, -2, 2}) if (at == null) at = CustomerVisits.standable(level, p.above(dy));
            if (at == null || at.closerThan(door, 4) || !level.canSeeSky(at) || v.town.isBuilding(at) || v.town.isHouse(at)
                    || !Carters.roomForTheCart(level, at)) continue;
            out.add(at.immutable());
        }
        return out.stream().min(Comparator.comparingDouble(x -> Math.sqrt(x.distSqr(door)) + (isRoad(level, x) ? 0 : 6))).orElse(null);
    }

    private static void hitch(Party p, Vec3 at, Vec3 towards) {
        Mule mule = EntityType.MULE.create(p.level);
        mule.moveTo(at);
        mule.setTamed(true);
        mule.setInvulnerable(true);
        mule.setPersistenceRequired();
        mule.getPersistentData().putLong(TAG, 0);
        mule.removeFreeWill();
        p.level.addFreshEntity(mule);
        p.mule = mule;
        p.cart = new Cart(p.level, at, towards, false);
    }

    /** The mule stays where it is for the night. */
    private static void halt(Party p) {
        p.parked = true;
        if (p.mule.isLeashed()) p.mule.dropLeash(true, false);
        p.mule.getNavigation().stop();
        p.mule.setNoAi(true);
    }

    /** A place at the tavern that nobody has: somebody of the village who has one gives it up if there is none. */
    private static TavernLife.Place place(ServerLevel level, ShopWorld.VillageEntry v) {
        List<TavernLife.Place> all = v.town.tavernPlaces().stream().filter(x -> !has(x.at()) && !ArmWrestle.uses(x.at())
                && (!x.stool() || TavernLife.isStool(level, x.at()))).toList();
        for (TavernLife.Place x : all) if (!TavernLife.isTaken(level, x.at())) return x;
        for (TavernLife.Place x : all) if (TavernLife.clear(x.at())) return x;
        return null;
    }

    /** Where they stand to sit down, or in the middle of the room with nowhere to sit. */
    private static BlockPos seat(Party p, ShopWorld.VillageEntry v, Guest g) {
        return g.place == null ? v.town.tavernMiddle() : TavernLife.beside(p.level, g.place);
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (var e : List.copyOf(PARTIES.entrySet())) {
            Party p = e.getValue();
            if (p.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            if (v == null || !v.town.hasTavern()) {
                dissolve(p);
                PARTIES.remove(e.getKey());
                continue;
            }
            for (Guest g : List.copyOf(p.guests)) {
                if (!(level.getEntity(g.id) instanceof Villager mc) || !mc.isAlive()) {
                    // The first one looks for a way; the others are not in the world until there is one.
                    if (g.stage != Stage.SCOUTING || g == p.guests.get(0)) drop(p, g);
                    continue;
                }
                step(p, v, g, mc);
            }
            if (p.cart != null) {
                if (!p.parked) pull(p);
                p.cart.follow(level, p.mule.position());
            }
            if (p.guests.isEmpty()) {
                dissolve(p);
                PARTIES.remove(e.getKey());
                GONE_ON.put(e.getKey(), p.day);
            }
        }
    }

    private static void stage(Party p, Guest g, Stage stage) {
        g.stage = stage;
        g.since = g.moved = p.level.getGameTime();
    }

    private static void step(Party p, ShopWorld.VillageEntry v, Guest g, Villager mc) {
        ServerLevel level = p.level;
        long now = level.getGameTime();
        int hour = hour(level);
        boolean morning = hour >= LEAVES + g.over && hour < NOON;
        switch (g.stage) {
            case SCOUTING -> scout(p, v, g, mc);
            case COMING -> {
                boolean cart = p.cart != null && !p.parked;
                BlockPos to = cart ? p.park : seat(p, v, g);
                Gestures.hold(level, mc, Gesture.HOLD, carries(g.trade));
                if (!walk(p, g, mc, to, cart ? 1.6 : g.place != null && g.place.stool() ? SIT_FROM : 0.8)) return;
                if (cart) {
                    halt(p);
                } else {
                    stage(p, g, Stage.EVENING);
                    g.speaks = now + 60 + 240L * p.guests.indexOf(g); // one after the other
                }
            }
            case EVENING -> {
                if (!settle(p, v, g, mc)) return;
                if (hour >= BED + g.over || hour < LEAVES) {
                    if (g.place != null) TavernLife.rise(level, mc, g.place);
                    g.bed = bed(p, v, g);
                    stage(p, g, Stage.TO_BED);
                } else if (morning && day(level) != p.day) leave(p, g);
                else if (now % 20 == 0) evening(p, v, g, mc);
            }
            case TO_BED -> {
                if (morning) leave(p, g);
                else if (g.bed == null) { // not a corner to lie down in: a long night on their feet
                    CustomerVisits.stay(mc);
                } else if (walk(p, g, mc, byTheBed(level, g.bed), 1.2)) lieDown(p, v, g, mc);
            }
            case ASLEEP -> {
                if (morning) leave(p, g);
                else if (!mc.isSleeping()) { // the bed is gone from under them, or something woke them
                    mc.setNoAi(false);
                    g.bed = bed(p, v, g);
                    stage(p, g, Stage.TO_BED);
                } else if (now % 80 == 0 && near(level, mc.blockPosition(), 8)) {
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.SNEEZE, mc.getX(), mc.getY() + 0.6, mc.getZ(), 1, 0.1, 0.1, 0.1, 0);
                }
            }
            case LEAVING -> {
                Gestures.hold(level, mc, Gesture.HOLD, carries(g.trade));
                if (p.cart != null && p.parked) {
                    // First to the mule.
                    if (walk(p, g, mc, p.mule.blockPosition(), 2.2)) {
                        p.parked = false;
                        p.mule.setNoAi(false);
                    }
                    return;
                }
                boolean out = p.exit == null || mc.blockPosition().closerThan(p.exit, 3);
                boolean away = !near(level, mc.blockPosition(), UNSEEN);
                if (out && away || now - g.since > GONE || p.exit == null) {
                    if (!away) Oddfolk.vanish(level, mc);
                    drop(p, g);
                } else if (!out && now - g.moved > STUCK - 100 && !p.cameBack) {
                    p.cameBack = true; // no way on: back by the road they came
                    p.exit = p.start;
                    g.moved = now;
                } else if (!out) toward(p, g, mc, p.exit);
            }
        }
    }

    /** Unseen, from one place and another, until there is a way to the tavern. */
    private static void scout(Party p, ShopWorld.VillageEntry v, Guest g, Villager mc) {
        ServerLevel level = p.level;
        long t = level.getGameTime() - p.scouted;
        if (!mc.onGround() && t < 30) return; // the path finder only plans for somebody standing
        BlockPos to = p.park != null ? p.park : seat(p, v, g);
        mc.getNavigation().stop();
        mc.getNavigation().setMaxVisitedNodesMultiplier(4);
        var path = mc.getNavigation().createPath(to, 1);
        if (path == null || !path.canReach()) {
            p.starts.remove(0);
            if (p.starts.isEmpty()) {
                List.copyOf(p.guests).forEach(x -> drop(p, x));
                return;
            }
            p.start = p.starts.get(0);
            mc.moveTo(Vec3.atBottomCenterOf(p.start));
            p.scouted = level.getGameTime();
            return;
        }
        mc.setInvisible(false);
        mc.setSilent(false);
        for (Guest x : p.guests) {
            stage(p, x, Stage.COMING);
            if (x != g) appear(p, v, x, mc.position());
        }
        if (p.park != null) hitch(p, mc.position(), Vec3.atBottomCenterOf(path.getNodePos(Math.min(3, path.getNodeCount() - 1))));
    }

    /** One tick towards there. True once there; whoever cannot get there is put there. */
    private static boolean walk(Party p, Guest g, Villager mc, BlockPos to, double near) {
        if (mc.position().closerThan(Vec3.atBottomCenterOf(to), near)) {
            mc.getNavigation().stop();
            return true;
        }
        toward(p, g, mc, to);
        if (p.level.getGameTime() - g.moved <= STUCK && p.level.getGameTime() - g.since <= TOO_LONG) return false;
        mc.moveTo(Vec3.atBottomCenterOf(to));
        return true;
    }

    private static void toward(Party p, Guest g, Villager mc, BlockPos to) {
        long now = p.level.getGameTime();
        // Whoever leads the mule waits for it.
        if (p.cart != null && !p.parked && p.mule.distanceTo(mc) > 6) {
            mc.getNavigation().stop();
            g.stood = now;
            return;
        }
        // Caught on a bend of the stairs or behind somebody: one step on, and not all the way at once.
        if (!mc.position().closerThan(g.stands, 0.6)) {
            g.stands = mc.position();
            g.stood = g.moved = now; // not in a straight line: to go up they first go away from the bed, to the stairs
        } else if (now - g.stood > CAUGHT) {
            var path = mc.getNavigation().getPath();
            if (path != null && !path.isDone()) {
                BlockPos next = path.getNextNodePos();
                mc.moveTo(next.getX() + 0.5, WalkNodeEvaluator.getFloorLevel(p.level, next), next.getZ() + 0.5);
                path.advance();
            }
            g.stood = now;
        }
        Rites.go(p.level, mc, Vec3.atBottomCenterOf(to), WALK, 100);
        Lives.openDoors(p.level, mc);
        Rites.makeWay(p.level, mc, x -> p.guests.stream().anyMatch(y -> y.id.equals(x)));
    }

    /** The mule goes after whoever leads it, and catches up at once if it is left far behind. */
    private static void pull(Party p) {
        if (p.guests.isEmpty() || !(p.level.getEntity(p.guests.get(0).id) instanceof Villager mc)) return;
        double gap = p.mule.distanceTo(mc);
        if (!p.mule.isLeashed() && gap < 6) p.mule.setLeashedTo(mc, true);
        if (gap < 2.4) p.mule.getNavigation().stop();
        else if ((p.level.getGameTime() + p.mule.getId()) % 5 == 0) p.mule.getNavigation().moveTo(mc, gap > 4 ? 1.1 : 0.8);
        if (gap > 5) {
            if (++p.behind > 80) {
                p.mule.moveTo(mc.position());
                p.behind = 0;
            }
        } else p.behind = 0;
    }

    private static Item carries(Trade trade) {
        return switch (trade) {
            case PILGRIM -> Items.STICK;
            case JOURNEYMAN -> Items.IRON_PICKAXE;
            case MESSENGER -> Items.PAPER;
            case MERCHANT -> Items.LEAD;
        };
    }

    // ---------------------------------------------------------------- the evening

    /** In their place, sitting if it is a stool. False: not yet. */
    private static boolean settle(Party p, ShopWorld.VillageEntry v, Guest g, Villager mc) {
        if (mc.isPassenger()) {
            var player = p.level.getNearestPlayer(mc, 4);
            CustomerVisits.look(mc, player != null ? player.blockPosition().above() : g.place.at().relative(g.place.looks()).above());
            return true;
        }
        if (g.place != null && g.place.stool()) {
            if (TavernLife.isStool(p.level, g.place.at()) && Town.sit(p.level, mc, g.place.at(), g.place.looks(), STOOL)) return true;
            g.place = place(p.level, v); // broken, or a player was quicker
            if (g.place != null) stage(p, g, Stage.COMING);
            return false;
        }
        BlockPos at = seat(p, v, g);
        mc.getNavigation().stop();
        CustomerVisits.look(mc, g.place != null ? at.relative(g.place.looks()).above() : v.town.beermanSpot().above());
        return true;
    }

    /** One second of their evening: a drink, a word with whoever is by, and what they know, aloud, when there is a player to hear it. */
    private static void evening(Party p, ShopWorld.VillageEntry v, Guest g, Villager mc) {
        ServerLevel level = p.level;
        if (Gestures.of(mc).isPresent()) return;
        long now = level.getGameTime();
        List<ServerPlayer> hear = level.players().stream().filter(x -> !x.isSpectator() && x.distanceTo(mc) < HEARD && v.town.isTavern(x.blockPosition())).toList();
        if (!hear.isEmpty() && now >= g.speaks && g.aloud < g.lines.size()) {
            speak(level, mc, hear, g, g.lines.get(g.aloud++));
            g.speaks = now + 20L * (SPEAKS_EVERY + level.random.nextInt(SPEAKS_OVER));
            TavernLife.somebody(level, v.bell).ifPresent(x -> Ambience.later(level, 70, () -> {
                if (x.isAlive()) Gestures.play(level, x, level.random.nextBoolean() ? Gesture.SHRUG : Gesture.LAUGH);
            }));
            return;
        }
        int n = level.random.nextInt(100);
        if (n < 9) {
            if (Barkeep.hasDrink(level, g.id)) Gestures.play(level, mc, Gesture.DRINK);
        } else if (n < 16) {
            Gestures.play(level, mc, Gesture.TALK, 60, ModContent.BEER.get());
            Ambience.say(level, mc, 0.4f);
        }
    }

    private static void speak(ServerLevel level, Villager mc, List<ServerPlayer> hear, Guest g, Component what) {
        Gestures.play(level, mc, Gesture.TALK);
        Ambience.say(level, mc, 0.8f);
        hear.forEach(p -> Oddfolk.say(p, mc.getCustomName(), what));
    }

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!is(target)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator() || !(target instanceof Villager mc)) return;
        talk(level, player, mc);
    }

    /** Asked, they tell one thing after another; and what is said of the player where they come from. */
    public static boolean talk(ServerLevel level, ServerPlayer player, Villager mc) {
        for (Party p : PARTIES.values()) {
            for (Guest g : p.guests) {
                if (!g.id.equals(mc.getUUID())) continue;
                if (g.stage == Stage.ASLEEP) {
                    player.displayClientMessage(Component.translatable("busybusiness.traveller.asleep"), true);
                    return true;
                }
                List<Component> all = new ArrayList<>(g.lines);
                fame(level, p, player).ifPresent(x -> all.add(1, x));
                int n = g.told.merge(player.getUUID(), 1, Integer::sum) - 1;
                speak(level, mc, List.of(player), g, all.get(n % all.size()));
                return true;
            }
        }
        return false;
    }

    private static Optional<Component> fame(ServerLevel level, Party p, ServerPlayer player) {
        return ShopWorld.get(level).region.members().stream().filter(m -> m.name().equals(p.from)).findFirst().flatMap(m -> {
            Standing s = m.life().standing();
            double fame = s.fame(player.getUUID());
            String said = s.level(player.getUUID()) == Standing.Level.HONOURED ? "honoured" : fame >= 3 ? "good" : fame <= -3 ? "bad" : null;
            return said == null ? Optional.empty() : Optional.of(Component.translatable("busybusiness.traveller.you." + said, m.name()));
        });
    }

    // ---------------------------------------------------------------- the night

    /** One of the tavern's beds that is nobody's home, or else straw on the floor. Null: there is no room at all. */
    private static BlockPos bed(Party p, ShopWorld.VillageEntry v, Guest g) {
        ServerLevel level = p.level;
        unlay(p, g);
        var poi = level.getPoiManager();
        BlockPos middle = v.town.tavernMiddle();
        Optional<BlockPos> free = v.town.tavernBeds(level).stream()
                .filter(b -> p.guests.stream().noneMatch(x -> b.equals(x.bed)) && !level.getBlockState(b).getValue(BedBlock.OCCUPIED))
                .filter(b -> poi.getInRange(h -> h.is(PoiTypes.HOME), b, 1, PoiManager.Occupancy.HAS_SPACE).anyMatch(r -> r.getPos().equals(b)))
                .min(Comparator.comparingDouble(b -> b.distSqr(middle)));
        if (free.isPresent()) return free.get();
        for (BlockPos at : v.town.tavernFloor()) {
            if (at.closerThan(v.town.tavernDoor(), 2.1) || at.closerThan(v.town.beermanSpot(), 1.5) || at.closerThan(v.town.minstrelSpot(), 1)) continue;
            Optional<BlockPos> head = Oddfolk.lay(level, ModContent.STRAW_BED.get(), at);
            if (head.isEmpty()) continue;
            g.mat = at;
            ShopWorld.get(level).odd.mats.put(g.id.toString(), at.asLong()); // to be taken away even if the game is closed
            ShopWorld.get(level).setDirty();
            return head.get();
        }
        return null;
    }

    private static void unlay(Party p, Guest g) {
        g.bed = null;
        if (g.mat == null) return;
        Oddfolk.pickUp(p.level, ModContent.STRAW_BED.get(), g.mat);
        ShopWorld.get(p.level).odd.mats.remove(g.id.toString());
        ShopWorld.get(p.level).setDirty();
        g.mat = null;
    }

    /** On the floor beside it, or on it if it is hemmed in. */
    private static BlockPos byTheBed(ServerLevel level, BlockPos head) {
        var s = level.getBlockState(head);
        if (!(s.getBlock() instanceof BedBlock)) return head;
        BlockPos foot = head.relative(s.getValue(BedBlock.FACING).getOpposite());
        for (BlockPos at : new BlockPos[] {foot, head}) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos p = at.relative(d);
                if (p.equals(foot) || p.equals(head) || !(level.getBlockState(p).getCollisionShape(level, p).isEmpty())) continue;
                if (p.equals(CustomerVisits.standable(level, p))) return p;
            }
        }
        return head;
    }

    private static void lieDown(Party p, ShopWorld.VillageEntry v, Guest g, Villager mc) {
        if (g.bed == null) g.bed = bed(p, v, g);
        if (g.bed == null) {
            stage(p, g, Stage.TO_BED);
            return;
        }
        Town.getUp(mc);
        mc.getNavigation().stop();
        mc.setNoAi(true);
        mc.setDeltaMovement(Vec3.ZERO);
        Oddfolk.sleep(mc, g.bed, true);
        stage(p, g, Stage.ASLEEP);
    }

    // ---------------------------------------------------------------- and on

    private static void leave(Party p, Guest g) {
        if (g.stage == Stage.LEAVING) return;
        if (g.stage == Stage.SCOUTING) {
            drop(p, g);
            return;
        }
        if (p.level.getEntity(g.id) instanceof Villager mc) {
            if (g.place != null) TavernLife.rise(p.level, mc, g.place);
            if (mc.isSleeping()) mc.stopSleeping();
            mc.setNoAi(false);
        }
        unlay(p, g);
        g.place = null;
        if (p.exit == null) {
            // On, not back, if they can.
            ShopWorld.VillageEntry v = ShopWorld.get(p.level).villages.get(bellOf(p));
            BlockPos from = p.start;
            List<BlockPos> ways = v == null ? List.of() : starts(p.level, v);
            p.exit = ways.stream().limit(8).max(Comparator.comparingDouble(x -> from == null ? 0 : x.distSqr(from))).orElse(from);
        }
        stage(p, g, Stage.LEAVING);
    }

    private static BlockPos bellOf(Party p) {
        return PARTIES.entrySet().stream().filter(e -> e.getValue() == p).map(Map.Entry::getKey).findFirst().orElse(BlockPos.ZERO);
    }

    private static void drop(Party p, Guest g) {
        unlay(p, g);
        p.guests.remove(g);
        if (p.level.getEntity(g.id) instanceof Villager mc) {
            Town.getUp(mc);
            if (mc.isSleeping()) mc.stopSleeping();
            mc.discard();
        }
    }

    private static void dissolve(Party p) {
        List.copyOf(p.guests).forEach(g -> drop(p, g));
        if (p.mule != null) p.mule.discard();
        if (p.cart != null) p.cart.discard();
        p.mule = null;
        p.cart = null;
    }

    /** Whoever was here when the game was closed does not come back from the save: the day brings them again. */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && is(event.getEntity())) event.setCanceled(true);
    }
}
