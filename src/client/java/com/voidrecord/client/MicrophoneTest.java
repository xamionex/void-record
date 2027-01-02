package com.voidrecord.client;

import com.voidrecord.client.compat.Graphics;
import com.voidrecord.client.compat.ModButton;
import com.voidrecord.client.style.Styles;
import com.voidrecord.audio.Cleaner;
import com.voidrecord.audio.Pcm;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;

/** Two buttons, one to record something and one to listen to it. */
final class MicrophoneTest {
    private static final int SECONDS = 10;
    /** The loudness of recordings that have nothing to be compared with. */
    private static final float LEVEL = 0.12f;

    private Microphone mic;
    /** The way it came from the microphone, so that it always plays with the clean-up that's chosen now. */
    private Pcm recorded;
    private Pcm playing;
    private boolean nothingHeard;

    Button recordButton() {
        TestButton button = new TestButton(() -> {
            if (isRecording()) stop();
            else start();
        }) {
            private float shown;

            @Override
            protected void draw(Graphics ctx) {
                setMessage(isRecording() ? PersonalScreen.text("test.on").copy().append(String.format(" (%.1f s)", mic.seconds())) : PersonalScreen.text(mic != null ? "test.failed" : "test"));
                super.draw(ctx);
                if (!isRecording()) return;
                shown = Math.max(mic.level(), shown * 0.93f);
                int full = getWidth() - 8, loud = Math.round(shown * full);
                ctx.fill(getX() + 4, getY() + 15, getX() + 4 + full, getY() + 17, Styles.line(0xFF000000));
                ctx.fill(getX() + 4, getY() + 15, getX() + 4 + loud, getY() + 17, Styles.mark(shown > 0.95f ? 0xFFFF5555 : shown > 0.1f ? 0xFF55FF55 : 0xFFFFFF55));
            }
        };
        button.setTooltip(Tooltip.create(PersonalScreen.text("test.description")));
        return button;
    }

    Button playButton() {
        TestButton button = new TestButton(() -> {
            if (isPlaying()) Playback.stop();
            else play();
        }) {
            @Override
            protected void draw(Graphics ctx) {
                active = recorded != null && !isRecording();
                setMessage(PersonalScreen.text(isPlaying() ? "test.stop" : nothingHeard ? "test.nothing" : "test.play"));
                super.draw(ctx);
            }
        };
        button.active = false;
        button.setTooltip(Tooltip.create(PersonalScreen.text("test.play.description")));
        return button;
    }

    private boolean isRecording() { return mic != null && !mic.failed(); }

    private boolean isPlaying() { return playing != null && Playback.position(playing) >= 0; }

    private void start() {
        Playback.stop();
        nothingHeard = false;
        mic = Microphone.record(SECONDS);
    }

    private void stop() {
        mic.stop();
        recorded = mic.result();
        mic = null;
    }

    private void play() {
        Pcm clean = Cleaner.clean(recorded, PersonalOptions.cleaning);
        nothingHeard = clean == null;
        if (nothingHeard) return;
        playing = Cleaner.normalize(clean, LEVEL);
        Playback.play(playing);
    }

    void tick() {
        if (isRecording() && mic.isFull()) stop();
    }

    void onNewMicrophone() {
        if (isRecording()) start();
        else mic = null; // the new one can work
    }

    void close() {
        if (mic != null) mic.stop();
        mic = null;
        Playback.stop();
    }

    private abstract static class TestButton extends ModButton {
        private final Runnable press;

        TestButton(Runnable press) {
            super(0, 0, 150, 20, PersonalScreen.text("test"));
            this.press = press;
        }

        @Override
        protected void pressed() { press.run(); }
    }
}
