package com.voidrecord.audio;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** @param list one after the other, each of them gets what the one before made */
public record Effects(List<Effect> list) {
    public static final Effects NONE = new Effects(List.of());

    public static final int MAX = 20;
    private static final int MAX_TEXT = 1024;
    private static final float LEVEL = 0.12f;

    public Effects { list = List.copyOf(list.subList(0, Math.min(MAX, list.size()))); }

    public boolean isEmpty() { return list.isEmpty(); }

    /** Compared to the original sound. This has to be applied after everything else, when the recording is made as loud as the original. */
    public float volume() {
        float volume = 1;
        for (Effect effect : list) if (effect.kind() == Effect.Kind.VOLUME) volume *= effect.values().getFirst() / 100f;
        return volume;
    }

    /** Everything except for the volume. */
    public Pcm apply(Pcm in) {
        if (in.samples().length == 0) return in;
        // some effects depend on the loudness, and this way they sound the same in the recorder and later
        float level = Cleaner.level(in);
        Pcm out = level < 1e-5f ? in : scale(in, LEVEL / level);
        for (Effect effect : list) out = tame(effect.apply(out).limit(Take.MAX_SECONDS));
        return out;
    }

    /** Many effects together can make it louder and louder, or too quiet. How loud it is gets decided at the end anyway. */
    private static Pcm tame(Pcm in) {
        float peak = in.peak();
        if (peak < 1e-9f || peak > 0.05f && peak < 4) return in;
        return scale(in, 1 / peak);
    }

    private static Pcm scale(Pcm in, float by) {
        float[] out = new float[in.samples().length];
        for (int i = 0; i < out.length; i++) out[i] = in.samples()[i] * by;
        return new Pcm(in.rate(), out);
    }

    /** Also how they're saved, like "ECHO 170 45 3;REVERSE". */
    @Override
    public String toString() {
        List<String> parts = new ArrayList<>();
        for (Effect effect : list) {
            StringBuilder part = new StringBuilder(effect.kind().name());
            for (int value : effect.values()) part.append(' ').append(value);
            parts.add(part.toString());
        }
        return String.join(";", parts);
    }

    /** Leaves out what it doesn't understand. */
    public static Effects parse(String text) {
        List<Effect> list = new ArrayList<>();
        for (String part : text.split(";")) {
            String[] words = part.trim().split(" ");
            List<Integer> values = new ArrayList<>();
            try {
                for (int i = 1; i < words.length; i++) values.add(Integer.parseInt(words[i]));
            } catch (NumberFormatException e) {
                continue;
            }
            Effect effect = Effect.of(words[0], values);
            if (effect != null) list.add(effect);
        }
        return new Effects(list);
    }

    public void write(RegistryFriendlyByteBuf buf) { buf.writeUtf(toString(), MAX_TEXT); }
    public static Effects read(RegistryFriendlyByteBuf buf) { return parse(buf.readUtf(MAX_TEXT)); }
}
