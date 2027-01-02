package com.voidrecord.test;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.test.compat.TestCompat;
import com.voidrecord.test.compat.TestSounds;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.blaze3d.platform.InputConstants;
import com.voidrecord.RecordOption;
import com.voidrecord.VoidRecord;
import com.voidrecord.RecordServer;
import com.voidrecord.audio.Pcm;
import com.voidrecord.client.ClientTakes;
import com.voidrecord.client.DoOverScreen;
import com.voidrecord.client.EffectOptionsScreen;
import com.voidrecord.client.Hearing;
import com.voidrecord.client.RecordScreen;

import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** One player in a flat world, with real clicks and a fake microphone. */
public class Solo {
    private final ClientGameTestContext context;
    private final T t;
    private final TestSingleplayerContext world;

    private Solo(ClientGameTestContext context, TestSingleplayerContext world) {
        this.context = context;
        this.t = new T(context);
        this.world = world;
        t.hud(true);
        command("gamerule spawn_mobs false", "gamerule advance_time false", "gamemode survival @a", "tp @a 0 -60 0 0 0");
        option(RecordOption.BREAK_SECONDS, 0);
        option(RecordOption.TOGGLE_GAME_EFFECTS, 1);
        allow(java.util.EnumSet.allOf(com.voidrecord.audio.Effect.Kind.class));
        // falling and walking make sounds too
        context.waitTicks(80);
        closeAll();
    }

    private interface Scene {
        void play(Solo solo);
    }

    private static void play(ClientGameTestContext context, int width, int height, Scene scene) {
        context.getInput().resizeWindow(width, height);
        context.runOnClient(c -> c.options.guiScale().set(2));

        try (TestSingleplayerContext world = TestCompat.world(context).create()) {
            TestCompat.waitForChunks(context, world);
            scene.play(new Solo(context, world));
        }

        T.finish();
    }

