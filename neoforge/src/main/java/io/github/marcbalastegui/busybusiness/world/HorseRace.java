package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The horse race of the summer feast (DESIGN.md 6, paso 8, point 7): a fenced track by the village with stands full of
 * neighbours. The player signs up with the judge at the gate, on their own horse, and runs {@link #LAPS} laps against
 * three neighbours; winning pays emeralds out of the village's treasury, and fame. If nobody signs up, the neighbours
 * run on their own. The bets in the stands are only talk.
 * <p>
 * The neighbours' horses are moved along the track by the mod (the simple version: they have no will of their own),
 * and are there only while the race lasts. Figures are proposals.
 */
public final class HorseRace {
    private HorseRace() {}

    public static final String JUDGE = BusyBusiness.MOD_ID + ":race_judge";
    private static final String RACER = BusyBusiness.MOD_ID + ":racer";
    /** The track: blocks along the side towards the village, over the ground, and deep (two of them, the stands). */
    static final int W = 25, H = 4, D = 15;
    /** The island in the middle, fence included: from here to here, in the track's own coordinates. */
    private static final int IN_A0 = 4, IN_A1 = 20, IN_B0 = 6, IN_B1 = 10;
    /** The stands, and the starting line. */
    private static final int STAND_A0 = 5, STAND_A1 = 19, LINE = 12;
    public static final int LAPS = 3;
    private static final int RIVALS = 3;
    /** How fast the neighbours ride, in blocks a tick along the middle of the track. */
    private static final double SLOWEST = 0.30, FASTEST = 0.38;
    /** When one can sign up, when the stands fill up and when the neighbours run by themselves, in ticks of the day. */
    private static final int SIGN_FROM = 1000, SIGN_UNTIL = 10500, WATCH_FROM = 4000, WATCH_UNTIL = 10500, ALONE_AT = 9000;
    /** From signing up to the start, and the longest a race may take. */
    private static final int COUNTDOWN = 20 * 20, LONGEST = 20 * 120;
    public static final int PRIZE = 10;
    public static final double FAME = 5;
    /** The track is laid from this day of summer on, so that it is there for the feast. */
    private static final int LAID_FROM = 7;
    private static final int EVERY = 20, NEAR = 64;
    /** The most of a lap anybody covers in a tick: more is a short cut, and does not count. */
    private static final double LEAP = 0.12;

    private static final class Runner {
        final UUID villager;
        final Horse horse;
        final int inset;
        final double speed;
        double ran; // in laps
        double pace = 1;

        Runner(UUID villager, Horse horse, int inset, double speed) {
            this.villager = villager;
            this.horse = horse;
            this.inset = inset;
            this.speed = speed;
        }
    }

    private static final class Race {
        final ServerLevel level;
        final List<Runner> runners = new ArrayList<>();
        /** Null when only neighbours run. */
        UUID player;
        long startsAt;
        double ran;
        double last;
        int lap = 1;
        /** Who has crossed the line, in order; the player by their own id. */
        final List<UUID> arrived = new ArrayList<>();

        Race(ServerLevel level) { this.level = level; }
    }

    private static final Map<BlockPos, Race> RACES = new HashMap<>();
    /** Who watches from where, by village. */
    private static final Map<BlockPos, Map<UUID, BlockPos>> STANDS = new HashMap<>();
    /** The day the race was told of in each village, not to say it twice. */
    private static final Map<BlockPos, Integer> TOLD = new HashMap<>();
    /** Horses of a race that was cut short by closing the game: their riders get off and they go. */
    private static final Set<Entity> STRAY = new HashSet<>();
    /** For the debug command and the tests: until when (in game time, which no /time changes) there is a race whatever the date. */
    private static final Map<BlockPos, Long> FORCED = new HashMap<>();

    /** There is a race today in this village: the track is laid if it has none. False if there is no room for it. */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.town.track == null && !lay(level, v)) return false;
        FORCED.put(v.bell, level.getGameTime() + 24000L);
        v.town.raceDay = Integer.MIN_VALUE;
        v.town.raced.clear();
        return true;
    }

    private static int date(ShopWorld.VillageEntry v) { return v.life.calendarDay(ShopService.today(v)); }

    /** Whether the village runs its race today. */
    static boolean isToday(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.life == null || v.town.track == null || Pillagers.occupied(v)) return false;
        return level.getGameTime() < FORCED.getOrDefault(v.bell, 0L)
                || Calendar.season(date(v)) == Calendar.Season.SUMMER && v.life.isFeast(ShopService.today(v));
    }

    // ---------------------------------------------------------------- the track

    /** Lays the track on free ground by the village. */
    public static boolean lay(ServerLevel level, ShopWorld.VillageEntry v) {
        var site = Town.site(level, v, W, D, H, List.of());
        if (site.isEmpty()) return false;
        Town.Place p = v.town.track = site.get();
        Block fence = switch (v.life.culture()) {
            case "desert" -> Blocks.BIRCH_FENCE;
            case "savanna" -> Blocks.ACACIA_FENCE;
            case "taiga", "snowy", "west" -> Blocks.SPRUCE_FENCE;
            default -> Blocks.OAK_FENCE;
        };
        Block gate = switch (v.life.culture()) {
            case "desert" -> Blocks.BIRCH_FENCE_GATE;
            case "savanna" -> Blocks.ACACIA_FENCE_GATE;
            case "taiga", "snowy", "west" -> Blocks.SPRUCE_FENCE_GATE;
            default -> Blocks.OAK_FENCE_GATE;
        };
        Block boards = Town.Palette.of(v).roof();
        for (int a = 0; a < W; a++) {
            for (int b = 2; b < D; b++) {
                boolean outer = a == 0 || a == W - 1 || b == 2 || b == D - 1;
                boolean island = a >= IN_A0 && a <= IN_A1 && b >= IN_B0 && b <= IN_B1;
                boolean inner = island && (a == IN_A0 || a == IN_A1 || b == IN_B0 || b == IN_B1);
                if (outer || inner) {
                    if (b == 2 && (a == 1 || a == 2)) {
                        Town.set(level, p, a, 0, b, gate.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
                    } else {
                        Town.set(level, p, a, 0, b, fence);
                    }
                } else if (!island) {
                    Town.set(level, p, a, -1, b, a == LINE && b < IN_B0 ? b % 2 == 0 ? Blocks.BLACK_WOOL : Blocks.WHITE_WOOL
                            : Blocks.COARSE_DIRT);
                }
            }
        }
        for (int a : new int[] {IN_A0, IN_A1}) {
            for (int b : new int[] {IN_B0, IN_B1}) Town.set(level, p, a, 1, b, Blocks.LANTERN);
        }
        for (int a : new int[] {8, 12, 16}) Town.set(level, p, a, 0, 8, Blocks.HAY_BLOCK);
        // The stands: two steps of boards towards the village, looking over the fence.
        for (int a = STAND_A0; a <= STAND_A1; a++) {
            Town.set(level, p, a, 0, 1, boards);
            Town.set(level, p, a, 0, 0, boards);
            Town.set(level, p, a, 1, 0, boards);
        }
        BuildingSite.freeTrapped(level, p.box(W, H, D));
        ShopWorld.get(level).setDirty();
        return true;
    }

    /** A spot of the track's own coordinates (the middle of a block is a whole number) in the world. */
    private static Vec3 at(Town.Place p, double a, double b) {
        Vec3 o = Vec3.atBottomCenterOf(p.at(0, 0, 0));
        Vec3 u = Vec3.atBottomCenterOf(p.at(1, 0, 0)).subtract(o), w = Vec3.atBottomCenterOf(p.at(0, 0, 1)).subtract(o);
        return o.add(u.scale(a)).add(w.scale(b));
    }

    /** The other way round: {a, b} of a place in the world. */
    private static double[] local(Town.Place p, Vec3 pos) {
        Vec3 o = Vec3.atBottomCenterOf(p.at(0, 0, 0)), d = pos.subtract(o);
        Vec3 u = Vec3.atBottomCenterOf(p.at(1, 0, 0)).subtract(o), w = Vec3.atBottomCenterOf(p.at(0, 0, 1)).subtract(o);
        return new double[] {d.dot(u), d.dot(w)};
    }

    /** Where one is after this share of a lap (0..1 from the line), so far from the fence: {a, b}. */
    private static double[] along(int inset, double lap) {
        double a0 = inset, a1 = W - 1 - inset, b0 = 2 + inset, b1 = D - 1 - inset, w = a1 - a0, h = b1 - b0;
        double s = Mth.positiveModulo(lap, 1.0) * 2 * (w + h);
        if (s < a1 - LINE) return new double[] {LINE + s, b0};
        s -= a1 - LINE;
        if (s < h) return new double[] {a1, b0 + s};
        s -= h;
        if (s < w) return new double[] {a1 - s, b1};
        s -= w;
        if (s < h) return new double[] {a0, b1 - s};
        return new double[] {a0 + s - h, b0};
    }

    /** The share of a lap at this place, on the middle of the track; -1 off it. */
    private static double share(double a, double b) {
        if (a < 0.4 || a > W - 1.4 || b < 2.4 || b > D - 1.4) return -1;
        if (a > IN_A0 + 0.5 && a < IN_A1 - 0.5 && b > IN_B0 + 0.5 && b < IN_B1 - 0.5) return -1;
        double a0 = 2, a1 = W - 3, b0 = 4, b1 = D - 3, w = a1 - a0, h = b1 - b0;
        double x = Mth.clamp(a, a0, a1), y = Mth.clamp(b, b0, b1);
        double front = y - b0, right = a1 - x, back = b1 - y, left = x - a0, near = Math.min(Math.min(front, right), Math.min(back, left));
        double s;
        if (near == front) s = x - LINE;
        else if (near == right) s = a1 - LINE + y - b0;
        else if (near == back) s = a1 - LINE + h + a1 - x;
        else s = a1 - LINE + h + w + b1 - y;
        return Mth.positiveModulo(s / (2 * (w + h)), 1.0);
    }

    // ---------------------------------------------------------------- the day of the race

    static void tick(ServerLevel level, ShopWorld world) {
        if (level.getGameTime() % EVERY != 0) return;
        for (Entity e : List.copyOf(STRAY)) {
            if (e.level() != level) continue;
            e.ejectPassengers();
            e.discard();
            STRAY.remove(e);
        }
        long time = Math.floorMod(level.getDayTime(), 24000L);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            boolean near = Oddfolk.playerNear(level, v.bell, NEAR);
            int date = date(v);
            if (v.town.track == null && near && Market.automatic && Calendar.season(date) == Calendar.Season.SUMMER
                    && Calendar.dayOfSeason(date) >= LAID_FROM && !Pillagers.occupied(v) && v.town.trackTried != date) {
                boolean feast = v.life.isFeast(ShopService.today(v));
                // Before the feast, when nobody looks; on the day itself, anyhow.
                if (feast || Neighbours.inView(level, v.bell, 48)) {
                    v.town.trackTried = date;
                    lay(level, v);
                }
            }
            if (v.town.track == null || !level.isLoaded(v.town.track.at(W / 2, 0, D / 2))) continue;
            boolean today = isToday(level, v);
            Race r = RACES.get(v.bell);
            judge(level, v, today && time >= SIGN_FROM && time < SIGN_UNTIL && (near || r != null));
            if (today && near && time < SIGN_UNTIL && !Integer.valueOf(date).equals(TOLD.put(v.bell, date))) {
                tell(level, v, Component.translatable("busybusiness.race.today", LAPS, PRIZE));
            }
            if (today && r == null && near && time >= ALONE_AT && time < SIGN_UNTIL && v.town.raceDay != date) begin(level, v, null);
            seats(level, v, today && (time >= WATCH_FROM && time < WATCH_UNTIL || RACES.containsKey(v.bell)));
        }
    }

    private static void tell(ServerLevel level, ShopWorld.VillageEntry v, Component text) {
        BlockPos middle = v.town.track.at(W / 2, 0, D / 2);
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && (p.blockPosition().closerThan(v.bell, 96) || p.blockPosition().closerThan(middle, 64))) p.sendSystemMessage(text);
        }
    }

    /** The judge stands by the gate while one can sign up. */
    private static void judge(ServerLevel level, ShopWorld.VillageEntry v, boolean wanted) {
        BlockPos at = v.town.track.at(3, 0, 1);
        List<Villager> there = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(at).inflate(4),
                x -> x.getPersistentData().contains(JUDGE));
        if (!wanted) there.forEach(Entity::discard);
        if (!wanted || !there.isEmpty()) return;
        Villager x = EntityType.VILLAGER.create(level);
        if (x == null) return;
        x.setVillagerData(x.getVillagerData().setType(Neighbours.looks(level.getBiome(at))).setProfession(VillagerProfession.LIBRARIAN));
        x.setCustomName(Component.translatable("busybusiness.race.judge"));
        x.setCustomNameVisible(true);
        x.setNoAi(true);
        x.setInvulnerable(true);
        float yaw = v.town.track.rotation().rotate(Direction.NORTH).toYRot();
        x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        x.setYHeadRot(yaw);
        x.setYBodyRot(yaw);
        x.getPersistentData().putLong(JUDGE, v.bell.asLong());
        level.addFreshEntity(x);
    }

    /** The neighbours who are free go to the stands, or back to their things. */
    private static void seats(ServerLevel level, ShopWorld.VillageEntry v, boolean wanted) {
        Map<UUID, BlockPos> now = STANDS.get(v.bell);
        if (!wanted) {
            if (now == null) return;
            now.keySet().forEach(id -> { if (level.getEntity(id) instanceof Villager mc) CustomerVisits.release(mc); });
            STANDS.remove(v.bell);
            return;
        }
        if (now != null) return;
        List<BlockPos> places = new ArrayList<>();
        for (int a = STAND_A0; a <= STAND_A1; a += 2) places.add(v.town.track.at(a, 2, 0));
        for (int a = STAND_A0 + 1; a <= STAND_A1; a += 2) places.add(v.town.track.at(a, 1, 1));
        Map<UUID, BlockPos> out = new HashMap<>();
        for (Villager mc : free(level, v)) {
            if (out.size() >= places.size()) break;
            out.put(mc.getUUID(), places.get(out.size()));
        }
        STANDS.put(v.bell, out);
    }

    /** The grown-ups about who are not at work: keepers stay at their stalls, and the player's people at theirs. */
    private static List<Villager> free(ServerLevel level, ShopWorld.VillageEntry v) {
        List<Villager> out = new ArrayList<>();
        for (Person p : v.life.people()) {
            if (p.isChild() || Neighbours.isKeeper(v, p.id()) || v.life.government().isMayor(p.id())
                    || !(level.getEntity(p.id()) instanceof Villager mc) || !mc.isAlive()
                    || mc.isSleeping() || mc.isPassenger() || StaffService.hasTag(mc)) continue;
            out.add(mc);
        }
        return out;
    }

    // ---------------------------------------------------------------- signing up

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!target.getPersistentData().contains(JUDGE)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(target.getPersistentData().getLong(JUDGE)));
        if (v == null || v.life == null) return;
        player.sendSystemMessage(Component.translatable("busybusiness.errand.says", target.getCustomName(), signUp(level, v, player)));
    }

    /** The player asks to run. Returns what the judge says. Public for the tests. */
    public static Component signUp(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        if (!isToday(level, v)) return Component.translatable("busybusiness.race.not_today");
        if (RACES.containsKey(v.bell)) return Component.translatable("busybusiness.race.busy");
        if (v.town.raceDay == date(v) && v.town.raced.contains(player.getUUID())) return Component.translatable("busybusiness.race.once");
        if (!(player.getVehicle() instanceof AbstractHorse)) return Component.translatable("busybusiness.race.no_horse");
        if (!begin(level, v, player)) return Component.translatable("busybusiness.race.nobody");
        return Component.translatable("busybusiness.race.signed", COUNTDOWN / 20);
    }

    // ---------------------------------------------------------------- the race

    /** Three neighbours mount at the line; they start in a moment. Without three neighbours free there is no race. */
    private static boolean begin(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        List<Villager> riders = free(level, v);
        if (riders.size() < RIVALS) return false;
        java.util.Collections.shuffle(riders, new java.util.Random(level.random.nextLong()));
        Race r = new Race(level);
        r.player = player == null ? null : player.getUUID();
        r.startsAt = level.getGameTime() + COUNTDOWN;
        if (v.town.raceDay != date(v)) v.town.raced.clear();
        v.town.raceDay = date(v);
        for (int i = 0; i < RIVALS; i++) {
            Villager mc = riders.get(i);
            Horse horse = EntityType.HORSE.create(level);
            if (horse == null) continue;
            horse.setNoAi(true);
            horse.setInvulnerable(true);
            horse.setTamed(true);
            horse.setVariant(Variant.byId(level.random.nextInt(Variant.values().length)));
            horse.equipSaddle(new ItemStack(Items.SADDLE), null);
            horse.getPersistentData().putBoolean(RACER, true);
            Runner x = new Runner(mc.getUUID(), horse, i + 1, Mth.lerp(level.random.nextDouble(), SLOWEST, FASTEST));
            put(v.town.track, x, true);
            level.addFreshEntity(horse);
            mc.startRiding(horse, true);
            r.runners.add(x);
        }
        RACES.put(v.bell, r);
        r.runners.stream().max(java.util.Comparator.comparingDouble(x -> x.speed)).ifPresent(x ->
                tell(level, v, Component.translatable("busybusiness.race.bets", nameOf(v, x.villager))));
        ShopWorld.get(level).setDirty();
        return true;
    }

    private static String nameOf(ShopWorld.VillageEntry v, UUID id) { return v.life.person(id).map(Person::name).orElse("?"); }

    private static Component whoIs(ServerLevel level, ShopWorld.VillageEntry v, UUID id, Race r) {
        return Component.literal(id.equals(r.player) ? Town.playerName(level, id) : nameOf(v, id));
    }

    /** Puts a neighbour's horse where it is in the race, turned the way it runs. */
    private static void put(Town.Place track, Runner x, boolean atOnce) {
        double[] here = along(x.inset, x.ran), next = along(x.inset, x.ran + 0.01);
        Vec3 to = at(track, here[0], here[1]), way = at(track, next[0], next[1]).subtract(to);
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        if (!atOnce) yaw = Mth.rotLerp(0.25f, x.horse.getYRot(), yaw);
        if (atOnce) x.horse.moveTo(to.x, to.y, to.z, yaw, 0);
        else x.horse.setPos(to);
        x.horse.setYRot(yaw);
        x.horse.setYBodyRot(yaw);
        x.horse.setYHeadRot(yaw);
        if (x.horse.getFirstPassenger() instanceof Villager mc) {
            mc.setYRot(yaw);
            mc.setYBodyRot(yaw);
            mc.setYHeadRot(yaw);
        }
    }

    /** Whether they have a place to watch the race from now. */
    static boolean isWatching(UUID id) { return STANDS.values().stream().anyMatch(s -> s.containsKey(id)); }

    /** Every tick: the spectators keep to their places and the race goes on. */
    static void steer(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            Map<UUID, BlockPos> stand = STANDS.get(v.bell);
            Race r = RACES.get(v.bell);
            if (v.town.track == null || stand == null && r == null) continue;
            if (stand != null && level.isLoaded(v.town.track.origin())) watch(level, v, stand, r != null && level.getGameTime() > r.startsAt);
            if (r == null || r.level != level) continue;
            if (!level.isLoaded(v.town.track.origin()) || r.runners.stream().anyMatch(x -> x.horse.isRemoved())) {
                finish(level, v, r);
                continue;
            }
            run(level, v, r);
        }
    }

    private static void watch(ServerLevel level, ShopWorld.VillageEntry v, Map<UUID, BlockPos> stand, boolean running) {
        BlockPos middle = v.town.track.at(W / 2, 0, D / 2);
        stand.forEach((id, spot) -> {
            if (!(level.getEntity(id) instanceof Villager mc) || !mc.isAlive() || mc.isSleeping() || mc.isPassenger()) return;
            var brain = mc.getBrain();
            if (brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID)) return;
            CustomerVisits.hold(mc, spot, middle);
            if (!running || !mc.onGround() || level.random.nextInt(120) != 0 || !mc.blockPosition().closerThan(spot, 2)) return;
            mc.getJumpControl().jump();
            level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, mc.getVoicePitch());
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, mc.getX(), mc.getY() + 2, mc.getZ(), 4, 0.3, 0.2, 0.3, 0);
        });
    }

    private static void run(ServerLevel level, ShopWorld.VillageEntry v, Race r) {
        long t = level.getGameTime() - r.startsAt;
        ServerPlayer player = r.player == null ? null : (ServerPlayer) level.getPlayerByUUID(r.player);
        BlockPos line = v.town.track.at(LINE, 0, 4);
        if (t < 0) {
            if (t >= -60 && t % 20 == 0) {
                level.playSound(null, line, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.NEUTRAL, 3f, 1f);
                if (player != null) player.displayClientMessage(Component.literal(String.valueOf(-t / 20)), true);
            }
            return;
        }
        if (t == 0) {
            level.playSound(null, line, SoundEvents.RAID_HORN.value(), SoundSource.NEUTRAL, 3f, 1.4f);
            if (r.player != null) {
                double[] at = player == null ? null : local(v.town.track, player.position());
                double share = at == null ? -1 : share(at[0], at[1]);
                if (player == null || !(player.getVehicle() instanceof AbstractHorse horse) || share < 0) {
                    // Not on the track: they do not run, and may try again today.
                    if (player != null) player.sendSystemMessage(Component.translatable("busybusiness.race.late"));
                    v.town.raceDay = Integer.MIN_VALUE;
                    finish(level, v, r);
                    return;
                }
                if (share < 0.8) { // ahead of the line: back to it
                    Vec3 back = at(v.town.track, LINE - 2, 4);
                    horse.teleportTo(back.x, back.y, back.z);
                    share = share(LINE - 2, 4);
                }
                r.last = share;
                r.ran = share - 1;
                v.town.raced.add(r.player);
                player.displayClientMessage(Component.translatable("busybusiness.race.go"), true);
            }
            return;
        }
        for (Runner x : r.runners) {
            if (x.ran >= LAPS) continue;
            if (t % 60 == 1) x.pace = 0.85 + level.random.nextDouble() * 0.3; // they tire and push on again
            double start = Math.min(1, t / 30.0);
            x.ran += x.speed * x.pace * start / LAP_BLOCKS;
            put(v.town.track, x, false);
            if (t % 7 == 0) level.playSound(null, x.horse.blockPosition(), SoundEvents.HORSE_GALLOP, SoundSource.NEUTRAL, 0.6f, 1f);
            if (x.ran >= LAPS) arrive(level, v, r, x.villager);
        }
        if (r.player != null && !r.arrived.contains(r.player)) {
            if (player == null) { // left the game or the dimension
                finish(level, v, r);
                return;
            }
            rides(level, v, r, player, t);
        }
        boolean over = r.player == null ? r.arrived.size() >= r.runners.size()
                : r.arrived.contains(r.player) || r.arrived.size() >= r.runners.size();
        if (over || t > LONGEST) finish(level, v, r);
    }

    /** Blocks in a lap, along the middle of the track. */
    private static final double LAP_BLOCKS = 2 * ((W - 5) + (D - 7));

    private static void rides(ServerLevel level, ShopWorld.VillageEntry v, Race r, ServerPlayer player, long t) {
        if (player.getVehicle() instanceof AbstractHorse) {
            double[] at = local(v.town.track, player.position());
            double share = share(at[0], at[1]);
            if (share >= 0) {
                double d = share - r.last;
                if (d > 0.5) d -= 1;
                if (d <= -0.5) d += 1;
                // Off the track, or too far at once (over the island): it does not count until they are back where they left.
                if (Math.abs(d) < LEAP) {
                    r.ran += d;
                    r.last = share;
                }
            }
        }
        if (r.ran >= LAPS) {
            arrive(level, v, r, r.player);
            return;
        }
        int lap = Mth.clamp((int) Math.floor(r.ran) + 1, 1, LAPS);
        if (lap > r.lap) {
            r.lap = lap;
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 1f, 1f);
        }
        if (t % 10 == 0) {
            long ahead = r.runners.stream().filter(x -> x.ran > r.ran).count();
            player.displayClientMessage(Component.translatable("busybusiness.race.lap", lap, LAPS, ahead + 1), true);
        }
    }

    private static void arrive(ServerLevel level, ShopWorld.VillageEntry v, Race r, UUID who) {
        r.arrived.add(who);
        if (r.arrived.size() > 1) return;
        boolean player = who.equals(r.player);
        Component name = whoIs(level, v, who, r);
        level.playSound(null, v.town.track.at(LINE, 0, 4), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3f, 1f);
        tell(level, v, Component.translatable("busybusiness.race.wins", name));
        v.life.chronicle().write(date(v), player ? Chronicle.Kind.PLAYER_RACE_WON : Chronicle.Kind.RACE_WON, who,
                player ? "" : nameOf(v, who), "", "");
        if (!player || !(level.getPlayerByUUID(who) instanceof ServerPlayer p)) return;
        int prize = PRIZE;
        while (prize > 0 && !v.village.takeFromTreasury(Money.emeralds(prize))) prize--;
        if (prize > 0) Oddfolk.give(p, new ItemStack(Items.EMERALD, prize));
        p.sendSystemMessage(prize > 0 ? Component.translatable("busybusiness.race.prize", prize)
                : Component.translatable("busybusiness.race.no_prize"));
        // Those who were there saw it, and will tell it.
        List<UUID> saw = new ArrayList<>(STANDS.getOrDefault(v.bell, Map.of()).keySet());
        for (Runner x : r.runners) if (!saw.contains(x.villager)) saw.add(x.villager);
        v.life.standing().deed(ShopService.today(v), who, saw, FAME);
    }

    /** The riders get off outside the fence, the horses go, and whoever did not win is told how they did. */
    private static void finish(ServerLevel level, ShopWorld.VillageEntry v, Race r) {
        RACES.remove(v.bell);
        if (r.player != null && level.getPlayerByUUID(r.player) instanceof ServerPlayer p && v.town.raced.contains(r.player)
                && v.town.raceDay == date(v) && !r.arrived.isEmpty() && !r.arrived.get(0).equals(r.player)) {
            int place = r.arrived.indexOf(r.player);
            p.sendSystemMessage(place < 0 ? Component.translatable("busybusiness.race.last")
                    : Component.translatable("busybusiness.race.place", place + 1));
        }
        int i = 0;
        for (Runner x : r.runners) {
            Entity rider = x.horse.getFirstPassenger();
            x.horse.ejectPassengers();
            x.horse.discard();
            if (rider == null) continue;
            BlockPos out = v.town.track.at(1 + i++, 0, 1);
            rider.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        }
        ShopWorld.get(level).setDirty();
    }

    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || event.getLevel().isClientSide()) return;
        var data = event.getEntity().getPersistentData();
        if (data.contains(JUDGE)) event.setCanceled(true);
        else if (data.contains(RACER)) STRAY.add(event.getEntity()); // its rider is a neighbour: they get off first
    }

    // ---------------------------------------------------------------- for the game tests

    public static boolean isRunning(ShopWorld.VillageEntry v) { return RACES.containsKey(v.bell); }

    /** Ticks the race has been on: below 0, before the start. */
    public static long clock(ServerLevel level, ShopWorld.VillageEntry v) {
        Race r = RACES.get(v.bell);
        return r == null ? Long.MIN_VALUE : level.getGameTime() - r.startsAt;
    }

    /** A place of the track after this share of a lap, on the outside or the inside. */
    public static Vec3 spot(ShopWorld.VillageEntry v, int inset, double lap) {
        double[] x = along(inset, lap);
        return at(v.town.track, x[0], x[1]);
    }

    /** How many laps the player has, and the neighbour who goes first. */
    public static double[] laps(ShopWorld.VillageEntry v) {
        Race r = RACES.get(v.bell);
        return r == null ? new double[2] : new double[] {r.ran, r.runners.stream().mapToDouble(x -> x.ran).max().orElse(0)};
    }

    public static int watching(ShopWorld.VillageEntry v) { return STANDS.getOrDefault(v.bell, Map.of()).size(); }

    static BoundingBox box(Town.Place p) { return p.box(W, H, D); }
}
