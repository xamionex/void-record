package com.voidrecord.audio;

import java.util.Arrays;

/** Cuts off everything before and after the sound someone made, and takes out noise like buzzing. */
public final class Cleaner {
    public enum Mode { NOISE_AND_TRIM, TRIM, OFF }

    private static final int FFT = 1024, HOP = FFT / 4;
    /** Below this there's nothing to hear, no matter how quiet the rest is. */
    private static final float SILENCE = 0.004f;
    /** How loud something that never changes has to be to count as a sound. */
    private static final float STEADY = 0.04f;
    /** Noises this short are clicks of the mouse, unless something else is close to them. */
    private static final float CLICK = 0.045f;
    /** How long a pause inside of the sound can be before both sides count as separate noises. */
    private static final float GAP = 0.09f;

    private Cleaner() {}

    /** @return the finished sound, or null if there was nothing to hear */
    public static Pcm clean(Pcm in, Mode mode) {
        if (mode == Mode.OFF) return in.peak() < SILENCE ? null : in;
        if (in.samples().length < in.rate() / 50) return null;
        Pcm sound = highPass(in);
        boolean[] active = findSound(sound);
        if (active == null) return null;
        if (mode == Mode.NOISE_AND_TRIM) sound = denoise(sound, active);
        int block = block(sound), first = 0, last = active.length - 1;
        while (!active[first]) first++;
        while (!active[last]) last--;
        int rate = sound.rate();
        Pcm cut = sound.slice(first * block - rate / 60, (last + 1) * block + rate / 16);
        return fade(cut);
    }

    private static int block(Pcm in) { return in.rate() / 100; }

    /** Removes everything too low for a voice, twice, because the hum of power lines is strong. */
    private static Pcm highPass(Pcm in) {
        float[] out = in.samples().clone();
        double w = 2 * Math.PI * 75 / in.rate(), alpha = Math.sin(w) / Math.sqrt(2), cos = Math.cos(w), a0 = 1 + alpha;
        double b0 = (1 + cos) / 2 / a0, b1 = -(1 + cos) / a0, a1 = -2 * cos / a0, a2 = (1 - alpha) / a0;
        for (int pass = 0; pass < 2; pass++) {
            double x1 = out.length > 0 ? out[0] : 0, x2 = x1, y1 = 0, y2 = 0;
            for (int i = 0; i < out.length; i++) {
                double x = out[i], y = b0 * x + b1 * x1 + b0 * x2 - a1 * y1 - a2 * y2;
                x2 = x1;
                x1 = x;
                y2 = y1;
                y1 = y;
                out[i] = (float) y;
            }
        }
        return new Pcm(in.rate(), out);
    }

    static float[] loudness(Pcm in, int block) {
        float[] out = new float[Math.max(1, in.samples().length / block)];
        for (int i = 0; i < out.length; i++) {
            double sum = 0;
            int end = Math.min((i + 1) * block, in.samples().length);
            for (int j = i * block; j < end; j++) sum += in.samples()[j] * in.samples()[j];
            out[i] = (float) Math.sqrt(sum / block);
        }
        return out;
    }

    /** Which hundredths of a second belong to the sound. Null if none do. */
    private static boolean[] findSound(Pcm in) {
        float[] loud = loudness(in, block(in));
        float[] sorted = loud.clone();
        Arrays.sort(sorted);
        // some microphones send nothing at all while it's quiet, which says nothing about the background
        int first = 0;
        while (first < sorted.length - 1 && sorted[first] < 0.0005f) first++;
        float floor = sorted[first + (sorted.length - first) / 8], peak = sorted[sorted.length - 1 - sorted.length / 100];
        if (peak < SILENCE) return null;
        if (sorted.length - first > 30 && peak < floor * 1.6f) {
            // it never changes, so it's either the background or something steady like a fuse, which is louder
            if (peak < STEADY) return null;
            boolean[] all = new boolean[loud.length];
            for (int i = 0; i < loud.length; i++) all[i] = loud[i] >= floor * 0.5f;
            return all;
        }
        // someone who starts right away and never pauses has no quiet parts, so the limit can't get too close to the sound
        float start = Math.max(SILENCE, Math.min(floor * 3.2f, peak * 0.3f)), stay = Math.max(SILENCE * 0.7f, Math.min(floor * 2f, start));
        boolean[] active = new boolean[loud.length];
        for (int i = 0; i < loud.length; i++) {
            if (loud[i] < start) continue;
            for (int j = i; j >= 0 && !active[j] && loud[j] >= stay; j--) active[j] = true;
            for (int j = i + 1; j < loud.length && loud[j] >= stay; j++) active[j] = true;
        }
        removeClicks(active, loud);
        for (boolean a : active) if (a) return active;
        return null;
    }

