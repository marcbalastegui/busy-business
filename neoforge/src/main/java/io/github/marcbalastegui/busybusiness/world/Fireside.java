package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The company round the village's fire (Marc, 18 Dec: they told nothing and stared at the flames like robots). They
 * talk, one at a time: first what the chronicle has written of late, then the village's own matters, then small talk;
 * the rest look at who speaks. In between each one looks where they will: the fire, a neighbour, the player, the sky.
 * And whoever has the log broken from under them gets up, tells who broke it what they think, and goes home.
 */
final class Fireside {
    private Fireside() {}

    /** Ticks between one thing said and the next, and how long the rest look at who speaks. */
    private static final int PAUSE = 90, PAUSE_MORE = 60, LISTEN = 60;
    /** Chance that somebody answers. */
    private static final double ANSWER = 0.45;
    /** How long somebody stays angry, in ticks, and what they think worse of who broke their seat. */
    private static final int ANGRY = 300;
    private static final double GRUDGE = -2;
    /** Each one takes a sip about once in so many ticks. */
    private static final int SIP = 900;
    /** How many lines of small talk, of answers and of complaints there are in the language files. */
    private static final int SMALL = 12, ANSWERS = 8, COMPLAINTS = 4;

    /** What has been said at one fire tonight. */
    private static final class Talk {
        final Set<String> told = new HashSet<>();
        long next;
        int newsInARow;
        long answerAt = -1;
        UUID speaker;
        long listenUntil;
    }

    private enum Look { FIRE, NEIGHBOUR, PLAYER, AWAY, SKY, DOWN }

    /** Where somebody is looking for a while. */
    private record Gaze(Look at, UUID whom, float turn, long until) {}

    private record Grudge(UUID whom, long until) {}

    private record Line(String id, Component text) {}

    private static final Map<BlockPos, Talk> TALKS = new HashMap<>();
    private static final Map<UUID, Gaze> GAZES = new HashMap<>();
    private static final Map<UUID, Grudge> GRUDGES = new HashMap<>();

    /** They went to bed: tomorrow there will be other things to say. */
    static void over(BlockPos bell, Iterable<UUID> who) {
        if (bell != null) TALKS.remove(bell);
        for (UUID id : who) {
            GAZES.remove(id);
            GRUDGES.remove(id);
        }
    }

    /** Every tick, with those who are already in their places. */
    static void tick(ServerLevel level, ShopWorld.VillageEntry v, BlockPos fire, List<Villager> company) {
        long now = level.getGameTime();
        Talk talk = TALKS.computeIfAbsent(v.bell, k -> new Talk());
        List<ServerPlayer> players = level.players().stream()
                .filter(p -> !p.isSpectator() && p.position().closerThan(Vec3.atCenterOf(fire), 9)).toList();
        if (!players.isEmpty() && !company.isEmpty()) talk(level, v, talk, company, players, now);
        for (Villager mc : company) {
            look(level, mc, fire, company, players, talk, now);
            if (level.getRandom().nextInt(SIP) == 0 && !isAngry(mc, now) && Gestures.of(mc).isEmpty()) Gestures.play(level, mc, Gesture.DRINK);
        }
    }

    // ---------------------------------------------------------------- the talk

    private static void talk(ServerLevel level, ShopWorld.VillageEntry v, Talk talk, List<Villager> company,
                             List<ServerPlayer> players, long now) {
        RandomSource random = level.getRandom();
        List<Villager> calm = company.stream().filter(mc -> !isAngry(mc, now)).toList();
        if (calm.isEmpty()) return;
        if (talk.answerAt >= 0 && now >= talk.answerAt) {
            talk.answerAt = -1;
            List<Villager> others = calm.stream().filter(mc -> !mc.getUUID().equals(talk.speaker)).toList();
            if (!others.isEmpty()) {
                speak(level, v, talk, others.get(random.nextInt(others.size())), players,
                        Component.translatable("busybusiness.fire.answer." + (1 + random.nextInt(ANSWERS))), now);
            }
            return;
        }
        if (now < talk.next) return;
        Villager mc = calm.get(random.nextInt(calm.size()));
        Line line = line(level, v, talk, mc, players, random);
        talk.next = now + PAUSE + random.nextInt(PAUSE_MORE);
        if (line == null) return;
        talk.told.add(line.id());
        speak(level, v, talk, mc, players, line.text(), now);
        if (calm.size() > 1 && random.nextDouble() < ANSWER) {
            talk.answerAt = now + 35 + random.nextInt(20);
            talk.next += 40;
        }
    }

