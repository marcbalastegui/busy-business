package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.Standing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The children of a village (DESIGN.md 6, "VIDA"): they play tag, one after the others and whoever is touched is it; and
 * they go in a line behind a player the village thinks well of, doing as the player does. Only for the eyes and ears.
 * How many, how long, when, and who counts as famous are a proposal: whoever has the village's letter.
 */
public final class Children {
    private Children() {}

    /** In the day only; from noon to bed there is enough of it. A game ends when they are all to go home. */
    private static final int FROM = 1500, UNTIL = 11500;
    /** With a player this near there is somebody to see them; those this near each other play together. */
    private static final double SEEN = 40, TOGETHER = 32;
    private static final int MOST = 6;
    /** A game lasts this long and they rest this long after it (ticks); whoever is touched counts to this first. */
    private static final int GAME = 1500, REST = 1000, COUNTS = 30;
    /** Touched at this distance; whoever is this near runs away; no further than this from where the game began. */
    private static final double TOUCH = 1.5, SCARED = 7, FIELD = 11;
    /** Walk speeds in Minecraft's measure: the one who is it is a little faster, or nobody would ever be caught. */
    private static final float CHASE = 0.85f, FLEE = 0.68f, FOLLOW = 0.8f;
    /** Nobody touched in this long: another is it. */
    private static final int TIRED = 300;

    /** They see the famous player this near, so many go, this long, and not again in this long. */
    private static final double SEES = 10, LOST = 24, BEHIND = 2;
    private static final int LINE = 4, FOLLOWS = 1500, AGAIN = 3600;
    private static final int LINES = 5;

    private static final class Game {
        final ServerLevel level;
        final BlockPos bell;
        final Vec3 field;
        final long until;
        final List<UUID> players = new ArrayList<>();
        UUID it, last;
        long from, since;
        int touches;

        Game(ServerLevel level, BlockPos bell, Vec3 field, long until) {
            this.level = level;
            this.bell = bell;
            this.field = field;
            this.until = until;
        }
    }

    private static final class Line {
        final ServerLevel level;
        final BlockPos bell;
        final UUID player;
        final long until;
        final List<UUID> children = new ArrayList<>();
        boolean crouched, forced;
        double height;

        Line(ServerLevel level, BlockPos bell, UUID player, long until) {
            this.level = level;
            this.bell = bell;
            this.player = player;
            this.until = until;
        }
    }

    private static final List<Game> GAMES = new ArrayList<>();
    private static final List<Line> FOLLOWERS = new ArrayList<>();
    /** When each village may play again, and each player be followed again. */
    private static final Map<BlockPos, Long> RESTED = new HashMap<>();
    private static final Map<UUID, Long> FOLLOWED = new HashMap<>();
    /** For the game tests: nothing starts by itself. */
    public static boolean automatic = true;

    // ---------------------------------------------------------------- asked by others

    static boolean isBusy(UUID id) {
        return GAMES.stream().anyMatch(g -> g.players.contains(id)) || FOLLOWERS.stream().anyMatch(l -> l.children.contains(id));
    }

    /** Who plays there now; the first is it. */
    public static List<UUID> playing(BlockPos bell) {
        for (Game g : GAMES) {
            if (!g.bell.equals(bell)) continue;
            List<UUID> out = new ArrayList<>(g.players);
            out.remove(g.it);
            out.add(0, g.it);
            return out;
        }
        return List.of();
    }

    /** How many have been touched in the game going on there. */
    public static int touches(BlockPos bell) {
        return GAMES.stream().filter(g -> g.bell.equals(bell)).mapToInt(g -> g.touches).sum();
    }

    public static List<UUID> behind(UUID player) {
        return FOLLOWERS.stream().filter(l -> l.player.equals(player)).flatMap(l -> l.children.stream()).toList();
    }

    /** They play now ({@code /busybusiness children tag}). */
    public static boolean play(ServerLevel level, ShopWorld.VillageEntry v, Vec3 near) {
        stop(level, v.bell);
        return start(level, v, near);
    }

    /** They go after this player now, famous or not ({@code /busybusiness children follow}). */
    public static boolean follow(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer player) {
        stop(level, v.bell);
        return line(level, v, player, SEEN, true);
    }

