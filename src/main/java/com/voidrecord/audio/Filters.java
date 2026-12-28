package com.voidrecord.audio;

import java.util.Arrays;
import java.util.Random;

/** What the effects do to the samples. Everything returns new ones. */
final class Filters {
    private static final double TURN = Math.PI * 2;

    private Filters() {}

    private static float at(float[] s, int i) { return i < 0 || i >= s.length ? 0 : s[i]; }

    private static float at(float[] s, double i) {
        int a = (int) Math.floor(i);
        return at(s, a) + (at(s, a + 1) - at(s, a)) * (float) (i - a);
    }

    private static float peak(float[] s) {
        float peak = 0;
        for (float f : s) peak = Math.max(peak, Math.abs(f));
        return peak;
    }

    private static float[] mix(float[] dry, float[] wet, float strength) {
        float[] out = new float[dry.length];
        for (int i = 0; i < out.length; i++) out[i] = dry[i] + (wet[i] - dry[i]) * strength;
        return out;
    }

    static float[] add(float[] in, float[] other, float volume) {
        float[] out = Arrays.copyOf(in, Math.max(in.length, other.length));
        for (int i = 0; i < other.length; i++) out[i] += other[i] * volume;
        return out;
    }

    /** Takes out high tones, or low ones, a bit more with every round. */
    private static float[] pass(float[] in, int rate, double tone, boolean high, int rounds) {
        double w = TURN * Math.min(tone, rate * 0.45) / rate, cos = Math.cos(w), alpha = Math.sin(w) / Math.sqrt(2), a0 = 1 + alpha;
        double b1 = (high ? -(1 + cos) : 1 - cos) / a0, b0 = Math.abs(b1) / 2, a1 = -2 * cos / a0, a2 = (1 - alpha) / a0;
        float[] out = in.clone();
        for (int round = 0; round < rounds; round++) {
            double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
            for (int i = 0; i < out.length; i++) {
                double x = out[i], y = b0 * x + b1 * x1 + b0 * x2 - a1 * y1 - a2 * y2;
                x2 = x1;
                x1 = x;
                y2 = y1;
                y1 = y;
                out[i] = (float) y;
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- rooms

    static float[] echo(float[] in, int delay, float volume, int repeats) {
        float[] out = Arrays.copyOf(in, in.length + delay * repeats);
        float loud = 1;
        for (int n = 1; n <= repeats; n++) {
            loud *= volume;
            for (int i = 0; i < in.length; i++) out[i + n * delay] += in[i] * loud;
        }
        return out;
    }

    /** Many echoes that are too close to each other to hear them apart. */
    static float[] reverb(float[] in, int rate, float size, float volume) {
        double seconds = 0.4 + size * 2.6;
        float[] dry = Arrays.copyOf(in, in.length + (int) (rate * seconds * 0.7)), wet = new float[dry.length];
        for (double ms : new double[]{29.7, 37.1, 41.1, 43.7}) {
            int delay = (int) (rate * ms * (0.5 + size) / 1000);
            float back = (float) Math.pow(10, -3.0 * delay / rate / seconds);
            float[] line = new float[dry.length];
            for (int i = 0; i < line.length; i++) {
                line[i] = dry[i] + at(line, i - delay) * back;
                wet[i] += at(line, i - delay) / 3;
            }
        }
        for (double ms : new double[]{5, 1.7}) {
            int delay = (int) (rate * ms / 1000);
            float[] before = wet;
            wet = new float[before.length];
            for (int i = 0; i < wet.length; i++) wet[i] = -0.7f * before[i] + at(before, i - delay) + 0.7f * at(wet, i - delay);
        }
        return add(dry, wet, volume);
    }

    static float[] muffle(float[] in, int rate, float strength) { return pass(in, rate, 6000 * Math.pow(0.04, strength), false, 2); }

    static float[] bass(float[] in, int rate, float strength) { return add(in, pass(in, rate, 180, false, 1), strength * 8); }

    // ---------------------------------------------------------------- voices

    /** Another pitch in semitones, as long as before. */
    static float[] shift(float[] in, int rate, int pitch) {
        if (pitch == 0) return in.clone();
        double step = Math.pow(2, pitch / 12.0);
        return Arrays.copyOf(Pcm.stretch(stretchTime(in, rate, step), step), in.length);
    }

    /** Lets short pieces overlap more or less than before. Each one starts where it fits best to the one before, or it would sound rough. */
    static float[] stretchTime(float[] in, int rate, double factor) {
        if (Math.abs(factor - 1) < 0.001) return in.clone();
        int hop = rate / 50, window = hop * 2, search = rate / 100;
        float[] out = new float[Math.max(1, (int) Math.round(in.length * factor))];
        for (int start = 0, before = 0; start < out.length; start += hop) {
            int from = 0;
            if (start > 0) {
                int wanted = (int) (start / factor);
                double best = Double.NEGATIVE_INFINITY;
                for (int offset = -search; offset <= search; offset += 4) {
                    double same = 0, power = 1e-6;
                    for (int j = 0; j < window; j += 4) {
                        float s = at(in, wanted + offset + j);
                        same += s * at(in, before + hop + j);
                        power += s * s;
                    }
                    same /= Math.sqrt(power);
                    if (same <= best) continue;
                    best = same;
                    from = wanted + offset;
                }
            }
            for (int j = 0; j < window && start + j < out.length; j++) {
                float loud = start == 0 && j < hop ? 1 : (float) (0.5 - 0.5 * Math.cos(TURN * j / window));
                out[start + j] += at(in, from + j) * loud;
            }
            before = from;
        }
        return out;
    }

    static float[] crowd(float[] in, int rate, int voices, float spread) {
        float[] out = in.clone();
        Random random = new Random(7); // the same crowd every time
        for (int n = 1; n < voices; n++) {
            float[] voice = Pcm.stretch(in, Math.pow(2, (random.nextFloat() * 8 - 4) * spread / 12));
            int delay = (int) (rate * 0.25f * spread * random.nextFloat());
            float[] later = new float[delay + voice.length];
            System.arraycopy(voice, 0, later, delay, voice.length);
            out = add(out, later, 0.8f);
        }
        return out;
    }

    static float[] ring(float[] in, int rate, int tone, float strength) {
        float[] wet = new float[in.length];
        for (int i = 0; i < wet.length; i++) wet[i] = in[i] * (float) Math.sin(TURN * tone * i / rate) * 1.4f;
        return mix(in, wet, strength);
    }

    // ---------------------------------------------------------------- bad quality

    static float[] crush(float[] in, int rate, float strength) {
        float peak = Math.max(1e-6f, peak(in)), steps = (float) Math.pow(2, 6 - strength * 5);
        int hold = Math.max(1, Math.round(rate / 32000f * (1 + strength * 15)));
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) out[i] = Math.round(in[i - i % hold] / peak * steps) / steps * peak;
        return out;
    }

    static float[] distort(float[] in, float strength) {
        float peak = Math.max(1e-6f, peak(in)), drive = 1 + strength * strength * 60;
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) out[i] = (float) (Math.tanh(in[i] / peak * drive) / Math.tanh(drive)) * peak;
        return out;
    }

    static float[] radio(float[] in, int rate, float strength, float noise) {
        float[] thin = distort(pass(pass(in, rate, 500, true, 2), rate, 2800, false, 2), 0.35f), hiss = new float[in.length];
        Random random = new Random(3);
        for (int i = 0; i < hiss.length; i++) hiss[i] = (random.nextFloat() * 2 - 1) * (random.nextInt(900) == 0 ? 4 : 1);
        return add(mix(in, thin, strength), pass(hiss, rate, 900, true, 1), noise * 0.4f * peak(in));
    }

    // ---------------------------------------------------------------- movement

    static float[] wobble(float[] in, int rate, int speed, float strength) {
        // the same strength sounds the same at every speed
        double depth = strength * 0.25 * rate / (TURN * speed);
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) out[i] = at(in, i + depth * Math.sin(TURN * speed * i / rate));
        return out;
    }

