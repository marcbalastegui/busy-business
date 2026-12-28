package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.network.KnockedOutPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Whoever hits the beerman gets a bottle over the head (Marc, 28 Dec): the eyes close, and they come to beside their bed
 * with everything they had on them. He may miss; then he goes after them for a minute, bottle in hand. The chance, his
 * pace, how far he goes and where whoever has no bed wakes up are proposals.
 */
public final class Brawl {
    private Brawl() {}

    /** The chance that a blow lands. Not final for the game tests. */
    public static double lands = 0.6;
    /** For how long he goes after them, in ticks. */
    public static final int CHASE = 20 * 60;
    /** From when he lifts it to when it comes down; the numbers are those of the pose in client/GestureModel. */
    public static final int BLOW = 16;
    /** After a miss he takes this long to try again. */
    private static final int AGAIN = 40;
    /** He comes right up to them before he lifts it, and it hits nobody who is further when it comes down (Marc, 29 Dec: not from two blocks). */
    private static final double CLOSE = 1.15, REACH = 1.4;
    /** He does not go further than this from the tavern. */
    private static final double TOO_FAR = 40;
    private static final int THINKS = 10;
    /** The eyes are shut by the first, and open again after the second. */
    public static final int SHUT = 20, OUT = 70;

    private static final class Fight {
        final ServerLevel level;
        final UUID player;
        final long until;
        /** When the bottle comes down, or -1; and the first tick he may lift it again. */
        long blow, next;
        boolean first = true;
        List<BlockPos> way = List.of();
        int at;
        long thought;

        Fight(ServerLevel level, UUID player) {
            this.level = level;
            this.player = player;
            until = level.getGameTime() + CHASE;
        }
    }

    private record Out(ServerLevel level, UUID player, BlockPos bell, long wakes, boolean[] moved) {}

    /** By the village's bell. */
    private static final Map<BlockPos, Fight> FIGHTS = new HashMap<>();
    /** The beermen who may be far from their tavern: after somebody, or on the way back. */
    private static final Map<BlockPos, UUID> ABROAD = new HashMap<>();
    private static final List<Out> KNOCKED = new ArrayList<>();

    /** Whether he is after somebody (for the game tests too). */
    public static boolean isOn(BlockPos bell) { return FIGHTS.containsKey(bell); }

    public static boolean isOut(UUID player) { return KNOCKED.stream().anyMatch(o -> o.player.equals(player)); }

    /** Him, if he has gone out after somebody and is not back yet; or null. */
    static Villager abroad(ServerLevel level, ShopWorld.VillageEntry v) {
        UUID id = ABROAD.get(v.bell);
        if (id == null || !(level.getEntity(id) instanceof Villager him) || !him.isAlive()) return null;
        if (!isOn(v.bell) && him.blockPosition().closerThan(v.town.beermanSpot(), 12)) {
            ABROAD.remove(v.bell);
            return null;
        }
        return him;
    }

    static void clear() {
        FIGHTS.clear();
        ABROAD.clear();
        KNOCKED.clear();
    }

