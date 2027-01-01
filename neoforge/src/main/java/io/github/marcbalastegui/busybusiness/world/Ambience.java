package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What a village sounds like (DESIGN.md 6, "VIDA"): the murmur of people together, children at play, laughter in the
 * tavern, the bell at the hours, and a voice of their own for each villager. The sounds that go with a gesture (the
 * hammer, the broom, a laugh) are played by the player's side, in step with the arms: client/GestureSounds. Every
 * sound is one of the mod's own, put together in sounds.json from Minecraft's or from a recording (sounds/, docs/CREDITS.md):
 * another one only changes that file.
 */
public final class Ambience {
    private Ambience() {}

    public enum Kind { MURMUR, CHILDREN, LAUGH, MUGS, BELL, CALL, WHISTLE, WORKS }

    /** People are heard this near a player; those this near each other are together. */
    private static final double HEARD = 24, TOGETHER = 8;
    /** Fewer than this together make no murmur; each adds so many voices a second, to a limit. */
    private static final int CROWD = 3;
    private static final double VOICES_EACH = 0.15, VOICES_MOST = 3;
    /** Shouts a second of the children playing, however many. */
    private static final double SHOUTS = 0.2;
    /** The tavern is heard this near, at these hours, one second in so many. */
    private static final double TAVERN_HEARD = 24;
    private static final int TAVERN_FROM = 10000, TAVERN_UNTIL = 17000, TAVERN_ONE_IN = 7;
    /** At work in a producer's building they call to each other: heard this near, and one second in so many. A proposal. */
    private static final double CALLS_HEARD = 40;
    private static final int CALLS_ONE_IN = 25;
    /** The least and the most ticks from one whistle to the next in a village: more often, one gets tired of it (Marc, 28 Dec). A proposal. */
    private static final int WHISTLE_LEAST = 20 * 120, WHISTLE_MOST = 20 * 240;
    /** The gears of the mill and the hammers of the forge: heard this near, for so long, and one second in so many. A proposal. */
    private static final double WORKS_HEARD = 24;
    private static final int WORKS_LAST = 20 * 9, WORKS_ONE_IN = 20;
    /** For the game tests: they call to each other every second. */
    public static boolean callsAlways;
    /**
     * The bell strikes once in the morning, twice at noon and three times at dusk, this far apart. Not at dawn itself:
     * that is when it tolls for who died in the night.
     */
    private static final int[] HOURS = {100, 6000, 12000};
    private static final int BETWEEN_STRIKES = 45;
    private static final int SECOND = 20;
    /** In a murmur, Minecraft's own grunts are this much quieter: they would drown it. */
    private static final float GRUNT = 0.6f;

    /** People together near a player, as they were at the last second. */
    private record Crowd(ServerLevel level, List<Villager> people, Kind kind, double perSecond) {}

    /** A sound for a little later. */
    private record Later(ServerLevel level, long when, Runnable what) {}

    private static final List<Crowd> CROWDS = new ArrayList<>();
    private static final List<Later> LATER = new ArrayList<>();
    /** When each bell last struck, in the time of day it did: time may stand still. */
    private static final Map<BlockPos, Long> STRUCK = new HashMap<>();
    /** When somebody may whistle again in each village, and when each building may be heard again, in game time. */
    private static final Map<BlockPos, Long> WHISTLES = new HashMap<>(), WORKS = new HashMap<>();
    private static final Map<Kind, Integer> COUNT = new EnumMap<>(Kind.class);

    /** How many times this has been heard since the game started. */
    public static int count(Kind kind) { return COUNT.getOrDefault(kind, 0); }

    // ---------------------------------------------------------------- the village

