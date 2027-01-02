package com.voidrecord.client;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.client.style.StyleScreen;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;

/** Opens once when the game starts, to choose a microphone and try it, and then a style. */
public class SetupScreen extends PersonalScreen {
    /** For automated tests and the like. */
    static final boolean SKIP = Arrays.asList(FabricLoader.getInstance().getLaunchArguments(false)).contains("--skip-onboarding");

    SetupScreen(Screen parent) {
        super(parent, Component.translatable("voidrecord.setup"));
    }

    /** Every tick. Other mods can have something like this too, so it waits until nothing else covers the title screen. */
    static void openOnce(Minecraft client) {
        if (SKIP || PersonalOptions.setupDone || ClientCompat.isLoading() || !(ClientCompat.screen() instanceof TitleScreen title)) return;
        ClientCompat.open(new SetupScreen(title));
    }

    @Override
    protected void addTitle() {
        LinearLayout header = LinearLayout.vertical().spacing(4);
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(title, font));
        header.addChild(new MultiLineTextWidget(Component.translatable("voidrecord.setup.description"), font).setMaxWidth(width - 20).setCentered(true));
        header.arrangeElements();
        layout.setHeaderHeight(header.getHeight() + 16);
        layout.addToHeader(header);
    }

    @Override
    protected void addOptions() { addPersonalOptions(); }

    @Override
    protected void addFooter() { layout.addToFooter(Button.builder(Component.translatable("voidrecord.setup.next"), b -> onClose()).width(200).build()); }

    @Override
    public void onClose() {
        ClientCompat.open(new StyleScreen(title, new SetupScreen(lastScreen), () -> {
            PersonalOptions.setupDone = true;
            PersonalOptions.save();
            ClientCompat.open(lastScreen);
        }));
    }
}
