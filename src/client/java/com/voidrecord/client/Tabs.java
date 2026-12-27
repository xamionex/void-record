package com.voidrecord.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The two buttons on top of both menus. */
final class Tabs {
    private Tabs() {}

    /** @param parent where both of them go back to */
    static void add(HeaderAndFooterLayout layout, Screen parent, boolean options) {
        LinearLayout row = layout.addToHeader(LinearLayout.horizontal().spacing(4));
        Button sounds = row.addChild(Button.builder(Component.translatable("voidrecord.do_over_sounds"),
                b -> Minecraft.getInstance().gui.setScreen(new DoOverScreen(parent))).width(150).build());
        Button settings = row.addChild(Button.builder(Component.translatable("options.voidrecord.title"),
                b -> Minecraft.getInstance().gui.setScreen(new OptionsScreen(parent))).width(150).build());
        sounds.active = options && ClientOptions.isActive();
        settings.active = !options;
    }
}
