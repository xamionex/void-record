package com.voidrecord.client;

import com.voidrecord.RecordOption;
import com.voidrecord.Voice;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import com.voidrecord.client.mixin.SoundManagerAccessor;
import com.voidrecord.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
    private static final Map<Identifier, Tuning> TUNINGS = new ConcurrentHashMap<>();
    /** What the sound engine calls them. A new recording gets a new name, or it would keep playing the old one. */
    private static final Map<Identifier, Identifier> FILES = new ConcurrentHashMap<>();

    /** Higher numbers were recorded later. */
    private static final Map<Identifier, Integer> AGES = new ConcurrentHashMap<>();
    private static int newest;

    private ClientTakes() {}

    public static boolean isRecorded(Identifier key) { return VOICES.containsKey(key); }
    static boolean hasArrived(Identifier key) { return FILES.containsKey(key); }
    static Voice voice(Identifier key) { return VOICES.get(key); }
    static Take take(Identifier key) { return TAKES.get(key); }
    static Set<Identifier> recorded() { return VOICES.keySet(); }

    /** What to play instead of the normal sound, or null. */
    public static Identifier fileFor(SoundInstance instance) { return FILES.get(instance.getIdentifier()); }

    static int age(Identifier key) { return AGES.getOrDefault(key, 0); }

    /** @param voices with the newest last */
    static void know(Map<Identifier, Voice> voices) {
        VOICES.putAll(voices);
        for (Identifier key : voices.keySet()) AGES.put(key, ++newest);
    }

    static void accept(Identifier key, Voice voice, Take take) {
        if (!take.isValid()) return;
        // after joining, the recordings of the sounds that are known already arrive one by one
        boolean known = voice.equals(VOICES.put(key, voice)), arrived = TAKES.put(key, take) != null;
        if (!known || arrived) {
            AGES.put(key, ++newest);
            TUNINGS.remove(key);
        }
        update(key);
    }

    static Tuning tuning(Identifier key) { return TUNINGS.getOrDefault(key, Tuning.NONE); }

    /** Does this always play at the pitch it was recorded at? */
    public static boolean isSteady(SoundInstance instance) { return hasArrived(instance.getIdentifier()) && isSteady(tuning(instance.getIdentifier()).steady()); }

    /** @param steady what was chosen for the recording, which only counts if the host allows that */
    static boolean isSteady(boolean steady) { return ClientOptions.is(RecordOption.TOGGLE_GAME_EFFECTS) ? steady : !ClientOptions.is(RecordOption.GAME_EFFECTS); }

    /** Servers before 1.4.0 can't keep the effects of a recording. */
    static boolean canHaveEffects() { return ClientPlayNetworking.canSend(Payloads.SetTuning.ID); }

    static boolean canBeSteady() { return canHaveEffects() || ClientPlayNetworking.canSend(Payloads.SetTuning2.ID); }

    /** For everyone. */
    static void change(Identifier key, Tuning tuning) {
        if (canHaveEffects()) ClientPlayNetworking.send(new Payloads.SetTuning(key, tuning));
        else if (canBeSteady()) ClientPlayNetworking.send(new Payloads.SetTuning2(key, tuning));
        // some screens pause the game, so the answer of the server may take a while
        tune(key, tuning);
    }

    static void tune(Identifier key, Tuning tuning) {
        if (tuning.equals(tuning(key))) return;
        TUNINGS.put(key, tuning);
        if (TAKES.containsKey(key)) update(key);
    }

    private static void update(Identifier key) {
        Playback.remove(FILES.put(key, Playback.add(TAKES.get(key), tuning(key))));
        ((RestartsSounds) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).getSoundEngine()).voidrecord$restart(key);
    }

    static void clear() {
        FILES.values().forEach(Playback::remove);
        FILES.clear();
        TAKES.clear();
        VOICES.clear();
        AGES.clear();
        TUNINGS.clear();
        newest = 0;
    }
}
