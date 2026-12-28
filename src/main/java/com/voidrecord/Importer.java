package com.voidrecord;

import com.voidrecord.audio.Cleaner;
import com.voidrecord.audio.OldVoice;
import com.voidrecord.audio.Pcm;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import com.voidrecord.net.Payloads;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/** Finds recordings of other worlds, and ones that were made with Sound Mimic. It only ever reads them. */
final class Importer {
    /** How loud imported recordings are, because there's no original to compare them with on a server. */
    private static final float LEVEL = 0.12f;

    /** On a server there are no other worlds, so recordings to bring over go in this folder of its world. */
    private static final String IMPORT_FOLDER = "voidrecord_import";

    /** Folders with recordings by the name they are shown with, in that order. */
    private final Map<String, Path> worlds = new LinkedHashMap<>();
    /** The same for recordings of Sound Mimic. */
    private final Map<String, Path> oldWorlds = new LinkedHashMap<>();
    private final String current;

    /** @param withOthers whether to also look at the worlds next to this one */
    Importer(Path world, boolean withOthers) {
        Path root = world.toAbsolutePath().normalize();
        current = root.getFileName().toString();
        add(root, IMPORT_FOLDER);
        if (!withOthers || root.getParent() == null) return;
        try (Stream<Path> others = Files.list(root.getParent())) {
            others.filter(other -> !other.equals(root)).sorted().forEach(other -> add(other, Storage.FOLDER));
        } catch (IOException e) {
            VoidRecord.LOGGER.warn("Could not look for other worlds", e);
        }
    }

    private void add(Path world, String folder) {
        String name = world.getFileName().toString();
        Path recordings = world.resolve(folder), old = world.resolve("soundmimic").resolve("voices");
        if (Files.isDirectory(recordings)) worlds.put(name, recordings);
        if (Files.isDirectory(old)) oldWorlds.put(name + Payloads.Source.SOUND_MIMIC, old);
    }

    record Import(Voice voice, Take take, Tuning tuning) {}

    static final class Result {
        final Map<Identifier, Import> takes = new LinkedHashMap<>();
        final List<String> broken = new ArrayList<>();
    }

    private record Old(OldVoice voice, String file, long time) {}

    private static List<Path> files(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> f.toString().endsWith(".voice")).sorted().toList();
        } catch (IOException e) {
            VoidRecord.LOGGER.warn("Could not read {}", folder, e);
            return List.of();
        }
    }

    /** The best recording for every sound: ones for exactly this sound come first, then the newest. */
    private static Map<Identifier, Old> choose(Path folder, Set<Identifier> taken, List<String> broken) {
        Map<Identifier, Old> best = new LinkedHashMap<>();
        for (Path file : files(folder)) {
            try {
                Old old = new Old(OldVoice.read(file), file.getFileName().toString(), Files.getLastModifiedTime(file).toMillis());
                for (String sound : old.voice.sounds()) {
                    Identifier key = Identifier.tryParse(sound);
                    if (key == null || taken.contains(key) || !SoundKeys.isValid(key)) continue;
                    best.merge(key, old, (a, b) -> {
                        boolean onlyA = a.voice.isOnlyFor(sound), onlyB = b.voice.isOnlyFor(sound);
                        return onlyA != onlyB ? onlyA ? a : b : b.time > a.time ? b : a;
                    });
                }
            } catch (IOException | RuntimeException e) {
                VoidRecord.LOGGER.warn("Could not import {}: {}", file, e.toString());
                broken.add(file.getFileName().toString());
            }
        }
        return best;
    }

    /** Sounds of mods that aren't here can't be played. */
    private static Map<Identifier, Path> missing(Storage storage, Set<Identifier> taken) {
        Map<Identifier, Path> files = storage.files();
        files.keySet().removeIf(key -> taken.contains(key) || !SoundKeys.isValid(key));
        return files;
    }

    List<Payloads.Source> sources(Set<Identifier> taken) {
        List<Payloads.Source> sources = new ArrayList<>();
        worlds.forEach((name, folder) -> {
            Storage storage = new Storage(folder);
            int files = storage.files().size();
            if (files > 0) sources.add(new Payloads.Source(name, name.equals(current), files, missing(storage, taken).size()));
        });
        oldWorlds.forEach((name, folder) -> {
            int files = files(folder).size();
            if (files > 0) sources.add(new Payloads.Source(name, name.equals(current + Payloads.Source.SOUND_MIMIC), files, choose(folder, taken, new ArrayList<>()).size()));
        });
        return sources;
    }

    /**
     * @param world one of the names from sources, so nobody can ask for any other folder
     * @param clean only for recordings of Sound Mimic, because the others were cleaned up when they were made
     */
    Result read(String world, boolean clean, Set<Identifier> taken) {
        Result result = new Result();
        if (worlds.containsKey(world)) {
            Storage storage = new Storage(worlds.get(world));
            Map<Identifier, Take> takes = new LinkedHashMap<>();
            Map<Identifier, Voice> voices = new HashMap<>();
            Map<Identifier, Tuning> tunings = storage.loadTunings();
            storage.load(missing(storage, taken), takes, voices, result.broken);
            takes.forEach((key, take) -> result.takes.put(key, new Import(voices.get(key), take, tunings.getOrDefault(key, Tuning.NONE))));
            return result;
        }
        Path folder = oldWorlds.get(world);
        if (folder == null) return result;
        // one recording often belongs to several sounds
        Map<Old, Optional<Import>> done = new IdentityHashMap<>();
        choose(folder, taken, result.broken).forEach((key, old) -> done.computeIfAbsent(old, o -> {
            Pcm pcm = Cleaner.clean(o.voice.pcm().limit(Take.MAX_SECONDS), clean ? Cleaner.Mode.NOISE_AND_TRIM : Cleaner.Mode.OFF);
            if (pcm == null) {
                result.broken.add(o.file);
                return Optional.empty();
            }
            String player = o.voice.player();
            return Optional.of(new Import(new Voice(player.substring(0, Math.min(64, player.length())), Voice.IMPORTED), Take.of(Cleaner.normalize(pcm, LEVEL)), Tuning.NONE));
        }).ifPresent(made -> result.takes.put(key, made)));
        return result;
    }
}
