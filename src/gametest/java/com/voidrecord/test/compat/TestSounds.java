package com.voidrecord.test.compat;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;

/** What the tests need from the sounds of the game that works differently in other versions. */
public final class TestSounds {
    private TestSounds() {}

    /** The game does this before it plays a sound. */
    public static void choose(SoundInstance sound, SoundManager manager) {
        //? if >=26.4 {
        sound.resolveAndSelectSound(manager);
        //?} else if >=26.3 {
        /*sound.getOrResolve(manager);
        *///?} else
        /*sound.resolve(manager);*/
    }
}
