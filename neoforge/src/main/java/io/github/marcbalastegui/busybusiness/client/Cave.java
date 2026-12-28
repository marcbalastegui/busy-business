package io.github.marcbalastegui.busybusiness.client;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTEfx;

/**
 * A real echo, made by the sound library itself and not by playing things twice: whatever is joined to it also sounds
 * as in a huge cave. Only OpenAL in here, and only from the thread of the sounds.
 */
final class Cave {
    /** The long tail, and the voice that comes back; the second is 0 where only one can be had. */
    private int reverb, echo;
    private int tail, voice;
    private int filter;

    /** Null if this computer's sound cannot do it. */
    static Cave open() {
        long context = ALC10.alcGetCurrentContext();
        if (context == 0) return null;
        long device = ALC10.alcGetContextsDevice(context);
        if (!ALC10.alcIsExtensionPresent(device, "ALC_EXT_EFX")) return null;
        int sends = ALC10.alcGetInteger(device, EXTEfx.ALC_MAX_AUXILIARY_SENDS);
        if (sends < 1) return null;
        AL10.alGetError();
        Cave c = new Cave();
        c.tail = EXTEfx.alGenEffects();
        EXTEfx.alEffecti(c.tail, EXTEfx.AL_EFFECT_TYPE, EXTEfx.AL_EFFECT_REVERB);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_DECAY_TIME, 5.5f);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_DECAY_HFRATIO, 0.6f);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_DIFFUSION, 0.6f);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_GAIN, 0.4f);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_REFLECTIONS_DELAY, 0.12f);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_LATE_REVERB_GAIN, 1.6f);
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_LATE_REVERB_DELAY, 0.08f);
        // The echo stays however far off the sound is, or only the nearest things would have it.
        EXTEfx.alEffectf(c.tail, EXTEfx.AL_REVERB_ROOM_ROLLOFF_FACTOR, 0f);
        c.reverb = slot(c.tail);
        if (sends > 1) {
            c.voice = EXTEfx.alGenEffects();
            EXTEfx.alEffecti(c.voice, EXTEfx.AL_EFFECT_TYPE, EXTEfx.AL_EFFECT_ECHO);
            EXTEfx.alEffectf(c.voice, EXTEfx.AL_ECHO_DELAY, 0.207f);
            EXTEfx.alEffectf(c.voice, EXTEfx.AL_ECHO_LRDELAY, 0.25f);
            EXTEfx.alEffectf(c.voice, EXTEfx.AL_ECHO_DAMPING, 0.35f);
            EXTEfx.alEffectf(c.voice, EXTEfx.AL_ECHO_FEEDBACK, 0.6f);
            EXTEfx.alEffectf(c.voice, EXTEfx.AL_ECHO_SPREAD, 0.7f);
            c.echo = slot(c.voice);
        }
        c.filter = EXTEfx.alGenFilters();
        EXTEfx.alFilteri(c.filter, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
        c.set(0, 0);
        if (AL10.alGetError() == AL10.AL_NO_ERROR) return c;
        c.close();
        AL10.alGetError();
        return null;
    }

    private static int slot(int effect) {
        int slot = EXTEfx.alGenAuxiliaryEffectSlots();
        EXTEfx.alAuxiliaryEffectSloti(slot, EXTEfx.AL_EFFECTSLOT_EFFECT, effect);
        return slot;
    }

    /** How much echo, and how deaf one is to what comes straight; both from 0 to 1. */
    void set(float wet, float deaf) {
        EXTEfx.alAuxiliaryEffectSlotf(reverb, EXTEfx.AL_EFFECTSLOT_GAIN, wet);
        if (echo != 0) EXTEfx.alAuxiliaryEffectSlotf(echo, EXTEfx.AL_EFFECTSLOT_GAIN, wet * 0.7f);
        EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAIN, 1 - 0.45f * deaf);
        EXTEfx.alFilterf(filter, EXTEfx.AL_LOWPASS_GAINHF, 1 - 0.97f * deaf);
    }

    /** A source takes the filter as it is at this moment: to follow it, it has to be joined again. */
    void join(int source) {
        AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, filter);
        org.lwjgl.openal.AL11.alSource3i(source, EXTEfx.AL_AUXILIARY_SEND_FILTER, reverb, 0, filter);
        if (echo != 0) org.lwjgl.openal.AL11.alSource3i(source, EXTEfx.AL_AUXILIARY_SEND_FILTER, echo, 1, filter);
    }

    void leave(int source) {
        AL10.alSourcei(source, EXTEfx.AL_DIRECT_FILTER, EXTEfx.AL_FILTER_NULL);
        org.lwjgl.openal.AL11.alSource3i(source, EXTEfx.AL_AUXILIARY_SEND_FILTER, EXTEfx.AL_EFFECTSLOT_NULL, 0, EXTEfx.AL_FILTER_NULL);
        if (echo != 0) org.lwjgl.openal.AL11.alSource3i(source, EXTEfx.AL_AUXILIARY_SEND_FILTER, EXTEfx.AL_EFFECTSLOT_NULL, 1, EXTEfx.AL_FILTER_NULL);
    }

    boolean hasBoth() { return echo != 0; }

    /** With every source out of it. */
    void close() {
        if (reverb != 0) EXTEfx.alDeleteAuxiliaryEffectSlots(reverb);
        if (echo != 0) EXTEfx.alDeleteAuxiliaryEffectSlots(echo);
        if (tail != 0) EXTEfx.alDeleteEffects(tail);
        if (voice != 0) EXTEfx.alDeleteEffects(voice);
        if (filter != 0) EXTEfx.alDeleteFilters(filter);
        reverb = echo = tail = voice = filter = 0;
    }
}
