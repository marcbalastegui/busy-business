package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
 * The minstrels' parade (DESIGN.md 6, "VIDA"): on the evening of the great feast, once the procession is over, two
 * minstrels come by the road and go through the village playing. Neighbours and children who hear them pass fall in
 * behind, and they end at the fire, where they dance until the feast begins and the minstrels get up on the stage
 * ({@link Feasts}). Only for the eyes. The hours, how many follow and the tune are a proposal.
 */
public final class Parade {
    private Parade() {}

    /** They come, go through the village, dance round the fire, and the minstrels leave if there is no feast after it. */
    public enum Stage { WALK, DANCE, AWAY }

    /** When it may begin, in ticks of the day, so that the stalls shut as they go by; the feast is from {@link Feasts#FROM}. */
    private static final int FROM = 10600, UNTIL = 11400, SHOPS_SHUT = 11000;
    private static final double NEAR = 96, UNSEEN = 32;
    /** They come from this far outside, and the whole way is no longer than this (blocks). */
    private static final int COME_FROM = 26, LONGEST = 150;
    /** Whoever is this near joins, up to so many; children come running from further. The rest only watch. */
    private static final double HEARS = 18, CHILD_HEARS = 30;
    private static final int MOST = 20;
    private static final double PACE = 0.48, CATCH_UP = 0.68;
    /** The drummer, the first row behind, from one row to the next, and to each side. */
    private static final double DRUMMER = 1.5, FIRST = 3.2, ROW = 1.6, SIDE = 0.7;
    /** They wait for whoever is this far from their place, not for ever; and those give up this far. */
    private static final double WAIT_FOR = 5, LOST = 44;
    private static final int PATIENCE = 120, STUCK = 160, SETTLE = 300;
    private static final int WALK_MOST = 20 * 120, DANCE_FORCED = 20 * 30, AWAY_MOST = 20 * 90;

    private static final class March {
        final ServerLevel level;
        final boolean forced;
        final UUID lute, drum;
        final BlockPos from;
        final List<BlockPos> way;
        final List<Vec3> trail = new ArrayList<>();
        final List<UUID> people = new ArrayList<>();
        /** Since when each is with them, until they reach their place; they are not waited for before. */
        final Map<UUID, Long> joining = new HashMap<>();
        /** Whoever has left it does not come back. */
        final Set<UUID> gone = new HashSet<>();
        final Map<UUID, BlockPos> spots = new HashMap<>();
        Stage stage = Stage.WALK;
        final long began;
        long since;
        double nearest = Double.MAX_VALUE;
        int stuck, waited;

        March(ServerLevel level, boolean forced, UUID lute, UUID drum, BlockPos from, List<BlockPos> way) {
            this.level = level;
            this.forced = forced;
            this.lute = lute;
            this.drum = drum;
            this.from = from;
            this.way = way;
            this.began = this.since = level.getGameTime();
        }
    }

    private static final Map<BlockPos, March> MARCHES = new HashMap<>();
    /** The last day each village had one. */
    private static final Map<BlockPos, Integer> HELD = new HashMap<>();

    // ---------------------------------------------------------------- asked by others

    /** Whether this villager goes with them now. */
    static boolean isIn(UUID id) {
        for (March m : MARCHES.values()) if (m.people.contains(id)) return true;
        return false;
    }

    public static Optional<Stage> stage(BlockPos bell) { return Optional.ofNullable(MARCHES.get(bell)).map(m -> m.stage); }

    /** Those who follow, the minstrels aside. */
    public static List<UUID> people(BlockPos bell) {
        March m = MARCHES.get(bell);
        return m == null ? List.of() : List.copyOf(m.people);
    }

    /** The feast begins: everybody is free, and the two minstrels (the lute first) are the feast's; empty if there are none. */
    static List<Villager> handOver(ServerLevel level, BlockPos bell) {
        March m = MARCHES.get(bell);
        if (m == null || m.level != level) return List.of();
        MARCHES.remove(bell);
        letGo(m);
        List<Villager> out = new ArrayList<>();
        for (UUID id : List.of(m.lute, m.drum)) if (level.getEntity(id) instanceof Villager x && x.isAlive()) out.add(x);
        if (out.size() == 2) return out;
        out.forEach(Villager::discard);
        return List.of();
    }

