package com.voidrecord.client;

import com.voidrecord.RecordOption;
import com.voidrecord.audio.Effect;
import com.voidrecord.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.server.permissions.Permissions;

import java.util.EnumSet;
import java.util.Set;

/** The options that the host of this world chose. */
public final class ClientOptions {
    private static int[] values = RecordOption.defaults();
    private static int known;
    private static boolean editable, active;
    /** Everything on servers with an older version. */
    private static Set<Effect.Kind> allowedEffects = EnumSet.allOf(Effect.Kind.class);

    private ClientOptions() {}

    /** Does the server have the mod too? Without it all sounds stay normal. */
    public static boolean isActive() { return active; }

    public static int get(RecordOption option) { return values[option.ordinal()]; }

    /** Servers with an older version don't know the newest options. */
    static boolean isKnown(RecordOption option) { return option.ordinal() < known; }

    public static boolean is(RecordOption option) { return get(option) != 0; }

    /** Players can become operators after they joined, which the game itself keeps track of. */
    static boolean editable() {
        var player = Minecraft.getInstance().player;
        return active && (editable || player != null && player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
    }

    static void accept(Payloads.Options options) {
        // a server with another version could have more or fewer of them, and doesn't do what it doesn't know. Only game effects were there before their options
        for (RecordOption o : RecordOption.values())
            values[o.ordinal()] = o.ordinal() < options.values().length ? o.clamp(options.values()[o.ordinal()]) : o == RecordOption.GAME_EFFECTS || o == RecordOption.TOGGLE_GAME_EFFECTS ? 1 : 0;
        known = options.values().length;
        editable = options.editable();
        active = true;
    }

    /** Shows it straight away, because the host may only hear about it once the game isn't paused any more. */
    static void change(RecordOption option, int value) {
        if (get(option) == value) return;
        values[option.ordinal()] = value;
        ClientPlayNetworking.send(new Payloads.SetOption(option, value));
    }

    static Set<Effect.Kind> allowedEffects() { return allowedEffects; }

    static boolean canAllowEffects() { return editable() && ClientPlayNetworking.canSend(Payloads.AllowedEffects.ID); }

    static void acceptAllowedEffects(Set<Effect.Kind> kinds) { allowedEffects = kinds; }

    static void allowEffects(Set<Effect.Kind> kinds) {
        allowedEffects = kinds;
        ClientPlayNetworking.send(new Payloads.AllowedEffects(kinds));
    }

    static void reset() {
        allowedEffects = EnumSet.allOf(Effect.Kind.class);
        values = RecordOption.defaults();
        known = 0;
        editable = false;
        active = false;
    }
}
