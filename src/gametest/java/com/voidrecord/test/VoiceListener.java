package com.voidrecord.test;

import java.util.concurrent.atomic.AtomicInteger;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;

/** Counts what this player hears of the others. Only loaded with Simple Voice Chat. */
public class VoiceListener implements VoicechatPlugin {
    static final AtomicInteger HEARD = new AtomicInteger();

    @Override
    public String getPluginId() {
        return "voidrecord-test";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, event -> {
            if (event.getRawAudio() != null && event.getRawAudio().length > 0) {
                HEARD.incrementAndGet();
            }
        });
    }
}
