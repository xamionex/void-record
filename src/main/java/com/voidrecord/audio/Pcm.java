package com.voidrecord.audio;

/** A mono sound, with samples from -1 to 1. Nothing changes the samples after it was made. */
public record Pcm(int rate, float[] samples) {
    public float seconds() { return samples.length / (float) rate; }

    public float peak() {
        float peak = 0;
        for (float s : samples) peak = Math.max(peak, Math.abs(s));
        return peak;
    }

    public Pcm slice(int from, int to) {
        int start = Math.clamp(from, 0, samples.length), end = Math.clamp(to, start, samples.length);
        float[] out = new float[end - start];
        System.arraycopy(samples, start, out, 0, out.length);
        return new Pcm(rate, out);
    }

    public Pcm limit(float seconds) {
        int max = (int) (seconds * rate);
        return samples.length <= max ? this : slice(0, max);
    }

    public Pcm resample(int newRate) {
        if (newRate == rate || samples.length == 0) return new Pcm(newRate, samples);
        return new Pcm(newRate, stretch(samples, rate / (double) newRate));
    }

    /** Plays through the samples in steps of this size. Averages them for bigger steps, or high tones would turn into other ones. */
    static float[] stretch(float[] in, double step) {
        float[] out = new float[Math.max(1, (int) (in.length / step))];
        for (int i = 0; i < out.length; i++) {
            double at = i * step;
            if (step <= 1) {
                int a = (int) at;
                float next = in[Math.min(a + 1, in.length - 1)];
                out[i] = (float) (in[a] + (next - in[a]) * (at - a));
                continue;
            }
            int from = (int) at, to = Math.clamp((int) Math.ceil(at + step), from + 1, in.length);
            float sum = 0;
            for (int j = from; j < to; j++) sum += in[j];
            out[i] = sum / (to - from);
        }
        return out;
    }

    public short[] toShorts() {
        short[] out = new short[samples.length];
        for (int i = 0; i < out.length; i++) out[i] = (short) Math.round(Math.clamp(samples[i], -1f, 1f) * 32767);
        return out;
    }

    public static Pcm of(int rate, short[] in) {
        float[] out = new float[in.length];
        for (int i = 0; i < out.length; i++) out[i] = in[i] / 32768f;
        return new Pcm(rate, out);
    }
}
