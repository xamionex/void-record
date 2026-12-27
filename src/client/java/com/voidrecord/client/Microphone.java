package com.voidrecord.client;

import com.voidrecord.VoidRecord;
import com.voidrecord.audio.Pcm;
import com.voidrecord.audio.Take;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.ALUtil;

import java.util.Arrays;
import java.util.List;

/** Listens to the microphone on a thread of its own, from when it's made until it's stopped. */
public final class Microphone {
    /** What the voice chat still has from before the end of a recording must not be sent. */
    private static final int MUTE_AFTER = 300;
    /** Loudness is measured this many times a second. */
    static final int LEVELS = 50;

    private static volatile Microphone current;
    private static volatile long mutedUntil;
    private static volatile boolean quiet;

    private final float[] samples;
    private final float[] levels;
    private final boolean endless;
    private volatile int length;
    private volatile float level;
    private volatile boolean stopped, failed;

    /** @param endless only for the level, without keeping what it hears */
    private Microphone(int seconds, boolean endless) {
        this.samples = new float[Take.RATE * seconds];
        this.levels = new float[LEVELS * seconds];
        this.endless = endless;
    }

    /** Names of all microphones, the way OpenAL knows them. */
    static List<String> devices() {
        List<String> devices = ALUtil.getStringList(0, ALC11.ALC_CAPTURE_DEVICE_SPECIFIER);
        return devices == null ? List.of() : devices;
    }

    static Microphone record(int seconds) {
        Microphone mic = start(new Microphone(seconds, false));
        setQuiet(PersonalOptions.quietGame);
        return mic;
    }

    static Microphone test() { return start(new Microphone(1, true)); }

    private static Microphone start(Microphone mic) {
        if (current != null) current.stop();
        current = mic;
        Thread thread = new Thread(mic::run, "Void Record Microphone");
        thread.setDaemon(true);
        thread.start();
        return mic;
    }

    private static void setQuiet(boolean value) {
        if (quiet == value) return;
        quiet = value;
        for (SoundSource source : SoundSource.values()) Minecraft.getInstance().getSoundManager().refreshCategoryVolume(source);
    }

    /** Is everything the game plays silent right now, so that the microphone can't hear it? */
    public static boolean isGameQuiet() { return quiet; }

    /** Should the voice chat send nothing right now? Called from its own thread. */
    static boolean isVoiceChatMuted() { return PersonalOptions.muteVoiceChat && (current != null || Util.getMillis() < mutedUntil); }

    private static long open(String name) {
        long device = ALC11.alcCaptureOpenDevice(name, Take.RATE, AL10.AL_FORMAT_MONO16, Take.RATE);
        return device != 0 && ALC10.alcGetError(device) == ALC10.ALC_NO_ERROR ? device : 0;
    }

    private void run() {
        long device = 0;
        try {
            if (!PersonalOptions.microphone.isEmpty()) device = open(PersonalOptions.microphone);
            // the chosen one can be unplugged
            if (device == 0) device = open(null);
            if (device == 0) {
                failed = true;
                return;
            }
            ALC11.alcCaptureStart(device);
            short[] buffer = new short[Take.RATE / LEVELS];
            while (!stopped && length < samples.length) {
                if (ALC10.alcGetInteger(device, ALC11.ALC_CAPTURE_SAMPLES) < buffer.length) {
                    Thread.sleep(4);
                    continue;
                }
                ALC11.alcCaptureSamples(device, buffer, buffer.length);
                add(buffer);
            }
            ALC11.alcCaptureStop(device);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException | UnsatisfiedLinkError e) {
            VoidRecord.LOGGER.error("Could not use the microphone", e);
            failed = true;
        } finally {
            if (device != 0) ALC11.alcCaptureCloseDevice(device);
        }
    }

    private void add(short[] buffer) {
        float boost = PersonalOptions.boost / 100f, peak = 0;
        int start = endless ? 0 : length;
        for (int i = 0; i < buffer.length; i++) {
            float s = Math.clamp(buffer[i] / 32768f * boost, -1f, 1f);
            samples[start + i] = s;
            peak = Math.max(peak, Math.abs(s));
        }
        level = peak;
        if (endless) return;
        levels[start / buffer.length] = peak;
        length = start + buffer.length;
    }

    void stop() {
        stopped = true;
        if (current != this) return;
        current = null;
        mutedUntil = Util.getMillis() + MUTE_AFTER;
        setQuiet(false);
    }

    boolean failed() { return failed; }

    boolean isFull() { return !endless && length >= samples.length; }

    float level() { return level; }

    float seconds() { return length / (float) Take.RATE; }

    float maxSeconds() { return samples.length / (float) Take.RATE; }

    /** How loud every part so far was. */
    float[] levels() { return Arrays.copyOf(levels, length / (Take.RATE / LEVELS)); }

    Pcm result() { return new Pcm(Take.RATE, Arrays.copyOf(samples, length)); }
}
