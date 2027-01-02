package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.block.CaskBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the people of a fishery do all day (Marc, 1 Jan). Who fishes throws the line, waits, pulls in what bites and puts it in the sack
 * at their side; who salts rubs the salt in and puts it away too. With the sack full they take it on the shoulder to the casks, empty it there
 * and come back with it. The master goes round them all, and talks only to somebody. Only for the eyes: the fish that is sold is the core's.
 */
final class Fishermen {
    private Fishermen() {}

    enum Job { MASTER, FISH, SALT, ABOARD }

    private enum Step { CAST, WAIT, REEL, STOW, SALT, THERE, EMPTY, BACK, GO, STAY }

    private static final class Work {
        final String house;
        final Job job;
        final BlockPos spot, store, cask;
        final Direction look;
        Step step;
        /** When what they are at ends, and since when they walk. */
        long until, since;
        /** Until when they have left it all for a thief, and who it is. */
        long startled;
        UUID thief;
        /** What is in the sack, and what makes it full; and whether there is a fish on the hook. */
        int caught, full;
        boolean fish;
        /** The master: where he goes, whom to see there, and when he last greeted a player. */
        BlockPos goal;
        UUID whom;
        long greeted = -GREET_AGAIN;

        Work(String house, Job job, BlockPos spot, Direction look, BlockPos store, BlockPos cask) {
            this.house = house;
            this.job = job;
            this.spot = spot;
            this.look = look;
            this.store = store;
            this.cask = cask;
        }

        Sack sack() { return caught < 2 ? Sack.SMALL : Sack.USUAL; }

        boolean isAway() { return step == Step.THERE || step == Step.EMPTY || step == Step.BACK; }
    }

    private static final Map<UUID, Work> AT = new HashMap<>();
    private static final double PACE = 0.5;
    /** Longer than this on the way, there is none. */
    private static final int LOST = 20 * 40;
    /** After this long, near the cask will do: somebody else is before it. */
    private static final int CROWDED = 20 * 12;
    /** A gesture goes on a little longer than it takes, for the next one to begin from it. */
    private static final int OVER = 15;
    private static final int GREET_AGAIN = 20 * 120;
    /** Who fishes looks aside at whoever is this near, no further round than this. */
    private static final double BY = 4;
    private static final float ASIDE = 48;
    /** Of what bites, one in so many gets away. */
    private static final int AWAY = 5;

    static boolean knows(Villager x) { return AT.containsKey(x.getUUID()); }

