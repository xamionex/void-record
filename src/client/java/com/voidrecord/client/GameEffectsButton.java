package com.voidrecord.client;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

/** Whether the game may change the pitch of a recording. */
final class GameEffectsButton extends Button.Plain {
    private final BooleanSupplier steady;

    GameEffectsButton(int x, int y, int width, BooleanSupplier steady, BooleanConsumer change) {
        super(x, y, width, 16, Component.empty(), b -> {
            change.accept(!steady.getAsBoolean());
            ((GameEffectsButton) b).refresh();
        }, DEFAULT_NARRATION);
        this.steady = steady;
        // servers with an older version can't save it
        active = ClientTakes.canBeSteady();
        setTooltip(Tooltip.create(Component.translatable(active ? "voidrecord.game_effects.description" : "voidrecord.game_effects.unavailable")));
        refresh();
    }

    private void refresh() { setMessage(Component.translatable(steady.getAsBoolean() ? "voidrecord.game_effects.off" : "voidrecord.game_effects.on")); }
}
