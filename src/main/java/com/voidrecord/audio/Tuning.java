package com.voidrecord.audio;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * How a finished recording is played. The recording itself stays the same, so this can be changed any number of times.
 * @param steady always at the same pitch. The game makes most sounds a bit higher or lower every time, and babies much higher.
 */
public record Tuning(Effects effects, boolean steady) {
    public static final Tuning NONE = new Tuning(Effects.NONE, false);

    /** Before 1.4.0 there was only a pitch and a volume, and the effects were part of the recording. */
    public static Tuning old(int pitch, int volume, boolean steady) {
        List<Effect> list = new ArrayList<>();
        if (pitch != 0) list.add(Effect.of("TAPE", List.of(pitch)));
        if (volume != 100) list.add(Effect.of("VOLUME", List.of(volume)));
        return new Tuning(new Effects(list), steady);
    }

    public Tuning withEffects(Effects effects) { return new Tuning(effects, steady); }
    public Tuning withSteady(boolean steady) { return new Tuning(effects, steady); }

    /** The effects are part of the samples, but not whether it's steady. */
    public Pcm apply(Pcm in) { return effects.isEmpty() ? in : Cleaner.normalize(effects.apply(in), Cleaner.level(in) * effects.volume()); }

    public void write(RegistryFriendlyByteBuf buf) {
        effects.write(buf);
        buf.writeBoolean(steady);
    }

    public static Tuning read(RegistryFriendlyByteBuf buf) { return new Tuning(Effects.read(buf), buf.readBoolean()); }

    /** For versions before 1.4.0. They get recordings with the effects in them, so there's no pitch and volume to change. */
    public void writeOld(RegistryFriendlyByteBuf buf, boolean withSteady) {
        buf.writeVarInt(0);
        buf.writeVarInt(100);
        if (withSteady) buf.writeBoolean(steady);
    }

    public static Tuning readOld(RegistryFriendlyByteBuf buf, boolean withSteady) { return old(buf.readVarInt(), buf.readVarInt(), withSteady && buf.readBoolean()); }
}