    // ---------------------------------------------------------------- it begins

    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getTarget() instanceof Villager him) || !him.getPersistentData().contains(Tavern.BEERMAN)
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        event.setCanceled(true);
        hit(player, him);
    }

    /** The player has hit him. In the middle of a game, or with his house on fire, he lets it go. */
    private static void hit(ServerPlayer player, Villager him) {
        ServerLevel level = player.serverLevel();
        ShopWorld.VillageEntry v = ShopWorld.get(level).villages.get(BlockPos.of(him.getPersistentData().getLong(Tavern.BEERMAN)));
        if (v == null || !v.town.hasTavern() || player.isSpectator() || player.gameMode.isCreative() || isOn(v.bell) || isOut(player.getUUID()) || TavernGames.isPlaying(v.bell)
                || TavernGames.isPlaying(player.getUUID()) || Barkeep.isOut(v.bell)) return;
        if (Barkeep.isServing(v.bell)) Barkeep.recall(level, v, him);
        TavernGames.halt(v.bell);
        TavernGames.begin(v.bell, player);
        Tavern.forget(player.getUUID());
        ABROAD.put(v.bell, him.getUUID());
        FIGHTS.put(v.bell, new Fight(level, player.getUUID()));
        him.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GLASS_BOTTLE));
        level.playSound(null, him.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1f, 0.7f);
    }

    private static void lift(ServerLevel level, Fight f, Villager him) {
        f.blow = level.getGameTime() + BLOW;
        Gestures.play(level, him, Gesture.SMASH);
    }

    // ---------------------------------------------------------------- every tick

    static void steer(ServerLevel level, ShopWorld world) {
        for (BlockPos bell : List.copyOf(FIGHTS.keySet())) {
            Fight f = FIGHTS.get(bell);
            if (f.level != level) {
                if (f.level.getServer() != level.getServer()) FIGHTS.remove(bell);
                continue;
            }
            ShopWorld.VillageEntry v = world.villages.get(bell);
            Villager him = v == null ? null : abroad(level, v);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(f.player);
            if (him == null) {
                FIGHTS.remove(bell);
                ABROAD.remove(bell);
                TavernGames.done(bell);
            } else if (player == null || player.level() != level || !player.isAlive() || player.isSpectator() || player.gameMode.isCreative() || level.getGameTime() > f.until
                    || !player.blockPosition().closerThan(v.town.beermanSpot(), TOO_FAR)) {
                if (player != null && player.isAlive()) Tavern.say(player, Component.translatable("busybusiness.beerman.brawl_over"));
                over(level, v, him);
            } else step(f, v, him, player);
        }
        long now = level.getGameTime();
        KNOCKED.removeIf(o -> {
            if (o.level != level) return o.level.getServer() != level.getServer();
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(o.player);
            if (player == null || !player.isAlive()) return true;
            if (!o.moved[0] && now >= o.wakes - OUT + SHUT) {
                o.moved[0] = true;
                carryHome(level, world, player, o.bell);
            }
            return now >= o.wakes;
        });
    }

    private static void step(Fight f, ShopWorld.VillageEntry v, Villager him, ServerPlayer player) {
        ServerLevel level = f.level;
        long now = level.getGameTime();
        Vec3 to = player.position().subtract(him.position());
        double near = to.horizontalDistance();
        boolean level2 = Math.abs(to.y) < 2;
        if (f.blow >= 0) {
            if (near > 0.1) Oddfolk.turn(him, (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90);
            if (now < f.blow) return;
            boolean reaches = level2 && near < REACH;
            boolean first = f.first;
            f.blow = -1;
            f.first = false;
            f.next = now + AGAIN;
            if (reaches && level.random.nextDouble() < lands) {
                knockOut(level, v, him, player);
                return;
            }
            level.playSound(null, him.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.8f, 0.7f);
            if (first) Tavern.say(player, Component.translatable("busybusiness.beerman.brawl_missed"));
            return;
        }
        if (level2 && near < CLOSE) {
            if (near > 0.1) Oddfolk.turn(him, (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90);
            if (now >= f.next) lift(level, f, him);
            return;
        }
        if (now - f.thought >= THINKS || f.at >= f.way.size()) {
            if (now == f.thought) return;
            f.thought = now;
            f.way = towards(him, player.blockPosition());
            f.at = f.way.size() > 1 ? 1 : 0; // the first is where he stands
        }
        if (f.at >= f.way.size()) return;
        Lives.openDoor(level, him, f.way.get(f.at));
        if (TavernGames.glide(him, f.way.get(f.at), TavernGames.RUNS)) f.at++;
    }

    /** The blocks to there, or to as near as one can get. */
    private static List<BlockPos> towards(Villager him, BlockPos to) {
        him.setOnGround(true); // as in TavernGames#way
        var path = him.getNavigation().createPath(to, 0);
        him.getNavigation().stop();
        List<BlockPos> out = new ArrayList<>();
        if (path != null) for (int i = 0; i < path.getNodeCount(); i++) out.add(path.getNodePos(i));
        return out;
    }

    private static void over(ServerLevel level, ShopWorld.VillageEntry v, Villager him) {
        FIGHTS.remove(v.bell);
        TavernGames.done(v.bell);
        him.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        TavernGames.goBack(level, v, him);
    }

    // ---------------------------------------------------------------- the blow

    private static void knockOut(ServerLevel level, ShopWorld.VillageEntry v, Villager him, ServerPlayer player) {
        Vec3 head = player.getEyePosition();
        level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 0.9f);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.GLASS_BOTTLE)), head.x, head.y + 0.2, head.z, 24, 0.2, 0.15, 0.2, 0.12);
        him.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        KNOCKED.add(new Out(level, player.getUUID(), v.bell, level.getGameTime() + OUT, new boolean[1]));
        if (player.connection != null && player.connection.hasChannel(KnockedOutPayload.TYPE)) PacketDistributor.sendToPlayer(player, new KnockedOutPayload(SHUT, OUT));
        FIGHTS.remove(v.bell);
        TavernGames.done(v.bell);
        // He stays looking a moment, and goes back to his things.
        Ambience.later(level, 40, () -> {
            if (him.isAlive() && !isOn(v.bell) && !TavernGames.isBusy(v.bell)) TavernGames.goBack(level, v, him);
        });
    }

    /** With the eyes shut, to beside their bed; whoever has none, out in the street before the tavern. */
    private static void carryHome(ServerLevel level, ShopWorld world, ServerPlayer player, BlockPos bell) {
        player.stopRiding();
        player.closeContainer();
        if (player.getRespawnPosition() != null) {
            DimensionTransition home = player.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING);
            if (!home.missingRespawnBlock()) {
                player.changeDimension(home);
                player.fallDistance = 0;
                tell(level, player, "home");
                return;
            }
        }
        ShopWorld.VillageEntry v = world.villages.get(bell);
        if (v == null || !v.town.hasTavern()) return;
        BlockPos street = Barkeep.street(level, v);
        if (street != null) player.teleportTo(street.getX() + 0.5, street.getY(), street.getZ() + 0.5);
        tell(level, player, "street");
    }

    /** Once the eyes open, wherever that is. */
    private static void tell(ServerLevel level, ServerPlayer player, String where) {
        UUID id = player.getUUID();
        Ambience.later(level, OUT - SHUT, () -> {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null) p.sendSystemMessage(Component.translatable("busybusiness.beerman.brawl_" + where));
        });
    }

    /** Nothing hurts whoever cannot see it coming. */
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isOut(player.getUUID())) event.setCanceled(true);
    }
}
