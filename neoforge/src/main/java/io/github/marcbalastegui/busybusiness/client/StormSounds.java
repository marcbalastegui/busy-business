package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.function.DoubleSupplier;

/** What goes on and on in a storm, all round the player: the water in the streets, and the wind with sand in it. */
final class StormSounds {
    private StormSounds() {}

    /** As loud as {@code level} says at each moment, coming and going little by little, and over when it is nothing. */
    static final class Loop {
        private final java.util.function.Supplier<SoundEvent> sound;
        private final DoubleSupplier level;
        private Playing playing;

        Loop(java.util.function.Supplier<SoundEvent> sound, DoubleSupplier level) {
            this.sound = sound;
            this.level = level;
        }

        /** Every tick. */
        void tick(Minecraft mc) {
            if (playing != null && !mc.getSoundManager().isActive(playing)) playing = null;
            if (playing != null || level.getAsDouble() <= 0.01) return;
            playing = new Playing(sound.get(), level);
            mc.getSoundManager().play(playing);
        }
    }

    private static final class Playing extends AbstractTickableSoundInstance {
        /** Of the volume, each tick. */
        private static final float CHANGE = 0.015f;
        private final DoubleSupplier level;

        private Playing(SoundEvent sound, DoubleSupplier level) {
            super(sound, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            this.level = level;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0;
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            // Out of the world, nobody moves it any more.
            float want = Minecraft.getInstance().level == null ? 0 : (float) level.getAsDouble();
            volume = net.minecraft.util.Mth.approach(volume, want, CHANGE);
            if (volume <= 0 && want <= 0.01) stop();
        }
    }
}
