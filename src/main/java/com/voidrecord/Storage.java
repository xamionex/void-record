package com.voidrecord;

import com.voidrecord.audio.Effect;
import com.voidrecord.audio.Effects;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import com.voidrecord.audio.Wav;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** The folder "voidrecord" of a world: a wav file for every sound, a list of who made them, and the options. */
final class Storage {
    static final String FOLDER = "voidrecord";
    private static final String ALLOWED_EFFECTS = "allowed_effects";

    /** Sounds that got another name in newer versions of Minecraft, so recordings from older worlds are still heard. */
    private static final Map<Identifier, Identifier> RENAMED = Map.of(
            Identifier.withDefaultNamespace("entity.leash_knot.place"), Identifier.withDefaultNamespace("item.lead.tied"),
            Identifier.withDefaultNamespace("entity.leash_knot.break"), Identifier.withDefaultNamespace("item.lead.break"));

    private final Path dir;

    /** @param dir the folder itself, which can also be the one of another world */
    Storage(Path dir) { this.dir = dir; }

    private Path optionsFile() { return dir.resolve("options.properties"); }

    private Properties readOptions() {
        Properties saved = new Properties();
        Path file = optionsFile();
        if (!Files.exists(file)) return saved;
        try (var in = Files.newBufferedReader(file)) {
            saved.load(in);
        } catch (IOException | IllegalArgumentException e) {
            VoidRecord.LOGGER.warn("Could not read {}", file, e);
        }
        return saved;
    }

    Set<Effect.Kind> loadAllowedEffects() {
        String names = readOptions().getProperty(ALLOWED_EFFECTS);
        return names == null ? Effect.allowedByDefault() : Effect.kinds(List.of(names.trim().split("\\s*,\\s*")));
    }

    int[] loadOptions() {
        int[] values = RecordOption.defaults();
        Properties saved = readOptions();
        for (RecordOption o : RecordOption.values()) {
            try {
                values[o.ordinal()] = o.clamp(Integer.parseInt(saved.getProperty(o.id(), String.valueOf(o.byDefault)).trim()));
            } catch (NumberFormatException e) {
                VoidRecord.LOGGER.warn("{} in {} is not a number", o.id(), optionsFile());
            }
        }
        return values;
    }

    void saveOptions(int[] values, Set<Effect.Kind> allowedEffects) {
        Properties saved = new Properties();
        for (RecordOption o : RecordOption.values()) saved.setProperty(o.id(), String.valueOf(values[o.ordinal()]));
        saved.setProperty(ALLOWED_EFFECTS, String.join(",", allowedEffects.stream().map(Enum::name).sorted().toList()));
        try {
            Files.createDirectories(dir);
            try (var out = Files.newBufferedWriter(optionsFile())) {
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
        return i < 0 || !name.endsWith(".wav") ? null : parseKey(name.substring(0, i) + ":" + name.substring(i + 2, name.length() - 4).replace('~', '/'));
    }

    private static Identifier parseKey(String s) {
        Identifier key = Identifier.tryParse(s);
        return key == null || BuiltInRegistries.SOUND_EVENT.containsKey(key) ? key : RENAMED.getOrDefault(key, key);
    }

    /** All recordings, without reading them. */
    Map<Identifier, Path> files() {
        Map<Identifier, Path> out = new LinkedHashMap<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                Identifier key = keyFromFile(name);
                if (key == null) continue;
                // one with an older name was recorded before
                if (name.equals(fileName(key))) out.put(key, file);
                else out.putIfAbsent(key, file);
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.error("Could not list recordings in {}", dir, e);
        }
        return out;
    }

    /** Fills both in the order they were recorded, with the newest last. */
    void load(Map<Identifier, Take> takes, Map<Identifier, Voice> voices) {
        load(files(), takes, voices, new ArrayList<>());
        VoidRecord.LOGGER.info("Void Record: loaded {} recordings", takes.size());
    }

    /** @param broken gets the names of files that can't be read */
    void load(Map<Identifier, Path> files, Map<Identifier, Take> takes, Map<Identifier, Voice> voices, List<String> broken) {
        Map<Identifier, Voice> known = loadVoices();
        files.forEach((key, file) -> {
            try {
                Take take = Take.of(Wav.read(file));
                if (!take.isValid()) throw new IOException("It is empty");
                takes.put(key, take);
                voices.put(key, known.getOrDefault(key, new Voice("", Voice.UNSCORED)));
            } catch (IOException | RuntimeException e) {
                VoidRecord.LOGGER.warn("Could not read recording {}", file, e);
                broken.add(file.getFileName().toString());
            }
        });
        for (Identifier key : known.keySet()) {
            if (!takes.containsKey(key)) continue;
            takes.put(key, takes.remove(key));
            voices.put(key, voices.remove(key));
        }
    }

    /** In the order they were recorded. Later lines replace earlier ones for the same sound. */
    private Map<Identifier, Voice> loadVoices() {
        Map<Identifier, Voice> known = new LinkedHashMap<>();
        Path file = dir.resolve("voices.txt");
        if (!Files.exists(file)) return known;
        try {
            for (String line : Files.readAllLines(file)) {
                String[] parts = line.split("\t");
                Identifier key = parts.length == 3 ? parseKey(parts[0]) : null;
                if (key == null) continue;
                try {
                    Voice voice = new Voice(parts[1], Float.parseFloat(parts[2]));
                    known.remove(key);
                    known.put(key, voice);
                } catch (NumberFormatException ignored) {}
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.warn("Could not read {}", file, e);
        }
        return known;
    }

    /** Only those that aren't played as they were recorded. Versions before 1.4.0 had them in another file. */
    Map<Identifier, Tuning> loadTunings() {
        Path file = dir.resolve("effects.txt"), old = dir.resolve("tunings.txt");
        return Files.exists(file) ? loadTunings(file, false) : loadTunings(old, true);
    }

    private static Map<Identifier, Tuning> loadTunings(Path file, boolean old) {
        Map<Identifier, Tuning> out = new LinkedHashMap<>();
        if (!Files.exists(file)) return out;
        try {
            for (String line : Files.readAllLines(file)) {
                String[] parts = line.split("\t", -1);
                Identifier key = parts.length >= 3 ? parseKey(parts[0]) : null;
                if (key == null) continue;
                try {
                    out.put(key, old ? Tuning.old(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), parts.length > 3 && parts[3].equals("steady"))
                            : new Tuning(Effects.parse(parts[2]), parts[1].equals("steady")));
                } catch (NumberFormatException ignored) {}
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.warn("Could not read {}", file, e);
        }
        return out;
    }

    void saveTunings(Map<Identifier, Tuning> tunings) {
        List<String> lines = new ArrayList<>();
        tunings.forEach((key, t) -> lines.add(key + "\t" + (t.steady() ? "steady" : "normal") + "\t" + t.effects()));
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve("effects.txt"), lines);
        } catch (IOException e) {
            VoidRecord.LOGGER.error("Could not save the sound settings", e);
        }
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
