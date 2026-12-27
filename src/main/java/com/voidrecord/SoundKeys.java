package com.voidrecord;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Set;

/** Which sounds can be recorded, and what they're called. */
public final class SoundKeys {
    /** These only say what makes the sound, which is clear from the rest of the name. */
    private static final Set<String> GROUPS = Set.of("entity", "block", "item", "event");

    /** Sounds that many different things share, or that aren't from a mob. */
    private static final Set<String> NOT_MOBS = Set.of("player", "generic", "hostile");

    private SoundKeys() {}

    public static boolean isValid(Identifier key) {
        return BuiltInRegistries.SOUND_EVENT.containsKey(key) && !key.getPath().contains("intentionally_empty");
    }

    /** Music, discs and buttons of menus. There's an option for them. */
    public static boolean isMusicOrMenu(Identifier key) {
        String path = key.getPath();
        return path.startsWith("music.") || path.startsWith("music_disc.") || path.startsWith("ui.");
    }

    /** All sounds of the mob that makes this one, or none if it isn't from a mob. Only mobs can be hurt and die, unlike minecarts and paintings. */
    public static List<Identifier> ofSameMob(Identifier key) {
        String[] parts = key.getPath().split("\\.");
        if (parts.length < 3 || !parts[0].equals("entity") || NOT_MOBS.contains(parts[1])) return List.of();
        String mob = "entity." + parts[1] + ".";
        List<Identifier> all = BuiltInRegistries.SOUND_EVENT.keySet().stream()
                .filter(k -> k.getNamespace().equals(key.getNamespace()) && k.getPath().startsWith(mob) && isValid(k)).sorted().toList();
        return all.stream().anyMatch(k -> k.getPath().startsWith(mob + "death") || k.getPath().startsWith(mob + "hurt")) ? all : List.of();
    }

    /** "entity.pig.ambient" is called "Pig Ambient". */
    public static String displayName(Identifier key) {
        String[] parts = key.getPath().split("[./]");
        StringBuilder name = new StringBuilder();
        for (int i = parts.length > 1 && GROUPS.contains(parts[0]) ? 1 : 0; i < parts.length; i++)
            for (String word : parts[i].split("_"))
                if (!word.isEmpty()) name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
        return name.toString();
    }
}