    /** Once a second: who is together, what the tavern sounds like, and whether it is time for the bell. */
    static void tick(ServerLevel level, ShopWorld world) {
        CROWDS.removeIf(c -> c.level == level || c.level.getServer() != level.getServer());
        LATER.removeIf(l -> l.level.getServer() != level.getServer()); // another world was open before
        List<ServerPlayer> heard = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            // Two players side by side hear the same people, once.
            if (heard.stream().anyMatch(p -> p.closerThan(player, HEARD))) continue;
            heard.add(player);
            List<Villager> near = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(HEARD, 10, HEARD),
                    Ambience::isAtEase);
            List<Villager> adults = together(near.stream().filter(x -> !x.isBaby()).toList(), 1);
            if (adults.size() >= CROWD) {
                CROWDS.add(new Crowd(level, adults, Kind.MURMUR, Math.min(VOICES_MOST, adults.size() * VOICES_EACH)));
            }
            List<Villager> children = together(near.stream().filter(Villager::isBaby).toList(), 1);
            if (!children.isEmpty()) CROWDS.add(new Crowd(level, children, Kind.CHILDREN, SHOUTS));
        }
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || Pillagers.occupied(v)) continue;
            hour(level, v);
            tavern(level, v);
        }
        for (List<Villager> crew : Workers.crews(level)) {
            if (!callsAlways && level.random.nextInt(CALLS_ONE_IN) != 0) continue;
            List<Villager> free = new ArrayList<>(crew.stream().filter(Ambience::isAtEase).toList());
            if (free.size() < 2) continue;
            Villager one = free.remove(level.random.nextInt(free.size()));
            if (level.getNearestPlayer(one.getX(), one.getY(), one.getZ(), CALLS_HEARD, false) == null) continue;
            call(level, one, free.get(level.random.nextInt(free.size())));
        }
        works(level);
    }

    private static boolean isAtEase(Villager mc) {
        var brain = mc.getBrain();
        return mc.isAlive() && !mc.isSleeping() && !brain.isActive(Activity.PANIC) && !brain.isActive(Activity.HIDE)
                && !brain.isActive(Activity.RAID) && Gestures.of(mc).filter(g -> g == Gesture.PRAY).isEmpty();
    }

    /** Those with at least so many others by them. */
    private static List<Villager> together(List<Villager> people, int others) {
        return people.stream().filter(a -> people.stream().filter(b -> b != a && b.closerThan(a, TOGETHER)).count() >= others)
                .toList();
    }

    /** Every tick, so that voices do not all come on the second. */
    static void steer(ServerLevel level) {
        for (Crowd c : CROWDS) {
            if (c.level != level || level.random.nextDouble() * SECOND >= c.perSecond) continue;
            Villager mc = c.people.get(level.random.nextInt(c.people.size()));
            if (mc.isRemoved() || mc.isSleeping()) continue;
            if (c.kind == Kind.MURMUR) murmur(level, mc);
            else shout(level, mc);
        }
        if (LATER.isEmpty()) return;
        long now = level.getGameTime();
        List<Later> due = LATER.stream().filter(l -> l.level == level && l.when <= now).toList();
        LATER.removeAll(due);
        due.forEach(l -> l.what.run());
    }

    static void later(ServerLevel level, int ticks, Runnable what) {
        LATER.add(new Later(level, level.getGameTime() + ticks, what));
    }

    private static void murmur(ServerLevel level, Villager mc) {
        play(level, mc.getEyePosition(), ModContent.MURMUR.get(), SoundSource.NEUTRAL, 0.7f + level.random.nextFloat() * 0.3f,
                voice(mc) * (0.92f + level.random.nextFloat() * 0.16f));
        did(Kind.MURMUR);
    }

    static void shout(ServerLevel level, Villager mc) {
        play(level, mc.getEyePosition(), ModContent.CHILDREN.get(), SoundSource.NEUTRAL, 0.8f + level.random.nextFloat() * 0.2f,
                voice(mc) * (0.95f + level.random.nextFloat() * 0.15f));
        did(Kind.CHILDREN);
    }

    // ---------------------------------------------------------------- the tavern

    private static void tavern(ServerLevel level, ShopWorld.VillageEntry v) {
        long hour = Math.floorMod(level.getDayTime(), 24000L);
        if (hour < TAVERN_FROM || hour >= TAVERN_UNTIL || !v.town.hasTavern() || level.random.nextInt(TAVERN_ONE_IN) != 0) return;
        BlockPos spot = v.town.beermanSpot();
        if (!level.isLoaded(spot)
                || level.getNearestPlayer(spot.getX(), spot.getY(), spot.getZ(), TAVERN_HEARD, false) == null) return;
        Vec3 at = Vec3.atCenterOf(spot);
        if (level.random.nextInt(5) < 2) {
            mugs(level, at);
            return;
        }
        // One of the regulars laughs in sight, with the sound the gesture makes; or the beerman; and another joins in.
        Optional<Villager> one = TavernLife.somebody(level, v.bell)
                .or(() -> Tavern.beermanOf(level, v).filter(b -> Gestures.of(b).isEmpty() && !BeermanHome.isAway(v.bell) && !TavernGames.isPlaying(v.bell)));
        if (one.isEmpty()) return;
        Gestures.play(level, one.get(), Gesture.LAUGH);
        did(Kind.LAUGH);
        if (level.random.nextBoolean()) later(level, 12, () -> TavernLife.somebody(level, v.bell).ifPresent(x -> Gestures.play(level, x, Gesture.LAUGH)));
    }

    static void mugs(ServerLevel level, Vec3 at) {
        play(level, at, ModContent.MUGS.get(), SoundSource.NEUTRAL, 1, 0.9f + level.random.nextFloat() * 0.2f);
        did(Kind.MUGS);
    }

    /** One laugh: three to five syllables, each a little lower. */
    private static void laugh(ServerLevel level, Vec3 at) {
        float voice = 0.85f + level.random.nextFloat() * 0.3f;
        int n = 3 + level.random.nextInt(3);
        for (int i = 0; i < n; i++) {
            float pitch = voice * (1 - 0.04f * i);
            later(level, 1 + i * 5, () -> play(level, at, ModContent.LAUGH.get(), SoundSource.NEUTRAL, 0.8f, pitch));
        }
        did(Kind.LAUGH);
    }

    // ---------------------------------------------------------------- the producers

    /** One calls out, long and rising, and another answers from where they are, each in their own voice. */
    private static void call(ServerLevel level, Villager one, Villager other) {
        float a = voice(one), b = voice(other);
        aloud(level, 1, one, ModContent.CALL.get(), a * 0.8f);
        aloud(level, 12, one, ModContent.CALL.get(), a);
        aloud(level, 34, other, ModContent.ANSWER.get(), b);
        if (level.random.nextInt(3) == 0) aloud(level, 42, other, ModContent.ANSWER.get(), b * 0.9f);
        did(Kind.CALL);
    }

    /** One of those at work whistles, once, to the carrier: there is a sack to take to the market. Now and then only. */
    public static void whistle(ServerLevel level, BlockPos bell, Villager carrier) {
        if (isWaiting(WHISTLES, level, bell, WHISTLE_MOST)) return;
        List<Villager> mates = Workers.mates(level, carrier).stream().filter(Ambience::isAtEase)
                .filter(mc -> level.getNearestPlayer(mc.getX(), mc.getY(), mc.getZ(), CALLS_HEARD, false) != null).toList();
        if (mates.isEmpty()) return;
        Villager one = mates.get(level.random.nextInt(mates.size()));
        WHISTLES.put(bell, level.getGameTime() + WHISTLE_LEAST + level.random.nextInt(WHISTLE_MOST - WHISTLE_LEAST + 1));
        one.getLookControl().setLookAt(carrier);
        Gestures.play(level, one, Gesture.WAVE);
        play(level, one.getEyePosition(), ModContent.WHISTLE.get(), SoundSource.NEUTRAL, 1, 0.96f + level.random.nextFloat() * 0.08f);
        did(Kind.WHISTLE);
    }

    /** Not yet. Whatever is further off than it could be is of another world. */
    private static boolean isWaiting(Map<BlockPos, Long> next, ServerLevel level, BlockPos at, int most) {
        long left = next.getOrDefault(at, 0L) - level.getGameTime();
        return left > 0 && left <= most;
    }

    /** The mill and the forge, while somebody works there. */
    private static void works(ServerLevel level) {
        Workers.going(level).forEach((box, type) -> {
            SoundEvent sound = type.equals("bakery") ? ModContent.MILL.get() : type.equals("forge") ? ModContent.FORGING.get() : null;
            BlockPos at = box.getCenter();
            if (sound == null || isWaiting(WORKS, level, at, WORKS_LAST) || !callsAlways && level.random.nextInt(WORKS_ONE_IN) != 0
                    || level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), WORKS_HEARD, false) == null) return;
            WORKS.put(at, level.getGameTime() + WORKS_LAST);
            play(level, Vec3.atCenterOf(at), sound, SoundSource.BLOCKS, 1, 1);
            did(Kind.WORKS);
        });
    }

    private static void aloud(ServerLevel level, int ticks, Villager mc, SoundEvent sound, float pitch) {
        later(level, ticks, () -> { if (!mc.isRemoved() && !mc.isSleeping()) play(level, mc.getEyePosition(), sound, SoundSource.NEUTRAL, 1, pitch); });
    }

    // ---------------------------------------------------------------- the bell

    private static void hour(ServerLevel level, ShopWorld.VillageEntry v) {
        long time = level.getDayTime(), hour = Math.floorMod(time, 24000L);
        for (int i = 0; i < HOURS.length; i++) {
            if (hour < HOURS[i] || hour >= HOURS[i] + SECOND) continue;
            Long last = STRUCK.put(v.bell, time);
            if (last == null || last != time) strike(level, v.bell, i + 1);
        }
    }

    /**
     * The bell swings and sounds, this many times. Only told to the players: villagers who hear a real stroke take it
     * for the alarm and hide.
     */
    static void strike(ServerLevel level, BlockPos bell, int times) {
        for (int i = 0; i < times; i++) later(level, i * BETWEEN_STRIKES, () -> {
            if (!level.isLoaded(bell) || !level.getBlockState(bell).is(Blocks.BELL)) return;
            level.getServer().getPlayerList().broadcast(null, bell.getX(), bell.getY(), bell.getZ(), 64, level.dimension(),
                    new ClientboundBlockEventPacket(bell, Blocks.BELL, 1, Direction.NORTH.get3DDataValue()));
            play(level, Vec3.atCenterOf(bell), ModContent.HOUR_BELL.get(), SoundSource.BLOCKS, 1, 1);
            did(Kind.BELL);
        });
    }

    // ---------------------------------------------------------------- voices

    /** The voices of a villager, which come out as their own; not those of pain. */
    private static final Set<SoundEvent> SAID = Set.of(SoundEvents.VILLAGER_AMBIENT, SoundEvents.VILLAGER_YES,
            SoundEvents.VILLAGER_NO, SoundEvents.VILLAGER_TRADE, SoundEvents.VILLAGER_CELEBRATE);

    /** How high this villager speaks: by their trade, and a little their own, always the same. 1 is Minecraft's. */
    public static float voice(Villager mc) {
        float own = 0.94f + Math.floorMod(mc.getUUID().hashCode(), 1000) / 1000f * 0.12f;
        return mc.isBaby() ? own : own * trade(mc.getVillagerData().getProfession());
    }

    private static float trade(VillagerProfession t) {
        if (t == VillagerProfession.ARMORER || t == VillagerProfession.WEAPONSMITH || t == VillagerProfession.TOOLSMITH
                || t == ModContent.FOUNDRY_HAND.get()) return 0.8f;
        if (t == VillagerProfession.MASON || t == ModContent.QUARRYMAN.get() || t == VillagerProfession.BUTCHER) return 0.85f;
        if (t == ModContent.MAYOR.get() || t == VillagerProfession.CLERIC || t == VillagerProfession.FISHERMAN) return 0.9f;
        if (t == VillagerProfession.FARMER || t == ModContent.FARM_HAND.get() || t == VillagerProfession.LEATHERWORKER) return 0.96f;
        if (t == VillagerProfession.LIBRARIAN || t == VillagerProfession.CARTOGRAPHER || t == VillagerProfession.SHEPHERD) return 1.08f;
        if (t == ModContent.BAKER.get() || t == ModContent.CLERK.get() || t == ModContent.PEDDLER.get()) return 1.15f;
        return 1;
    }

    /**
     * What a villager says comes from exactly where they are, and gets their voice. The scenes that choose a voice of
     * their own (the creepy man, a threat) play it at the middle of a block, and keep it.
     */
    public static void onSound(PlayLevelSoundEvent.AtPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getSound() == null
                || !SAID.contains(event.getSound().value())) return;
        Vec3 at = event.getPosition();
        level.getEntitiesOfClass(Villager.class, AABB.ofSize(at, 0.5, 0.5, 0.5), x -> x.position().equals(at)).stream()
                .findFirst().ifPresent(mc -> {
                    event.setNewPitch(event.getNewPitch() * voice(mc));
                    if (event.getSound().value() == SoundEvents.VILLAGER_AMBIENT && CROWDS.stream()
                            .anyMatch(c -> c.kind == Kind.MURMUR && c.people.contains(mc))) {
                        event.setNewVolume(event.getNewVolume() * GRUNT);
                    }
                });
    }

    /** Somebody says something, in their own voice. */
    static void say(ServerLevel level, Villager mc, float volume) {
        level.playSound(null, mc.getX(), mc.getY(), mc.getZ(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, volume,
                mc.getVoicePitch());
    }

    // ----------------------------------------------------------------

    private static void play(ServerLevel level, Vec3 at, SoundEvent sound, SoundSource source, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, source, volume, pitch);
    }

    private static void did(Kind kind) { COUNT.merge(kind, 1, Integer::sum); }

    /** The names of {@link #demo}. */
    public static final List<String> DEMOS = List.of("murmur", "children", "laugh", "mugs", "bell", "iron", "stone", "broom", "choir", "call", "whistle", "mill", "forge", "mortar", "voices");

    /** One sound by itself, by the player, to listen to it ({@code /busybusiness sound}). */
    public static boolean demo(ServerLevel level, ServerPlayer player, String which) {
        Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(3));
        switch (which) {
            case "murmur" -> {
                // Five seconds of a full square.
                for (int i = 0; i < 12; i++) {
                    float voice = 0.8f + level.random.nextFloat() * 0.4f;
                    Vec3 from = at.add(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4);
                    later(level, 1 + i * 8, () -> play(level, from, ModContent.MURMUR.get(), SoundSource.NEUTRAL, 0.85f, voice));
                }
            }
            case "children" -> {
                for (int i = 0; i < 4; i++) {
                    float voice = 0.95f + level.random.nextFloat() * 0.2f;
                    later(level, 1 + i * 15, () -> play(level, at, ModContent.CHILDREN.get(), SoundSource.NEUTRAL, 1, voice));
                }
            }
            case "laugh" -> laugh(level, at);
            case "mugs" -> mugs(level, at);
            case "bell" -> {
                Optional<ShopWorld.VillageEntry> v = Crimes.village(level, player.blockPosition());
                if (v.isEmpty()) return false;
                strike(level, v.get().bell, 3);
            }
            case "iron", "stone", "broom" -> {
                SoundEvent sound = which.equals("iron") ? ModContent.HAMMER_IRON.get()
                        : which.equals("stone") ? ModContent.HAMMER_STONE.get() : ModContent.BROOM.get();
                for (int i = 0; i < 4; i++) {
                    later(level, 1 + i * 16, () -> play(level, at, sound, SoundSource.NEUTRAL, 1, 1));
                }
            }
            case "choir" -> play(level, at, ModContent.CHOIR.get(), SoundSource.AMBIENT, 1, 1);
            case "whistle" -> play(level, at, ModContent.WHISTLE.get(), SoundSource.NEUTRAL, 1, 1);
            case "mill" -> play(level, at, ModContent.MILL.get(), SoundSource.BLOCKS, 1, 1);
            case "forge" -> play(level, at, ModContent.FORGING.get(), SoundSource.BLOCKS, 1, 1);
            case "mortar" -> play(level, at, ModContent.MORTAR.get(), SoundSource.NEUTRAL, 1, 1);
            case "call" -> {
                later(level, 1, () -> play(level, at, ModContent.CALL.get(), SoundSource.NEUTRAL, 1, 0.8f));
                later(level, 12, () -> play(level, at, ModContent.CALL.get(), SoundSource.NEUTRAL, 1, 1));
                later(level, 34, () -> play(level, at.add(6, 0, 6), ModContent.ANSWER.get(), SoundSource.NEUTRAL, 1, 1));
            }
            case "voices" -> {
                // Those around speak one after another, each with their trade written.
                List<Villager> near = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(16),
                        x -> isAtEase(x) && !x.isBaby()).stream().limit(12).toList();
                if (near.isEmpty()) return false;
                for (int i = 0; i < near.size(); i++) {
                    Villager mc = near.get(i);
                    later(level, 1 + i * 30, () -> {
                        if (mc.isRemoved()) return;
                        var trade = BuiltInRegistries.VILLAGER_PROFESSION.getKey(mc.getVillagerData().getProfession());
                        player.displayClientMessage(Component.translatable("entity.minecraft.villager."
                                + (trade.getNamespace().equals("minecraft") ? "" : trade.getNamespace() + ".") + trade.getPath()), false);
                        Gestures.play(level, mc, Gesture.WAVE);
                        say(level, mc, 1);
                    });
                }
            }
            default -> { return false; }
        }
        return true;
    }
}
