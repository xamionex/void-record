package com.voidrecord.client;

import com.voidrecord.RecordOption;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The options of this player, and below them the ones of the world. Everyone can look at those, but only the host and operators can change them. */
public class OptionsScreen extends PersonalScreen {
    public OptionsScreen(Screen parent) {
        super(parent, Component.translatable("options.voidrecord.title"));
    }

    @Override
    protected void addTitle() { Tabs.add(layout, lastScreen, Tabs.Tab.OPTIONS, width); }

    @Override
    protected void addOptions() {
        list.addHeader(text("personal"));
        addPersonalOptions();
        add(Button.builder(text("setup"), b -> minecraft.gui.setScreen(new SetupScreen(new OptionsScreen(lastScreen)))).width(310).build(), "setup");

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
}
