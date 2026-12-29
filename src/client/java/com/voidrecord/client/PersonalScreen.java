package com.voidrecord.client;

import com.voidrecord.audio.Cleaner;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** A list with the options that are only for this player, and a test of the microphone. */
abstract class PersonalScreen extends OptionsSubScreen {
    private final MicrophoneTest test = new MicrophoneTest();

    PersonalScreen(Screen parent, Component title) {
        super(parent, Minecraft.getInstance().options, title);
    }

    static Component text(String id) { return Component.translatable("options.voidrecord." + id); }

    final void add(AbstractWidget widget, String id) {
        widget.setTooltip(Tooltip.create(text(id + ".description")));
        list.addBig(widget);
    }

    final void addSwitch(String id, boolean value, boolean active, Consumer<Boolean> change) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(value).create(0, 0, 310, 20, text(id), (b, v) -> change.accept(v));
        button.active = active;
        add(button, id);
    }

    final void addNumber(String id, int value, int min, int max, int step, boolean active, IntFunction<Component> label, IntConsumer change) {
        NumberSlider slider = new NumberSlider(text(id), value, min, max, step, label, change);
        slider.active = active;
        add(slider, id);
    }

    final void addPersonalOptions() {
        addMicrophones();
        list.addSmall(test.recordButton(), test.playButton());
        addNumber("boost", PersonalOptions.boost, 25, 400, 25, true, v -> Component.literal(v + "%"), v -> PersonalOptions.boost = v);
        CycleButton<Cleaner.Mode> cleaning = CycleButton.<Cleaner.Mode>builder(m -> text("cleaning." + m.name().toLowerCase(Locale.ROOT)), PersonalOptions.cleaning)
                .withValues(Cleaner.Mode.values()).create(0, 0, 310, 20, text("cleaning"), (b, v) -> PersonalOptions.cleaning = v);
        add(cleaning, "cleaning");
        addSwitch("mute_voice_chat", PersonalOptions.muteVoiceChat, FabricLoader.getInstance().isModLoaded("voicechat"), v -> PersonalOptions.muteVoiceChat = v);
        addSwitch("quiet_game", PersonalOptions.quietGame, true, v -> PersonalOptions.quietGame = v);
        addSwitch("countdown", PersonalOptions.countdown, true, v -> PersonalOptions.countdown = v);
    }

    private void addMicrophones() {
        List<String> devices = new ArrayList<>(List.of(""));
        devices.addAll(Microphone.devices());
        if (!devices.contains(PersonalOptions.microphone)) devices.add(PersonalOptions.microphone);
        CycleButton<String> button = CycleButton.<String>builder(
                        d -> d.isEmpty() ? text("microphone.default") : Component.literal(d.replace("OpenAL Soft on ", "")), PersonalOptions.microphone)
                .withValues(devices).create(0, 0, 310, 20, text("microphone"), (b, v) -> {
                    PersonalOptions.microphone = v;
                    test.onNewMicrophone();
                });
        add(button, "microphone");
    }

    @Override
    public void tick() {
        super.tick();
        test.tick();
    }

    @Override
    public void removed() {
        test.close();
        PersonalOptions.save();
        super.removed();
    }

    private static class NumberSlider extends AbstractSliderButton {
        private final Component name;
        private final int min, max, step;
        private final IntFunction<Component> label;
        private final IntConsumer change;

        NumberSlider(Component name, int value, int min, int max, int step, IntFunction<Component> label, IntConsumer change) {
            super(0, 0, 310, 20, Component.empty(), (value - min) / (double) (max - min));
            this.name = name;
            this.min = min;
            this.max = max;
            this.step = step;
            this.label = label;
            this.change = change;
            updateMessage();
        }

        private int number() { return Math.clamp(min + Math.round(value * (max - min) / step) * step, min, max); }

        @Override
        protected void updateMessage() { setMessage(Component.translatable("options.generic_value", name, label.apply(number()))); }

        @Override
        protected void applyValue() { change.accept(number()); }
    }
}
