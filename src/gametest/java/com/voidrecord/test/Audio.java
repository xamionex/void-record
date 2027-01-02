package com.voidrecord.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import com.voidrecord.audio.Pcm;
import com.voidrecord.audio.Wav;

/** The fake microphone and speaker of audio.sh. */
final class Audio {
    static final Path FOLDER = Path.of(System.getProperty("java.io.tmpdir"), "void-record-sounds");

    private Audio() {
    }

    static Process start(String... command) {
        String session = System.getenv("XDG_RUNTIME_DIR");
        // without audio.sh, this would play on the real speakers and record the real microphone
        if (session == null || session.startsWith("/run/")) throw new AssertionError("This test needs the fake microphone and speaker, see audio.sh");

        try {
            return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** The microphone hears this. */
    static void say(Pcm pcm) {
        try {
            Files.createDirectories(FOLDER);
            Path file = Files.createTempFile(FOLDER, "say", ".wav");
            Wav.write(file, pcm.rate(), pcm.toShorts());
            start("paplay", "--device=feed", file.toString());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** A second of buzzing, the sound with buzzing in it, and another second of buzzing. */
    static Pcm inBuzz(Pcm sound) {
        int second = sound.rate();
        float[] out = new float[sound.samples().length + 2 * second];
        Random random = new Random(1);

        for (int i = 0; i < out.length; i++) {
            out[i] = (float) (0.012 * Math.signum(Math.sin(2 * Math.PI * 50 * i / second)) + 0.003 * random.nextGaussian());
        }

        for (int i = 0; i < sound.samples().length; i++) {
            out[second + i] += sound.samples()[i] * 0.8f;
        }

        return new Pcm(second, out);
    }

    /** Listens to the speaker for as long as this takes. @return the loudest sample */
    static float loudest(Runnable during) {
        try {
            Files.createDirectories(FOLDER);
            Path file = Files.createTempFile(FOLDER, "heard", ".raw");
            Process recorder = start("parecord", "--latency-msec=30", "--device=speaker.monitor", "--raw", "--format=s16le", "--rate=32000", "--channels=1", file.toString());
            Thread.sleep(400);
            during.run();
            Thread.sleep(900);
            recorder.destroy();
            recorder.waitFor();
            short[] samples = new short[(int) (Files.size(file) / 2)];
            java.nio.ByteBuffer.wrap(Files.readAllBytes(file)).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
            return samples.length < 8000 ? -1 : Pcm.of(32000, samples).peak();
        } catch (IOException | InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}
