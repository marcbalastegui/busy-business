package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.TumblePayload;
import io.github.marcbalastegui.busybusiness.network.LidsPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Drunk, one ends up on the ground (Marc, 28 Dec): coming down from a jump, the more drunk the likelier, or after
 * running for a while. A couple of seconds flat, where everybody can see it, and up slowly ({@code client.Drunkenness}).
 * The eyelids weigh too, and as drunk as can be, the fifth time they do not open: asleep, and awake by their own bed.
 */
public final class Tumbles {
    private Tumbles() {}

    /** Ticks on the ground. */
    public static final int DOWN = 40;
    /** Of every five jumps, how many end badly, one by one and not by chance, so that there is always one that goes well; and the ticks one can run before tripping. By how drunk, from 1 to 4. Provisional. */
    private static final int[] JUMPS = {1, 2, 3, 4}, RUNS = {140, 100, 70, 50};
    /** Once past them, one tick of so many. */
    private static final int TRIPS = 30;

    /** How many times the eyelids fall, as drunk as can be, before the player is asleep; and the ticks until they are in bed, and until they wake. */
    private static final int NODS = 5, CARRIED = 45, WAKES = 95;

    private static final class Legs {
        long up = -1, jumped = -1;
        int running;
        /** What is left of these five jumps, and how many of them are bad. */
        int jumps, bad;
        int nextLids = -1, nods;
        long bed = -1;
    }

    private static final Map<UUID, Legs> LEGS = new HashMap<>();

    private static int drunk(ServerPlayer player) {
        var e = player.getEffect(ModContent.DRUNK);
        return e == null ? 0 : Math.min(4, e.getAmplifier() + 1);
    }

    private static boolean stands(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isSleeping() && !player.isInWater()
                && !player.getAbilities().flying && !player.isFallFlying();
    }

    public static boolean isDown(ServerPlayer player) {
        Legs legs = LEGS.get(player.getUUID());
        return legs != null && legs.up >= 0;
    }

    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        int drunk = drunk(player);
        if (drunk == 0 || !stands(player) || isDown(player) || !goesWrong(player, drunk)) return;
        LEGS.computeIfAbsent(player.getUUID(), id -> new Legs()).jumped = player.level().getGameTime();
    }

    /** Whether the next jump ends on the ground. Public for the game tests. */
    public static boolean goesWrong(ServerPlayer player, int drunk) {
        Legs legs = LEGS.computeIfAbsent(player.getUUID(), id -> new Legs());
        if (legs.jumps == 0) {
            legs.jumps = 5;
            legs.bad = JUMPS[drunk - 1];
        }
        boolean wrong = player.getRandom().nextInt(legs.jumps--) < legs.bad;
        if (wrong) legs.bad--;
        return wrong;
    }

    /** Down they go. False if there is nowhere to fall from. */
    public static boolean down(ServerPlayer player, int ticks) {
        if (!stands(player) || isDown(player)) return false;
        lay(player, ticks);
        return true;
    }

    private static void lay(ServerPlayer player, int ticks) {
        Legs legs = LEGS.computeIfAbsent(player.getUUID(), id -> new Legs());
        legs.up = player.level().getGameTime() + ticks;
        legs.jumped = -1;
        legs.running = 0;
        player.setSprinting(false);
        player.setForcedPose(Pose.SWIMMING);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_BIG_FALL, player.getSoundSource(), 0.7f, 0.8f);
        send(player, new TumblePayload(ticks));
    }

    /** Asleep where they stand, if they have a bed to be taken to. Public for the game tests. */
    public static boolean fallAsleep(ServerPlayer player) {
        if (!stands(player) || Brawl.isOut(player.getUUID()) || !Blackouts.hasBed(player)) return false;
        lay(player, WAKES);
        LEGS.get(player.getUUID()).bed = player.level().getGameTime() + CARRIED;
        send(player, new LidsPayload(WAKES - 10, 100));
        return true;
    }

    /** The more drunk, the oftener and the lower. Nothing the first time. */
    private static void nod(ServerPlayer player, Legs legs, int drunk) {
        var random = player.getRandom();
        if (drunk < 4) legs.nods = 0;
        if (drunk < 2) legs.nextLids = -1;
        else if (legs.nextLids < 0) legs.nextLids = 60 + random.nextInt(100);
        else if (legs.nextLids-- == 0) {
            int lasts = 24 + 6 * drunk + random.nextInt(12);
            legs.nextLids = lasts + 20 * (22 - 3 * drunk) + random.nextInt(100);
            if (drunk == 4 && ++legs.nods >= NODS) {
                legs.nods = 0;
                if (fallAsleep(player)) return;
            }
            send(player, new LidsPayload(lasts, 55 + 9 * drunk));
        }
    }

    private static void send(ServerPlayer player, CustomPacketPayload what) {
        if (player.connection != null && player.connection.hasChannel(what.type())) PacketDistributor.sendToPlayer(player, what);
    }

    /** Every tick. */
    static void steer(ServerLevel level) {
        long now = level.getGameTime();
        for (ServerPlayer player : List.copyOf(level.players())) { // some leave for their bed, perhaps in another world
            Legs legs = LEGS.get(player.getUUID());
            int drunk = drunk(player);
            if (legs != null && legs.bed < 0) nod(player, legs, drunk);
            if (legs != null && legs.bed >= 0 && now >= legs.bed) {
                legs.bed = -1;
                if (player.isAlive() && Blackouts.wakeByBed(player, Component.translatable("busybusiness.drunk.carried"))) Drinks.sleptItOff(player);
            }
            if (legs != null && legs.up >= 0) {
                if (now < legs.up && now > legs.up - 20 * 60 && stands(player)) continue;
                legs.up = legs.bed = -1;
                player.setForcedPose(null);
                send(player, new TumblePayload(0));
            }
            if (drunk == 0) {
                if (legs != null) LEGS.remove(player.getUUID());
                continue;
            }
            if (legs == null) LEGS.put(player.getUUID(), legs = new Legs());
            if (legs.jumped >= 0 && now - legs.jumped > 3 && player.onGround()) {
                legs.jumped = -1;
                if (down(player, DOWN)) continue;
            }
            legs.running = player.isSprinting() && stands(player) ? legs.running + 1 : Math.max(0, legs.running - 2);
            if (legs.running > RUNS[drunk - 1] && player.onGround() && player.getRandom().nextInt(TRIPS) == 0) down(player, DOWN);
        }
    }

    /** Whoever leaves gets up first. */
    public static void onLeave(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) { LEGS.remove(event.getEntity().getUUID()); }
}
