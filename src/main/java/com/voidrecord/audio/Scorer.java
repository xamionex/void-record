package com.voidrecord.audio;

/** Compares how two sounds change over time: how loud they are and which tones they have. */
public final class Scorer {
    private static final int RATE = 16000, FFT = 512, BANDS = 24, MAX_FRAMES = 260;
    /** Voices are higher or lower than what they imitate, so the tones can be moved by this many bands. */
    private static final int MAX_SHIFT = 4;

    private Scorer() {}

    /** What's left of a sound for comparing it. */
    private record Shape(float[] loud, float[][] tones, float seconds) {}

    /** @return from 0 to 100 */
    public static float score(Pcm original, Pcm take) {
        Shape a = shape(original), b = shape(take);
        if (a == null || b == null) return 0;
        float best = Float.MAX_VALUE;
        for (int shift = -MAX_SHIFT; shift <= MAX_SHIFT; shift++) best = Math.min(best, distance(a, b, shift) + 0.012f * Math.abs(shift));
        float length = Math.min(a.seconds, b.seconds) / Math.max(a.seconds, b.seconds);
        double closeness = Math.max(0, 1 - best / 0.42);
        return (float) (100 * closeness * Math.pow(length, 0.3));
    }

    private static Shape shape(Pcm in) {
        Pcm pcm = in.resample(RATE);
        float[] loudness = Cleaner.loudness(pcm, RATE / 100);
        float peak = 0;
        for (float l : loudness) peak = Math.max(peak, l);
        if (peak < 1e-4f) return null;
        int first = 0, last = loudness.length - 1;
        while (loudness[first] < peak * 0.02f) first++;
        while (loudness[last] < peak * 0.02f) last--;
        pcm = pcm.slice(first * RATE / 100, (last + 1) * RATE / 100);
        float[] s = pcm.samples();
        int hop = Math.max(RATE / 100, s.length / MAX_FRAMES), frames = Math.max(3, s.length / hop);
        Fft fft = new Fft(FFT);
        float[][] tones = new float[frames][BANDS];
        float[] loud = new float[frames], re = new float[FFT], im = new float[FFT];
        float max = 0;
        for (int f = 0; f < frames; f++) {
            float[] bands = tones[f];
            // long sounds have big steps, so several pieces are needed to not miss anything in between
            int parts = Math.max(1, hop / (FFT / 2));
            for (int p = 0; p < parts; p++) {
                int start = f * hop + (2 * p + 1) * hop / (2 * parts) - FFT / 2;
                for (int i = 0; i < FFT; i++) {
                    int at = start + i;
                    re[i] = at >= 0 && at < s.length ? s[at] * fft.window[i] : 0;
                    im[i] = 0;
                }
                fft.forward(re, im);
                for (int k = 2; k < FFT / 2; k++) {
                    float power = re[k] * re[k] + im[k] * im[k];
                    float at = band(k * RATE / (float) FFT);
                    int low = (int) at;
                    if (low < BANDS) bands[low] += power * (1 - (at - low));
                    if (low + 1 < BANDS) bands[low + 1] += power * (at - low);
                }
            }
            for (float b : bands) loud[f] += b;
            max = Math.max(max, loud[f]);
        }
        for (int f = 0; f < frames; f++) {
            float strongest = 1e-12f;
            for (float b : tones[f]) strongest = Math.max(strongest, b);
            for (int k = 0; k < BANDS; k++) tones[f][k] = Math.max(0, 1 + decibels(tones[f][k] / strongest) / 40);
            loud[f] = Math.max(0, 1 + decibels(loud[f] / max) / 40);
        }
        return new Shape(loud, tones, pcm.seconds());
    }

    private static float decibels(float power) { return (float) (10 * Math.log10(power + 1e-12)); }

    /** Bands are as wide as the ear hears them: the same number of them for low and for high tones. */
    private static float band(float hertz) {
        double low = mel(60), high = mel(7800);
        return (float) Math.max(0, (mel(hertz) - low) / (high - low) * (BANDS - 1));
    }

    private static double mel(double hertz) { return Math.log1p(hertz / 700); }

    /** Lines both up, so being a bit too early or too late somewhere is fine. */
    private static float distance(Shape a, Shape b, int shift) {
        int n = a.loud.length, m = b.loud.length;
        float[] cost = new float[m + 1], before = new float[m + 1];
        java.util.Arrays.fill(before, Float.MAX_VALUE / 4);
        before[0] = 0;
        float weightA = 1f / n, weightB = 1f / m;
        int slack = Math.max(3, m / 6);
        for (int i = 1; i <= n; i++) {
            java.util.Arrays.fill(cost, Float.MAX_VALUE / 4);
            int middle = i * m / n;
            for (int j = Math.max(1, middle - slack); j <= Math.min(m, middle + slack); j++) {
                float d = difference(a, i - 1, b, j - 1, shift);
                cost[j] = Math.min(before[j - 1] + d * (weightA + weightB), Math.min(before[j] + (d + 0.03f) * weightA, cost[j - 1] + (d + 0.03f) * weightB));
            }
            float[] t = before;
            before = cost;
            cost = t;
        }
        return before[m] / 2;
    }

    private static float difference(Shape a, int i, Shape b, int j, int shift) {
        float loud = Math.abs(a.loud[i] - b.loud[j]), tones = 0;
        int n = 0;
        for (int k = Math.max(0, -shift); k < BANDS && k + shift < BANDS; k++) {
            tones += Math.abs(a.tones[i][k] - b.tones[j][k + shift]);
            n++;
        }
        // nobody hears which tones the quiet parts have
        return 0.5f * loud + 0.8f * tones / n * Math.max(a.loud[i], b.loud[j]);
    }
}
