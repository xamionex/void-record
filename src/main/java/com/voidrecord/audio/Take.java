package com.voidrecord.audio;

/** A finished recording, squeezed to 4 bits per sample (IMA ADPCM) for memory and the network. */
public record Take(int rate, int length, byte[] data) {
    public static final int RATE = 32000;
    public static final int MAX_SECONDS = 15;
    private static final int MIN_RATE = 8000, MAX_RATE = 48000;
    /** Enough for the longest take at the highest rate. */
    public static final int MAX_BYTES = MAX_RATE * MAX_SECONDS / 2 + 1;

    private static final int[] INDEX = {-1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] STEPS = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};

    /** Other players send these, so they can't be trusted. */
    public boolean isValid() {
        return rate >= MIN_RATE && rate <= MAX_RATE && length > 0 && length <= rate * MAX_SECONDS && data.length == (length + 1) / 2;
    }

    public static Take of(Pcm sound) {
        Pcm pcm = sound.rate() < MIN_RATE || sound.rate() > MAX_RATE ? sound.resample(RATE) : sound;
        short[] in = pcm.limit(MAX_SECONDS).toShorts();
        byte[] out = new byte[(in.length + 1) / 2];
        int value = 0, index = 0;
        for (int i = 0; i < in.length; i++) {
            int step = STEPS[index], diff = in[i] - value, code = 0;
            if (diff < 0) {
                code = 8;
                diff = -diff;
            }
            if (diff >= step) { code |= 4; diff -= step; }
            if (diff >= step >> 1) { code |= 2; diff -= step >> 1; }
            if (diff >= step >> 2) code |= 1;
            value = next(value, step, code);
            index = Math.clamp(index + INDEX[code & 7], 0, 88);
            out[i >> 1] |= (byte) (i % 2 == 0 ? code : code << 4);
        }
        return new Take(pcm.rate(), in.length, out);
    }

    public short[] decode() {
        short[] out = new short[length];
        int value = 0, index = 0;
        for (int i = 0; i < length; i++) {
            int code = (i % 2 == 0 ? data[i >> 1] : data[i >> 1] >> 4) & 15;
            value = next(value, STEPS[index], code);
            index = Math.clamp(index + INDEX[code & 7], 0, 88);
            out[i] = (short) value;
        }
        return out;
    }

    public Pcm toPcm() { return Pcm.of(rate, decode()); }

    private static int next(int value, int step, int code) {
        int diff = step >> 3;
        if ((code & 4) != 0) diff += step;
        if ((code & 2) != 0) diff += step >> 1;
        if ((code & 1) != 0) diff += step >> 2;
        return Math.clamp((code & 8) != 0 ? value - diff : value + diff, -32768, 32767);
    }
}
