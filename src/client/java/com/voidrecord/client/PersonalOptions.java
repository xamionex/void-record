package com.voidrecord.client;

import com.voidrecord.VoidRecord;
import com.voidrecord.audio.Cleaner;
import com.voidrecord.client.style.Styles;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** What only matters for the player at this computer, in every world. */
public final class PersonalOptions {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("voidrecord.properties");

    /** Empty for the one that the system uses. */
    static String microphone = "";
    /** In percent. */
    static int boost = 100;
    static Cleaner.Mode cleaning = Cleaner.Mode.NOISE_AND_TRIM;
    static boolean muteVoiceChat = true, quietGame = true, countdown = false;
    /** Has this player seen the setup already? */
    static boolean setupDone;
    /** Has this player finished or skipped the tutorial of the recorder? */
    static boolean tutorialDone;

    private PersonalOptions() {}

    static void load() {
        if (!Files.exists(FILE)) return;
        Properties saved = new Properties();
        try (var in = Files.newBufferedReader(FILE)) {
            saved.load(in);
            microphone = saved.getProperty("microphone", "");
            boost = Math.clamp(Integer.parseInt(saved.getProperty("boost", "100")), 25, 400);
            cleaning = Cleaner.Mode.valueOf(saved.getProperty("cleaning", cleaning.name()));
            muteVoiceChat = Boolean.parseBoolean(saved.getProperty("mute_voice_chat", "true"));
            quietGame = Boolean.parseBoolean(saved.getProperty("quiet_game", "true"));
            setupDone = Boolean.parseBoolean(saved.getProperty("setup_done", "false"));
            tutorialDone = Boolean.parseBoolean(saved.getProperty("tutorial_done", "false"));
            Styles.read(saved);
            countdown = Boolean.parseBoolean(saved.getProperty("countdown", "false"));
        } catch (IOException | IllegalArgumentException e) {
            VoidRecord.LOGGER.warn("Could not read {}", FILE, e);
        }
    }

    public static void save() {
        Properties saved = new Properties();
        saved.setProperty("microphone", microphone);
        saved.setProperty("boost", String.valueOf(boost));
        saved.setProperty("cleaning", cleaning.name());
        saved.setProperty("mute_voice_chat", String.valueOf(muteVoiceChat));
        saved.setProperty("quiet_game", String.valueOf(quietGame));
        saved.setProperty("countdown", String.valueOf(countdown));
        saved.setProperty("setup_done", String.valueOf(setupDone));
        saved.setProperty("tutorial_done", String.valueOf(tutorialDone));
        Styles.write(saved);
        try {
            Files.createDirectories(FILE.getParent());
            try (var out = Files.newBufferedWriter(FILE)) {
                saved.store(out, "Void Record options of this player");
            }
        } catch (IOException e) {
            VoidRecord.LOGGER.error("Could not save {}", FILE, e);
        }
    }
}
