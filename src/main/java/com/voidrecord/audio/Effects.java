package com.voidrecord.audio;

import java.util.List;

/** @param list one after the other, each of them gets what the one before made */
public record Effects(List<Effect> list) {
    public static final Effects NONE = new Effects(List.of());

    public Effects { list = List.copyOf(list); }

    /** Compared to the original sound. This has to be applied after everything else, when the recording is made as loud as the original. */
    public float volume() {
        float volume = 1;
        for (Effect effect : list) if (effect.kind() == Effect.Kind.VOLUME) volume *= effect.values().getFirst() / 100f;
        return volume;
    }

    /** Everything except for the volume. */
    public Pcm apply(Pcm in) {
        if (in.samples().length == 0) return in;
        Pcm out = in;
        for (Effect effect : list) out = effect.apply(out).limit(Take.MAX_SECONDS);
        return out;
    }
}
