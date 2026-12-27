package com.voidrecord.client;

import net.minecraft.resources.Identifier;

/** Added to the sound engine of the game. */
public interface RestartsSounds {
    /** Loops that are playing right now keep their old file until they start again. */
    void voidrecord$restart(Identifier key);
}
