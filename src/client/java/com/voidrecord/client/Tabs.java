package com.voidrecord.client;

import com.voidrecord.client.compat.ClientCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.function.Function;

/** The buttons on top of all three menus. */
final class Tabs {
    enum Tab {
        SOUNDS("voidrecord.do_over_sounds", "voidrecord.do_over_sounds", DoOverScreen::new),
        OPTIONS("options.voidrecord.title", "options.voidrecord.title.short", OptionsScreen::new),
        EFFECTS("options.voidrecord.effects", "options.voidrecord.effects.short", EffectOptionsScreen::new);

        private final String title, shortTitle;
        private final Function<Screen, Screen> open;

        Tab(String title, String shortTitle, Function<Screen, Screen> open) {
            this.title = title;
            this.shortTitle = shortTitle;
            this.open = open;
        }
    }

    private Tabs() {}

    /** @param parent where all of them go back to */
    static void add(HeaderAndFooterLayout layout, Screen parent, Tab current, int width) {
        LinearLayout row = layout.addToHeader(LinearLayout.horizontal().spacing(4));
        Font font = Minecraft.getInstance().font;
        int[] widths = Arrays.stream(Tab.values()).mapToInt(tab -> font.width(Component.translatable(tab.title)) + 14).toArray();
        int[] wide = Arrays.stream(widths).map(w -> Math.max(w, 150)).toArray();
        int space = width - 20;
        boolean small = Arrays.stream(widths).sum() > space;
        if (small) Arrays.fill(widths, space / widths.length);
        else if (Arrays.stream(wide).sum() <= space) widths = wide;
        for (Tab tab : Tab.values()) {
            Button button = row.addChild(Button.builder(Component.translatable(small ? tab.shortTitle : tab.title), b -> ClientCompat.open(tab.open.apply(parent)))
                    .width(widths[tab.ordinal()]).build());
            button.active = tab != current && (tab != Tab.SOUNDS || ClientOptions.isActive());
        }
    }
}