    static float[] tremble(float[] in, int rate, int speed, float strength) {
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) out[i] = in[i] * (float) (1 - strength * (0.5 - 0.5 * Math.cos(TURN * speed * i / rate)));
        return out;
    }

    static float[] tape(float[] in, int pitch) { return Pcm.stretch(in, Math.pow(2, pitch / 12.0)); }

    static float[] slide(float[] in, int start, int end) {
        float[] out = new float[in.length * 2 + 1]; // an octave lower is twice as long
        int length = 0;
        for (double i = 0; i < in.length && length < out.length; i += Math.pow(2, (start + (end - start) * i / in.length) / 12)) out[length++] = at(in, i);
        return Arrays.copyOf(out, length);
    }

    // ---------------------------------------------------------------- pieces

    static float[] reverse(float[] in) {
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) out[i] = in[in.length - 1 - i];
        return out;
    }

    static float[] stutter(float[] in, int rate, int length, int repeats) {
        int piece = Math.min(length, in.length), edge = Math.max(1, Math.min(rate / 500, piece / 2));
        float[] out = new float[piece * repeats + in.length];
        for (int n = 0; n < repeats; n++)
            for (int i = 0; i < piece; i++) out[n * piece + i] = in[i] * Math.min(1, Math.min(i, piece - 1 - i) / (float) edge); // or it clicks
        System.arraycopy(in, 0, out, piece * repeats, in.length);
        return out;
    }

    static float[] repeat(float[] in, int rate, int times, int gap) {
        float[] out = new float[(int) Math.min((long) (in.length + gap) * times - gap, (long) rate * Take.MAX_SECONDS)];
        for (int n = 0; n < times; n++) {
            int from = n * (in.length + gap);
            if (from < out.length) System.arraycopy(in, 0, out, from, Math.min(in.length, out.length - from));
        }
        return out;
    }

    static float[] fade(float[] in, float start, float end) {
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) {
            float at = (i + 0.5f) / out.length;
            out[i] = in[i] * Math.min(1, start == 0 ? 1 : at / start) * Math.min(1, end == 0 ? 1 : (1 - at) / end);
        }
        return out;
    }

    /** Always leaves a bit. */
    static float[] cut(float[] in, int rate, float start, float end) {
        int least = Math.min(in.length, rate / 20), from = Math.min((int) (in.length * start), in.length - least);
        return Arrays.copyOfRange(in, from, Math.max(from + least, in.length - (int) (in.length * end)));
    }
}