    public static void recording(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::record);
    }

    public static void menus(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::browse);
    }

    public static void importing(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::importOld);
    }

    /** The screen that opens once when the game starts. Needs -Ponboarding, because all other tests skip it. */
    public static void setup(ClientGameTestContext context) {
        Class<?> options = T.type("com.voidrecord.client.PersonalOptions");
        T t = new T(context);
        context.waitTicks(5);
        T.check(t.client(c -> ClientCompat.screen().getClass().getSimpleName()).equals("SetupScreen"), "it opens on its own: " + t.client(c -> ClientCompat.screen().getClass().getName()));

        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("paintedvoid")) {
            boolean drawFirst = t.client(c -> ClientCompat.screen().getClass().getName()).startsWith("com.paintedvoid.");
            t.button("Next");
            context.waitTicks(3);
            t.button("Neon");
            t.button("Theme: Dark");
            t.shot("setup_first");
            t.button("Done");
            context.waitTicks(10);
            T.check(t.client(c -> ClientCompat.screen().getClass().getName()).equals(drawFirst ? "com.voidrecord.client.SetupScreen" : "com.paintedvoid.client.SetupScreen"), "the other mod's comes next: " + t.client(c -> ClientCompat.screen().getClass().getName()));
            t.button("Next");
            context.waitTicks(3);
            t.shot("setup_second");
            T.check(t.hasButton("Theme: Light"), "it starts with the style of the first one");
            t.button("Done");
            context.waitTicks(10);
            T.check(t.client(c -> ClientCompat.screen()) instanceof net.minecraft.client.gui.screens.TitleScreen, "and only once");
            T.finish();
            return;
        }

        for (int[] size : new int[][] {{640, 480}, {1920, 1080}, {1280, 720}}) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.waitTicks(5);
            t.shot("setup_" + size[0]);
        }

        t.button("Record a Test");
        context.waitTicks(20);
        Audio.say(tone());
        context.waitTicks(14);
        t.shot("setup_recording");
        T.check(!T.<Boolean>get(options, "setupDone"), "it isn't done yet");
        t.button("Stop");
        context.waitTicks(3);
        float heard = Audio.loudest(() -> {
            t.button("Play Back");
            context.waitTicks(3);
            t.shot("setup_playing");
        });
        T.check(heard > 0.05f, "the test comes out of the speaker: " + heard);
        context.waitTicks(30);
        T.check(t.hasButton("Play Back"), "it can be played again");

        // silence
        t.button("Record a Test");
        context.waitTicks(20);
        t.button("Stop");
        context.waitTicks(2);
        t.button("Play Back");
        context.waitTicks(3);
        T.check(t.hasButton("Nothing to Hear"), "silence is told apart");
        t.button("Record a Test");
        context.waitTicks(230);
        T.check(t.hasButton("Record a Test"), "it stops on its own");
        t.button("Record a Test");
        context.waitTicks(5);
        t.button("Next");
        context.waitTicks(3);
        t.shot("setup_style");
        t.button("Back");
        context.waitTicks(3);
        T.check(t.hasButton("Record a Test"), "it can go back");
        t.button("Next");
        context.waitTicks(3);
        t.button("Modern");
        t.button("Done");
        context.waitTicks(10);
        T.check(T.get(T.type("com.voidrecord.client.Microphone"), "current") == null, "closing it turns the microphone off");
        T.check(t.client(c -> ClientCompat.screen()) instanceof net.minecraft.client.gui.screens.TitleScreen, "then the title screen stays");

        try {
            T.check(Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("voidrecord.properties")).contains("setup_done=true"), "it won't open the next time");
            T.check(Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("voidrecord.properties")).contains("style=modern"), "the style is saved");
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        T.finish();
    }

    private void command(String... commands) {
        for (String c : commands) {
            world.getServer().runCommand(TestCompat.command(c));
        }
    }

    private RecordServer server() {
        return T.get(VoidRecord.class, "recordServer");
    }

    private void option(RecordOption option, int value) {
        world.getServer().runOnServer(s -> server().setOption(option, value));
        context.waitTicks(3);
    }

    private void allow(java.util.Set<com.voidrecord.audio.Effect.Kind> kinds) {
        world.getServer().runOnServer(s -> server().setAllowedEffects(kinds));
        context.waitTicks(3);
    }

    private String allowed() {
        String now = T.<java.util.Set<?>>get(server(), "allowedEffects").stream().map(Object::toString).sorted().toList().toString();
        String saved = world.getServer().computeOnServer(s -> T.<java.util.Set<?>>get(new com.voidrecord.RecordServer(s), "allowedEffects")).stream().map(Object::toString).sorted().toList().toString();
        String here = t.client(c -> T.<java.util.Set<?>>call(type("ClientOptions"), "allowedEffects")).stream().map(Object::toString).sorted().toList().toString();
        T.check(now.equals(saved) && now.equals(here), "the server, the file and the client have the same allowed effects");
        return now;
    }

    /** The tab for game effects and allowed effects. */
    public static void effectOptions(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::allowedEffects);
    }

    private void allowedEffects() {
        var none = com.voidrecord.audio.Tuning.NONE;
        var echo = com.voidrecord.audio.Effect.of(com.voidrecord.audio.Effect.Kind.ECHO);
        var volume = com.voidrecord.audio.Effect.of(com.voidrecord.audio.Effect.Kind.VOLUME);
        var cow = Identifier.withDefaultNamespace("entity.cow.ambient");
        String me = t.client(c -> c.player.getName().getString());
        allow(com.voidrecord.audio.Effect.allowedByDefault());
        T.check(allowed().equals("[PITCH, VOLUME]"), "only pitch and volume at first");
        option(RecordOption.TOGGLE_GAME_EFFECTS, RecordOption.TOGGLE_GAME_EFFECTS.byDefault);
        option(RecordOption.REQUIRED_MATCH, 0);
        world.getServer().runOnServer(s -> T.call(server(), "put", cow, new com.voidrecord.Voice(me, 80f), com.voidrecord.audio.Take.of(tone()), none));
        context.waitTicks(10);

        // what players see
        sound("entity.pig.ambient", "0 -59 2");
        context.waitTicks(25);
        t.button("New Effect");
        context.waitTicks(2);
        t.shot("allowed_1_picker");
        T.check(t.hasButton("Pitch") && t.hasButton("Volume") && !t.hasButton("Echo"), "the recorder only offers those");
        closeAll();

        // the server doesn't rely on that
        context.runOnClient(c -> T.call(ClientTakes.class, "change", cow, new com.voidrecord.audio.Tuning(new com.voidrecord.audio.Effects(List.of(echo, volume)), false)));
        context.waitTicks(10);
        T.check(tuned(cow).equals("VOLUME 150 / VOLUME 150"), "others are taken out: " + tuned(cow));

        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(new PauseScreen(true))));
        context.waitTicks(5);
        t.button("Allowed Effects & Using Game Effects");
        context.waitTicks(3);
        T.check(screenName().equals("EffectOptionsScreen"), "the tab opens " + screenName());
        t.shot("allowed_2_tab");
        t.button("Add Effect");
        context.waitTicks(3);
        T.check(!t.hasButton("Pitch") && t.hasButton("Echo"), "the picker has the ones that aren't allowed");
        t.button("Echo");
        t.button("Robot");
        t.button("Cave");
        t.button("Cave");
        context.waitTicks(3);
        t.shot("allowed_3_selected");
        t.button("Add All Selected (2)");
        context.waitTicks(10);
        T.check(allowed().equals("[ECHO, PITCH, ROBOT, VOLUME]"), "adds the selected ones: " + allowed());
        t.shot("allowed_4_added");

        context.runOnClient(c -> T.call(ClientTakes.class, "change", cow, new com.voidrecord.audio.Tuning(new com.voidrecord.audio.Effects(List.of(echo, volume)), false)));
        context.waitTicks(10);
        T.check(tuned(cow).startsWith("ECHO") && tuned(cow).contains("/ ECHO"), "now echo works: " + tuned(cow));
        t.button("Echo");
        t.button("Remove Selected (1)");
        context.waitTicks(10);
        T.check(allowed().equals("[PITCH, ROBOT, VOLUME]"), "removes one: " + allowed());
        T.check(tuned(cow).startsWith("ECHO"), "finished recordings keep it: " + tuned(cow));
        context.runOnClient(c -> T.call(ClientTakes.class, "change", cow, new com.voidrecord.audio.Tuning(new com.voidrecord.audio.Effects(List.of(echo.with(0, 100), echo)), false)));
        context.waitTicks(10);
        T.check(tuned(cow).startsWith("ECHO 100") && !tuned(cow).contains(";"), "it can be changed there, but not added again: " + tuned(cow));
        t.button("Add Effect");
        context.waitTicks(2);
        t.button("Add All");
        context.waitTicks(10);
        T.check(allowed().split(",").length == com.voidrecord.audio.Effect.Kind.values().length, "Add All adds everything");
        T.check(!t.client(c -> screenButton(c, "Add Effect").active), "and then there's nothing left to add");
        t.shot("allowed_5_all");

        // the switch
        T.check(enginePitch("entity.cow.ambient") == 1.5f, "the game changes the pitch");
        t.button("Game Effects are used by default: ON");
        context.waitTicks(10);
        T.check(!server().is(RecordOption.GAME_EFFECTS) && enginePitch("entity.cow.ambient") == 1, "not any more after turning it off");
        T.check(enginePitch("entity.sheep.ambient") == 1.5f, "sounds that aren't recorded stay normal");
        // other tests can leave it at something else
        T.set(DoOverScreen.class, "filter", type("DoOverScreen$Filter").getEnumConstants()[0]);
        t.button("Do-over Sounds");
        context.waitTicks(3);
        t.button("Sound Settings");
        context.waitTicks(3);
        T.check(!t.client(c -> screenButton(c, "Game Effects: OFF").active), "Sound Settings can't turn it on");
        t.shot("allowed_6_settings_off");
        option(RecordOption.TOGGLE_GAME_EFFECTS, 1);
        T.check(enginePitch("entity.cow.ambient") == 1.5f, "when it can be toggled, the recording has its own setting again");
        option(RecordOption.TOGGLE_GAME_EFFECTS, 0);
        context.runOnClient(c -> T.call(ClientTakes.class, "change", cow, new com.voidrecord.audio.Tuning(new com.voidrecord.audio.Effects(List.of(volume)), true)));
        context.waitTicks(10);
        T.check(!T.<java.util.Map<Identifier, com.voidrecord.audio.Tuning>>get(server(), "tunings").get(cow).steady(), "nobody can toggle it when that's off");
        allow(java.util.Set.of());

        for (int[] size : new int[][] {{640, 480}, {960, 540}}) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.waitTicks(5);
            context.runOnClient(c -> ClientCompat.open(new EffectOptionsScreen(null)));
            context.waitTicks(5);
            t.shot("allowed_7_none_" + size[0]);
            t.button("Add Effect");
            context.waitTicks(3);
            t.shot("allowed_8_adding_" + size[0]);
            context.runOnClient(c -> ClientCompat.screen().onClose());
            T.check(t.client(c -> ClientCompat.screen() != null), "closing the picker only goes back");
            context.runOnClient(c -> ClientCompat.screen().onClose());
            T.check(t.client(c -> ClientCompat.screen() == null), "and then it closes");
        }

        sound("entity.sheep.ambient", "0 -59 2");
        context.waitTicks(25);
        context.getInput().resizeWindow(1280, 720);
        context.waitTicks(3);
        t.shot("allowed_9_recorder_none");
        T.check(!t.client(c -> screenButton(c, "New Effect").active), "the recorder has nothing to add");
        closeAll();
    }

    /** What the server and the client have. */
    private String tuned(Identifier key) {
        var there = T.<java.util.Map<Identifier, com.voidrecord.audio.Tuning>>get(server(), "tunings").getOrDefault(key, com.voidrecord.audio.Tuning.NONE);
        return there.effects() + " / " + t.client(c -> T.<com.voidrecord.audio.Tuning>call(ClientTakes.class, "tuning", key)).effects();
    }

    private static net.minecraft.client.gui.components.AbstractWidget screenButton(net.minecraft.client.Minecraft c, String label) {
        return ClientCompat.screen().children().stream().filter(w -> w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.getMessage().getString().equals(label))
                .map(w -> (net.minecraft.client.gui.components.AbstractWidget) w).findFirst().orElseThrow(() -> new AssertionError("No button " + label));
    }

    private void closeAll() {
        for (int i = 0; i < 20; i++) {
            if (t.client(c -> ClientCompat.screen() instanceof RecordScreen)) {
                T.log("closing " + t.client(T::recording));
                context.runOnClient(c -> ClientCompat.screen().onClose());
            }

            context.waitTicks(3);
        }
    }

    /** Plays a sound in the world, in front of the player unless told otherwise. */
    private void sound(String id, String position) {
        command("playsound " + id + " neutral @a " + position);
    }

    private boolean opens(String id, String position) {
        sound(id, position);
        context.waitTicks(25);
        boolean open = t.client(c -> ("minecraft:" + id).equals(T.recording(c)));

        if (t.client(c -> ClientCompat.screen() instanceof RecordScreen)) {
            context.runOnClient(c -> ClientCompat.screen().onClose());
            context.waitTicks(2);
        }

        return open;
    }

    private RecordScreen screen() {
        context.waitFor(c -> ClientCompat.screen() instanceof RecordScreen r && r.isReady(), 100);
        return t.client(c -> (RecordScreen) ClientCompat.screen());
    }

    private void recordFor(int ticks, Pcm pcm) {
        context.getInput().pressKey(InputConstants.KEY_R);
        context.waitTicks(8);

        if (pcm != null) {
            Audio.say(pcm);
        }

        context.waitTicks(ticks);
    }

    private void stop() {
        context.getInput().pressKey(InputConstants.KEY_R);
        context.waitTicks(25);
    }

    private static boolean recorded(String id) {
        return ClientTakes.isRecorded(Identifier.withDefaultNamespace(id));
    }

    private float loudest(String id) {
        return Audio.loudest(() -> {
            sound(id, "0 -59 2");
            context.waitTicks(30);
        });
    }

    // ---------------------------------------------------------------- scenes

    /** The sounds of leads have other names since 1.21.6. */
    private static void renamedSounds() {
        boolean renamed = !net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(id("entity.leash_knot.place"));
        try {
            Path dir = Files.createTempDirectory("voidrecord");
            var storage = T.type("com.voidrecord.Storage").getDeclaredConstructor(Path.class);
            storage.setAccessible(true);
            for (String name : new String[] {"entity.leash_knot.place", "entity.leash_knot.break", "item.lead.break"}) Files.createFile(dir.resolve("minecraft__" + name + ".wav"));
            java.util.Map<Identifier, Path> files = T.call(storage.newInstance(dir), "files");
            T.check(renamed ? files.size() == 2 && files.get(id("item.lead.tied")).endsWith("minecraft__entity.leash_knot.place.wav") && files.get(id("item.lead.break")).endsWith("minecraft__item.lead.break.wav")
                    : files.size() == 3, "recordings of sounds that were renamed: " + files.keySet());
            try (Stream<Path> all = Files.list(dir)) {
                for (Path file : all.toList()) Files.delete(file);
            }
            Files.delete(dir);
        } catch (IOException | ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void record() {
        String pig = "entity.pig.ambient";
        option(RecordOption.ASK_WHEN, RecordOption.OWN_ACTIONS);
        float before = loudest(pig);
        T.check(before < 0.003f, "an unrecorded sound is silent: " + before);
        option(RecordOption.SILENCE_UNRECORDED, 0);
        float normal = loudest(pig);
        T.check(normal > 0.02f, "without silencing it sounds normal: " + normal);
        option(RecordOption.SILENCE_UNRECORDED, 1);
        option(RecordOption.ASK_WHEN, RecordOption.NEAR);

        sound(pig, "0 -59 2");
        RecordScreen screen = screen();
        T.check(screen.key().getPath().equals(pig), "hearing a pig opens the recorder");
        t.shot("record_1_empty");
        renamedSounds();
        world.getServer().runOnServer(s -> {
            TestCompat.hurt(s.getPlayerList().getPlayers().get(0), 5);
        });
        context.waitTicks(3);
        T.check(t.client(c -> c.player.getHealth()) == 20, "invulnerable while recording");

        Audio.say(new Pcm(32000, new float[32000]));
        recordFor(30, null);
        T.check(screen.isRecording(), "R starts the recording");
        String meanwhile = "entity.sheep.ambient";
        sound(meanwhile, "0 -59 2");
        context.waitTicks(10);
        T.check(t.client(c -> T.<java.util.Map<Identifier, Float>>get(Hearing.class, "MISSED").remove(id(meanwhile)) != null && T.<java.util.Set<Identifier>>get(Hearing.class, "HEARD").remove(id(meanwhile))), "what the game plays meanwhile can be recorded later");
        stop();
        T.check(!screen.isComplete(), "silence does not count, score " + screen.score());
        t.shot("record_2_silence");

        List<Pcm> originals = T.get(screen, "originals");
        T.check(originals.size() > 1, "found " + originals.size() + " variants");
        recordFor(35, Audio.inBuzz(originals.get(1)));
        t.shot("record_3_recording");
        context.waitTicks(25);
        stop();
        Pcm take = T.get(T.get(screen, "result"), "sound");
        T.check(screen.score() > 60, "the original through a microphone with buzzing gets " + screen.score());
        T.check(take != null && take.seconds() > 0.2f && take.seconds() < originals.get(1).seconds() + 0.1f, "the buzzing is cut off: " + (take == null ? 0 : take.seconds()) + " s of " + originals.get(1).seconds());
        t.shot("record_4_done");

        context.runOnClient(c -> TestCompat.openChat());
        context.waitTicks(5);
        context.runOnClient(c -> ClientCompat.open(null));
        context.waitTicks(15);
        T.check(t.client(c -> ClientCompat.screen()) == screen && screen.isComplete(), "comes back with the same recording after another screen");

        Pcm played = take;
        float mine = Audio.loudest(() -> {
            context.runOnClient(c -> { });
            context.getInput().pressKey(InputConstants.KEY_F);
            context.waitTicks(30);
        });
        T.check(mine > 0.05f, "P plays the recording: " + mine);
        inGame(screen, id(pig));
        t.button("New Effect");
        context.waitTicks(2);
        t.shot("effects_1_picker");
        t.button("Echo");
        context.waitTicks(20);
        t.shot("effects_2_echo");
        Pcm echo = T.get(T.get(screen, "result"), "sound");
        T.check(echo.seconds() > played.seconds() + 0.4f, "echo makes it longer");
        effects(screen, played);
        t.button("Delete Effect");
        context.waitTicks(20);
        float score = screen.score();
        float level = com.voidrecord.audio.Cleaner.level(T.get(T.get(screen, "result"), "sound"));

        T.check(!t.hasButton("Pitch") && !t.hasButton("Volume"), "pitch and volume are only in the effects");

        RecordScreen recorder = screen;

        // 150% twice, then 50% instead of the second one
        for (int step = 0; step < 3; step++) {
            if (step < 2) {
                t.button("New Effect");
                context.waitTicks(2);
                t.button("Volume");
            } else {
                context.runOnClient(c -> {
                    List<com.voidrecord.audio.Effect> all = T.get(T.<Object>get(recorder, "panel"), "effects");
                    all.set(1, all.get(1).with(0, 50));
                    T.call(recorder, "setEffects", new com.voidrecord.audio.Effects(all));
                });
            }

            context.waitTicks(20);
            float expected = new float[] {1.5f, 2.25f, 0.75f}[step];
            float now = com.voidrecord.audio.Cleaner.level(T.get(T.get(screen, "result"), "sound"));
            T.check(Math.abs(now / level - expected) < 0.2f && screen.score() == score, "volume effects give " + now / level + " instead of " + expected + ", score " + screen.score());
            if (step == 1) t.shot("record_4_volume");
        }

        t.button("Delete Effect");
        t.button("Delete Effect");
        context.waitTicks(20);
        t.button("Complete");
        context.waitTicks(10);
        T.check(t.client(c -> ClientCompat.screen()) == null, "Complete closes the recorder");
        T.check(server().count() == 1, "the server has it");
        Path file = world.getServer().computeOnServer(s -> s.getWorldPath(LevelResource.ROOT)).resolve("voidrecord/minecraft__entity.pig.ambient.wav");
        T.check(Files.exists(file), "saved as " + file.getFileName());
        float after = loudest(pig);
        T.check(after > 0.02f, "the recording plays in the world: " + after);
        T.check(!opens(pig, "0 -59 2"), "a recorded sound does not ask again");
        t.shot("record_5_world");

        option(RecordOption.REQUIRED_MATCH, 0);
        sound("entity.cow.ambient", "0 -59 2");
        screen = screen();
        java.util.Random random = new java.util.Random(2);
        float[] hiss = new float[12000];

        for (int i = 0; i < hiss.length; i++) {
            hiss[i] = (float) random.nextGaussian() * 0.15f;
        }

        recordFor(30, new Pcm(32000, hiss));
        stop();
        T.check(screen.isComplete(), "with 0% anything counts");
        t.shot("record_6_no_score");
        t.button("Later");
        context.waitTicks(5);
        T.check(!recorded("entity.cow.ambient") && t.client(c -> ClientCompat.screen()) == null, "Later leaves it unrecorded");
        T.check(!opens("entity.cow.ambient", "0 -59 2"), "a skipped sound does not ask again right away");

        option(RecordOption.ASK_WHEN, RecordOption.IN_VIEW);
        T.check(opens("entity.sheep.ambient", "0 -59 4"), "in view: in front");
        T.check(!opens("entity.chicken.ambient", "0 -59 -4"), "in view: not from behind");
        option(RecordOption.ASK_WHEN, RecordOption.NEAR);
        T.check(opens("entity.chicken.ambient", "0 -59 -4"), "near: from behind");
        option(RecordOption.NEAR_DISTANCE, 4);
        T.check(!opens("entity.wolf.ambient", "0 -59 9"), "near: not from far away");
        option(RecordOption.ASK_WHEN, RecordOption.OWN_ACTIONS);
        T.check(!opens("entity.cat.ambient", "0 -59 3"), "own actions: not from an animal");
        context.runOnClient(c -> c.player.setXRot(80));
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(30);
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(15);
        String own = t.client(T::recording);
        T.check(own != null && own.contains("grass"), "own actions: digging opens " + own);
        closeAll();
    }

    /** Sounds that are silent in the game. */
    public static void withoutOriginal(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::silentOnes);
    }

    private void silentOnes() {
        List<Identifier> all = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet().stream().filter(com.voidrecord.SoundKeys::isValid).sorted().toList();
        Class<?> originals;

        try {
            originals = Class.forName("com.voidrecord.client.Originals");
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }

        long[] slowest = {0, 0};
        List<Identifier> silent = t.client(c -> all.stream().filter(k -> {
            long start = System.nanoTime();
            boolean exists = T.<Boolean>call(originals, "exists", k);
            slowest[0] = Math.max(slowest[0], System.nanoTime() - start);
            slowest[1] += System.nanoTime() - start;
            return !exists;
        }).toList());
        System.out.println("[voidrecord-test] silent: " + silent + ", slowest " + slowest[0] / 1000 + " us, all " + slowest[1] / 1000000 + " ms");
        T.check(!silent.isEmpty() && silent.size() < 100, silent.size() + " of " + all.size() + " sounds have no original");

        for (Identifier key : all.subList(0, 60)) {
            boolean loaded = !t.client(c -> T.<java.util.concurrent.CompletableFuture<List<Pcm>>>call(originals, "load", key)).join().isEmpty();
            if (loaded == silent.contains(key)) T.check(false, "the recorder agrees about " + key);
        }

        option(RecordOption.REQUIRED_MATCH, 0);
        option(RecordOption.BREAK_SECONDS, 0);
        option(RecordOption.VOICE_ALL_MOB_NOISES, 1);
        T.check(t.client(c -> !com.voidrecord.client.ClientOptions.is(RecordOption.SOUNDS_WITHOUT_ORIGINAL)), "it is off by default");
        Identifier quiet = silent.stream().filter(k -> !com.voidrecord.SoundKeys.ofSameMob(k).isEmpty() && com.voidrecord.SoundKeys.ofSameMob(k).stream().anyMatch(o -> !silent.contains(o))).findFirst().orElse(null);
        T.check(quiet != null, "a mob with a silent sound: " + quiet);

        if (quiet != null) {
            List<Identifier> mob = com.voidrecord.SoundKeys.ofSameMob(quiet);
            Identifier loud = mob.stream().filter(o -> !silent.contains(o)).findFirst().orElseThrow();

            for (int on = 0; on < 2; on++) {
                option(RecordOption.SOUNDS_WITHOUT_ORIGINAL, on);
                context.runOnClient(c -> T.call(Hearing.class, "reset"));
                context.waitTicks(80);
                closeAll();
                context.runOnClient(c -> T.<java.util.Map<?, ?>>get(Hearing.class, "snoozedUntil").clear());
                sound(loud.getPath(), "0 -59 2");
                screen();
                long expected = on == 1 ? mob.size() : mob.stream().filter(o -> !silent.contains(o)).count();
                int queued = t.client(c -> T.<Integer>call(Hearing.class, "queued"));
                T.check(queued == expected - 1, (on == 1 ? "on" : "off") + ": " + queued + " more after " + loud + " of " + mob.size());
                closeAll();
            }
        }
    }

    /** Everything a mob can say, one after the other. */
    public static void mobNoises(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::noises);
    }

    public static void silent(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::unheard);
    }

    /** Sounds that were easy to miss: from while a screen is open, two at once, loops that start silently, and thunder. */
    private void noises() {
        option(RecordOption.REQUIRED_MATCH, 0);
        option(RecordOption.BREAK_SECONDS, 5);
        option(RecordOption.VOICE_ALL_MOB_NOISES, 1);
        List<String> pig = t.client(c -> com.voidrecord.SoundKeys.ofSameMob(Identifier.withDefaultNamespace("entity.pig.ambient")).stream().map(Identifier::getPath).toList());
        T.log("pig: " + pig);
        T.check(pig.size() >= 4 && pig.stream().allMatch(s -> s.startsWith("entity.pig.")), "all sounds of a pig");

        for (String other : new String[] {"entity.minecart.riding", "entity.player.hurt", "entity.generic.explode", "block.wood.break", "entity.item_frame.place"}) {
            T.check(t.client(c -> com.voidrecord.SoundKeys.ofSameMob(Identifier.withDefaultNamespace(other)).isEmpty()), other + " is not from a mob");
        }

        sound("entity.pig.ambient", "0 -59 2");
        java.util.Set<String> asked = new java.util.LinkedHashSet<>();

        Identifier quiet = null;

        for (int i = 0; i < pig.size(); i++) {
            RecordScreen screen = screen();
            asked.add(screen.key().getPath());
            T.check(t.client(c -> T.<Integer>call(Hearing.class, "queued")) == pig.size() - 1 - i, "how many are left after " + screen.key().getPath());
            T.check(t.client(c -> T.<String>call(Hearing.class, "progress")).equals((i + 1) + " of " + pig.size()), "the title counts them");

            if (i == 0) {
                t.shot("noises_1_first");
            }

            recordFor(20, tone());
            stop();
            if (i == 0) {
                t.button("Game Effects: ON");
                context.waitTicks(2);
                t.shot("game_effects");
                quiet = screen.key();
            }

            t.button("Complete");

            if (i < pig.size() - 1) {
                context.waitTicks(25);
                T.check(t.client(T::recording) != null, "the next one opens without a break");
            }
        }

        context.waitTicks(10);
        Identifier steady = quiet;
        T.check(T.get(server(), "tunings").equals(java.util.Map.of(steady, com.voidrecord.audio.Tuning.NONE.withSteady(true))), "the switch in the recorder arrives: " + T.get(server(), "tunings"));
        T.check(t.client(c -> T.<com.voidrecord.audio.Tuning>call(ClientTakes.class, "tuning", steady)).steady(), "and at the client");
        T.check(asked.equals(new java.util.LinkedHashSet<>(pig)) || asked.containsAll(pig), "every one of them opened: " + asked);
        context.waitTicks(140);
        T.check(t.client(T::recording) == null, "and nothing after that");

        sound("entity.cow.ambient", "0 -59 2");
        screen();
        t.button("Later");
        context.waitTicks(60);
        T.check(t.client(T::recording) == null, "Later skips the rest: " + t.client(T::recording));
        sound("entity.cow.hurt", "0 -59 2");
        context.waitTicks(30);
        T.check(t.client(T::recording) == null, "and they don't ask again right away");
        context.waitTicks(60);
        sound("entity.rabbit.ambient", "0 -59 2");
        RecordScreen left = screen();
        t.shot("noises_2_pass");
        t.button("Let someone else do this");
        context.waitTicks(130);
        context.runOnClient(c -> T.<java.util.Map<?, ?>>get(Hearing.class, "snoozedUntil").clear());
        sound("entity.rabbit.hurt", "0 -59 2");
        context.waitTicks(30);
        T.check(t.client(T::recording) == null, "a mob that's left to someone else doesn't ask again");
        context.runOnClient(c -> T.call(Hearing.class, "choose", left.key()));
        context.waitTicks(10);
        String told = t.client(c -> ((com.voidrecord.test.mixin.HudAccessor) TestCompat.hud(c)).getOverlayMessageString().getString());
        T.check(t.client(T::recording) == null && told.startsWith("You let someone else record Rabbit"), "not even from the list: " + told);
        t.shot("noises_3_told");
        context.runOnClient(c -> T.<java.util.Map<?, ?>>get(Hearing.class, "passedUntil").clear());
        sound("entity.rabbit.hurt", "0 -59 2");
        screen();
        t.button("Later");
        context.waitTicks(130);
        option(RecordOption.VOICE_ALL_MOB_NOISES, 0);
        sound("entity.sheep.ambient", "0 -59 2");
        screen();
        T.check(t.client(c -> T.<Integer>call(Hearing.class, "queued")) == 0, "nothing is queued when it is off");
        closeAll();
    }

    private void unheard() {
        command("setblock 0 -60 2 chest");
        context.waitTicks(20);
        closeAll();
        context.runOnClient(c -> c.player.setXRot(35));
        context.waitTicks(5);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTicks(20);
        T.check(t.client(c -> ClientCompat.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen), "the chest is open: " + screenName());
        context.runOnClient(c -> c.player.closeContainer());
        context.waitTicks(25);
        String first = t.client(T::recording);
        T.check("minecraft:block.chest.open".equals(first), "the chest asks once it is closed: " + first);
        context.runOnClient(c -> ClientCompat.screen().onClose());
        context.waitTicks(25);
        String second = t.client(T::recording);
        T.check("minecraft:block.chest.close".equals(second), "and then its other sound: " + second);
        closeAll();

        sound("entity.pig.ambient", "0 -59 2");
        sound("entity.cow.ambient", "0 -59 2");
        context.waitTicks(25);
        first = t.client(T::recording);
        context.runOnClient(c -> ClientCompat.screen().onClose());
        context.waitTicks(25);
        second = t.client(T::recording);
        T.check(first != null && second != null && !first.equals(second), "two at once ask one after the other: " + first + ", " + second);
        closeAll();

        option(RecordOption.REQUIRED_MATCH, 0);
        command("fill -8 -61 3 8 -61 3 redstone_block", "fill -8 -60 3 8 -60 3 powered_rail[shape=east_west,powered=true]", "setblock -9 -60 3 stone", "setblock 9 -60 3 stone",
                "summon minecart 0 -60 3 {Motion:[0.3d,0d,0d]}");
        boolean found = false;

        for (int i = 0; i < 60 && !found; i++) {
            context.waitTicks(5);
            String open = t.client(T::recording);
            found = "minecraft:entity.minecart.riding".equals(open);

            if (open != null && !found) {
                T.log("closing " + open);
                context.runOnClient(c -> ClientCompat.screen().onClose());
            }
        }

        T.check(found, "a rolling minecart asks");

        if (found) {
            float before = Audio.loudest(() -> context.waitTicks(20));
            T.check(before < 0.003f, "it is silent until then: " + before);
            recordFor(35, tone());
            stop();
            t.button("Complete");
            option(RecordOption.ASK_WHEN, RecordOption.OWN_ACTIONS);
            context.waitTicks(10);
            closeAll();
            float after = Audio.loudest(() -> context.waitTicks(40));
            T.check(after > 0.01f, "the minecart that is rolling already uses the recording: " + after);
            option(RecordOption.ASK_WHEN, RecordOption.NEAR);
        }

        command("kill @e[type=minecart]");
        closeAll();
        context.runOnClient(c -> c.level.playLocalSound(200, 0, 200, net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER, net.minecraft.sounds.SoundSource.WEATHER, 10000, 1, false));
        context.waitTicks(25);
        T.check("minecraft:entity.lightning_bolt.thunder".equals(t.client(T::recording)), "thunder asks from far away: " + t.client(T::recording));
        closeAll();
    }

    /** Needs Void Paint, see the option -Pmods. */
    public static void together(ClientGameTestContext context) {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("paintedvoid")) {
            T.log("skipped, Void Paint is not there");
            return;
        }

        play(context, 1280, 720, Solo::drawAndRecord);
    }

    private String screenName() {
        return t.client(c -> ClientCompat.screen() == null ? "none" : ClientCompat.screen().getClass().getSimpleName());
    }

    private void closePainters() {
        for (int i = 0; i < 6 && !screenName().equals("none"); i++) {
            context.runOnClient(c -> ClientCompat.screen().onClose());
            context.waitTicks(3);
        }
    }

    private void drawAndRecord() {
        closePainters();
        option(RecordOption.ASK_WHEN, RecordOption.OWN_ACTIONS);
        command("gamemode creative @a");
        context.runOnClient(c -> c.player.setXRot(80));
        context.waitTicks(5);
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
        context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(30);
        T.check(screenName().equals("PaintScreen"), "the painter comes first: " + screenName());
        t.shot("together_1_painter");
        closePainters();
        context.waitTicks(30);
        T.check(screenName().equals("RecordScreen"), "the recorder comes after it: " + screenName());
        t.shot("together_2_recorder");

        // a painter that opens in the middle of a recording has to wait
        context.getInput().pressKey(InputConstants.KEY_R);
        context.waitTicks(5);
        Object recorder = t.client(c -> ClientCompat.screen());
        command("setblock 1 -60 1 gold_block", "give @a emerald");
        context.waitTicks(40);
        T.check(t.client(c -> ClientCompat.screen()) == recorder && ((RecordScreen) recorder).isRecording(), "the painter does not close the recorder: " + screenName());
        context.runOnClient(c -> ClientCompat.screen().onClose());
        context.waitTicks(15);
        T.check(screenName().equals("PaintScreen"), "the painter opens after the recorder: " + screenName());
        closePainters();
        closeAll();
        closePainters();
        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(null)));
        context.waitTicks(3);
        command("give @a diamond");
        context.waitTicks(20);
        T.check(screenName().equals("DoOverScreen"), "the painter does not close the list: " + screenName());
        context.runOnClient(c -> ClientCompat.open(null));
        int ticks = 0;

        while (screenName().equals("none") && ticks < 100) {
            context.waitTick();
            ticks++;
        }

        T.check(screenName().equals("PaintScreen"), "it opens after the list: " + screenName() + " after " + ticks + " ticks");
        closePainters();
        closeAll();

        for (int[] size : new int[][] {{1280, 720}, {640, 480}, {640, 400}}) {
            context.getInput().resizeWindow(size[0], size[1]);
            context.waitTicks(5);
            context.runOnClient(c -> ClientCompat.open(new PauseScreen(true)));
            context.waitTicks(5);
            t.shot("together_3_pause_" + size[1]);
            t.button("Void Paint...");
            context.waitTicks(3);
            T.check(screenName().equals("OptionsScreen"), "Void Paint has a button at " + size[1]);
            context.runOnClient(c -> ClientCompat.screen().onClose());
            context.waitTicks(3);
            T.check(t.client(c -> ClientCompat.screen() instanceof net.minecraft.client.gui.screens.PauseScreen), "goes back to the pause menu");
            t.button("Do-over Sounds");
            context.waitTicks(3);
            T.check(screenName().equals("DoOverScreen"), "Void Record has a button at " + size[1]);
            context.runOnClient(c -> ClientCompat.open(null));
            context.waitTicks(5);
        }

        context.getInput().resizeWindow(1280, 720);
    }

    private String listed() {
        return t.client(c -> T.<List<Identifier>>call(DoOverScreen.class, "sounds").stream().map(k -> k.getPath().split("\\.")[1]).collect(java.util.stream.Collectors.joining(" ")));
    }

    private void browse() {
        option(RecordOption.REQUIRED_MATCH, 0);
        String[] sounds = {"entity.pig.ambient", "entity.cow.ambient", "block.wood.break"};

        for (String id : sounds) {
            sound(id, "0 -59 2");
            RecordScreen screen = screen();
            List<Pcm> originals = T.get(screen, "originals");
            recordFor(40, Audio.inBuzz(originals.get(0)));
            stop();
            t.button("Complete");
            context.waitTicks(10);
        }

        context.runOnClient(c -> ClientCompat.open(new PauseScreen(true)));
        context.waitTicks(5);
        t.shot("menu_1_pause");
        t.button("Do-over Sounds");
        context.waitTicks(5);
        T.check(t.client(c -> ClientCompat.screen() instanceof DoOverScreen), "the pause menu opens the list");
        t.shot("menu_2_list");
        T.check(listed().equals("wood cow pig"), "sorted by newest at first: " + listed());
        t.button("Sort");
        context.waitTicks(3);
        T.check(listed().equals("cow pig wood"), "sorted by name: " + listed());
        t.button("Sort");
        context.waitTicks(3);
        t.shot("menu_2_newest");
        context.runOnClient(c -> {
            Identifier pig = Identifier.withDefaultNamespace("entity.pig.ambient");
            T.call(com.voidrecord.client.ClientTakes.class, "accept", pig, T.call(com.voidrecord.client.ClientTakes.class, "voice", pig), T.call(com.voidrecord.client.ClientTakes.class, "take", pig));
        });
        T.check(listed().equals("pig wood cow"), "recording one again puts it first: " + listed());
        String saved = world.getServer().computeOnServer(s -> {
            var again = new com.voidrecord.RecordServer(s);
            return T.<java.util.Map<Identifier, ?>>get(again, "voices").keySet().stream().map(k -> k.getPath().split("\\.")[1]).collect(java.util.stream.Collectors.joining(" "));
        });
        T.check(saved.equals("pig cow wood"), "the order is the same after loading the world again, newest last: " + saved);
        t.button("Sort");
        context.waitTicks(3);
        float played = Audio.loudest(() -> {
            t.button("Play");
            context.waitTicks(30);
        });
        T.check(played > 0.03f, "Play in the paused list: " + played);
        t.button("Sound Settings");
        context.waitTicks(3);
        T.check(screenName().equals("SoundSettingsScreen"), "Sound Settings opens " + screenName());

        t.button("New Effect");
        context.waitTicks(2);
        t.shot("menu_2_settings_picker");
        t.button("Volume");
        context.waitTicks(2);
        context.runOnClient(c -> {
            Object panel = T.get(ClientCompat.screen(), "panel");
            List<com.voidrecord.audio.Effect> all = T.get(panel, "effects");
            T.check(all.size() == 1, "the picker works here too: " + all);
            all.set(0, all.get(0).with(0, 50));
            all.add(0, com.voidrecord.audio.Effect.of("TAPE", List.of(-12)));
            T.<java.util.function.Consumer<List<com.voidrecord.audio.Effect>>>get(panel, "change").accept(all);
            TestCompat.resize(ClientCompat.screen());
        });
        context.waitTicks(2);

        Identifier cow = Identifier.withDefaultNamespace("entity.cow.ambient");
        previewPitch(cow, 1.5f, "with game effects, Play has the pitch of the game");
        T.check(enginePitch("entity.cow.ambient") == 1.5f, "the game changes the pitch");
        t.button("Game Effects: ON");
        context.waitTicks(2);
        t.shot("menu_2_settings");
        previewPitch(cow, 1, "and without them its own");
        float tuned = Audio.loudest(() -> {
            t.button("Play");
            context.waitTicks(30);
        });
        T.check(tuned > 0.005f && tuned < played * 0.8f, "50% is quieter: " + tuned + ", before " + played);
        t.button("Done");
        context.waitTicks(3);
        t.shot("menu_2_tuned");
        context.runOnClient(c -> ClientCompat.open(null));
        context.waitTicks(10);
        var expected = com.voidrecord.audio.Tuning.old(-12, 50, true);
        T.check(T.<java.util.Map<Identifier, ?>>get(server(), "tunings").equals(java.util.Map.of(cow, expected)), "the server has it");
        T.check(world.getServer().computeOnServer(s -> T.<java.util.Map<Identifier, ?>>get(new com.voidrecord.RecordServer(s), "tunings")).equals(java.util.Map.of(cow, expected)), "and saved it");
        T.check(enginePitch("entity.cow.ambient") == 1 && enginePitch("entity.pig.ambient") == 1.5f, "without game effects it stays the same, and others don't");
        float inWorld = loudest("entity.cow.ambient");
        T.check(inWorld > 0.003f, "it plays in the world: " + inWorld);
        context.runOnClient(c -> {
            Object take = T.call(com.voidrecord.client.ClientTakes.class, "take", cow);
            float was = ((com.voidrecord.audio.Take) take).toPcm().seconds();
            float now = expected.apply(((com.voidrecord.audio.Take) take).toPcm()).seconds();
            T.check(Math.abs(now / was - 2) < 0.05f, "an octave lower is twice as long: " + was + ", " + now);
        });
        world.getServer().runOnServer(s -> T.call(server(), "put", cow, T.<java.util.Map<Identifier, ?>>get(server(), "voices").get(cow), T.<java.util.Map<Identifier, ?>>get(server(), "takes").get(cow), com.voidrecord.audio.Tuning.NONE));
        context.waitTicks(10);
        T.check(T.<java.util.Map<Identifier, ?>>get(server(), "tunings").isEmpty() && t.client(c -> T.call(com.voidrecord.client.ClientTakes.class, "tuning", cow)).equals(com.voidrecord.audio.Tuning.NONE), "recording it again resets them");
        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(new PauseScreen(true))));
        context.waitTicks(5);
        var alex = new com.voidrecord.Voice("Alex", 80f);
        world.getServer().runOnServer(s -> T.call(server(), "put", cow, alex, T.<java.util.Map<Identifier, ?>>get(server(), "takes").get(cow), com.voidrecord.audio.Tuning.NONE));
        context.waitTicks(10);

        for (int only = 1; only >= 0; only--) {
            option(RecordOption.ONLY_OWN_DO_OVERS, only);
            context.waitTicks(5);
            context.runOnClient(c -> ClientCompat.open(null));
            context.waitTicks(5);
            world.getServer().runOnServer(s -> server().onRequest(s.getPlayerList().getPlayers().get(0), cow, true));
            context.waitTicks(20);
            T.check((t.client(T::recording) == null) == (only == 1), "asking the server for the sound of someone else, option " + only + ": " + t.client(T::recording));
            closeAll();
            context.runOnClient(c -> ClientCompat.open(new DoOverScreen(new PauseScreen(true))));
            context.waitTicks(5);
            t.shot("menu_2_only_own_" + only);
            boolean active = t.client(c -> ((net.minecraft.client.gui.components.AbstractSelectionList<?>) T.<Object>get(ClientCompat.screen(), "list")).children().stream().findFirst().map(e -> T.<net.minecraft.client.gui.components.Button>get(e, "doOver").active).orElseThrow());
            T.check(active == (only == 0), "the button for it is " + (active ? "on" : "off"));
            boolean settings = t.client(c -> ((net.minecraft.client.gui.components.AbstractSelectionList<?>) T.<Object>get(ClientCompat.screen(), "list")).children().stream().findFirst().map(e -> T.<net.minecraft.client.gui.components.Button>get(e, "settings").active).orElseThrow());
            T.check(settings == active, "and the one for its settings too");
            context.runOnClient(c -> ClientCompat.open(null));
            context.runOnClient(c -> T.call(ClientTakes.class, "change", cow, com.voidrecord.audio.Tuning.old(3, 70, false)));
            context.waitTicks(10);
            boolean changed = T.<java.util.Map<Identifier, ?>>get(server(), "tunings").containsKey(cow);
            int count = t.client(c -> T.<com.voidrecord.audio.Tuning>call(ClientTakes.class, "tuning", cow)).effects().list().size();
            T.check(changed == (only == 0) && count == (changed ? 2 : 0), "changing them anyway: " + changed + ", effects here " + count);
        }

        option(RecordOption.ONLY_OWN_DO_OVERS, 1);
        String me = t.client(c -> c.player.getName().getString());
        world.getServer().runOnServer(s -> T.call(server(), "put", cow, new com.voidrecord.Voice(me, 80f), T.<java.util.Map<Identifier, ?>>get(server(), "takes").get(cow), com.voidrecord.audio.Tuning.NONE));
        context.waitTicks(10);
        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(new PauseScreen(true))));
        context.waitTicks(5);
        t.button("Do-over");
        RecordScreen screen = screen();
        T.check(screen.key().getPath().equals("entity.cow.ambient"), "Do-over opens the recorder for the first one: " + screen.key());
        t.button("Later");
        context.waitTicks(5);
        T.check(t.client(c -> ClientCompat.screen() instanceof DoOverScreen), "goes back to the list");
        T.check(recorded("entity.cow.ambient"), "the old recording stays");
        t.button("Recorded");
        t.button("Heard");
        context.waitTicks(3);
        t.shot("menu_3_all");
        t.button("Void Record Options");
        context.waitTicks(5);
        t.button("Record a Test");
        context.waitTicks(20);
        Audio.say(tone());
        context.waitTicks(14);
        t.shot("menu_4_options");
        t.button("Stop");
        context.waitTicks(2);
        t.button("Play Back");
        context.waitTicks(4);
        T.check(t.hasButton("Stop Playing"), "the test can be played back");
        t.button("Stop Playing");
        t.move(640 / 2.0, 200);
        context.getInput().scroll(-100);
        context.waitTicks(5);
        t.shot("menu_5_world_options");
        context.runOnClient(c -> ClientCompat.screen().onClose());
        context.waitTicks(20);

        // the smallest window that the game makes a GUI for
        context.getInput().resizeWindow(640, 480);
        context.waitTicks(10);
        context.runOnClient(c -> ClientCompat.open(new PauseScreen(true)));
        context.waitTicks(5);
        t.shot("small_1_pause");
        t.button("Do-over Sounds");
        context.waitTicks(5);
        t.shot("small_2_list");
        t.button("Record");
        screen = screen();
        recordFor(40, Audio.inBuzz(T.<List<Pcm>>get(screen, "originals").get(0)));
        stop();
        option(RecordOption.REQUIRED_MATCH, 40);
        context.waitTicks(5);
        t.shot("small_3_recorder");
        t.button("Effects");
        context.waitTicks(2);
        t.button("New Effect");
        context.waitTicks(2);
        t.button("Echo");
        context.waitTicks(20);
        t.shot("small_4_effects");
        t.button("< Original");
        context.waitTicks(3);
        context.getInput().resizeWindow(960, 540);
        context.waitTicks(5);
        t.shot("small_5_roomy");
        context.runOnClient(c -> ClientCompat.screen().onClose());
        context.waitTicks(5);
        context.runOnClient(c -> ClientCompat.open(null));
        context.getInput().resizeWindow(1280, 720);
    }

    /** The second wave of the recorder, which is only there with game effects. */
    private void inGame(RecordScreen screen, Identifier key) {
        int height = t.client(c -> T.get(screen, "waveH"));
        T.check(T.<Boolean>get(screen, "showsGame"), "game effects are on, so there's a second wave");
        context.getInput().pressKey(InputConstants.KEY_F);
        context.waitTicks(2);
        T.check(playingPitch() == 1, "P plays it the way it was recorded: " + playingPitch());
        java.util.Set<Float> pitches = new java.util.TreeSet<>();
        boolean fits = true;

        for (int i = 0; i < 8; i++) {
            context.getInput().pressKey(InputConstants.KEY_V);
            context.waitTicks(3);
            float pitch = playingPitch();
            pitches.add(pitch);
            float[] wave = T.get(screen, "gameWave"), mine = T.get(screen, "takeWave");
            fits &= pitch == T.<Float>get(T.get(screen, "game"), "pitch") && Math.abs(wave.length * pitch - mine.length) < 3;
            if (i == 0) t.shot("game_1_playing");
            context.waitTicks(3);
        }

        T.check(pitches.size() > 4, "G plays it at random pitches: " + pitches);
        T.check(fits, "the second wave is as long as what plays");
        context.waitTicks(40);
        float loud = Audio.loudest(() -> {
            double[] at = t.client(c -> {
                var b = T.<net.minecraft.client.gui.components.Button>get(screen, "playGameButton");
                return new double[] {b.getX() + 10, b.getY() + 8};
            });
            t.click(at[0], at[1]);
            context.waitTicks(30);
        });
        T.check(loud > 0.05f, "its button plays it too: " + loud);

        // the game plays this one quietly
        context.runOnClient(c -> {
            for (int i = 0; i < 16; i++) T.call(type("GameSound"), "heard", key, 1f, 0.4f, net.minecraft.sounds.SoundSource.BLOCKS);
        });
        float[] levels = new float[3];

        for (int i = 0; i < 3; i++) {
            double slider = i == 2 ? 0.5 : 1;
            int button = i == 0 ? InputConstants.KEY_F : InputConstants.KEY_V;
            context.runOnClient(c -> c.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.BLOCKS).set(slider));
            levels[i] = Audio.loudest(() -> {
                context.getInput().pressKey(button);
                context.waitTicks(30);
            });
            float volume = t.client(c -> T.get(type("Playback"), "playing") instanceof net.minecraft.client.resources.sounds.SoundInstance p ? p.getVolume() : -1f);
            float wanted = i == 0 ? 1 : i == 1 ? 0.4f : 0.2f;
            T.check(Math.abs(volume - wanted) < 0.01f, "volume " + volume + ", wanted " + wanted);
            if (i == 1) t.shot("game_1_quiet");
        }

        T.check(Math.abs(levels[1] / levels[0] - 0.4f) < 0.1f && Math.abs(levels[2] / levels[0] - 0.2f) < 0.07f, "and that's how loud it is: " + java.util.Arrays.toString(levels));
        context.runOnClient(c -> {
            c.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.BLOCKS).set(1.0);
            T.call(type("GameSound"), "clear");
        });
        t.shot("game_2_done");
        t.button("Game Effects: ON");
        context.waitTicks(3);
        T.check(!T.<Boolean>get(screen, "showsGame") && T.get(screen, "playGameButton") == null && T.<Integer>get(screen, "waveH") >= height, "without game effects there's no second wave");
        t.shot("game_3_off");
        context.runOnClient(c -> T.call(type("Playback"), "stop"));
        context.getInput().pressKey(InputConstants.KEY_V);
        context.waitTicks(2);
        T.check(t.client(c -> T.get(type("Playback"), "playing")) == null, "and G does nothing");
        t.button("Game Effects: OFF");
        context.waitTicks(3);
        T.check(T.<Boolean>get(screen, "showsGame") && screen.isComplete(), "turning them on again brings it back, with the same recording");
        option(RecordOption.TOGGLE_GAME_EFFECTS, 0);
        option(RecordOption.GAME_EFFECTS, 0);
        context.waitTicks(3);
        T.check(!T.<Boolean>get(screen, "showsGame"), "it follows the options of the host");
        option(RecordOption.GAME_EFFECTS, 1);
        option(RecordOption.TOGGLE_GAME_EFFECTS, 1);
        context.waitTicks(3);
        T.check(T.<Boolean>get(screen, "showsGame"), "both ways");
    }

    private float playingPitch() {
        return t.client(c -> ((net.minecraft.client.resources.sounds.SoundInstance) T.<Object>get(type("Playback"), "playing")).getPitch());
    }

    private static Pcm tone() {
        float[] s = new float[32000];

        for (int i = 0; i < s.length; i++) {
            s[i] = (float) Math.sin(i * 0.1) * 0.5f;
        }

        return new Pcm(32000, s);
    }

    /** Uses the copies of real recordings in the folder -Dvoidrecord.old, one folder per world. */
    /** Recordings that were made with Void Record in another world. */
    public static void importingOurs(ClientGameTestContext context) {
        play(context, 1280, 720, Solo::importOurs);
    }

    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    /** What the sound engine makes of a sound that the game plays higher. */
    private void previewPitch(Identifier key, float expected, String what) {
        context.runOnClient(c -> {
            for (int i = 0; i < 16; i++) T.call(type("GameSound"), "heard", key, 1.5f, 1f, net.minecraft.sounds.SoundSource.MASTER);
        });
        t.button("Play");
        context.waitTicks(10);
        float pitch = t.client(c -> ((net.minecraft.client.resources.sounds.SoundInstance) T.<Object>get(type("Playback"), "playing")).getPitch());
        T.check(pitch == expected, what + ": " + pitch);
    }

    private static Class<?> type(String name) {
        try {
            return Class.forName("com.voidrecord.client." + name);
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }

    /** The effects are saved separately, so the finished recording has to sound like it did in the recorder. */
    private void sameLater(Pcm sound) {
        for (var kind : com.voidrecord.audio.Effect.Kind.values()) {
            var effects = new com.voidrecord.audio.Effects(List.of(com.voidrecord.audio.Effect.of(kind)));
            Object result = T.call(RecordScreen.class, "calculate", sound, effects, List.of(), com.voidrecord.audio.Cleaner.Mode.values()[0]);
            Pcm now = T.get(result, "sound"), plain = T.get(result, "plain");
            float[] a = now.samples(), b = new com.voidrecord.audio.Tuning(effects, false).apply(com.voidrecord.audio.Take.of(plain).toPcm()).samples();
            double off = 0, all = 1e-9;
            for (int i = 0; i < Math.min(a.length, b.length); i++) {
                off += (a[i] - b[i]) * (a[i] - b[i]);
                all += a[i] * a[i];
            }
            T.check(Math.abs(a.length - b.length) < 700 && Math.sqrt(off / all) < 0.001, kind.title + " sounds the same later, off by " + Math.round(Math.sqrt(off / all) * 1000) / 10f + "%, samples " + a.length + " " + b.length);
        }

        var many = new com.voidrecord.audio.Effects(java.util.Collections.nCopies(20, com.voidrecord.audio.Effect.of("CROWD", List.of(10, 100))));
        long start = System.nanoTime();
        new com.voidrecord.audio.Tuning(many, false).apply(new Pcm(32000, java.util.Arrays.copyOf(sound.samples(), 32000 * 15)));
        System.out.println("[voidrecord-test] ok   20 crowds on 15 seconds take " + (System.nanoTime() - start) / 1000000 + " ms");
        T.check(com.voidrecord.audio.Effects.parse(many.toString()).equals(many) && com.voidrecord.audio.Effects.parse("NEWER 3;ECHO 99999 x;REVERSE;;PITCH 900").toString().equals("REVERSE;PITCH 12"), "reading effects back: " + com.voidrecord.audio.Effects.parse("NEWER 3;ECHO 99999 x;REVERSE;;PITCH 900"));
    }

    private float enginePitch(String id) {
        return t.client(c -> {
            var sound = new net.minecraft.client.resources.sounds.SimpleSoundInstance(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id(id)), net.minecraft.sounds.SoundSource.NEUTRAL, 1, 1.5f, net.minecraft.util.RandomSource.create(), 0, 0, 0);
            TestSounds.choose(sound, c.getSoundManager());
            return ((com.voidrecord.test.mixin.SoundEngineInvoker) ((com.voidrecord.client.mixin.SoundManagerAccessor) c.getSoundManager()).getSoundEngine()).callCalculatePitch(sound);
        });
    }

    /** Every effect with its lowest, normal and highest settings. */
    private void effects(RecordScreen screen, Pcm sound) {
        StringBuilder slow = new StringBuilder();

        for (var kind : com.voidrecord.audio.Effect.Kind.values()) {
            for (int which = 0; which < 3; which++) {
                var effect = com.voidrecord.audio.Effect.of(kind);

                for (int i = 0; i < kind.settings.size() && which != 1; i++) {
                    effect = effect.with(i, which == 0 ? kind.settings.get(i).min() : kind.settings.get(i).max());
                }

                for (Pcm in : new Pcm[] {sound, new Pcm(32000, new float[] {0.5f}), tone(), new Pcm(32000, new float[32000 * 15])}) {
                    long start = System.nanoTime();
                    Pcm out = new com.voidrecord.audio.Effects(List.of(effect)).apply(in);
                    long ms = (System.nanoTime() - start) / 1000000;
                    boolean fine = out.samples().length > 0 && out.seconds() <= 15;

                    for (float s : out.samples()) {
                        fine &= Float.isFinite(s) && Math.abs(s) < 50;
                    }

                    if (!fine) T.check(false, effect + " with " + in.samples().length + " samples gives " + out.samples().length + ", peak " + out.peak());
                    if (ms > 150) slow.append(effect).append(' ').append(ms).append(" ms, ");
                    if (which == 1 && in == sound && kind != com.voidrecord.audio.Effect.Kind.VOLUME) T.check(!java.util.Arrays.equals(out.samples(), in.samples()) && out.peak() > 0.02f, kind.title + " does something: " + in.seconds() + " s to " + out.seconds() + " s, peak " + in.peak() + " to " + out.peak());
                }
            }
        }

        sameLater(sound);
        System.out.println("[voidrecord-test] slow: " + slow);
        // the tone has 509 Hz
        Pcm higher = new com.voidrecord.audio.Effects(List.of(com.voidrecord.audio.Effect.of(com.voidrecord.audio.Effect.Kind.PITCH).with(0, 12))).apply(tone());
        int turns = 0;
        for (int i = 8001; i < 24000; i++) if (higher.samples()[i - 1] < 0 && higher.samples()[i] >= 0) turns++;
        T.check(higher.samples().length == 32000 && Math.abs(turns - 509) < 15, "an octave higher and as long as before: " + turns * 2 + " Hz");

        for (String name : new String[] {"Robot", "Reverse", "Cave"}) {
            t.button("New Effect");
            context.waitTicks(2);
            t.button(name);
            context.waitTicks(4);
        }

        context.waitTicks(20);
        t.shot("effects_3_several");
        List<?> list = T.get(T.get(screen, "effects"), "list");
        T.check(list.size() == 4, "they are in the list: " + list);
        t.button("Delete Effect");
        t.button("Delete Effect");
        t.button("Delete Effect");
        context.waitTicks(20);
        list = T.get(T.get(screen, "effects"), "list");
        T.check(list.size() == 1 && list.toString().contains("ECHO"), "Delete takes away the selected one, and then the one before: " + list);
    }

    private void importOurs() {
        float[] s = new float[32000];

        for (int i = 0; i < s.length; i++) {
            s[i] = (float) Math.sin(i * 0.05) * 0.4f;
        }

        var take = com.voidrecord.audio.Take.of(new com.voidrecord.audio.Pcm(32000, s));
        Identifier cow = id("entity.cow.ambient"), pig = id("entity.pig.ambient"), sheep = id("entity.sheep.ambient"), goat = id("entity.goat.ambient");
        world.getServer().runOnServer(x -> T.call(server(), "put", cow, new com.voidrecord.Voice("Me", 80f), take, com.voidrecord.audio.Tuning.NONE));
        Path here = world.getServer().computeOnServer(x -> x.getWorldPath(LevelResource.ROOT)).toAbsolutePath().normalize();
        Path other = here.getParent().resolve("Our Old World/voidrecord");

        try {
            Files.createDirectories(other);

            for (String name : new String[] {"entity.cow.ambient", "entity.pig.ambient", "entity.sheep.ambient", "entity.goat.ambient", "gone.mod.sound"}) {
                Files.copy(here.resolve("voidrecord/minecraft__entity.cow.ambient.wav"), other.resolve((name.startsWith("gone") ? "gone__" : "minecraft__") + name + ".wav"));
            }

            Files.writeString(other.resolve("minecraft__entity.wolf.growl.wav"), "not a sound");
            Files.writeString(other.resolve("voices.txt"), "minecraft:entity.sheep.ambient\tAlex\t71.5\nminecraft:entity.pig.ambient\tSteve\t-1.0\nminecraft:entity.cow.ambient\tAlex\t99.0\nminecraft:entity.goat.ambient\tSteve\t50.0\n");
            Files.writeString(other.resolve("tunings.txt"), "minecraft:entity.pig.ambient\t5\t60\nminecraft:entity.cow.ambient\t3\t30\n");
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(null)));
        context.waitTicks(5);
        t.button("Import Recordings");
        context.waitFor(c -> t(c), 400);

        for (int i = 0; i < 20 && !t.client(c -> T.<com.voidrecord.net.Payloads.Source>call(ClientCompat.screen(), "source")).world().equals("Our Old World"); i++) {
            t.button("From");
            context.waitTicks(1);
        }

        var source = t.client(c -> T.<com.voidrecord.net.Payloads.Source>call(ClientCompat.screen(), "source"));
        T.check(source.world().equals("Our Old World") && source.files() == 6 && source.sounds() == 4 && !source.isSoundMimic(), "finds it: " + source);
        context.waitTicks(3);
        t.shot("import_ours_1_found");
        t.button("Import");
        context.waitFor(c -> ClientCompat.screen() != null && T.get(ClientCompat.screen(), "done") != null, 1200);
        var done = t.client(c -> T.<com.voidrecord.net.Payloads.ImportDone>get(ClientCompat.screen(), "done"));
        T.check(done.sounds() == 3 && done.broken().equals(List.of("minecraft__entity.wolf.growl.wav")), "brings over what works: " + done);
        context.waitTicks(3);
        t.shot("import_ours_2_done");
        context.runOnClient(c -> ClientCompat.open(null));
        context.waitTicks(20);
        var voices = T.<java.util.Map<Identifier, com.voidrecord.Voice>>get(server(), "voices");
        T.check(List.copyOf(voices.keySet()).equals(List.of(cow, sheep, pig, goat)), "in the same order: " + voices.keySet());
        T.check(voices.get(cow).player().equals("Me") && voices.get(sheep).equals(new com.voidrecord.Voice("Alex", 71.5f)) && voices.get(pig).isImported(), "with who made them, and mine stays: " + voices);
        var settings = java.util.Map.of(pig, com.voidrecord.audio.Tuning.old(5, 60, false));
        T.check(T.get(server(), "tunings").equals(settings), "with their settings: " + T.get(server(), "tunings"));
        T.check(world.getServer().computeOnServer(x -> T.get(new com.voidrecord.RecordServer(x), "tunings")).equals(settings), "which are saved");
        T.check(t.client(c -> T.call(ClientTakes.class, "tuning", pig)).equals(settings.get(pig)) && t.client(c -> T.call(ClientTakes.class, "tuning", cow)).equals(com.voidrecord.audio.Tuning.NONE), "and arrive at the client");
        T.check(t.client(c -> T.<java.util.Map<?, ?>>get(ClientTakes.class, "TAKES").size()) == 4, "all arrived");
        T.check(java.util.Arrays.equals(T.<java.util.Map<Identifier, com.voidrecord.audio.Take>>get(server(), "takes").get(goat).decode(), T.<java.util.Map<Identifier, com.voidrecord.audio.Take>>get(server(), "takes").get(cow).decode()), "they sound the same");
    }

    private void importOld() {
        Path old = Path.of(System.getProperty("voidrecord.old", "/tmp/opencode/vr/voices"));

        if (!Files.isDirectory(old)) {
            T.log("skipped, there are no old recordings in " + old);
            return;
        }

        Path saves = world.getServer().computeOnServer(s -> s.getWorldPath(LevelResource.ROOT)).toAbsolutePath().normalize().getParent();
        long size = 0;

        try (Stream<Path> worlds = Files.list(old)) {
            for (Path w : worlds.sorted().toList()) {
                Path to = saves.resolve("old " + w.getFileName()).resolve("soundmimic/voices");
                Files.createDirectories(to);

                try (Stream<Path> files = Files.list(w)) {
                    for (Path f : files.toList()) {
                        Files.copy(f, to.resolve(f.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
                        size += Files.size(f);
                    }
                }
            }

            Files.writeString(saves.resolve("old djok/soundmimic/voices/broken.voice"), "SMV1 but not really");
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        T.log("copied " + size / 1000000 + " MB of old recordings");
        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(null)));
        context.waitTicks(5);
        t.button("Import Recordings");
        context.waitFor(c -> t(c), 400);
        context.waitTicks(3);
        t.shot("import_1_found");
        int all = 0;

        for (int i = 0; i < 5; i++) {
            t.button("From");
            context.waitTicks(2);
            t.button("Import");
            context.waitFor(c -> ClientCompat.screen() != null && T.get(ClientCompat.screen(), "done") != null, 1200);
            context.waitTicks(3);
            t.shot("import_2_done_" + i);
            int now = server().count();
            T.log("world " + i + " brings it to " + now + " sounds");
            T.check(now >= all, "more sounds than before");
            all = now;
            t.button("Done");
            context.waitTicks(3);
            t.button("Import Recordings");
            context.waitFor(c -> t(c), 400);
            context.waitTicks(3);

            for (int j = 0; j <= i; j++) {
                t.button("From");
                context.waitTicks(1);
            }
        }

        T.check(all > 200, "imported " + all + " sounds");
        context.runOnClient(c -> ClientCompat.open(null));
        int total = all;
        context.waitFor(c -> T.<java.util.Map<?, ?>>get(ClientTakes.class, "TAKES").size() == total, 600);
        T.check(true, "all of them arrived at the client");
        context.runOnClient(c -> ClientCompat.open(new DoOverScreen(null)));
        context.waitTicks(5);
        t.shot("import_3_list");
        context.runOnClient(c -> ClientCompat.open(null));

        try (Stream<Path> files = Files.walk(saves)) {
            long after = files.filter(f -> f.toString().endsWith(".voice") && !f.endsWith("broken.voice")).mapToLong(f -> f.toFile().length()).sum();
            T.check(after == size, "the old files are still the same size");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean t(net.minecraft.client.Minecraft c) {
        return ClientCompat.screen() != null && ClientCompat.screen().getClass().getSimpleName().equals("ImportScreen") && T.get(ClientCompat.screen(), "sources") != null;
    }
}
