package com.voidrecord;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;

/**
 * Friends don't have to listen to every attempt. Only loaded when Simple Voice Chat is installed, which also does that on servers.
 * This drops what the microphone hears instead of muting it, so nobody stays muted by accident.
 */
public class VoiceChatIntegration implements VoicechatPlugin {
    @Override
    public String getPluginId() { return VoidRecord.MOD_ID; }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(ClientSoundEvent.class, event -> {
            if (VoidRecord.voiceChatMuted.getAsBoolean()) event.cancel();
        });
    }
}
