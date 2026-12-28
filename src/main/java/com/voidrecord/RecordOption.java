package com.voidrecord;

import java.util.Locale;

/** What the host can choose for a world. These aren't game rules, because Fabric turns away players without the mod when there are any new ones. */
public enum RecordOption {
    REQUIRED_MATCH(40, 0, 100, 5),
    ASK_WHEN(0, 0, 2, 1),
    NEAR_DISTANCE(16, 4, 48, 2),
    BREAK_SECONDS(5, 0, 120, 5),
    INVULNERABLE_WHILE_RECORDING(1),
    SILENCE_UNRECORDED(1),
    INCLUDE_MUSIC_AND_MENUS(0),
    // players and servers with other versions go by the order, so new ones have to be last
    VOICE_ALL_MOB_NOISES(0),
    /** Only clients know which sounds those are, because servers have no sound files. */
    SOUNDS_WITHOUT_ORIGINAL(0),
    ONLY_OWN_DO_OVERS(1),
    /** Whether the game changes the pitch of recordings. This and the next one have a menu of their own, together with the allowed effects. */
    GAME_EFFECTS(1),
    /** Whether each recording can have its own setting for that. */
    TOGGLE_GAME_EFFECTS(0);

    /** The values of ASK_WHEN. */
    public static final int NEAR = 0, IN_VIEW = 1, OWN_ACTIONS = 2;

    public final int byDefault, min, max, step;
    public final boolean isSwitch;

    RecordOption(int byDefault, int min, int max, int step) {
        this.byDefault = byDefault;
        this.min = min;
        this.max = max;
        this.step = step;
        this.isSwitch = false;
    }

    RecordOption(int byDefault) {
        this.byDefault = byDefault;
        this.min = 0;
        this.max = 1;
        this.step = 1;
        this.isSwitch = true;
    }

    public int clamp(int value) { return Math.clamp(value, min, max); }

    /** Used in commands, translations and the settings file. */
    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static int[] defaults() {
        int[] values = new int[values().length];
        for (RecordOption o : values()) values[o.ordinal()] = o.byDefault;
        return values;
    }
}