    /** Clicking Record and Stop makes a noise too. It's short, and far away from the rest. */
    private static void removeClicks(boolean[] active, float[] loud) {
        int gap = Math.round(GAP * 100), click = Math.round(CLICK * 100);
        double total = 0;
        for (int i = 0; i < loud.length; i++) if (active[i]) total += loud[i] * loud[i];
        for (int i = 0; i < active.length; i++) {
            if (!active[i]) continue;
            int end = i, quiet = 0, count = 0;
            double energy = 0;
            for (int j = i; j < active.length && quiet <= gap; j++) {
                quiet = active[j] ? 0 : quiet + 1;
                if (!active[j]) continue;
                end = j;
                count++;
                energy += loud[j] * loud[j];
            }
            boolean atEdge = i < 25 || end > active.length - 25;
            if (count <= click && energy < total * (atEdge ? 0.5 : 0.04)) Arrays.fill(active, i, end + 1, false);
            i = end;
        }
    }

    /** Learns what the background sounds like from the parts without the sound, and takes that out everywhere. */
    private static Pcm denoise(Pcm in, boolean[] active) {
        float[] samples = in.samples();
        int block = block(in), frames = (samples.length + FFT) / HOP + 1;
        Fft fft = new Fft(FFT);
        float[][] re = new float[frames][FFT], im = new float[frames][FFT];
        float[] noise = new float[FFT / 2 + 1];
        int quiet = 0;
        for (int f = 0; f < frames; f++) {
            int start = f * HOP - FFT + HOP;
            for (int i = 0; i < FFT; i++) if (start + i >= 0 && start + i < samples.length) re[f][i] = samples[start + i] * fft.window[i];
            fft.forward(re[f], im[f]);
            if (start < 0 || start + FFT > samples.length || touches(active, start / block, (start + FFT) / block)) continue;
            for (int k = 0; k < noise.length; k++) noise[k] += power(re[f], im[f], k);
            quiet++;
        }
        if (quiet < 4) return in;
        for (int k = 0; k < noise.length; k++) noise[k] /= quiet;
        float[] out = new float[samples.length], gain = new float[noise.length], before = new float[noise.length];
        Arrays.fill(before, 1);
        for (int f = 0; f < frames; f++) {
            for (int k = 0; k < gain.length; k++) {
                float p = power(re[f], im[f], k), g = (float) Math.sqrt(Math.max(0, 1 - 2.5f * noise[k] / Math.max(p, 1e-12f)));
                // changing too quickly sounds like water
                gain[k] = Math.max(0.05f, Math.max(g, before[k] * 0.55f));
            }
            for (int k = 0; k < gain.length; k++) {
                float g = (gain[Math.max(0, k - 1)] + 2 * gain[k] + gain[Math.min(gain.length - 1, k + 1)]) / 4;
                re[f][k] *= g;
                im[f][k] *= g;
                if (k > 0 && k < FFT / 2) {
                    re[f][FFT - k] *= g;
                    im[f][FFT - k] *= g;
                }
            }
            System.arraycopy(gain, 0, before, 0, gain.length);
            fft.inverse(re[f], im[f]);
            int start = f * HOP - FFT + HOP;
            // four windows overlap everywhere, and their squares add up to 1.5
            for (int i = 0; i < FFT; i++) if (start + i >= 0 && start + i < out.length) out[start + i] += re[f][i] * fft.window[i] / 1.5f;
        }
        return new Pcm(in.rate(), out);
    }

    private static boolean touches(boolean[] active, int from, int to) {
        for (int i = Math.max(0, from); i <= to && i < active.length; i++) if (active[i]) return true;
        return false;
    }

    private static float power(float[] re, float[] im, int k) { return re[k] * re[k] + im[k] * im[k]; }

    private static Pcm fade(Pcm in) {
        float[] s = in.samples();
        int start = Math.min(s.length / 4, in.rate() / 200), end = Math.min(s.length / 3, in.rate() / 25);
        for (int i = 0; i < start; i++) s[i] *= i / (float) start;
        for (int i = 0; i < end; i++) s[s.length - 1 - i] *= i / (float) end;
        return in;
    }

    /** Loudness of the parts that can be heard, without the pauses. */
    public static float level(Pcm in) {
        float[] loud = loudness(in, block(in));
        float peak = 0;
        for (float l : loud) peak = Math.max(peak, l);
        double sum = 0;
        int n = 0;
        for (float l : loud) if (l > peak * 0.1f) {
            sum += l * l;
            n++;
        }
        return n == 0 ? 0 : (float) Math.sqrt(sum / n);
    }

    /** Makes a sound this loud. Short peaks get rounded off instead of making everything else quiet. */
    public static Pcm normalize(Pcm in, float level) {
        float now = level(in);
        if (now < 1e-5f) return in;
        float gain = Math.min(level / now, 40);
        float[] out = new float[in.samples().length];
        for (int i = 0; i < out.length; i++) {
            float s = in.samples()[i] * gain, a = Math.abs(s);
            out[i] = a <= 0.7f ? s : Math.copySign(0.7f + 0.28f * (float) Math.tanh((a - 0.7f) / 0.28f), s);
        }
        return new Pcm(in.rate(), out);
    }
}
