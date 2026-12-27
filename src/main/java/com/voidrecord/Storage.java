package com.voidrecord;

import com.voidrecord.audio.Take;
import com.voidrecord.audio.Wav;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** The folder "voidrecord" of a world: a wav file for every sound, a list of who made them, and the options. */
final class Storage {
    private final Path dir;

    Storage(Path world) { dir = world.resolve("voidrecord"); }

    int[] loadOptions() {
        int[] values = RecordOption.defaults();
        Path file = dir.resolve("options.properties");
        if (!Files.exists(file)) return values;
        Properties saved = new Properties();
        try (var in = Files.newBufferedReader(file)) {
            saved.load(in);
        } catch (IOException | IllegalArgumentException e) {
            VoidRecord.LOGGER.warn("Could not read {}", file, e);
        }
        for (RecordOption o : RecordOption.values()) {
            try {
                values[o.ordinal()] = o.clamp(Integer.parseInt(saved.getProperty(o.id(), String.valueOf(o.byDefault)).trim()));
            } catch (NumberFormatException e) {
                VoidRecord.LOGGER.warn("{} in {} is not a number", o.id(), file);
            }
        }
        return values;
    }

    void saveOptions(int[] values) {
        Properties saved = new Properties();
        for (RecordOption o : RecordOption.values()) saved.setProperty(o.id(), String.valueOf(values[o.ordinal()]));
        try {
            Files.createDirectories(dir);
            try (var out = Files.newBufferedWriter(dir.resolve("options.properties"))) {
                saved.store(out, "Void Record options of this world");
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.error("Could not save the options", e);
        }
    }

    private static String fileName(Identifier key) {
        return key.getNamespace() + "__" + key.getPath().replace('/', '~') + ".wav";
    }

    private static Identifier keyFromFile(String name) {
        int i = name.indexOf("__");
        return i < 0 || !name.endsWith(".wav") ? null
                : Identifier.tryParse(name.substring(0, i) + ":" + name.substring(i + 2, name.length() - 4).replace('~', '/'));
    }

    void load(Map<Identifier, Take> takes, Map<Identifier, Voice> voices) {
        if (!Files.isDirectory(dir)) return;
        Map<Identifier, Voice> known = loadVoices();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.sorted().toList()) {
                Identifier key = keyFromFile(file.getFileName().toString());
                if (key == null) continue;
                try {
                    Take take = Take.of(Wav.read(file));
                    if (!take.isValid()) throw new IOException("It is empty");
                    takes.put(key, take);
                    voices.put(key, known.getOrDefault(key, new Voice("", Voice.UNSCORED)));
                } catch (IOException | RuntimeException e) {
                    VoidRecord.LOGGER.warn("Could not read recording {}", file, e);
                }
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.error("Could not list recordings in {}", dir, e);
        }
        VoidRecord.LOGGER.info("Void Record: loaded {} recordings", takes.size());
    }

    /** Later lines replace earlier ones for the same sound. */
    private Map<Identifier, Voice> loadVoices() {
        Map<Identifier, Voice> known = new HashMap<>();
        Path file = dir.resolve("voices.txt");
        if (!Files.exists(file)) return known;
        try {
            for (String line : Files.readAllLines(file)) {
                String[] parts = line.split("\t");
                Identifier key = parts.length == 3 ? Identifier.tryParse(parts[0]) : null;
                if (key == null) continue;
                try {
                    known.put(key, new Voice(parts[1], Float.parseFloat(parts[2])));
                } catch (NumberFormatException ignored) {}
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.warn("Could not read {}", file, e);
        }
        return known;
    }

    void save(Identifier key, Voice voice, Take take) {
        try {
            Files.createDirectories(dir);
            Wav.write(dir.resolve(fileName(key)), take.rate(), take.decode());
            Files.writeString(dir.resolve("voices.txt"), key + "\t" + voice.player().replaceAll("\\s", " ") + "\t" + voice.score() + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            VoidRecord.LOGGER.error("Could not save recording {}", key, e);
        }
    }
}
