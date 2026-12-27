package com.voidrecord;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.Set;

/** Which sounds can be recorded, and what they're called. */
public final class SoundKeys {
    /** These only say what makes the sound, which is clear from the rest of the name. */
    private static final Set<String> GROUPS = Set.of("entity", "block", "item", "event");

    private SoundKeys() {}

    public static boolean isValid(Identifier key) {
        return BuiltInRegistries.SOUND_EVENT.containsKey(key) && !key.getPath().contains("intentionally_empty");
    }

    /** Music, discs and buttons of menus. There's an option for them. */
    public static boolean isMusicOrMenu(Identifier key) {
        String path = key.getPath();
        return path.startsWith("music.") || path.startsWith("music_disc.") || path.startsWith("ui.");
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