    private static void stop(ServerLevel level, BlockPos bell) {
        for (Game g : List.copyOf(GAMES)) if (g.level == level && g.bell.equals(bell)) end(g);
        for (Line l : List.copyOf(FOLLOWERS)) if (l.level == level && l.bell.equals(bell)) end(l);
    }

    // ---------------------------------------------------------------- they begin

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime();
        RESTED.values().removeIf(t -> now >= t || t > now + REST + GAME);
        FOLLOWED.values().removeIf(t -> now >= t || t > now + AGAIN + FOLLOWS);
        if (!automatic || !isTime(level)) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || v.life.children() == 0 || !level.isLoaded(v.bell) || Pillagers.occupied(v)) continue;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || !p.blockPosition().closerThan(v.bell, ShopService.radius(v) + SEEN)) continue;
                if (!FOLLOWED.containsKey(p.getUUID()) && isFamous(level, v, p)) line(level, v, p, SEES, false);
                if (!RESTED.containsKey(v.bell) && GAMES.stream().noneMatch(g -> g.level == level && g.bell.equals(v.bell))) start(level, v, p.position());
            }
        }
    }

    private static boolean isTime(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return time >= FROM && time < UNTIL && !level.isRaining();
    }

    /** They have the village's letter, and nobody is after them. */
    private static boolean isFamous(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer p) {
        return v.life.standing().level(p.getUUID()) != Standing.Level.STRANGER && !p.isInvisible() && Crimes.wantedBy(level, p).isEmpty();
    }

    private static List<Villager> free(ServerLevel level, ShopWorld.VillageEntry v, Vec3 near, double reach) {
        return level.getEntitiesOfClass(Villager.class, new AABB(near, near).inflate(reach, 12, reach),
                        x -> canPlay(v, x) && !isBusy(x.getUUID())).stream()
                .sorted(Comparator.comparingDouble(x -> x.distanceToSqr(near))).toList();
    }

    /** Whether the minstrels may take this child along: they leave a game for it, but not the player they follow. */
    static boolean isFree(ShopWorld.VillageEntry v, Villager mc) {
        return canPlay(v, mc) && FOLLOWERS.stream().noneMatch(l -> l.children.contains(mc.getUUID()));
    }

    private static boolean canPlay(ShopWorld.VillageEntry v, Villager mc) {
        return mc.isBaby() && !mc.isNoAi() && v.life.person(mc.getUUID()).isPresent() && !Lives.walking(mc.getUUID())
                && !Contraband.isAsleep(mc) && Rounds.canGoOn(v, mc);
    }

    private static boolean start(ServerLevel level, ShopWorld.VillageEntry v, Vec3 near) {
        List<Villager> all = free(level, v, near, SEEN);
        for (Villager first : all) {
            List<Villager> them = all.stream().filter(x -> x.distanceTo(first) < TOGETHER)
                    .sorted(Comparator.comparingDouble(x -> x.distanceToSqr(first))).limit(MOST).toList();
            if (them.size() < 2) continue;
            BlockPos field = field(level, v, first.blockPosition());
            if (field == null) continue;
            long now = level.getGameTime();
            Game g = new Game(level, v.bell, Vec3.atBottomCenterOf(field), now + GAME);
            them.forEach(x -> g.players.add(x.getUUID()));
            GAMES.add(g);
            isIt(g, them.get(level.random.nextInt(them.size())), null);
            return true;
        }
        return false;
    }

    /** Under the open sky with room to run, the nearest to them: a street or the square, not a kitchen. */
    private static BlockPos field(ServerLevel level, ShopWorld.VillageEntry v, BlockPos near) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < 60; i++) {
            BlockPos at = CustomerVisits.standable(level, near.offset(level.random.nextInt(33) - 16, 0, level.random.nextInt(33) - 16));
            if (at == null || !isOpen(level, v, at)) continue;
            int room = 0;
            for (int k = 0; k < 8; k++) {
                BlockPos side = CustomerVisits.standable(level, at.offset(Mth.floor(Math.cos(k * Math.PI / 4) * 5 + 0.5), 0, Mth.floor(Math.sin(k * Math.PI / 4) * 5 + 0.5)));
                if (side != null && isOpen(level, v, side)) room++;
            }
            double cost = Math.sqrt(at.distSqr(near)) + 6 * (8 - room);
            if (room >= 4 && cost < least) {
                least = cost;
                best = at;
            }
        }
        return best;
    }

    private static boolean isOpen(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at) {
        return level.canSeeSky(at) && level.getFluidState(at).isEmpty() && level.getFluidState(at.below()).isEmpty()
                && !v.town.isBuilding(at) && !v.town.isHouse(at);
    }

    private static void isIt(Game g, Villager mc, UUID last) {
        g.it = mc.getUUID();
        g.last = last;
        g.since = g.level.getGameTime();
        g.from = g.since + COUNTS;
    }

    private static boolean line(ServerLevel level, ShopWorld.VillageEntry v, ServerPlayer p, double sees, boolean forced) {
        if (FOLLOWERS.stream().anyMatch(l -> l.player.equals(p.getUUID()))) return false;
        List<Villager> them = free(level, v, p.position(), sees).stream().filter(x -> forced || x.hasLineOfSight(p)).limit(LINE).toList();
        if (them.isEmpty()) return false;
        long now = level.getGameTime();
        Line l = new Line(level, v.bell, p.getUUID(), now + FOLLOWS);
        l.forced = forced;
        l.height = p.getY();
        FOLLOWERS.add(l);
        FOLLOWED.put(p.getUUID(), now + FOLLOWS + AGAIN);
        for (Villager x : them) {
            l.children.add(x.getUUID());
            x.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(p, true));
            Gestures.play(level, x, Gesture.WAVE);
            Ambience.shout(level, x);
        }
        Component name = them.get(0).getCustomName();
        Oddfolk.say(p, name != null ? name : them.get(0).getName(),
                Component.translatable("busybusiness.child.follow." + (1 + level.random.nextInt(LINES)), p.getDisplayName()));
        return true;
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (Game g : List.copyOf(GAMES)) {
            if (g.level != level) {
                if (g.level.getServer() != level.getServer()) GAMES.remove(g);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(g.bell);
            if (v == null || v.life == null || !run(g, v)) end(g);
        }
        for (Line l : List.copyOf(FOLLOWERS)) {
            if (l.level != level) {
                if (l.level.getServer() != level.getServer()) FOLLOWERS.remove(l);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(l.bell);
            if (v == null || v.life == null || !goAfter(l, v)) end(l);
        }
    }

    /** One tick of the game; false when it is over. */
    private static boolean run(Game g, ShopWorld.VillageEntry v) {
        ServerLevel level = g.level;
        long now = level.getGameTime();
        List<Villager> all = new ArrayList<>();
        for (UUID id : g.players) if (level.getEntity(id) instanceof Villager x && canPlay(v, x)) all.add(x);
        g.players.retainAll(ids(all));
        if (all.size() < 2 || now >= g.until || Math.floorMod(level.getDayTime(), 24000L) >= UNTIL + 400 || Pillagers.occupied(v)) return false;
        Villager it = all.stream().filter(x -> x.getUUID().equals(g.it)).findFirst().orElse(null);
        if (it == null || now - g.since > TIRED) {
            UUID before = g.it;
            isIt(g, all.stream().filter(x -> !x.getUUID().equals(before)).findFirst().orElse(all.get(0)), null);
            return true;
        }
        boolean counting = now < g.from;
        Villager prey = null;
        double nearest = Double.MAX_VALUE;
        for (Villager x : all) {
            // Not straight back to whoever has just touched them, if there is anybody else.
            if (x == it || x.getUUID().equals(g.last) && all.size() > 2) continue;
            double d = x.distanceTo(it);
            if (d < nearest) {
                nearest = d;
                prey = x;
            }
        }
        if (counting) {
            CustomerVisits.stay(it);
            if (now % 10 == 0) level.sendParticles(ParticleTypes.CRIT, it.getX(), it.getY() + 1.1, it.getZ(), 2, 0.15, 0.1, 0.15, 0.02);
        } else if (prey != null) {
            it.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(prey, true));
            it.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(prey.blockPosition(), CHASE, 0));
            if (nearest < TOUCH && Math.abs(prey.getY() - it.getY()) < 1.2) {
                g.touches++;
                level.sendParticles(ParticleTypes.POOF, prey.getX(), prey.getY() + 0.6, prey.getZ(), 4, 0.15, 0.15, 0.15, 0.01);
                Ambience.shout(level, prey);
                Gestures.play(level, it, Gesture.LAUGH, 30);
                isIt(g, prey, it.getUUID());
                return true;
            }
        }
        for (Villager x : all) {
            if (x == it) continue;
            double d = x.distanceTo(it);
            boolean away = x.position().distanceTo(g.field) > FIELD + 3;
            if (d < SCARED || away) {
                if ((now + x.getId()) % 8 == 0 || !x.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
                    BlockPos to = flee(g, v, x, it);
                    if (to != null) x.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, FLEE, 0));
                }
            } else {
                // Out of reach for now: they stop, look back and jump about.
                CustomerVisits.stay(x);
                x.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(it, true));
                if (x.onGround() && level.random.nextInt(40) == 0) x.getJumpControl().jump();
            }
        }
        return true;
    }

    private static Set<UUID> ids(List<Villager> all) {
        Set<UUID> out = new HashSet<>();
        all.forEach(x -> out.add(x.getUUID()));
        return out;
    }

    /** Five steps off, as far from who is it as can be, and without leaving the game. */
    private static BlockPos flee(Game g, ShopWorld.VillageEntry v, Villager x, Villager it) {
        BlockPos best = null;
        double most = -Double.MAX_VALUE;
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            BlockPos at = CustomerVisits.standable(g.level, BlockPos.containing(x.getX() + Math.cos(a) * 5, x.getY() + 0.2, x.getZ() + Math.sin(a) * 5));
            if (at == null || !isOpen(g.level, v, at)) continue;
            Vec3 there = Vec3.atBottomCenterOf(at);
            // Half way there must be floor too: not through a wall.
            if (CustomerVisits.standable(g.level, BlockPos.containing(x.position().lerp(there, 0.5).add(0, 0.2, 0))) == null) continue;
            double good = there.distanceTo(it.position()) - 2 * Math.max(0, there.distanceTo(g.field) - FIELD) + g.level.random.nextDouble();
            if (good > most) {
                most = good;
                best = at;
            }
        }
        return best;
    }

    /** One tick of the line behind the player; false when they have had enough. */
    private static boolean goAfter(Line l, ShopWorld.VillageEntry v) {
        ServerLevel level = l.level;
        if (!(level.getPlayerByUUID(l.player) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || level.getGameTime() >= l.until) return false;
        if (Math.floorMod(level.getDayTime(), 24000L) >= UNTIL + 400 && !l.forced || Pillagers.occupied(v) || p.isPassenger()
                || !l.forced && !isFamous(level, v, p) || !p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 16)) return false;
        net.minecraft.world.entity.Entity ahead = p;
        boolean crouches = p.isCrouching() && !l.crouched, jumps = p.getY() - l.height > 0.3 && !p.onGround();
        l.crouched = p.isCrouching();
        if (p.onGround()) l.height = p.getY();
        for (UUID id : List.copyOf(l.children)) {
            if (!(level.getEntity(id) instanceof Villager x) || !canPlay(v, x) || x.distanceTo(p) > LOST) {
                l.children.remove(id);
                if (level.getEntity(id) instanceof Villager gone) CustomerVisits.release(gone);
                continue;
            }
            double gap = x.distanceTo(ahead);
            x.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(ahead, true));
            if (gap > BEHIND) x.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(ahead.blockPosition(), gap > 5 ? FOLLOW * 1.25f : FOLLOW, 1));
            else CustomerVisits.stay(x);
            // What the player does, they do.
            if (jumps && x.onGround()) x.getJumpControl().jump();
            if (crouches) Gestures.play(level, x, Gesture.LAUGH, 30);
            ahead = x;
        }
        return !l.children.isEmpty();
    }

    // ---------------------------------------------------------------- and end

    private static void end(Game g) {
        GAMES.remove(g);
        RESTED.put(g.bell, g.level.getGameTime() + REST);
        letGo(g.level, g.players, null);
    }

    private static void end(Line l) {
        FOLLOWERS.remove(l);
        letGo(l.level, l.children, Gesture.WAVE);
    }

    private static void letGo(ServerLevel level, List<UUID> them, Gesture last) {
        for (UUID id : them) {
            if (!(level.getEntity(id) instanceof Villager x)) continue;
            CustomerVisits.release(x);
            if (last != null && x.isAlive() && !x.isSleeping()) Gestures.play(level, x, last);
        }
    }
}
