package com.voidrecord.client.compat;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/** A sound that isn't in any list of the game and comes from nowhere. */
public abstract class OwnSound extends SimpleSoundInstance {
    protected OwnSound(Identifier key, SoundSource source, float volume, float pitch) {
        super(key, source, volume, pitch, SoundInstance.createUnseededRandom(), false, 0, Attenuation.NONE, 0, 0, 0, true);
    }

    /** Has to set the sound. */
    protected abstract void choose();

    //? if >=26.4 {
    @Override
    public boolean resolveAndSelectSound(SoundManager manager) {
        choose();
        soundEvent = new WeighedSoundEvents(null);
        return true;
    }
    //?} else {
    /*@Override
    public WeighedSoundEvents /^? if >=26.3 {^//^getOrResolve^//^?} else {^/resolve/^?}^/(SoundManager manager) {
        choose();
        return new WeighedSoundEvents(Identifier.withDefaultNamespace("none"), null);
    }
    *///?}
}
