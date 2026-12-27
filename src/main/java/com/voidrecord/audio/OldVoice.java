package com.voidrecord.audio;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A recording that was made with Sound Mimic.
 * @param action what the player did, like "sound:minecraft:entity.pig.ambient" or "attack:minecraft:pig"
 * @param sounds the sounds of the game it belongs to
 */
public record OldVoice(String action, String player, List<String> sounds, Pcm pcm) {
    private static final int MAGIC = 0x534D5631;

    /** Was it made for exactly this sound? */
    public boolean isOnlyFor(String sound) { return action.equals("sound:" + sound); }

    public static OldVoice read(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) throw new IOException("Not a recording");
            String action = in.readUTF(), player = in.readUTF();
            int count = in.readInt();
            if (count < 0 || count > 4096) throw new IOException("Broken list of sounds");
            List<String> sounds = new ArrayList<>();
            for (int i = 0; i < count; i++) sounds.add(in.readUTF());
            int rate = in.readInt(), bytes = in.readInt();
            if (rate < 8000 || rate > 96000 || bytes < 2 || bytes > rate * 2 * 120) throw new IOException("Broken sound");
            byte[] data = in.readNBytes(bytes);
            if (data.length != bytes) throw new IOException("The end is missing");
            short[] samples = new short[bytes / 2];
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
            return new OldVoice(action, player, List.copyOf(sounds), Pcm.of(rate, samples));
        }
    }
}