    /** @param store where they stand to put the fish in the {@code cask} */
    static void employ(ServerLevel level, Villager x, String house, Job job, BlockPos spot, Direction look, BlockPos store, BlockPos cask) {
        Work w = new Work(house, job, spot, look, store, cask);
        RandomSource random = level.random;
        // Each at a different point of it.
        w.full = 3 + random.nextInt(3);
        w.caught = random.nextInt(w.full);
        w.step = switch (job) {
            case MASTER -> Step.STAY;
            case SALT -> Step.SALT;
            default -> Step.WAIT;
        };
        w.until = level.getGameTime() + 20 + random.nextInt(160);
        // Minecraft takes the trade, and the clothes with it, from whoever is at its first level and has no post of their own.
        x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.FISHERMAN).setLevel(Math.max(2, x.getVillagerData().getLevel())));
        settle(x, w);
        AT.put(x.getUUID(), w);
    }

    /** Every tick. */
    static void steer(ServerLevel level) {
        if (AT.isEmpty() || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        AT.entrySet().removeIf(e -> !(level.getEntity(e.getKey()) instanceof Villager x) || !x.isAlive());
        for (var e : List.copyOf(AT.entrySet())) {
            Villager x = (Villager) level.getEntity(e.getKey());
            if (x == null) continue;
            if (isStartled(level, x, e.getValue())) continue;
            if (e.getValue().job == Job.MASTER) master(level, x, e.getValue());
            else work(level, x, e.getValue());
        }
    }

    /** They have seen somebody steal: they turn to them and point, for a moment. */
    static void startle(ServerLevel level, Villager x, Entity thief) {
        Work w = AT.get(x.getUUID());
        if (w == null || w.isAway() || w.step == Step.GO) return; // on the way they only shout
        w.startled = level.getGameTime() + Gesture.POINT.ticks;
        w.thief = thief.getUUID();
        Gestures.play(level, x, Gesture.POINT);
    }

    private static boolean isStartled(ServerLevel level, Villager x, Work w) {
        if (w.startled == 0) return false;
        long now = level.getGameTime();
        if (now < w.startled) {
            Entity thief = level.getEntity(w.thief);
            if (thief != null) Oddfolk.turn(x, towards(x, thief));
            return true;
        }
        w.startled = 0;
        if (w.job == Job.MASTER) return false;
        Oddfolk.turn(x, w.look.toYRot());
        begin(level, x, w, w.job == Job.SALT ? Step.SALT : Step.CAST);
        return false;
    }

    // ---------------------------------------------------------------- those who work

    private static void work(ServerLevel level, Villager x, Work w) {
        long now = level.getGameTime();
        switch (w.step) {
            case WAIT -> {
                Gestures.hold(level, x, Gesture.FISH, Items.AIR, w.sack());
                glance(level, x, w);
            }
            case SALT -> {
                Gestures.hold(level, x, Gesture.KNEAD, Items.COD, w.sack());
                if (now % 40 == x.getId() % 40) level.playSound(null, x.blockPosition(), SoundEvents.SAND_HIT, SoundSource.NEUTRAL, 0.25f, 1.4f);
            }
            case THERE, BACK -> {
                Gestures.hold(level, x, w.sack());
                boolean there = w.step == Step.THERE, lost = now - w.since > LOST;
                if (!lost && !walk(level, x, there ? w.store : w.spot, there && now - w.since > CROWDED ? 1.3 : 0.6)) return;
                x.getNavigation().stop();
                if (there && lost) { // no way to the casks: back to work
                    begin(level, x, w, Step.BACK);
                } else if (there) {
                    x.setDeltaMovement(Vec3.ZERO);
                    x.setNoAi(true);
                    begin(level, x, w, Step.EMPTY);
                } else {
                    settle(x, w);
                    w.full = 3 + level.random.nextInt(3);
                    begin(level, x, w, w.job == Job.SALT ? Step.SALT : Step.CAST);
                }
                return;
            }
            case EMPTY -> {
                CustomerVisits.look(x, w.cask);
                x.setYBodyRot(x.getYRot());
                if (w.until - now == Angling.EMPTY - Angling.TIPS) CaskBlock.open(level, w.cask);
                if (w.until - now == Angling.EMPTY - Angling.EMPTIED) w.caught = 0;
            }
            default -> {}
        }
        if (now < w.until) return;
        boolean salts = w.job == Job.SALT;
        begin(level, x, w, switch (w.step) {
            case CAST -> Step.WAIT;
            case WAIT -> Step.REEL;
            case REEL -> w.fish ? Step.STOW : Step.CAST;
            case SALT -> Step.STOW;
            // On the boat there are casks at hand: nobody leaves it.
            case STOW -> w.caught >= w.full && w.job != Job.ABOARD ? Step.THERE : salts ? Step.SALT : Step.CAST;
            case EMPTY -> Step.BACK;
            default -> salts ? Step.SALT : Step.CAST;
        });
    }

    private static void begin(ServerLevel level, Villager x, Work w, Step step) {
        RandomSource random = level.random;
        long now = level.getGameTime();
        w.step = step;
        w.since = now;
        if (w.look != null && step != Step.THERE && step != Step.EMPTY && step != Step.BACK) x.setYHeadRot(w.look.toYRot());
        switch (step) {
            case CAST -> gesture(level, x, w, Gesture.CAST, Items.AIR);
            case WAIT -> w.until = now + 80 + random.nextInt(220);
            case SALT -> w.until = now + Angling.SALT;
            case REEL -> {
                w.fish = random.nextInt(AWAY) > 0;
                gesture(level, x, w, Gesture.REEL, w.fish ? Items.COD : Items.AIR);
            }
            case STOW -> {
                gesture(level, x, w, Gesture.STOW, Items.COD);
                w.caught = w.job == Job.ABOARD && w.caught >= w.full ? 0 : w.caught + 1;
            }
            case EMPTY -> gesture(level, x, w, Gesture.EMPTY, Items.COD);
            case THERE, BACK -> x.setNoAi(false);
            default -> {}
        }
    }

    private static void gesture(ServerLevel level, Villager x, Work w, Gesture g, Item item) {
        w.until = level.getGameTime() + g.ticks;
        Gestures.play(level, x, g, g.ticks + OVER, item, w.sack());
    }

    /** In their place, as if they had never left it. */
    private static void settle(Villager x, Work w) {
        x.setDeltaMovement(Vec3.ZERO);
        x.moveTo(w.spot.getX() + 0.5, w.spot.getY(), w.spot.getZ() + 0.5);
        x.setNoAi(true);
        Oddfolk.turn(x, w.look.toYRot());
    }

    /** Waiting, they look at who comes by, without letting go of the rod. */
    private static void glance(ServerLevel level, Villager x, Work w) {
        if (level.getGameTime() % 5 != 0) return;
        float ahead = w.look.toYRot();
        Entity by = level.getNearestPlayer(x, BY);
        if (by == null) by = masterOf(level, w);
        float to = by == null || by.distanceToSqr(x) > BY * BY ? 0 : Mth.wrapDegrees(towards(x, by) - ahead);
        x.setYHeadRot(ahead + (Math.abs(to) > 120 ? 0 : Mth.clamp(to, -ASIDE, ASIDE)));
    }

    private static Entity masterOf(ServerLevel level, Work w) {
        for (var e : AT.entrySet()) if (e.getValue().job == Job.MASTER && e.getValue().house.equals(w.house)) return level.getEntity(e.getKey());
        return null;
    }

    private static float towards(Entity x, Entity to) { return (float) Math.toDegrees(Math.atan2(to.getZ() - x.getZ(), to.getX() - x.getX())) - 90; }

    /** True once they are there. */
    private static boolean walk(ServerLevel level, Villager x, BlockPos to, double near) {
        long now = level.getGameTime();
        Muleteers.still(level, x);
        double off = x.position().distanceTo(Vec3.atBottomCenterOf(to));
        if (off <= near) return true;
        if (x.getNavigation().isDone() && off < 1.6) x.getMoveControl().setWantedPosition(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, PACE);
        else if (now % 20 == 0 || x.getNavigation().isDone() && now % 5 == 0) x.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0, PACE);
        return false;
    }

    // ---------------------------------------------------------------- the master

    private static void master(ServerLevel level, Villager x, Work w) {
        long now = level.getGameTime();
        var player = level.getNearestPlayer(x, 5);
        if (player != null && !player.isSpectator()) { // whoever comes to buy finds him waiting
            stop(x);
            Oddfolk.watch(level, x, 5);
            if (Gestures.of(x).filter(g -> g == Gesture.TALK).isPresent()) Gestures.stop(level, x);
            if (now - w.greeted > GREET_AGAIN) Gestures.play(level, x, Gesture.WAVE);
            w.greeted = now;
            if (w.step == Step.STAY) w.until = Math.max(w.until, now + 40);
            return;
        }
        if (w.step == Step.GO) {
            if (x.isNoAi()) x.setNoAi(false);
            boolean lost = now - w.since > LOST;
            if (!lost && !walk(level, x, w.goal, 0.7)) return;
            stop(x);
            w.step = Step.STAY;
            w.until = now + (lost ? 20 : 160 + level.random.nextInt(200));
            if (w.whom == null && !lost && w.goal.equals(w.store)) {
                CustomerVisits.look(x, w.cask);
                CaskBlock.open(level, w.cask);
                Gestures.play(level, x, Gesture.SCRATCH);
            } else if (w.whom == null) Oddfolk.turn(x, w.look.toYRot());
            return;
        }
        Work other = w.whom == null ? null : AT.get(w.whom);
        if (other != null && level.getEntity(w.whom) instanceof Villager hand && !other.isAway() && hand.distanceToSqr(x) < BY * BY) {
            if (now % 5 == 0) Oddfolk.turn(x, towards(x, hand));
            // A few words, and he watches them work.
            if (Gestures.of(x).isEmpty() && level.random.nextInt(70) == 0) {
                Gestures.play(level, x, level.random.nextInt(4) == 0 ? Gesture.POINT : Gesture.TALK);
                Ambience.say(level, x, 0.35f);
            }
        } else if (w.whom != null) w.until = Math.min(w.until, now + 20); // gone with the sack: on to the next one
        if (now < w.until) return;
        next(level, x, w);
    }

    private static void stop(Villager x) {
        if (x.isNoAi()) return;
        x.getNavigation().stop();
        x.setDeltaMovement(Vec3.ZERO);
        x.setNoAi(true);
    }

    /** Most times to see one of his people, and if not, to the casks or to his door. */
    private static void next(ServerLevel level, Villager x, Work w) {
        List<Map.Entry<UUID, BlockPos>> places = new ArrayList<>();
        for (var e : AT.entrySet()) {
            Work o = e.getValue();
            if (o.job == Job.MASTER || o.job == Job.ABOARD || !o.house.equals(w.house) || o.isAway() || e.getKey().equals(w.whom)) continue;
            BlockPos at = beside(level, o);
            if (at != null) places.add(Map.entry(e.getKey(), at));
        }
        int which = level.random.nextInt(5);
        boolean see = !places.isEmpty() && which > 1;
        var to = see ? places.get(level.random.nextInt(places.size())) : null;
        w.whom = see ? to.getKey() : null;
        w.goal = see ? to.getValue() : which == 0 ? w.store : w.spot;
        w.step = Step.GO;
        w.since = level.getGameTime();
    }

    /** Somewhere to stand by them: not on the side where their sack is, and in nobody's place. */
    private static BlockPos beside(ServerLevel level, Work o) {
        Direction right = o.look.getClockWise();
        for (BlockPos p : List.of(o.spot.relative(right, 2), o.spot.relative(o.look.getOpposite(), 2), o.spot.relative(right), o.spot.relative(o.look.getOpposite()))) {
            if (!level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir() || !level.getBlockState(p.below()).isSolid()) continue;
            if (AT.values().stream().noneMatch(y -> y.job != Job.MASTER && y.spot.distManhattan(p) < 1)) return p;
        }
        return null;
    }
}
