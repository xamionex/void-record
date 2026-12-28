package com.voidrecord.client;

import com.voidrecord.SoundKeys;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Remembers how high the game plays each sound, so that previews sound like it. */
final class GamePitch {
    private static final int KEPT = 16, ENOUGH = 4;
    private static final Map<Identifier, List<Float>> HEARD = new HashMap<>();

    private GamePitch() {}

    static void heard(Identifier key, float pitch) {
        List<Float> all = HEARD.computeIfAbsent(key, k -> new ArrayList<>());
        if (all.size() == KEPT) all.removeFirst();
        all.add(Math.clamp(pitch, 0.5f, 2f));
    }

    /** One of those that were heard. Before there are enough of them, mobs get what the game does for most of them. */
    static float next(Identifier key) {
        List<Float> all = HEARD.getOrDefault(key, List.of());
        if (all.size() < ENOUGH && !SoundKeys.ofSameMob(key).isEmpty() && !key.getPath().endsWith(".step")) {
            boolean baby = !all.isEmpty() && all.getLast() > 1.25f;
            return (float) (1 + (Math.random() - Math.random()) * 0.2) + (baby ? 0.5f : 0);
        }
        return all.isEmpty() ? 1 : all.get((int) (Math.random() * all.size()));
    }

    /** The lowest one that's likely, which also takes the longest. */
    static float lowest(Identifier key) {
        float lowest = !SoundKeys.ofSameMob(key).isEmpty() && !key.getPath().endsWith(".step") ? 0.8f : 1;
        for (float heard : HEARD.getOrDefault(key, List.of())) lowest = Math.min(lowest, heard);
        return lowest;
    }

    static void clear() { HEARD.clear(); }
}
