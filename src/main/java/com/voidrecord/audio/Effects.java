package com.voidrecord.audio;

/**
 * @param pitch in semitones, which also makes it shorter or longer, like a tape
 * @param volume in percent of the original sound. It has to be applied after everything else, when the recording is made as loud as the original.
 */
public record Effects(int pitch, int volume, boolean reverse, boolean echo) {
    public static final Effects NONE = new Effects(0, 100, false, false);
    public static final int MAX_PITCH = 12, MIN_VOLUME = 10, MAX_VOLUME = 200;

    public Effects withPitch(int pitch) { return new Effects(pitch, volume, reverse, echo); }
    public Effects withVolume(int volume) { return new Effects(pitch, volume, reverse, echo); }
    public Effects withReverse(boolean reverse) { return new Effects(pitch, volume, reverse, echo); }
    public Effects withEcho(boolean echo) { return new Effects(pitch, volume, reverse, echo); }

    /** Everything except for the volume. */
    public Pcm apply(Pcm in) {
        float[] s = in.samples();
        if (pitch != 0 && s.length > 0) s = Pcm.stretch(s, Math.pow(2, pitch / 12.0));
        if (reverse) {
            float[] r = new float[s.length];
            for (int i = 0; i < s.length; i++) r[i] = s[s.length - 1 - i];
            s = r;
        }
        if (echo) {
            int delay = in.rate() * 17 / 100;
            float[] e = new float[s.length + delay * 3];
            for (int n = 0; n <= 3; n++)
                for (int i = 0; i < s.length; i++) e[i + n * delay] += s[i] * (float) Math.pow(0.45, n);
            s = e;
        }
        return s == in.samples() ? in : new Pcm(in.rate(), s);
    }
}
