package com.voidrecord.client.style;

import com.voidrecord.client.PersonalOptions;

/** The only part of this package that isn't the same in both mods. */
final class StyleHome {
    static final String MOD = "voidrecord";
    /** The options of the other mod. */
    static final String OTHER_FILE = "paintedvoid.properties";

    private StyleHome() {}

    static void save() { PersonalOptions.save(); }
}
