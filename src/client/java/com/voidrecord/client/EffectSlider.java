package com.voidrecord.client;

import com.voidrecord.audio.Effect;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Changes a setting of an effect, in steps. */
final class EffectSlider extends AbstractSliderButton {
    private final int min, max, step;
    private final IntFunction<String> label;
    private final IntConsumer change;
    private int current;

    private EffectSlider(int x, int y, int width, int min, int max, int step, int current, IntFunction<String> label, IntConsumer change) {
        super(x, y, width, 16, Component.empty(), (current - min) / (double) (max - min));
        this.min = min;
        this.max = max;
        this.step = step;
        this.current = current;
        this.label = label;
        this.change = change;
        updateMessage();
    }

    static EffectSlider setting(int width, Effect.Setting setting, int current, IntConsumer change) {
        return new EffectSlider(0, 0, width, setting.min(), setting.max(), setting.step(), current, setting::label, change);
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
