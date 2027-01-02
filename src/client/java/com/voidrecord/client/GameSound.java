package com.voidrecord.client;

import com.voidrecord.client.compat.SoundCompat;
import com.voidrecord.SoundKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Remembers how high and how loud the game plays each sound, so that previews sound like it. */
final class GameSound {
    private static final int KEPT = 16, ENOUGH = 4;
    private static final Map<Identifier, List<GameSound>> HEARD = new HashMap<>();
    private static final GameSound UNKNOWN = new GameSound(1, 1, SoundSource.MASTER);

    final float pitch;
    private final float volume;
    private final SoundSource source;

    private GameSound(float pitch, float volume, SoundSource source) {
        this.pitch = pitch;
        this.volume = volume;
        this.source = source;
    }

    /** From right next to it, with the slider for this kind of sound. The main volume counts for everything anyway. */
    float volume() {
        return source == SoundSource.MASTER ? volume : volume * Minecraft.getInstance().options.getSoundSourceVolume(source);
    }

    static void heard(SoundInstance instance) { heard(SoundCompat.key(instance), instance.getPitch(), instance.getVolume(), instance.getSource()); }

    private static void heard(Identifier key, float pitch, float volume, SoundSource source) {
        List<GameSound> all = HEARD.computeIfAbsent(key, k -> new ArrayList<>());
        if (all.size() == KEPT) all.removeFirst();
        // louder ones can only be heard from further away
        all.add(new GameSound(Math.clamp(pitch, 0.5f, 2f), Math.clamp(volume, 0f, 1f), source));
    }

    /** One of those that were heard. Before there are enough of them, mobs get the pitch that the game has for most of them. */
    static GameSound next(Identifier key) {
        List<GameSound> all = HEARD.getOrDefault(key, List.of());
        GameSound one = all.isEmpty() ? UNKNOWN : all.get((int) (Math.random() * all.size()));
        if (all.size() < ENOUGH && !SoundKeys.ofSameMob(key).isEmpty() && !key.getPath().endsWith(".step")) {
            boolean baby = !all.isEmpty() && all.getLast().pitch > 1.25f;
            return new GameSound((float) (1 + (Math.random() - Math.random()) * 0.2) + (baby ? 0.5f : 0), one.volume, one.source);
        }
        return one;
    }

    /** The lowest pitch that's likely, which also takes the longest. */
    static float lowest(Identifier key) {
        float lowest = !SoundKeys.ofSameMob(key).isEmpty() && !key.getPath().endsWith(".step") ? 0.8f : 1;
        for (GameSound heard : HEARD.getOrDefault(key, List.of())) lowest = Math.min(lowest, heard.pitch);
        return lowest;
    }

    static void clear() { HEARD.clear(); }
}
