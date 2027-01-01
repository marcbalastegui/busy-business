package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.world.Ambience;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * What the gestures sound like (DESIGN.md 6, "VIDA"), in step with the arms of {@link GestureModel}: the hammer when it
 * comes down, the broom as it goes across, a laugh as the shoulders shake.
 */
public final class GestureSounds {
    private GestureSounds() {}

    /** Further than this from the player nothing is played: it would not be heard. */
    private static final double HEARD = 24;

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        GestureModel.each(mc.level, (villager, gesture, t) -> {
            // He works with his whole body: Minecraft turns it a second later than the head.
            if (GestureModel.ownHammer(villager)) villager.setYBodyRot(villager.getYHeadRot());
            if (villager.closerThan(mc.player, HEARD)) at(villager, gesture, t);
        });
    }

    /** @param t ticks since the gesture began */
    private static void at(Villager who, Gesture gesture, long t) {
        RandomSource random = who.getRandom();
        FishingView.tick(who, gesture, t);
        switch (gesture) {
            // The numbers are those of the poses in GestureModel.
            case HAMMER, SHOE -> {
                if (t > 0 && t % 16 == 0) play(who, stone(who) ? ModContent.HAMMER_STONE.get() : ModContent.HAMMER_IRON.get(),
                        SoundSource.NEUTRAL, 0.85f + random.nextFloat() * 0.15f, 0.96f + random.nextFloat() * 0.08f);
            }
            case SWEEP -> {
                if (t % 13 == 6) play(who, ModContent.BROOM.get(), SoundSource.NEUTRAL, 1, 0.95f + random.nextFloat() * 0.1f);
            }
            case LAUGH -> {
                if (t >= 6 && t <= 31 && (t - 6) % 5 == 0) play(who, ModContent.LAUGH.get(), SoundSource.NEUTRAL, 0.8f,
                        Ambience.voice(who) * (who.isBaby() ? 1.35f : 1) * (1.04f - 0.006f * (t - 6)));
            }
            case DRINK -> {
                if (t % 60 == 18) play(who, SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 0.3f, 0.9f + random.nextFloat() * 0.1f);
            }
            case EAT -> {
                if (t % 20 == 9) play(who, SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.35f, 0.9f + random.nextFloat() * 0.2f);
            }
            case TOAST -> {
                if (t == 34) play(who, SoundEvents.GENERIC_DRINK, SoundSource.NEUTRAL, 0.3f, 0.9f + random.nextFloat() * 0.1f);
            }
            case WORK -> {
                SoundEvent sound = who.getVillagerData().getProfession().workSound();
                if (sound != null && t % 50 == 10) play(who, sound, SoundSource.NEUTRAL, 0.35f, 0.95f + random.nextFloat() * 0.1f);
            }
            case WIPE -> {
                if (t > 12 && t % 11 == 4) play(who, SoundEvents.WOOL_HIT, SoundSource.NEUTRAL, 0.15f, 1.5f + random.nextFloat() * 0.2f);
            }
            case SCRATCH -> {
                if (t % 7 == 3) play(who, SoundEvents.WOOL_HIT, SoundSource.NEUTRAL, 0.25f, 1.8f + random.nextFloat() * 0.2f);
            }
            case DRUM -> {
                if (t % 5 == 0) play(who, SoundEvents.WOOD_HIT, SoundSource.NEUTRAL, 0.25f, 1.7f + random.nextFloat() * 0.2f);
            }
            default -> {}
        }
    }

    private static boolean stone(Villager who) {
        VillagerProfession trade = who.getVillagerData().getProfession();
        return trade == VillagerProfession.MASON || trade == ModContent.QUARRYMAN.get();
    }

    private static void play(Villager who, SoundEvent sound, SoundSource source, float volume, float pitch) {
        who.level().playLocalSound(who.getX(), who.getY() + 1, who.getZ(), sound, source, volume, pitch, false);
    }
}
