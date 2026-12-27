package com.voidrecord.audio;

import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * How a finished recording is played. The recording itself stays the same, so this can be changed any number of times.
 * @param pitch in semitones
 * @param volume in percent of the recording
 */
public record Tuning(int pitch, int volume) {
    public static final Tuning NONE = new Tuning(0, 100);

    /** Players send these, so they can't be trusted. */
    public Tuning {
        pitch = Math.clamp(pitch, -Effects.MAX_PITCH, Effects.MAX_PITCH);
        volume = Math.clamp(volume, Effects.MIN_VOLUME, Effects.MAX_VOLUME);
    }

    public Pcm apply(Pcm in) {
        Pcm out = Effects.NONE.withPitch(pitch).apply(in);
        return volume == 100 ? out : Cleaner.normalize(out, Cleaner.level(out) * volume / 100);
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(pitch);
        buf.writeVarInt(volume);
    }

    public static Tuning read(RegistryFriendlyByteBuf buf) { return new Tuning(buf.readVarInt(), buf.readVarInt()); }
}
