package com.voidrecord.client;

import com.voidrecord.client.compat.Graphics;
import com.voidrecord.client.compat.Quads;
import com.voidrecord.audio.Pcm;

/** Any number of coloured boxes that count as a single GUI element, because drawing each line of a sound wave on its own would be slow. They're all below whatever is drawn later. */
final class Shapes {
    private final Quads quads;

    Shapes(Graphics ctx) { quads = Quads.start(ctx); }

    void fill(int x0, int y0, int x1, int y1, int color) {
        if (x1 > x0 && y1 > y0) quads.add(x0, y0, color, x0, y1, color, x1, y1, color, x1, y0, color);
    }

    /** The loudest point of every column of pixels. */
    static float[] columns(Pcm pcm, int width) {
        float[] out = new float[Math.max(1, width)], s = pcm.samples();
        for (int x = 0; x < out.length; x++) {
            int end = (int) ((x + 1L) * s.length / out.length);
            for (int i = (int) ((long) x * s.length / out.length); i < end; i++) out[x] = Math.max(out[x], Math.abs(s[i]));
        }
        return out;
    }

    /** @param highlight columns before this are brighter, because they were played already */
    void wave(float[] columns, float scale, int x, int middle, int height, int color, int bright, int highlight) {
        for (int i = 0; i < columns.length; i++) {
            int half = Math.round(Math.min(1, columns[i] * scale) * height / 2f);
            fill(x + i, middle - half, x + i + 1, middle + half + 1, i < highlight ? bright : color);
        }
    }
}