    // ---------------------------------------------------------------- it begins

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        MARCHES.values().removeIf(m -> m.level.getServer() != level.getServer());
        long hour = Math.floorMod(level.getDayTime(), 24000L);
        if (hour < FROM || hour >= UNTIL) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.town.fire == null || !Feasts.isToday(level, v) || MARCHES.containsKey(v.bell)
                    || Rites.stage(v.bell).filter(s -> s != Rites.Stage.BACK).isPresent() || Pillagers.occupied(v)) continue;
            int today = ShopService.today(v);
            if (HELD.getOrDefault(v.bell, Integer.MIN_VALUE) == today) continue;
            if (start(level, v, false)) HELD.put(v.bell, today);
        }
    }

    /** Now, whatever the day and the hour ({@code /busybusiness feast parade}). */
    public static boolean force(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v.life == null || v.town.fire == null) return false;
        March m = MARCHES.get(v.bell);
        if (m != null) end(m, v);
        return start(level, v, true);
    }

    private static boolean start(ServerLevel level, ShopWorld.VillageEntry v, boolean forced) {
        BlockPos fire = v.town.fire;
        if (!Presence.ready(level, fire, 1) || level.getNearestPlayer(fire.getX(), fire.getY(), fire.getZ(), NEAR, false) == null) return false;
        List<BlockPos> by = Rites.doors(v);
        if (v.town.hasTemple()) by.add(v.town.templeDoor().relative(Rites.outwards(v), 3));
        // They begin at the end of the village furthest from the fire, to have it all before them.
        BlockPos first = by.stream().max(Comparator.comparingDouble(p -> p.distSqr(fire))).map(p -> Rites.ground(level, p)).orElse(fire);
        Villager lute = Feasts.minstrel(level, v, first, fire, Items.AIR);
        if (lute == null) return false;
        BlockPos from = outside(level, v, lute, first);
        if (from == null) from = first;
        Villager drum = Feasts.minstrel(level, v, from, fire, Items.AIR);
        if (drum == null) {
            lute.discard();
            return false;
        }
        lute.moveTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        Rites.legs(lute);
        Rites.legs(drum);
        March m = new March(level, forced, lute.getUUID(), drum.getUUID(), from, Rites.route(level, from, by, fire, LONGEST));
        MARCHES.put(v.bell, m);
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.blockPosition().closerThan(v.bell, NEAR)) p.sendSystemMessage(Component.translatable("busybusiness.parade.comes", Regions.name(v)));
        }
        return true;
    }

    /** Somewhere outside from where one can walk there, best where nobody is looking; or null. */
    private static BlockPos outside(ServerLevel level, ShopWorld.VillageEntry v, Villager x, BlockPos to) {
        var player = level.getNearestPlayer(to.getX(), to.getY(), to.getZ(), NEAR, false);
        double a = player == null ? 0 : Math.atan2(to.getZ() - player.getZ(), to.getX() - player.getX());
        Rites.legs(x);
        x.getNavigation().setMaxVisitedNodesMultiplier(4);
        for (int i = 0; i < 8; i++) {
            // First away from the player, then to one side and the other.
            double b = a + (i + 1) / 2 * (i % 2 == 0 ? 1 : -1) * Math.PI / 4;
            BlockPos at = to.offset((int) (Math.cos(b) * COME_FROM), 0, (int) (Math.sin(b) * COME_FROM));
            if (!level.isLoaded(at)) continue;
            at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            if (Math.abs(at.getY() - to.getY()) > 4 || v.town.isBuilding(at) || v.town.isHouse(at) || v.town.isCemetery(at) || !level.getFluidState(at.below()).isEmpty()
                    || CustomerVisits.standable(level, at) == null || player != null && at.closerToCenterThan(player.position(), UNSEEN / 2)) continue;
            x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            x.setOnGround(true); // or it does not look for a way
            var path = x.getNavigation().createPath(to, 1);
            if (path != null && path.canReach()) return at;
        }
        return null;
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (var e : List.copyOf(MARCHES.entrySet())) {
            March m = e.getValue();
            if (m.level != level) continue;
            ShopWorld.VillageEntry v = world.villages.get(e.getKey());
            if (v == null || v.life == null || v.town.fire == null) {
                letGo(m);
                discard(m);
                MARCHES.remove(e.getKey());
                continue;
            }
            if (!(level.getEntity(m.lute) instanceof Villager lute) || !(level.getEntity(m.drum) instanceof Villager drum)
                    || !lute.isAlive() || !drum.isAlive()) {
                end(m, v);
                continue;
            }
            m.people.removeIf(id -> !(level.getEntity(id) instanceof Villager mc) || !mc.isAlive());
            if (m.stage != Stage.AWAY && interrupted(m, v)) away(m);
            Rites.own(level, lute);
            Rites.own(level, drum);
            switch (m.stage) {
                case WALK -> walk(m, v, lute, drum);
                case DANCE -> dance(m, v, lute, drum);
                case AWAY -> leave(m, v, lute, drum);
            }
            if (m.stage == Stage.AWAY) continue;
            Gestures.hold(level, lute, Gesture.LUTE);
            Gestures.hold(level, drum, Gesture.HOLD, Items.NOTE_BLOCK);
            play(level, lute, v.life.culture(), level.getGameTime() - m.began);
        }
    }

    /** Pillagers, somebody hurt, or the night went by without a feast. */
    private static boolean interrupted(March m, ShopWorld.VillageEntry v) {
        if (Pillagers.occupied(v) || m.level.isRaided(v.bell)) return true;
        long hour = Math.floorMod(m.level.getDayTime(), 24000L);
        if (!m.forced && (hour < FROM || hour >= Feasts.FROM + Feasts.WAITS + 100)) return true;
        return m.people.stream().anyMatch(id -> m.level.getEntity(id) instanceof Villager mc && mc.hurtTime > 0 && mc.getLastHurtByMob() != null);
    }

    private static void walk(March m, ShopWorld.VillageEntry v, Villager lute, Villager drum) {
        ServerLevel level = m.level;
        Vec3 here = lute.position();
        if (m.trail.isEmpty() || m.trail.get(m.trail.size() - 1).distanceTo(here) > 0.3) m.trail.add(here);
        BlockPos to = m.way.get(0);
        double left = here.distanceTo(Vec3.atBottomCenterOf(to));
        if (left < m.nearest - 0.3) {
            m.nearest = left;
            m.stuck = 0;
        }
        boolean last = m.way.size() == 1, late = level.getGameTime() - m.since > WALK_MOST;
        if (left < (last ? 1.5 : 2.5) || m.stuck > STUCK || late) {
            m.nearest = Double.MAX_VALUE;
            m.stuck = 0;
            lute.getNavigation().stop();
            if (last || late) around(m, v);
            else m.way.remove(0);
            return;
        }
        if (level.getGameTime() % 20 == 0) join(m, v, lute, drum);
        double behind = follow(m, lute, drum);
        if (behind > WAIT_FOR && m.waited < PATIENCE) {
            m.waited++;
            lute.getNavigation().stop();
        } else {
            if (behind <= WAIT_FOR) m.waited = Math.max(0, m.waited - 1);
            m.stuck++;
            Rites.go(level, lute, Vec3.atBottomCenterOf(to), PACE, 100);
            Rites.makeWay(level, lute, id -> id.equals(m.drum) || m.people.contains(id));
        }
    }

    /** Whoever hears them pass and has nothing better to do goes after them, one or two at a time. */
    private static void join(March m, ShopWorld.VillageEntry v, Villager lute, Villager drum) {
        if (m.people.size() >= MOST) return;
        long hour = Math.floorMod(m.level.getDayTime(), 24000L);
        m.level.getEntitiesOfClass(Villager.class, new AABB(drum.blockPosition()).inflate(CHILD_HEARS, 6, CHILD_HEARS), x -> x != lute && x != drum
                        && (x.isBaby() || x.distanceTo(drum) < HEARS)
                        && !Mourning.isMourning(x) && !m.gone.contains(x.getUUID()) && !m.people.contains(x.getUUID())
                        && (x.isBaby() ? Children.isFree(v, x) : Rounds.canLeave(v, x) && (hour >= SHOPS_SHUT || !Neighbours.isKeeper(v, x.getUUID())))).stream()
                .sorted(Comparator.comparingDouble(x -> x.distanceToSqr(drum))).limit(Math.min(2, MOST - m.people.size())).forEach(x -> {
                    m.people.add(x.getUUID());
                    m.joining.put(x.getUUID(), m.level.getGameTime());
                    m.level.sendParticles(ParticleTypes.NOTE, x.getX(), x.getY() + x.getBbHeight() + 0.3, x.getZ(), 0, m.level.random.nextDouble(), 0, 0, 1);
                    if (x.isBaby()) Ambience.shout(m.level, x);
                });
    }

    /** The drummer behind the lute and the rest two and two, all in his steps. The furthest anybody is from their place. */
    private static double follow(March m, Villager lute, Villager drum) {
        double worst = keep(m, drum, DRUMMER, 0, lute), length = Rites.length(m.trail);
        long now = m.level.getGameTime();
        for (int i = 0; i < m.people.size(); i++) {
            if (!(m.level.getEntity(m.people.get(i)) instanceof Villager mc)) continue;
            Rites.own(m.level, mc);
            // Before the trail is long enough they stand where they are.
            double back = Math.min(FIRST + i / 2 * ROW, Math.max(length, FIRST));
            double gap = keep(m, mc, back, i % 2 == 0 ? SIDE : -SIDE, lute);
            Long since = m.joining.get(mc.getUUID());
            if (since != null) {
                if (gap < 2) m.joining.remove(mc.getUUID());
                else if (now - since > SETTLE) gap = LOST + 1;
            }
            if (gap > LOST) {
                leave(m, mc);
                return worst;
            }
            if (since == null) worst = Math.max(worst, gap);
            if (gap < 2) Gestures.hold(m.level, mc, Gesture.DANCE);
            if (mc.onGround() && gap < 2 && m.level.random.nextInt(mc.isBaby() ? 30 : 90) == 0) mc.getJumpControl().jump();
        }
        if (now % 80 == 0 && !m.people.isEmpty() && m.level.getEntity(m.people.get(m.level.random.nextInt(m.people.size()))) instanceof Villager mc) {
            m.level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 0.8f, mc.getVoicePitch());
        }
        return worst;
    }

    /** To their place on the way he has gone; how far they are from it. */
    private static double keep(March m, Villager mc, double back, double side, Villager lute) {
        if (back > Rites.length(m.trail)) { // he has not gone that far yet
            mc.getNavigation().stop();
            mc.getLookControl().setLookAt(lute);
            return 0;
        }
        Vec3[] at = Rites.along(m.trail, back);
        Vec3 to = at[0].add(new Vec3(-at[1].z, 0, at[1].x).scale(side));
        BlockPos cell = BlockPos.containing(to);
        if (!cell.equals(CustomerVisits.standable(m.level, cell))) to = at[0]; // a narrow way: one behind another
        double gap = mc.position().distanceTo(to);
        if (gap < 0.4) mc.getNavigation().stop();
        else Rites.go(m.level, mc, to, gap > 2.5 ? CATCH_UP : gap > 1 ? PACE * 1.12 : PACE * 0.95, 6);
        Vec3 look = mc.position().add(at[1].scale(4));
        mc.getLookControl().setLookAt(look.x, mc.getEyeY(), look.z);
        return gap;
    }

    // ---------------------------------------------------------------- round the fire

    private static void next(March m, Stage stage) {
        m.stage = stage;
        m.since = m.level.getGameTime();
    }

    /** They are there: a place for each round the fire, not up on the benches. */
    private static void around(March m, ShopWorld.VillageEntry v) {
        BlockPos fire = v.town.fire;
        List<BlockPos> free = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(fire.offset(-7, 0, -7), fire.offset(7, 0, 7))) {
            BlockPos at = CustomerVisits.standable(m.level, p.immutable());
            if (at == null || at.closerThan(fire, 2.9) || !at.closerThan(fire, 7.5) || v.town.isBuilding(at)
                    || m.level.getBlockState(at.below()).is(BlockTags.LOGS)) continue;
            free.add(at);
        }
        List<UUID> all = new ArrayList<>(List.of(m.drum));
        all.addAll(m.people);
        if (m.level.getEntity(m.lute) instanceof Villager x) free.removeIf(p -> p.closerToCenterThan(x.position(), 1.2));
        for (UUID id : all) {
            if (!(m.level.getEntity(id) instanceof Villager mc)) continue;
            BlockPos best = null;
            double least = Double.MAX_VALUE;
            for (BlockPos p : free) {
                double score = p.distSqr(fire) + mc.blockPosition().distSqr(p) * 0.5;
                for (BlockPos o : m.spots.values()) if (o.distManhattan(p) == 1) score += 6;
                if (score < least) {
                    least = score;
                    best = p;
                }
            }
            m.spots.put(id, best == null ? mc.blockPosition() : best);
            free.remove(best);
        }
        next(m, Stage.DANCE);
    }

    private static void dance(March m, ShopWorld.VillageEntry v, Villager lute, Villager drum) {
        Vec3 fire = Vec3.atCenterOf(v.town.fire);
        lute.getNavigation().stop();
        lute.getLookControl().setLookAt(fire.x, fire.y + 1, fire.z);
        List<Villager> all = new ArrayList<>(List.of(drum));
        for (UUID id : m.people) if (m.level.getEntity(id) instanceof Villager mc) all.add(mc);
        for (Villager mc : all) {
            Rites.own(m.level, mc);
            Vec3 at = Vec3.atBottomCenterOf(m.spots.get(mc.getUUID()));
            double gap = mc.position().subtract(at).horizontalDistance();
            if (gap < 0.6) mc.getNavigation().stop();
            else Rites.go(m.level, mc, at, 0.45, 40);
            mc.getLookControl().setLookAt(fire.x, fire.y + 1, fire.z);
            if (mc == drum || gap > 1.5) continue;
            Gestures.hold(m.level, mc, Gesture.DANCE);
            if (mc.onGround() && m.level.random.nextInt(50) == 0) mc.getJumpControl().jump();
        }
        // On the day itself the feast comes for them; asked for by itself, it ends here.
        boolean feast = Feasts.isToday(m.level, v) && Math.floorMod(m.level.getDayTime(), 24000L) >= FROM;
        if (!feast && m.level.getGameTime() - m.since > DANCE_FORCED) away(m);
    }

    // ---------------------------------------------------------------- and ends

    private static void away(March m) {
        letGo(m);
        next(m, Stage.AWAY);
    }

    /** The two of them back to where they came from; if nobody is looking, they are gone already. */
    private static void leave(March m, ShopWorld.VillageEntry v, Villager lute, Villager drum) {
        boolean out = lute.blockPosition().closerThan(m.from, 3), seen = m.level.getNearestPlayer(lute, UNSEEN) != null || m.level.getNearestPlayer(drum, UNSEEN) != null;
        if (!seen || out || m.level.getGameTime() - m.since > AWAY_MOST) {
            end(m, v);
            return;
        }
        Vec3 to = Vec3.atBottomCenterOf(m.from);
        Rites.go(m.level, lute, to, 0.5, 100);
        Rites.go(m.level, drum, to, 0.5, 100);
        Rites.makeWay(m.level, lute, id -> id.equals(m.drum));
    }

    private static void leave(March m, Villager mc) {
        m.people.remove(mc.getUUID());
        m.joining.remove(mc.getUUID());
        m.gone.add(mc.getUUID());
        Rites.free(m.level, mc);
    }

    private static void letGo(March m) {
        for (UUID id : m.people) if (m.level.getEntity(id) instanceof Villager mc) Rites.free(m.level, mc);
        m.people.clear();
        m.joining.clear();
    }

    private static void discard(March m) {
        for (UUID id : List.of(m.lute, m.drum)) if (m.level.getEntity(id) instanceof Villager x) x.discard();
    }

    private static void end(March m, ShopWorld.VillageEntry v) {
        MARCHES.remove(v.bell);
        letGo(m);
        discard(m);
    }

    // ---------------------------------------------------------------- the music

    /** A walking tune of the mod's own, in steps of the village's scale; R is a rest. Eight to a bar, each half played twice. */
    private static final int R = -1;
    private static final int[] TUNE_A = {4, R, 4, 5, 4, 3, 2, R, 3, R, 3, 4, 3, 2, 1, R, 2, R, 4, R, 7, R, 5, 4, 3, 2, 1, 2, 0, R, R, R};
    private static final int[] TUNE_B = {7, 7, 6, 5, 4, R, 4, R, 5, 5, 4, 3, 2, R, 2, R, 3, 4, 5, 3, 4, R, 2, R, 1, 2, 3, 1, 0, R, R, R};
    private static final int[] BASS_A = {0, 4, 3, 1, 0, 4, 1, 0}, BASS_B = {4, 0, 3, 2, 3, 0, 1, 0};
    private static final int NOTE = 4;
    /** Heard some 30 blocks away. */
    private static final float VOLUME = 1.9f;

    private static void play(ServerLevel level, Villager x, String culture, long t) {
        if (t % NOTE != 0) return;
        int beat = (int) (t / NOTE % (4 * TUNE_A.length)), i = beat % TUNE_A.length;
        boolean second = beat >= 2 * TUNE_A.length;
        int[] scale = Feasts.scale(culture);
        int degree = (second ? TUNE_B : TUNE_A)[i];
        if (degree != R) {
            note(level, x, Feasts.lead(culture), 5 + scale[degree], 1);
            level.sendParticles(ParticleTypes.NOTE, x.getX(), x.getY() + 2.3, x.getZ(), 0, degree / 8.0, 0, 0, 1);
        }
        if (i % 4 == 0) {
            note(level, x, SoundEvents.NOTE_BLOCK_BASS.value(), 5 + scale[(second ? BASS_B : BASS_A)[i / 4]], 0.8f);
            note(level, x, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 10, 0.8f);
        } else if (i % 4 >= 2) {
            note(level, x, SoundEvents.NOTE_BLOCK_SNARE.value(), 12, i % 4 == 2 ? 0.5f : 0.3f);
        }
    }

    private static void note(ServerLevel level, Villager x, SoundEvent sound, int note, float share) {
        level.playSound(null, x.getX(), x.getY() + 1, x.getZ(), sound, SoundSource.RECORDS, VOLUME * share, (float) Math.pow(2, (note - 12) / 12.0));
    }
}
