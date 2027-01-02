package com.voidrecord.client;

import com.voidrecord.client.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Added to the sound engine of the game. */
public interface RestartsSounds {
    static RestartsSounds engine() { return (RestartsSounds) ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).getSoundEngine(); }

    /** Loops that are playing right now keep their old file until they start again. */
    void voidrecord$restart(Identifier key);

    /** Tells everything that's playing how loud it is now. The game's own way stops what's silent in older versions, so that it never comes back. */
    void voidrecord$refreshVolumes();
}
