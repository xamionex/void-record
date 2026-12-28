package com.voidrecord;

import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * Who recorded a sound, and how well it matched.
 * @param score in percent, or IMPORTED or UNSCORED
 */
public record Voice(String player, float score) {
    public static final float IMPORTED = -1, UNSCORED = -2;

    public boolean isImported() { return score == IMPORTED; }

    /** Did this player make it? Nobody knows for sure who made the ones from Sound Mimic, so those count for everyone. */
    public boolean isBy(String name) { return player.isEmpty() || isImported() || player.equals(name); }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(player, 64);
        buf.writeFloat(score);
    }

    public static Voice read(RegistryFriendlyByteBuf buf) { return new Voice(buf.readUtf(64), buf.readFloat()); }
}