    private static void speak(ServerLevel level, ShopWorld.VillageEntry v, Talk talk, Villager mc,
                              List<ServerPlayer> players, Component what, long now) {
        talk.speaker = mc.getUUID();
        talk.listenUntil = now + LISTEN;
        // They talk with their hands, not always.
        int hands = level.getRandom().nextInt(3);
        if (hands < 2) Gestures.play(level, mc, hands == 0 ? Gesture.LAUGH : Gesture.SHRUG);
        Component who = Component.literal(Crimes.nameOf(v, mc.getUUID()));
        players.forEach(p -> Oddfolk.say(p, who, what));
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.7f,
                0.85f + level.getRandom().nextFloat() * 0.3f);
    }

    /** Something not said yet tonight: the news first, then what is going on, then small talk. Null: nothing left. */
    private static Line line(ServerLevel level, ShopWorld.VillageEntry v, Talk talk, Villager mc,
                             List<ServerPlayer> players, RandomSource random) {
        int today = ShopService.today(v);
        // The village lived its last day this morning: its news are those of today and yesterday.
        // No more than two in a row, and the same thing only once, however many times it was written.
        if (talk.newsInARow < 2) {
            for (Chronicle.Entry e : v.life.news(today - 1)) {
                Component what = Town.line(level, e);
                String id = "news." + what.getString();
                if (e.kind() == Chronicle.Kind.FOUNDED || talk.told.contains(id)) continue;
                talk.newsInARow++;
                return new Line(id, Component.translatable("busybusiness.campfire.news", what));
            }
        }
        talk.newsInARow = 0;
        List<Line> now = new ArrayList<>();
        Person p = v.life.person(mc.getUUID()).orElse(null);
        if (v.life.isMarketDay(today + 1)) now.add(of("market_tomorrow"));
        else for (int d = 2; d < 7; d++) {
            if (v.life.isMarketDay(today + d)) now.add(of("market_in", d));
        }
        if (level.isRaining()) now.add(of("rain"));
        if (v.life.assaultPlanned().isPresent()) now.add(of("fear"));
        now.add(of("people", v.life.people().size()));
        if (p != null) {
            if (p.hunger() > 0) now.add(of("hungry"));
            if (p.isIll()) now.add(of("ill"));
            if (p.partner() != null) v.life.person(p.partner()).ifPresent(x -> now.add(of("partner", x.given())));
            v.life.people().stream().filter(x -> x.isChild() && x.isChildOf(p.id())).findFirst()
                    .ifPresent(x -> now.add(of("child", x.given())));
            for (ServerPlayer player : players) {
                double opinion = v.life.standing().opinion(player.getUUID(), p.id());
                if (opinion >= 10) now.add(of("likes_you"));
                else if (opinion <= -5) now.add(of("watches_you"));
            }
        }
        now.removeIf(x -> talk.told.contains(x.id()));
        if (!now.isEmpty() && random.nextInt(3) > 0) return now.get(random.nextInt(now.size()));
        List<Line> small = new ArrayList<>(now);
        for (int n = 1; n <= SMALL; n++) if (!talk.told.contains("small." + n)) small.add(of("small." + n));
        // A long evening: when all is said, the small talk starts over.
        if (small.isEmpty()) talk.told.removeIf(id -> !id.startsWith("news."));
        return small.isEmpty() ? null : small.get(random.nextInt(small.size()));
    }

    private static Line of(String id, Object... args) {
        return new Line(id, Component.translatable("busybusiness.fire." + id, args));
    }

    // ---------------------------------------------------------------- where they look

    private static void look(ServerLevel level, Villager mc, BlockPos fire, List<Villager> company,
                             List<ServerPlayer> players, Talk talk, long now) {
        Gaze gaze = GAZES.get(mc.getUUID());
        if (gaze == null || now >= gaze.until()) {
            gaze = choose(level, mc, company, players, now);
            GAZES.put(mc.getUUID(), gaze);
        }
        // Most turn to who speaks; some go on with their own.
        if (now < talk.listenUntil && talk.speaker != null && !talk.speaker.equals(mc.getUUID())
                && Math.floorMod(mc.getId() * 31L + talk.listenUntil, 4) != 0
                && level.getEntity(talk.speaker) instanceof Villager speaker) {
            at(mc, speaker.getEyePosition());
            return;
        }
        Vec3 eye = mc.getEyePosition(), flames = Vec3.atCenterOf(fire);
        Vec3 ahead = flames.subtract(eye).multiply(1, 0, 1).normalize().yRot(gaze.turn());
        var whom = gaze.whom() == null ? null : level.getEntity(gaze.whom());
        at(mc, switch (gaze.at()) {
            case NEIGHBOUR, PLAYER -> whom != null && whom.distanceTo(mc) < 12 ? whom.getEyePosition() : flames;
            case AWAY -> eye.add(ahead.scale(8));
            case SKY -> eye.add(ahead.scale(6)).add(0, 5, 0);
            case DOWN -> eye.add(ahead.scale(1.2)).add(0, -1.2, 0);
            case FIRE -> flames;
        });
    }

    private static Gaze choose(ServerLevel level, Villager mc, List<Villager> company, List<ServerPlayer> players, long now) {
        RandomSource random = level.getRandom();
        long until = now + 30 + random.nextInt(110);
        float turn = (random.nextFloat() - 0.5f) * 2f;
        int n = random.nextInt(100);
        List<Villager> others = company.stream().filter(x -> x != mc).toList();
        if (n < 35 && !others.isEmpty()) {
            return new Gaze(Look.NEIGHBOUR, others.get(random.nextInt(others.size())).getUUID(), 0, until);
        }
        if (n < 50 && !players.isEmpty()) {
            return new Gaze(Look.PLAYER, players.get(random.nextInt(players.size())).getUUID(), 0, until);
        }
        if (n < 60) return new Gaze(Look.AWAY, null, turn, until);
        if (n < 67) return new Gaze(Look.SKY, null, turn * 0.5f, until);
        if (n < 76) return new Gaze(Look.DOWN, null, turn * 0.5f, until);
        return new Gaze(Look.FIRE, null, 0, until);
    }

    /** On their feet, they do not take their eyes off who broke the bench. */
    static void glare(ServerLevel level, Villager mc) {
        Grudge g = GRUDGES.get(mc.getUUID());
        var whom = g == null ? null : level.getEntity(g.whom());
        if (whom != null && whom.distanceTo(mc) < 24) at(mc, whom.getEyePosition());
        CustomerVisits.stay(mc);
    }

    private static void at(Villager mc, Vec3 where) {
        mc.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(where));
    }

    // ---------------------------------------------------------------- the broken bench

    static boolean isAngry(Villager mc, long now) {
        Grudge g = GRUDGES.get(mc.getUUID());
        return g != null && now < g.until();
    }

    /** The log they sat on is gone: up, cross, and telling who did it. */
    static void seatBroken(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, ServerPlayer who) {
        level.broadcastEntityEvent(mc, (byte) 13);
        mc.setUnhappyCounter(40);
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1f, 0.8f);
        if (who == null) return;
        Gestures.pointAt(level, mc, who);
        GRUDGES.put(mc.getUUID(), new Grudge(who.getUUID(), level.getGameTime() + ANGRY));
        Oddfolk.say(who, Component.literal(Crimes.nameOf(v, mc.getUUID())),
                Component.translatable("busybusiness.fire.seat." + (1 + level.getRandom().nextInt(COMPLAINTS))));
        if (who.gameMode.isSurvival()) v.life.standing().touch(who.getUUID(), mc.getUUID(), GRUDGE);
    }
}
