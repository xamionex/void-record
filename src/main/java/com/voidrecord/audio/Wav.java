package com.voidrecord.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Recordings are saved as normal 16 bit wav files, so any program can open them. */
public final class Wav {
    private Wav() {}

    /** Writes to another file first, so a crash can't leave half a recording. */
    public static void write(Path file, int rate, short[] samples) throws IOException {
        int bytes = samples.length * 2;
        ByteBuffer out = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN);
        out.put(ascii("RIFF")).putInt(36 + bytes).put(ascii("WAVEfmt ")).putInt(16);
        out.putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        out.put(ascii("data")).putInt(bytes);
        for (short s : samples) out.putShort(s);
        Path unfinished = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(unfinished, out.array());
        Files.move(unfinished, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Reads 16 bit wav files with any number of channels, in case someone edited or replaced one. */
    public static Pcm read(Path file) throws IOException {
        ByteBuffer in = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        if (in.remaining() < 12 || in.getInt(0) != 0x46464952 || in.getInt(8) != 0x45564157) throw new IOException("Not a wav file");
        in.position(12);
        int channels = 0, rate = 0;
        while (in.remaining() >= 8) {
            int id = in.getInt(), size = in.getInt(), start = in.position();
            if (size < 0) throw new IOException("Broken wav file");
            if (id == 0x20746D66 && size >= 16 && in.remaining() >= 16) {
                int format = in.getShort(start) & 0xFFFF;
                channels = in.getShort(start + 2);
                rate = in.getInt(start + 4);
                if (format != 1 && format != 0xFFFE || in.getShort(start + 14) != 16) throw new IOException("Only 16 bit wav files work");
            } else if (id == 0x61746164) {
                if (channels < 1 || rate < 1) throw new IOException("Broken wav file");
                float[] out = new float[Math.min(size, in.remaining()) / 2 / channels];
                for (int i = 0; i < out.length; i++)
                    for (int c = 0; c < channels; c++) out[i] += in.getShort() / 32768f / channels;
                return new Pcm(rate, out);
            }
            // chunks have an even size
            in.position((int) Math.min(in.limit(), (long) start + size + (size & 1)));
        }
        throw new IOException("No sound in this wav file");
    }

    private static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }
}
