package com.voidrecord;

import com.voidrecord.audio.Cleaner;
import com.voidrecord.audio.OldVoice;
import com.voidrecord.audio.Pcm;
import com.voidrecord.audio.Take;
import com.voidrecord.net.Payloads;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/** Finds recordings that were made with Sound Mimic. It only ever reads them. */
final class Importer {
    /** How loud imported recordings are, because there's no original to compare them with on a server. */
    private static final float LEVEL = 0.12f;

    /** Worlds by their name, in the order they are shown. */
    private final Map<String, Path> worlds = new LinkedHashMap<>();
    private final String current;

    /** @param withOthers whether to also look at the worlds next to this one */
    Importer(Path world, boolean withOthers) {
        Path root = world.toAbsolutePath().normalize();
        current = root.getFileName().toString();
        add(root);
        if (!withOthers || root.getParent() == null) return;
        try (Stream<Path> others = Files.list(root.getParent())) {
            others.sorted().forEach(this::add);
        } catch (IOException e) {
            VoidRecord.LOGGER.warn("Could not look for other worlds", e);
        }
    }

    private void add(Path world) {
        Path voices = world.resolve("soundmimic").resolve("voices");
        if (Files.isDirectory(voices)) worlds.putIfAbsent(world.getFileName().toString(), voices);
    }

    record Import(Voice voice, Take take) {}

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

    List<Payloads.Source> sources(Set<Identifier> taken) {
        List<Payloads.Source> sources = new ArrayList<>();
        worlds.forEach((name, folder) -> {
            int files = files(folder).size();
            if (files > 0) sources.add(new Payloads.Source(name, name.equals(current), files, choose(folder, taken, new ArrayList<>()).size()));
        });
        return sources;
    }

    /** @param world one of the names from sources, so nobody can ask for any other folder */
    Result read(String world, boolean clean, Set<Identifier> taken) {
        Result result = new Result();
        Path folder = worlds.get(world);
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
            return Optional.of(new Import(new Voice(player.substring(0, Math.min(64, player.length())), Voice.IMPORTED), Take.of(Cleaner.normalize(pcm, LEVEL))));
        }).ifPresent(made -> result.takes.put(key, made)));
        return result;
    }
}
