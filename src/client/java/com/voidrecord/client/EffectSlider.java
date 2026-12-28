package com.voidrecord.client;

import com.voidrecord.audio.Effect;
import com.voidrecord.audio.Effects;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Changes the pitch or volume of a recording, or a setting of an effect, in steps. */
final class EffectSlider extends AbstractSliderButton {
    private final int min, max, step;
    private final IntFunction<String> label;
    private final IntConsumer change;
    private int current;

    private EffectSlider(int x, int y, int width, int min, int max, int step, int current, String tooltip, IntFunction<String> label, IntConsumer change) {
        super(x, y, width, 16, Component.empty(), (current - min) / (double) (max - min));
        this.min = min;
        this.max = max;
        this.step = step;
        this.current = current;
        this.label = label;
        this.change = change;
        if (tooltip != null) setTooltip(Tooltip.create(Component.literal(tooltip)));
        updateMessage();
    }

    static String signed(int pitch) { return (pitch > 0 ? "+" : "") + pitch; }

    static EffectSlider pitch(int x, int y, int width, int current, IntConsumer change) {
        return new EffectSlider(x, y, width, -Effects.MAX_PITCH, Effects.MAX_PITCH, 1, current, "Higher is also shorter, and lower is longer.", v -> "Pitch: " + signed(v), change);
    }

    static EffectSlider volume(int x, int y, int width, int current, String tooltip, IntConsumer change) {
        return new EffectSlider(x, y, width, Effects.MIN_VOLUME, Effects.MAX_VOLUME, 5, current, tooltip, v -> "Volume: " + v + "%", change);
    }

    static EffectSlider setting(int width, Effect.Setting setting, int current, IntConsumer change) {
        return new EffectSlider(0, 0, width, setting.min(), setting.max(), setting.step(), current, null, setting::label, change);
    }

    private int number() { return min + (int) Math.round(value * (max - min) / step) * step; }

    @Override
    protected void updateMessage() { setMessage(Component.literal(label.apply(number()))); }

    @Override
    protected void applyValue() {
        if (number() == current) return;
        current = number();
        change.accept(current);
    }
}
