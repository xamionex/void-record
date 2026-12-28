package com.voidrecord.audio;

import java.util.List;

/**
 * @param pitch in semitones, which also makes it shorter or longer, like a tape
 * @param volume in percent of the original sound. It has to be applied after everything else, when the recording is made as loud as the original.
 * @param list one after the other, each of them gets what the one before made
 */
public record Effects(int pitch, int volume, List<Effect> list) {
    public static final Effects NONE = new Effects(0, 100, List.of());
    public static final int MAX_PITCH = 12, MIN_VOLUME = 10, MAX_VOLUME = 200;

    public Effects withPitch(int pitch) { return new Effects(pitch, volume, list); }
    public Effects withVolume(int volume) { return new Effects(pitch, volume, list); }
    public Effects withList(List<Effect> list) { return new Effects(pitch, volume, List.copyOf(list)); }

    /** Everything except for the volume. */
    public Pcm apply(Pcm in) {
        if (in.samples().length == 0) return in;
        Pcm out = pitch == 0 ? in : new Pcm(in.rate(), Pcm.stretch(in.samples(), Math.pow(2, pitch / 12.0)));
        for (Effect effect : list) out = effect.apply(out).limit(Take.MAX_SECONDS);
        return out;
    }
}
