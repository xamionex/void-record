package com.voidrecord.audio;

import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * How a finished recording is played. The recording itself stays the same, so this can be changed any number of times.
 * @param pitch in semitones, which also makes it shorter or longer, like a tape
 * @param volume in percent of the recording
 * @param steady always at the same pitch. The game makes most sounds a bit higher or lower every time, and babies much higher.
 */
public record Tuning(int pitch, int volume, boolean steady) {
    public static final Tuning NONE = new Tuning(0, 100, false);

    public static final int MAX_PITCH = 12, MIN_VOLUME = 10, MAX_VOLUME = 200;

    /** Players send these, so they can't be trusted. */
    public Tuning {
        pitch = Math.clamp(pitch, -MAX_PITCH, MAX_PITCH);
        volume = Math.clamp(volume, MIN_VOLUME, MAX_VOLUME);
    }

    public Tuning(int pitch, int volume) { this(pitch, volume, false); }

    public Tuning withPitch(int pitch) { return new Tuning(pitch, volume, steady); }
    public Tuning withVolume(int volume) { return new Tuning(pitch, volume, steady); }
    public Tuning withSteady(boolean steady) { return new Tuning(pitch, volume, steady); }

    /** The pitch and volume are part of the samples, but not whether it's steady. */
    public Pcm apply(Pcm in) {
        Pcm out = pitch == 0 || in.samples().length == 0 ? in : new Pcm(in.rate(), Pcm.stretch(in.samples(), Math.pow(2, pitch / 12.0)));
        return volume == 100 ? out : Cleaner.normalize(out, Cleaner.level(out) * volume / 100);
    }

    /** The way that versions before 1.3.0 know, without steady. */
    public void writeOld(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(pitch);
        buf.writeVarInt(volume);
    }

    public static Tuning readOld(RegistryFriendlyByteBuf buf) { return new Tuning(buf.readVarInt(), buf.readVarInt()); }

    public void write(RegistryFriendlyByteBuf buf) {
        writeOld(buf);
        buf.writeBoolean(steady);
    }

    public static Tuning read(RegistryFriendlyByteBuf buf) { return readOld(buf).withSteady(buf.readBoolean()); }
}
