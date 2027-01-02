package com.voidrecord.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/** What the sounds of the game call differently in other versions. */
public final class SoundCompat {
    private SoundCompat() {}

    public static Identifier key(SoundInstance instance) {
        //? if >=1.21.11 {
        return instance.getIdentifier();
        //?} else {
        /*return instance.getLocation();
        *///?}
    }

    /** From how far away it can be heard. */
    public static float reach(Sound sound, float volume) {
        //? if >=26.3 {
        return sound.getAttenuationDistance(volume);
        //?} else {
        /*return Math.max(volume, 1) * sound.getAttenuationDistance();
        *///?}
    }

    /** Has the player turned this kind of sound off, or all of them? */
    public static boolean isOff(SoundSource source) {
        Options options = Minecraft.getInstance().options;
        return options.getSoundSourceVolume(source) <= 0 || options.getSoundSourceVolume(SoundSource.MASTER) <= 0;
    }
}
