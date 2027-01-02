package com.voidrecord.client;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.VoidRecord;
import com.voidrecord.net.Payloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public class VoidRecordClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PersonalOptions.load();
        VoidRecord.voiceChatMuted = Microphone::isVoiceChatMuted;
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Options.ID, (p, ctx) -> ClientOptions.accept(p));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.AllowedEffects.ID, (p, ctx) -> ClientOptions.acceptAllowedEffects(p.kinds()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.PlayerBusy.ID, (p, ctx) -> BusyPlayers.accept(p));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Known.ID, (p, ctx) -> ClientTakes.know(p.voices()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.SyncTake.ID, (p, ctx) -> ClientTakes.accept(p.key(), p.voice(), p.take()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Tunings1.ID, (p, ctx) -> p.tunings().forEach(ClientTakes::tune));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Tunings2.ID, (p, ctx) -> p.tunings().forEach(ClientTakes::tune));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Tunings.ID, (p, ctx) -> p.tunings().forEach(ClientTakes::tune));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.OpenRecorder.ID, (p, ctx) -> Hearing.onOpen(p.key()));
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Imports.ID, (p, ctx) -> {
            if (ClientCompat.screen() instanceof ImportScreen screen) screen.accept(p.sources());
        });
        ClientPlayNetworking.registerGlobalReceiver(Payloads.ImportDone.ID, (p, ctx) -> {
            if (ClientCompat.screen() instanceof ImportScreen screen) screen.accept(p);
        });

        // when joining instead of leaving, because the game drops everything that's scheduled while it leaves a world
        ClientPlayConnectionEvents.INIT.register((handler, client) -> {
            ClientOptions.reset();
            ClientTakes.clear();
            Hearing.reset();
            BusyPlayers.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(Hearing::tick);
        ClientTickEvents.END_CLIENT_TICK.register(BusyPlayers::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Playback::tick);
        ClientTickEvents.END_CLIENT_TICK.register(SetupScreen::openOnce);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && ClientOptions.isActive()) addButton(client, pause);
        });
    }

    /**
     * Below all other buttons of the pause menu, or in the corner if there's no space.
     * Void Paint has a button there too, so both share a row.
     */
    private static void addButton(Minecraft client, PauseScreen screen) {
        int bottom = 0;
        AbstractWidget other = null;
        for (AbstractWidget widget : ClientCompat.widgets(screen)) {
            if (widget.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals("paintedvoid.pause_button")) other = widget;
            if (widget.getX() < screen.width / 2 + 102 && widget.getX() + widget.getWidth() > screen.width / 2 - 102) bottom = Math.max(bottom, widget.getY() + widget.getHeight());
        }
        int x = screen.width / 2 - 102, y = bottom + 4, w = 204;
        if (other != null && other.getWidth() == w) {
            other.setWidth(98);
            x += 106;
            y = other.getY();
            w = 98;
        } else if (other != null) {
            x = other.getX();
            y = other.getY() + 24;
            w = other.getWidth();
        } else if (y + 20 > screen.height) {
            x = y = 4;
            w = 98;
        }
        ClientCompat.widgets(screen).add(Button.builder(Component.translatable("voidrecord.do_over_sounds"), b -> ClientCompat.open(new DoOverScreen(screen))).bounds(x, y, w, 20).build());
    }
}
