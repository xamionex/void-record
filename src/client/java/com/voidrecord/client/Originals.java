package com.voidrecord.client;

import com.voidrecord.VoidRecord;
import com.voidrecord.audio.Pcm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/** The normal sounds of the game, for listening to them and comparing with them. */
final class Originals {
    /** Nobody imitates more than this of a long one, like rain. */
    static final int MAX_SECONDS = 6;
    private static final int MAX_VARIANTS = 12;
    private static final float SILENCE = 0.001f;

    /** Whether there's anything to hear. The game makes new events when it loads other resource packs, so those get checked again. */
    private static final Map<WeighedSoundEvents, Boolean> AUDIBLE = new WeakHashMap<>();

    private Originals() {}

    /** Fast enough to wait for it, because most sounds are loud enough within their first few samples. */
    static boolean exists(Identifier key) {
        Minecraft client = Minecraft.getInstance();
        WeighedSoundEvents event = client.getSoundManager().getSoundEvent(key);
        return event != null && AUDIBLE.computeIfAbsent(event, e -> files(e).stream().anyMatch(file -> isAudible(client, file)));
    }

    private static boolean isAudible(Minecraft client, Identifier file) {
        try (JOrbisAudioStream in = new JOrbisAudioStream(client.getResourceManager().open(file))) {
            AudioFormat format = in.getFormat();
            int max = (int) format.getSampleRate() * format.getChannels() * MAX_SECONDS;
            int[] at = {0};
            boolean[] heard = {false};
            while (!heard[0] && at[0] < max && in.readChunk(s -> {
                at[0]++;
                heard[0] |= Math.abs(s) > SILENCE;
            })) {}
            return heard[0];
        } catch (IOException e) {
            return false;
        }
    }

    /** The game only gives out random ones, so this asks often enough to see all of them. */
    private static Set<Identifier> files(WeighedSoundEvents event) {
        Set<Identifier> files = new TreeSet<>();
        RandomSource random = RandomSource.create(1);
        for (int i = 0; i < 300 && files.size() < MAX_VARIANTS; i++) {
            Sound sound = event.getSound(random);
            if (sound != null) files.add(sound.getPath());
        }
        return files;
    }

    /** All variants of a sound. Empty if there's nothing to hear. */
    static CompletableFuture<List<Pcm>> load(Identifier key) {
        Minecraft client = Minecraft.getInstance();
        WeighedSoundEvents event = client.getSoundManager().getSoundEvent(key);
        if (event == null) return CompletableFuture.completedFuture(List.of());
        Set<Identifier> files = files(event);
        return CompletableFuture.supplyAsync(() -> {
            List<Pcm> variants = new ArrayList<>();
            for (Identifier file : files) {
                try {
                    Pcm pcm = read(client, file);
                    if (pcm.peak() > SILENCE) variants.add(pcm);
                } catch (IOException e) {
                    VoidRecord.LOGGER.warn("Could not read {}: {}", file, e.toString());
                }
            }
            return variants;
        }, Util.ioPool());
    }

    private static Pcm read(Minecraft client, Identifier file) throws IOException {
        try (JOrbisAudioStream in = new JOrbisAudioStream(client.getResourceManager().open(file))) {
            AudioFormat format = in.getFormat();
            int rate = (int) format.getSampleRate(), channels = format.getChannels(), max = rate * MAX_SECONDS;
            float[] out = new float[max];
            int[] at = {0};
            // stops early, because music can be several minutes long
            while (at[0] / channels < max && in.readChunk(s -> {
                int i = at[0]++;
                if (i / channels < max) out[i / channels] += s / channels;
            })) {}
            return new Pcm(rate, out).slice(0, at[0] / channels);
        }
    }
}
