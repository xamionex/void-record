package com.voidrecord.client;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.client.compat.Graphics;
import com.voidrecord.client.compat.ModScreen;
import com.voidrecord.RecordOption;
import com.voidrecord.SoundKeys;
import com.voidrecord.audio.Effects;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Changes the effects of a finished recording, and whether the game changes its pitch too. */
public class SoundSettingsScreen extends ModScreen {
    private static final int WIDTH = 204, HALF = 100, TITLE = 32, BUTTONS = 76;

    private final Screen parent;
    private final Identifier key;
    private final EffectsPanel panel;
    private Tuning tuning;
    private int top;

    /** @param parent where the list of sounds goes back to */
    SoundSettingsScreen(Screen parent, Identifier key) {
        super(Component.translatable("voidrecord.sound_settings"));
        this.parent = parent;
        this.key = key;
        this.tuning = ClientTakes.tuning(key);
        this.panel = new EffectsPanel(tuning.effects().list(), list -> tuning = tuning.withEffects(new Effects(list)));
    }

    static boolean isAvailable(Identifier key) { return ClientTakes.take(key) != null && ClientTakes.canHaveEffects(); }

    @Override
    protected void init() {
        int x = (width - WIDTH) / 2, right = x + WIDTH - HALF, space = height - TITLE - BUTTONS, size = Math.min(space, 240);
        top = TITLE + (space - size) / 2;
        int y = top + size + 6;
        panel.show(x, top, WIDTH, top + size, this::addRenderableWidget);
        addRenderableWidget(new GameEffectsButton(x, y, WIDTH, () -> tuning.steady(), v -> tuning = tuning.withSteady(v)));
        addRenderableWidget(Button.builder(Component.literal("Play"), b -> play()).bounds(x, y + 20, HALF, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            tuning = Tuning.NONE.withSteady(!ClientOptions.is(RecordOption.GAME_EFFECTS));
            panel.set(List.of());
            rebuildWidgets();
        }).bounds(right, y + 20, HALF, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> done()).bounds(x, y + 44, HALF, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(right, y + 44, HALF, 20).build());
    }

    private void play() {
        Take take = ClientTakes.take(key);
        if (take != null) Playback.play(key, take, tuning);
    }

    private void done() {
        if (!tuning.equals(ClientTakes.tuning(key)) && isAvailable(key)) ClientTakes.change(key, tuning);
        onClose();
    }

    @Override
    protected void draw(Graphics ctx) {
        super.draw(ctx);
        int y = top - 26;
        ctx.centeredText(font, title.copy().append(": ").append(Component.literal(SoundKeys.displayName(key)).withStyle(ChatFormatting.YELLOW)), width / 2, y, 0xFFFFFFFF);
        ctx.centeredText(font, Component.translatable("voidrecord.sound_settings.everyone").withStyle(ChatFormatting.GRAY), width / 2, y + 12, 0xFFFFFFFF);
    }

    @Override
    public void removed() { Playback.stop(); }

    @Override
    public void onClose() { ClientCompat.open(new DoOverScreen(parent)); }
}
