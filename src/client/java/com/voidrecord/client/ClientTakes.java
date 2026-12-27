package com.voidrecord.client;

import com.voidrecord.Voice;
import com.voidrecord.audio.Take;
import com.voidrecord.client.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Client copy of every recording. */
public final class ClientTakes {
    /** Everything that's recorded, even if the recording itself hasn't arrived yet. */
    private static final Map<Identifier, Voice> VOICES = new ConcurrentHashMap<>();
    private static final Map<Identifier, Take> TAKES = new ConcurrentHashMap<>();
    /** What the sound engine calls them. A new recording gets a new name, or it would keep playing the old one. */
    private static final Map<Identifier, Identifier> FILES = new ConcurrentHashMap<>();

    private ClientTakes() {}

    public static boolean isRecorded(Identifier key) { return VOICES.containsKey(key); }
    static boolean hasArrived(Identifier key) { return FILES.containsKey(key); }
    static Voice voice(Identifier key) { return VOICES.get(key); }
    static Take take(Identifier key) { return TAKES.get(key); }
    static Set<Identifier> recorded() { return VOICES.keySet(); }

    /** What to play instead of the normal sound, or null. */
    public static Identifier fileFor(SoundInstance instance) { return FILES.get(instance.getIdentifier()); }

    static void know(Map<Identifier, Voice> voices) { VOICES.putAll(voices); }

    static void accept(Identifier key, Voice voice, Take take) {
        if (!take.isValid()) return;
        VOICES.put(key, voice);
        TAKES.put(key, take);
        Playback.remove(FILES.put(key, Playback.add(take)));
        ((RestartsSounds) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).getSoundEngine()).voidrecord$restart(key);
    }

    static void clear() {
        FILES.values().forEach(Playback::remove);
        FILES.clear();
        TAKES.clear();
        VOICES.clear();
    }
}
