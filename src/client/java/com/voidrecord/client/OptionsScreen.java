package com.voidrecord.client;

import com.voidrecord.RecordOption;
import com.voidrecord.audio.Cleaner;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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

/** The options of this player, and below them the ones of the world. Everyone can look at those, but only the host and operators can change them. */
public class OptionsScreen extends OptionsSubScreen {
    private Microphone test;
    private Button testButton;

    public OptionsScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("options.voidrecord.title"));
    }

    @Override
    protected void addTitle() { Tabs.add(layout, lastScreen, Tabs.Tab.OPTIONS, width); }

    private static Component text(String id) { return Component.translatable("options.voidrecord." + id); }

    private void add(AbstractWidget widget, String id) {
        widget.setTooltip(Tooltip.create(text(id + ".description")));
        list.addBig(widget);
    }

    private void addSwitch(String id, boolean value, boolean active, Consumer<Boolean> change) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(value).create(0, 0, 310, 20, text(id), (b, v) -> change.accept(v));
        button.active = active;
        add(button, id);
    }

    private void addNumber(String id, int value, int min, int max, int step, boolean active, IntFunction<Component> label, IntConsumer change) {
        NumberSlider slider = new NumberSlider(text(id), value, min, max, step, label, change);
        slider.active = active;
        add(slider, id);
    }

    @Override
    protected void addOptions() {
        list.addHeader(text("personal"));
        addMicrophones();
        testButton = new LevelButton();
        add(testButton, "test");
        addNumber("boost", PersonalOptions.boost, 25, 400, 25, true, v -> Component.literal(v + "%"), v -> PersonalOptions.boost = v);
        CycleButton<Cleaner.Mode> cleaning = CycleButton.<Cleaner.Mode>builder(m -> text("cleaning." + m.name().toLowerCase(Locale.ROOT)), PersonalOptions.cleaning)
                .withValues(Cleaner.Mode.values()).create(0, 0, 310, 20, text("cleaning"), (b, v) -> PersonalOptions.cleaning = v);
        add(cleaning, "cleaning");
        addSwitch("mute_voice_chat", PersonalOptions.muteVoiceChat, FabricLoader.getInstance().isModLoaded("voicechat"), v -> PersonalOptions.muteVoiceChat = v);
        addSwitch("quiet_game", PersonalOptions.quietGame, true, v -> PersonalOptions.quietGame = v);
        addSwitch("countdown", PersonalOptions.countdown, true, v -> PersonalOptions.countdown = v);

        boolean active = ClientOptions.isActive(), canChange = ClientOptions.editable();
        list.addHeader(text(canChange ? "everyone" : active ? "host_only" : "no_world"));
        if (!active) return;
        for (RecordOption o : RecordOption.values()) {
            if (o == RecordOption.GAME_EFFECTS || o == RecordOption.TOGGLE_GAME_EFFECTS) continue; // see EffectOptionsScreen
            String id = o.id();
            boolean editable = canChange && ClientOptions.isKnown(o);
            if (o == RecordOption.ASK_WHEN) {
                CycleButton<Integer> button = CycleButton.<Integer>builder(v -> text(id + "." + v), ClientOptions.get(o)).withValues(List.of(0, 1, 2))
                        .create(0, 0, 310, 20, text(id), (b, v) -> ClientOptions.change(o, v));
                button.active = editable;
                add(button, id);
            } else if (o.isSwitch) {
                addSwitch(id, ClientOptions.is(o), editable, v -> ClientOptions.change(o, v ? 1 : 0));
            } else {
                addNumber(id, ClientOptions.get(o), o.min, o.max, o.step, editable,
                        v -> v == 0 ? text(id + ".zero") : Component.translatable("options.voidrecord." + id + ".value", v), v -> ClientOptions.change(o, v));
            }
        }
    }

    private void addMicrophones() {
        List<String> devices = new ArrayList<>(List.of(""));
        devices.addAll(Microphone.devices());
        if (!devices.contains(PersonalOptions.microphone)) devices.add(PersonalOptions.microphone);
        CycleButton<String> button = CycleButton.<String>builder(
                        d -> d.isEmpty() ? text("microphone.default") : Component.literal(d.replace("OpenAL Soft on ", "")), PersonalOptions.microphone)
                .withValues(devices).create(0, 0, 310, 20, text("microphone"), (b, v) -> {
                    PersonalOptions.microphone = v;
                    if (test != null) test = Microphone.test(); // listens to the new one
                });
        add(button, "microphone");
    }

    private void stopTest() {
        if (test != null) test.stop();
        test = null;
    }

    @Override
    public void removed() {
        stopTest();
        PersonalOptions.save();
        super.removed();
    }

    /** Shows how loud the microphone is while it's on. */
    private class LevelButton extends Button.Plain {
        private float shown;

        LevelButton() {
            super(0, 0, 310, 20, text("test"), b -> {
                if (test == null) test = Microphone.test();
                else stopTest();
            }, DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor ctx) {
            setMessage(text(test == null ? "test" : test.failed() ? "test.failed" : "test.on"));
            super.extractContents(ctx);
            if (test == null || test.failed()) return;
            shown = Math.max(test.level(), shown * 0.93f);
            int full = getWidth() - 8, loud = Math.round(shown * full);
            ctx.fill(getX() + 4, getY() + 15, getX() + 4 + full, getY() + 17, 0xFF000000);
            ctx.fill(getX() + 4, getY() + 15, getX() + 4 + loud, getY() + 17, shown > 0.95f ? 0xFFFF5555 : shown > 0.1f ? 0xFF55FF55 : 0xFFFFFF55);
        }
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
