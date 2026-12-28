package com.voidrecord.client;

import com.voidrecord.RecordOption;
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
        boolean available = ClientTakes.canBeSteady(), allowed = ClientOptions.is(RecordOption.TOGGLE_GAME_EFFECTS);
        active = available && allowed;
        setTooltip(Tooltip.create(Component.translatable("voidrecord.game_effects." + (!available ? "unavailable" : allowed ? "description" : "same_for_all"))));
        refresh();
    }

    private void refresh() { setMessage(Component.translatable(ClientTakes.isSteady(steady.getAsBoolean()) ? "voidrecord.game_effects.off" : "voidrecord.game_effects.on")); }
}
