package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * Drinking (DESIGN.md 6, paso 8, Marc 17 Dec): what was drunk in the last few minutes is counted. From the third, the
 * player is drunk (the camera sways and now and then they step aside), more the more they drink; at the sixth they
 * fall down. Drunk enough, the drunkenness ends in a hangover: slow, and tired at picking.
 */
public final class Drinks {
    private Drinks() {}

    private static final String DRANK = BusyBusiness.MOD_ID + ":drank";
    /** How long a drink counts, in ticks: five minutes. */
    private static final long COUNTS = 20 * 60 * 5;
    public static final int DRUNK_FROM = 3;
    public static final int FALL_AT = 6;
    private static final int DRUNK_TICKS = 20 * 60 * 3;
    private static final int HANGOVER_TICKS = 20 * 60 * 4;

    /** How many drinks the player has had lately. */
    public static int lately(Player player) {
        long now = player.level().getGameTime();
        int n = 0;
        for (Tag t : player.getPersistentData().getList(DRANK, Tag.TAG_LONG)) {
            if (now - ((LongTag) t).getAsLong() < COUNTS) n++;
        }
        return n;
    }

    /** One more drink: drunk from the third; at the sixth, down. Returns how many lately. */
    public static int drank(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        var list = new net.minecraft.nbt.ListTag();
        for (Tag t : data.getList(DRANK, Tag.TAG_LONG)) {
            if (now - ((LongTag) t).getAsLong() < COUNTS) list.add(t);
        }
        list.add(LongTag.valueOf(now));
        data.put(DRANK, list);
        int n = list.size();
        if (n >= DRUNK_FROM) {
            player.addEffect(new MobEffectInstance(ModContent.DRUNK, DRUNK_TICKS + 20 * 60 * (n - DRUNK_FROM),
                    Math.min(3, n - DRUNK_FROM)));
        }
        if (n >= FALL_AT) fall(player);
        return n;
    }

    /** What each neighbour who sees the player drunk thinks of it, once a day. */
    private static final double SEEN_DRUNK = -1;
    private static final java.util.Map<java.util.UUID, Long> SEEN = new java.util.HashMap<>();

    /** Drunk in the street, the neighbours respect the player a little less (DESIGN.md 6, paso 8). Not in the tavern. */
    static void tick(net.minecraft.server.level.ServerLevel level) {
        if (level.getGameTime() % 100 != 0) return;
        for (ServerPlayer player : level.players()) {
            if (player.hasEffect(ModContent.DRUNK) && Crimes.counts(player)) seenDrunk(level, player);
        }
    }

    /** Public for the game tests. */
    public static boolean seenDrunk(net.minecraft.server.level.ServerLevel level, ServerPlayer player) {
        long today = level.getDayTime() / 24000L;
        if (Long.valueOf(today).equals(SEEN.get(player.getUUID()))) return false;
        var v = Crimes.village(level, player.blockPosition()).orElse(null);
        if (v == null || v.life == null
                || Tavern.beermanOf(level, v).filter(b -> b.distanceTo(player) < 10).isPresent()) return false;
        var saw = Crimes.witnesses(level, player, v);
        if (saw.isEmpty()) return false;
        SEEN.put(player.getUUID(), today);
        v.life.standing().deed(ShopService.today(v), player.getUUID(), saw, SEEN_DRUNK);
        ShopWorld.get(level).setDirty();
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("busybusiness.drunk.seen"), true);
        return true;
    }

    /** Too much: the player falls down for a few seconds. */
    public static void fall(ServerPlayer player) {
        Tumbles.down(player, Tumbles.DOWN * 3 / 2);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 8, 4));
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 20 * 10));
    }

    /** Asleep till it was over: nothing drunk counts any more, and what is left is the hangover. */
    static void sleptItOff(ServerPlayer player) {
        player.getPersistentData().remove(DRANK);
        player.removeEffect(ModContent.DRUNK);
        player.addEffect(new MobEffectInstance(ModContent.HANGOVER, HANGOVER_TICKS));
    }

    /** A drunkenness that was strong ends in a hangover. */
    public static void onExpired(MobEffectEvent.Expired event) {
        var e = event.getEffectInstance();
        LivingEntity who = event.getEntity();
        if (e == null || !e.is(ModContent.DRUNK) || e.getAmplifier() < 1 || who.level().isClientSide()) return;
        who.addEffect(new MobEffectInstance(ModContent.HANGOVER, HANGOVER_TICKS));
    }
}
