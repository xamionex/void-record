package com.voidrecord.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.voidrecord.VoidRecord;
import com.voidrecord.audio.Pcm;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Gives samples to the sound engine of the game, which treats them like files. */
public final class Playback {
    private record Samples(int rate, short[] data) {}

    private static final Map<Identifier, Supplier<Samples>> FILES = new ConcurrentHashMap<>();
    private static int next;

    private Playback() {}

    private static synchronized Identifier newFile(String kind) {
        return Identifier.fromNamespaceAndPath(VoidRecord.MOD_ID, "sounds/" + kind + "/" + next++ + ".ogg");
    }

    static Identifier add(Take take, Tuning tuning) {
        Identifier file = newFile("take");
        FILES.put(file, () -> {
            if (tuning.effects().isEmpty()) return new Samples(take.rate(), take.decode());
            Pcm pcm = tuning.apply(take.toPcm());
            return new Samples(pcm.rate(), pcm.toShorts());
        });
        return file;
    }

    static void remove(Identifier file) {
        if (file != null) FILES.remove(file);
    }

    /** Nothing at all if it was replaced just now. */
    private static Samples load(Identifier file) {
        Supplier<Samples> samples = FILES.get(file);
        return samples == null ? new Samples(8000, new short[1]) : samples.get();
    }

    private static AudioFormat format(Samples samples) { return new AudioFormat(samples.rate, 16, 1, true, false); }

    private static ByteBuffer bytes(short[] data, int from, int to) {
        ByteBuffer out = BufferUtils.createByteBuffer((to - from) * 2);
        out.asShortBuffer().put(data, from, to - from);
        return out;
    }

    public static SoundBuffer buffer(Identifier file) {
        Samples samples = load(file);
        return new SoundBuffer(bytes(samples.data, 0, samples.data.length), format(samples));
    }

    public static AudioStream stream(Identifier file, boolean looping) {
        Samples samples = load(file);
        return new AudioStream() {
            private int at;

            @Override public AudioFormat getFormat() { return format(samples); }

            @Override
            public ByteBuffer read(int expectedSize) {
                if (at >= samples.data.length) {
                    if (!looping) return null;
                    at = 0;
                }
                int from = at;
                at = Math.min(samples.data.length, from + Math.max(1, expectedSize / 2));
                return bytes(samples.data, from, at);
            }

            @Override public void close() {}
        };
    }

    // ---------------------------------------------------------------- listening to something in a menu

    private static Preview playing;
    private static boolean muting;

    /** Doesn't come from anywhere in the world, and only the main volume counts for it. */
    static final class Preview extends SimpleSoundInstance {
        private final Pcm pcm;
        private final Identifier file;
        private final long start = Util.getMillis();
        private final float speed;

        Preview(Pcm pcm, float pitch, float volume) {
            super(Identifier.fromNamespaceAndPath(VoidRecord.MOD_ID, "preview"), SoundSource.MASTER, volume, pitch, SoundInstance.createUnseededRandom(),
                    false, 0, Attenuation.NONE, 0, 0, 0, true);
            this.pcm = pcm;
            this.speed = pitch;
            this.file = newFile("preview");
        }

        @Override
        public boolean resolveAndSelectSound(SoundManager manager) {
            String path = file.getPath();
            Identifier location = file.withPath(path.substring("sounds/".length(), path.length() - ".ogg".length()));
            sound = new Sound(location, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, 16);
            soundEvent = new WeighedSoundEvents(null);
            return true;
        }
    }

    /** Is this silent while someone listens to something in a menu? */
    public static boolean mutes(SoundInstance instance) { return muting && !(instance instanceof Preview); }

    private static void setMuting(boolean value) {
        if (muting == value) return;
        muting = value;
        Minecraft.getInstance().getSoundManager().refreshCategoryVolume(SoundSource.MASTER); // also refreshes all others
    }

    /** Everything else comes back once it has finished. */
    static void tick(Minecraft client) {
        if (muting && (playing == null || position(playing.pcm) < 0)) setMuting(false);
    }

    static void play(Pcm pcm) { play(pcm, 1, 1); }

    /** The way it sounds in the game. Many effects take a moment, so this happens on another thread. */
    static void play(Identifier key, Take take, Tuning tuning) {
        Minecraft client = Minecraft.getInstance();
        Screen screen = client.gui.screen();
        CompletableFuture.supplyAsync(() -> tuning.apply(take.toPcm()), Util.backgroundExecutor()).thenAcceptAsync(pcm -> {
            if (client.gui.screen() != screen) return;
            if (ClientTakes.isSteady(tuning.steady())) play(pcm);
            else play(pcm, GameSound.next(key));
        }, client);
    }

    static void play(Pcm pcm, GameSound like) { play(pcm, like.pitch, like.volume()); }

    /** @param pitch also makes it faster or slower, like in the game */
    private static void play(Pcm pcm, float pitch, float volume) {
        stop();
        playing = new Preview(pcm, pitch, volume);
        short[] data = pcm.toShorts();
        FILES.put(playing.file, () -> new Samples(pcm.rate(), data));
        setMuting(true);
        Minecraft.getInstance().getSoundManager().play(playing);
    }

    static void stop() {
        setMuting(false);
        if (playing == null) return;
        Minecraft.getInstance().getSoundManager().stop(playing);
        FILES.remove(playing.file);
        playing = null;
    }

    /** How many seconds of this sound have played, or -1 if it isn't playing. */
    static float position(Pcm pcm) {
        if (playing == null || playing.pcm != pcm) return -1;
        float seconds = (Util.getMillis() - playing.start) / 1000f * playing.speed;
        return seconds < pcm.seconds() ? seconds : -1;
    }
}
