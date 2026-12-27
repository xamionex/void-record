package com.voidrecord.client;

import com.voidrecord.SoundKeys;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import com.voidrecord.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Changes the pitch and volume of a finished recording. */
public class SoundSettingsScreen extends Screen {
    private static final int WIDTH = 204, HALF = 100;

    private final Screen parent;
    private final Identifier key;
    private Tuning tuning;

    /** @param parent where the list of sounds goes back to */
    SoundSettingsScreen(Screen parent, Identifier key) {
        super(Component.translatable("voidrecord.sound_settings"));
        this.parent = parent;
        this.key = key;
        this.tuning = ClientTakes.tuning(key);
    }

    static boolean isAvailable(Identifier key) { return ClientTakes.take(key) != null && ClientPlayNetworking.canSend(Payloads.SetTuning.ID); }

    @Override
    protected void init() {
        int x = (width - WIDTH) / 2, right = x + WIDTH - HALF, y = height / 2 - 40;
        addRenderableWidget(EffectSlider.pitch(x, y, WIDTH, tuning.pitch(), v -> tuning = new Tuning(v, tuning.volume())));
        addRenderableWidget(EffectSlider.volume(x, y + 20, WIDTH, tuning.volume(), "100% is as loud as it was recorded.", v -> tuning = new Tuning(tuning.pitch(), v)));
        addRenderableWidget(Button.builder(Component.literal("Play"), b -> play()).bounds(x, y + 40, HALF, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            tuning = Tuning.NONE;
            rebuildWidgets(); // puts the sliders back
        }).bounds(right, y + 40, HALF, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> done()).bounds(x, y + 72, HALF, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(right, y + 72, HALF, 20).build());
    }

    private void play() {
        Take take = ClientTakes.take(key);
        if (take != null) Playback.play(tuning.apply(take.toPcm()));
    }

    private void done() {
        if (!tuning.equals(ClientTakes.tuning(key)) && isAvailable(key)) {
            ClientPlayNetworking.send(new Payloads.SetTuning(key, tuning));
            // this pauses the game, so the answer of the server may take a while
            ClientTakes.tune(key, tuning);
        }
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) {
        super.extractRenderState(ctx);
        int y = height / 2 - 72;
        ctx.centeredText(font, title.copy().append(": ").append(Component.literal(SoundKeys.displayName(key)).withStyle(ChatFormatting.YELLOW)), width / 2, y, 0xFFFFFFFF);
        ctx.centeredText(font, Component.translatable("voidrecord.sound_settings.everyone").withStyle(ChatFormatting.GRAY), width / 2, y + 12, 0xFFFFFFFF);
    }

    @Override
    public void removed() { Playback.stop(); }

    @Override
    public void onClose() { minecraft.gui.setScreen(new DoOverScreen(parent)); }
}
