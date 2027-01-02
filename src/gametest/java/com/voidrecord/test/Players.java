package com.voidrecord.test;

import com.voidrecord.test.compat.TestCompat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.resources.Identifier;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/** Two players on one server, each in a client of their own. They wait for each other with files, see "players" in void-record-test.sh. */
public class Players {
    private static final String PIG = "entity.pig.ambient";

    private final ClientGameTestContext context;
    private final T t;
    private final Path shared = Path.of(System.getProperty("voidrecord.shared"));
    private final boolean first;
    private int meetings;

    private Players(ClientGameTestContext context) {
        this.context = context;
        this.t = new T(context);
        this.first = t.client(c -> c.getUser().getName()).equals("Singer");
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(c -> {
            c.options.framerateLimit().set(30);
            c.options.renderDistance().set(2);
        });
    }

    /** Goes on once both players are here. */
    private void meet() {
        int n = meetings++;

        try {
            Files.createDirectories(shared);
            Files.writeString(shared.resolve(n + (first ? "a" : "b")), "");
        } catch (IOException e) {
            throw new AssertionError(e);
        }

        Path other = shared.resolve(n + (first ? "b" : "a"));
        long end = System.currentTimeMillis() + 180_000;

        while (!Files.exists(other)) {
            if (System.currentTimeMillis() > end) {
                throw new AssertionError("The other player did not come to meeting " + n);
            }

            wait(100);
        }
    }

    /** In real time, because the server is another process. */
    private void wait(int milliseconds) {
        long end = System.currentTimeMillis() + milliseconds;

        while (System.currentTimeMillis() < end) {
            context.waitTick();
        }
    }

    private void command(String command) {
        context.runOnClient(c -> c.player.connection.sendCommand(TestCompat.command(command)));
        wait(150);
    }

    private boolean isRecording() {
        return t.client(c -> T.recording(c) != null);
    }

    private static boolean recorded(String id) {
        return com.voidrecord.client.ClientTakes.isRecorded(Identifier.withDefaultNamespace(id));
    }

    private void join() {
        context.runOnClient(client -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(
                TestCompat.screen(), client, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString("127.0.0.1:25598"),
                new net.minecraft.client.multiplayer.ServerData("test", "127.0.0.1:25598", net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null));
        context.waitFor(c -> c.level != null && c.player != null, 1200);
        wait(4000);
    }

    private void prepare() {
        command("voidrecord option ask_when 2");
        command("voidrecord option break_seconds 0");
        command("gamerule spawn_mobs false");
        // new worlds can already have some, and the recorder would open for them
        command("tp @e[type=!player] 0 -500 0");
        command("tp @a 0 -60 0 0 0");
        wait(2500);

        if (isRecording()) {
            context.runOnClient(c -> TestCompat.screen().onClose());
            wait(300);
        }
    }

    private void say(float seconds) {
        float[] s = new float[(int) (32000 * seconds)];

        for (int i = 0; i < s.length; i++) {
            s[i] = (float) (Math.sin(i * 0.04) * (0.3 + 0.2 * Math.sin(i * 0.0012)));
        }

        Audio.say(new com.voidrecord.audio.Pcm(32000, s));
    }

    public static void twoPlayers(ClientGameTestContext context) {
        new Players(context).both();
        T.finish();
    }

    private void both() {
        join();
        meet();

        if (first) {
            prepare();
            command("voidrecord option required_match 0");
            command("voidrecord option ask_when 0");
        } else {
            wait(4500);

            if (isRecording()) {
                context.runOnClient(c -> TestCompat.screen().onClose());
            }
        }

        meet();

        // both hear it at the same time, and only one of them may record it
        if (first) {
            command("playsound minecraft:" + PIG + " neutral @a 0 -59 2");
        }

        wait(1500);
        boolean mine = isRecording();
        mark(mine ? "recorder" : "busy");
        meet();
        T.check(marked("recorder") && marked("busy"), "exactly one of both gets the recorder, here: " + mine);
        t.shot(mine ? "players_1_recorder" : "players_1_busy");
        boolean voice = FabricLoader.getInstance().isModLoaded("voicechat");

        if (mine) {
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(300);
        }

        meet();

        if (voice) {
            wait(500);
            int before = Voice.heard();

            if (mine) {
                say(2.5f);
            }

            wait(2500);

            if (!mine) {
                T.check(Voice.heard() == before, "the voice chat is silent while someone records: " + (Voice.heard() - before));
            }
        } else {
            if (mine) {
                say(1);
            }

            wait(1500);
        }

        meet();

        if (mine) {
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(1500);
            t.button("Complete");
        }

        meet();
        wait(1000);
        T.check(recorded(PIG), "both have the recording");
        T.check(t.client(c -> com.voidrecord.client.ClientTakes.fileFor(net.minecraft.client.resources.sounds.SimpleSoundInstance.forAmbientAddition(
                net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(PIG)))) != null), "and it can be played");
        meet();

        if (voice) {
            int before = Voice.heard();

            if (mine) {
                wait(600);
                say(2.5f);
            }

            wait(3500);

            if (!mine) {
                T.check(Voice.heard() > before + 10, "the voice chat works again afterwards: " + (Voice.heard() - before));
            }
        }

        meet();

        // a do-over reserves it too, and leaving the game gives it back
        if (mine) {
            command("voidrecord option only_own_do_overs 0");
            open(PIG);
            wait(1200);
            T.check(isRecording(), "do-over opens");
        }

        meet();

        if (!mine) {
            open(PIG);
            wait(1200);
            T.check(!isRecording(), "nobody else can do it over at the same time");
            t.shot("players_2_busy");
        }

        meet();

        if (mine) {
            context.runOnClient(TestCompat::leave);
            wait(1500);
            context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
            meet();
            join();
            T.check(recorded(PIG), "still recorded after joining again");
            wait(1000);
            T.check(t.client(c -> T.<java.util.Map<?, ?>>get(com.voidrecord.client.ClientTakes.class, "TAKES").size()) == 1, "and it was sent again");
        } else {
            meet();
            wait(500);
            open(PIG);
            wait(1200);
            T.check(isRecording(), "free again after the other one left");
            context.runOnClient(c -> TestCompat.screen().onClose());
        }

        meet();
        leave();
    }

    /** Whoever is closer to a sound gets to record it. Also the settings of a finished recording. */
    public static void closest(ClientGameTestContext context) {
        new Players(context).distances();
        T.finish();
    }

    private String recordingKey() {
        return t.client(c -> T.recording(c) == null ? "nothing" : T.recording(c).replace("minecraft:", ""));
    }

    private void closeRecorder() {
        if (isRecording()) {
            context.runOnClient(c -> TestCompat.screen().onClose());
        }

        wait(500);
    }

    private Object tuning(String id) {
        return t.client(c -> T.call(com.voidrecord.client.ClientTakes.class, "tuning", Identifier.withDefaultNamespace(id)));
    }

    private void distances() {
        join();
        meet();

        if (first) {
            prepare();
            command("difficulty peaceful"); // slimes hurt players in flat worlds
            command("voidrecord option required_match 0");
            command("voidrecord option ask_when 0");
        } else {
            wait(4500);
        }

        meet();
        // steps and the like would open recorders in between
        context.runOnClient(c -> {
            java.util.Map<Identifier, Long> snoozed = T.get(com.voidrecord.client.Hearing.class, "snoozedUntil");
            net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet().stream()
                    .filter(k -> k.getPath().startsWith("entity.player.") || k.getPath().startsWith("entity.slime.") || k.getPath().startsWith("block.") && !k.getPath().startsWith("block.chest."))
                    .forEach(k -> snoozed.put(k, Long.MAX_VALUE));
        });
        closeRecorder();
        String[] sounds = {"entity.cow.ambient", "entity.sheep.ambient", "entity.chicken.ambient", "entity.wolf.growl", "entity.horse.ambient", "entity.goat.ambient"};

        for (int i = 0; i < sounds.length; i++) {
            // they take turns at being closer, and at being the one who runs the command
            boolean closer = first == (i % 2 == 0);
            command("tp @s 0 -60 " + (closer ? 3 : 8) + " 0 0");
            wait(2500);
            closeRecorder();
            meet();

            if (first == (i % 4 < 2)) {
                command("playsound minecraft:" + sounds[i] + " neutral @a 0 -59 0");
            }

            wait(2000);
            String got = recordingKey();
            T.check(got.equals(closer ? sounds[i] : "nothing"), sounds[i] + ", " + (closer ? "closer" : "farther") + ": " + got);

            if (i == 0) {
                t.shot("closest_1_" + (closer ? "closer" : "farther"));
            }

            meet();
            closeRecorder();
            meet();
        }

        // the closer one is recording already, so the other one gets the next sound
        command("tp @s 0 -60 " + (first ? 3 : 8) + " 0 0");
        wait(2500);
        closeRecorder();
        meet();

        if (first) {
            open(PIG);
            wait(1000);
            T.check(isRecording(), "the closer one is recording");
        }

        meet();

        if (!first) {
            command("playsound minecraft:entity.donkey.ambient neutral @a 0 -59 0");
        }

        wait(2000);
        T.check(recordingKey().equals(first ? PIG : "entity.donkey.ambient"), "the farther one gets it when the closer one is busy: " + recordingKey());
        meet();
        closeRecorder();
        context.runOnClient(c -> TestCompat.open(null));
        meet();

        // the one who opens a chest can only record it after closing it
        if (first) {
            command("setblock 0 -60 5 chest");
        }

        wait(3000);
        closeRecorder();
        meet();

        if (first) {
            context.runOnClient(c -> {
                var pos = new net.minecraft.core.BlockPos(0, -60, 5);
                c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
            });
        }

        wait(3000);
        T.check(!recordingKey().equals("block.chest.open"), "nobody records the chest while it is open: " + recordingKey());

        if (first) {
            String screen = t.client(c -> String.valueOf(TestCompat.screen()));
            T.check(t.client(c -> TestCompat.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen), "the chest is open: " + screen);
        }

        meet();

        if (first) {
            context.runOnClient(c -> TestCompat.screen().onClose());
        }

        wait(3500);
        T.check(recordingKey().equals("block.chest.open") == first, "the one who opened it gets it: " + recordingKey());
        meet();
        closeRecorder();
        context.runOnClient(c -> TestCompat.open(null));
        meet();

        // settings of a finished recording
        if (first) {
            open(PIG);
            wait(1200);
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(300);
            say(1);
            wait(1500);
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(1500);
            t.button("Complete");
            wait(1000);
            context.runOnClient(c -> TestCompat.open(null));
        }

        meet();
        wait(1000);
        T.check(recorded(PIG), "both have the recording");
        Object changed = Settings.changed();

        if (!first) {
            context.runOnClient(c -> Settings.send(PIG));
        }

        wait(1000);
        T.check(!tuning(PIG).equals(changed), "someone else can't change them: " + tuning(PIG));
        meet();

        if (first) {
            command("voidrecord option only_own_do_overs 0");
            context.runOnClient(c -> Newer.allowAll());
        }

        wait(1000);
        meet();

        if (!first) {
            context.runOnClient(c -> Settings.send(PIG));
        }

        wait(1000);
        T.check(tuning(PIG).equals(changed), "both have the new settings: " + tuning(PIG));
        meet();

        if (!first) {
            leave();
            wait(1000);
            join();
            T.check(tuning(PIG).equals(changed), "also after joining again: " + tuning(PIG));
        }

        meet();
        leave();
    }

    /** The second player has a version before 1.4.0, see OLD_JAR. */
    public static void olderPlayer(ClientGameTestContext context) {
        new Players(context).older(false);
        T.finish();
    }

    /** The server and the second player have a version before 1.4.0. */
    public static void olderServer(ClientGameTestContext context) {
        new Players(context).older(true);
        T.finish();
    }

    /** The server and the second player have a version since 1.4.0, which keeps effects separately like this one. */
    public static void recentServer(ClientGameTestContext context) {
        new Players(context).recent();
        T.finish();
    }

    private void recent() {
        String[] sounds = {PIG, "entity.cow.ambient"};
        join();
        meet();

        if (first) {
            prepare();
            command("voidrecord option required_match 0");
        }

        meet();
        wait(1000);
        open(sounds[first ? 0 : 1]);
        wait(1200);
        context.getInput().pressKey(InputConstants.KEY_R);
        wait(300);
        meet();

        // both have the same microphone
        if (first) say(1);
        wait(1500);
        context.getInput().pressKey(InputConstants.KEY_R);
        wait(1500);

        if (first) {
            T.check(t.client(c -> Newer.showsGame()), "the recorder has the wave with game effects");
            context.getInput().pressKey(InputConstants.KEY_V);
            wait(200);
            T.check(t.client(c -> T.get(T.type("com.voidrecord.client.Playback"), "playing")) != null, "and plays it");
            t.shot("recent_1_recorder");
        }

        t.button("Complete");
        wait(1000);
        context.runOnClient(c -> TestCompat.open(null));
        meet();
        wait(1500);

        for (String sound : sounds) {
            T.check(recorded(sound) && t.client(c -> T.call(com.voidrecord.client.ClientTakes.class, "take", Identifier.withDefaultNamespace(sound))) != null, "both have the recording of " + sound);
        }

        meet();
        leave();
    }

    private void older(boolean server) {
        Identifier pig = Identifier.withDefaultNamespace(PIG);
        join();
        meet();

        if (first) {
            prepare();
            command("voidrecord option required_match 0");
            command("voidrecord option only_own_do_overs 0");
            if (!server) context.runOnClient(c -> Newer.allowAll());
            if (!server) command("voidrecord option toggle_game_effects 1");
            T.check(t.client(c -> Newer.gameEffects()), "game effects are on");
            open(PIG);
            wait(1200);
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(300);
            say(1);
            wait(1500);
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(1500);
            context.runOnClient(c -> Newer.tape());
            wait(1500);
            t.button("Game Effects: ON");
            t.button("Complete");
            wait(1000);
            context.runOnClient(c -> TestCompat.open(null));
            T.check(t.client(c -> Newer.canHaveEffects()) != server, "effects are saved separately: " + !server);
        }

        meet();
        wait(1500);
        float seconds = t.client(c -> T.<com.voidrecord.audio.Take>call(com.voidrecord.client.ClientTakes.class, "take", pig).toPcm().seconds());
        T.check(server || !first ? seconds > 1.5f : seconds < 1.5f, "the effect is " + (server || !first ? "" : "not ") + "part of the recording: " + seconds + " s, " + tuning(PIG));
        meet();

        // the old player changes the pitch and volume
        if (!first) context.runOnClient(c -> T.call(com.voidrecord.client.ClientTakes.class, "change", pig, Older.tuning()));
        wait(1500);
        System.out.println("[voidrecord-test] ok   after a change by the old one: " + tuning(PIG));
        if (first && !server) T.check(tuning(PIG).toString().contains("TAPE -12;TAPE 5;VOLUME 60, steady=true"), "it comes after the effects: " + tuning(PIG));
        if (!first && !server) {
            float now = t.client(c -> T.<com.voidrecord.audio.Take>call(com.voidrecord.client.ClientTakes.class, "take", pig).toPcm().seconds());
            T.check(now < seconds * 0.85f && tuning(PIG).toString().contains("pitch=0, volume=100, steady=true"), "and is part of what the old one has: " + now + " s, " + tuning(PIG));
        }
        meet();

        if (!first) {
            leave();
            wait(1000);
            join();
            float now = t.client(c -> T.<com.voidrecord.audio.Take>call(com.voidrecord.client.ClientTakes.class, "take", pig).toPcm().seconds());
            T.check(server ? now > 1.5f : now < seconds * 0.85f, "the same after joining again: " + now + " s, " + tuning(PIG));
            open("entity.cow.ambient");
            wait(1200);
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(300);
            say(1);
            wait(1500);
            context.getInput().pressKey(InputConstants.KEY_R);
            wait(1500);
            t.button("Complete");
            wait(1000);
            context.runOnClient(c -> TestCompat.open(null));
        }

        meet();
        wait(1000);
        T.check(recorded("entity.cow.ambient") && t.client(c -> T.call(com.voidrecord.client.ClientTakes.class, "take", Identifier.withDefaultNamespace("entity.cow.ambient"))) != null, "recordings of the old one arrive");
        meet();
        leave();
    }

    /** Only loaded with the current version. */
    private static final class Newer {
        static void tape() {
            T.call(TestCompat.screen(), "setEffects", new com.voidrecord.audio.Effects(List.of(com.voidrecord.audio.Effect.of("TAPE", List.of(-12)))));
        }

        static void allowAll() {
            T.call(T.type("com.voidrecord.client.ClientOptions"), "allowEffects", java.util.EnumSet.allOf(com.voidrecord.audio.Effect.Kind.class));
        }

        static boolean showsGame() { return T.get(TestCompat.screen(), "showsGame"); }

        static boolean gameEffects() { return com.voidrecord.client.ClientOptions.is(com.voidrecord.RecordOption.GAME_EFFECTS); }

        static boolean canHaveEffects() { return T.call(com.voidrecord.client.ClientTakes.class, "canHaveEffects"); }
    }

    /** Pitch and volume of versions before 1.4.0. */
    private static final class Older {
        static Object tuning() {
            try {
                return Class.forName("com.voidrecord.audio.Tuning").getConstructor(int.class, int.class, boolean.class).newInstance(5, 60, true);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    /** One player voices everything of a mob, although both hear it. */
    public static void oneMob(ClientGameTestContext context) {
        new Players(context).mob();
        T.finish();
    }

    private void quietBlocks() {
        context.runOnClient(c -> {
            java.util.Map<Identifier, Long> snoozed = T.get(com.voidrecord.client.Hearing.class, "snoozedUntil");
            net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet().stream()
                    .filter(k -> k.getPath().startsWith("entity.player.") || k.getPath().startsWith("entity.slime.") || k.getPath().startsWith("block."))
                    .forEach(k -> snoozed.put(k, Long.MAX_VALUE));
        });
    }

    private void mob() {
        join();
        meet();

        if (first) {
            prepare();
            command("difficulty peaceful");
            command("voidrecord option required_match 0");
            command("voidrecord option ask_when 0");
            command("voidrecord option voice_all_mob_noises 1");
            command("voidrecord option break_seconds 5");
        } else {
            wait(4500);
        }

        meet();
        closeRecorder();
        quietBlocks();
        command("tp @s 0 -60 " + (first ? 3 : 8) + " 0 0");
        wait(6000);
        closeRecorder();
        wait(5500);
        meet();
        java.util.List<Identifier> all = t.client(c -> com.voidrecord.SoundKeys.ofSameMob(Identifier.withDefaultNamespace("entity.axolotl.hurt")));

        // both sounds at once, like in a fight
        if (!first) {
            command("playsound minecraft:entity.axolotl.hurt neutral @a 0 -59 0");
            command("playsound minecraft:entity.axolotl.splash neutral @a 0 -59 0");
        }

        wait(1500);
        meet();

        for (int i = 0; i < all.size(); i++) {
            String got = recordingKey();
            T.check(first ? got.startsWith("entity.axolotl.") : got.equals("nothing"), "sound " + (i + 1) + ": " + got);

            if (i == 1) {
                t.shot("mob_1_" + (first ? "voicing" : "other"));
            }

            meet();

            if (!first) {
                // this player goes on hearing them
                for (Identifier key : all) {
                    command("playsound " + key + " neutral @s 0 -59 7");
                }
            } else {
                context.getInput().pressKey(InputConstants.KEY_R);
                wait(300);
                say(1);
                wait(1200);
                context.getInput().pressKey(InputConstants.KEY_R);
                wait(1500);
                t.button("Complete");
            }

            meet();
            wait(1300);
            meet();
        }

        T.check(recordingKey().equals("nothing"), "nothing is left: " + recordingKey());
        T.check(t.client(c -> all.stream().allMatch(k -> com.voidrecord.client.ClientTakes.isRecorded(k))), "all are recorded");
        wait(5500);
        meet();

        // Later gives the rest to others
        if (!first) {
            command("playsound minecraft:entity.panda.bite neutral @a 0 -59 0");
        }

        wait(1500);
        T.check(first == recordingKey().equals("entity.panda.bite"), "the next mob: " + recordingKey());
        meet();

        if (first) {
            t.button("Later");
        }

        wait(1000);
        meet();

        if (!first) {
            command("playsound minecraft:entity.panda.eat neutral @s 0 -59 7");
        }

        wait(1500);
        T.check(first ? recordingKey().equals("nothing") : recordingKey().equals("entity.panda.eat"), "after Later others can have them: " + recordingKey());
        meet();
        closeRecorder();
        meet();
        leave();
    }

    /** The labels above the head of a player who is busy. Needs Void Paint, see -Pmods. */
    public static void labels(ClientGameTestContext context) {
        new Players(context).label();
        T.finish();
    }

    private static int busy(String mod) {
        return T.<java.util.Set<?>>get(T.type("com." + mod + ".client.BusyPlayers"), "BUSY").size();
    }

    private void label() {
        join();
        meet();

        if (first) {
            prepare();
            command("paintedvoid option draw_mobs false");
            command("voidrecord option silence_unrecorded 0");
        } else {
            wait(4500);
        }

        meet();
        command(first ? "tp @s 0 -60 0 180 0" : "tp @s 0 -60 -3 0 0");
        wait(1500);
        // steps can open it in the meantime
        if (isRecording()) context.runOnClient(c -> TestCompat.screen().onClose());
        context.runOnClient(c -> TestCompat.open(null));
        wait(1000);
        meet();
        T.check(busy("voidrecord") == 0 && busy("paintedvoid") == 0, "nobody is busy at first");
        meet();

        if (first) {
            open(PIG);
            wait(1000);
            T.check(isRecording(), "recording");
        }

        meet();
        wait(700);
        T.check(busy("voidrecord") == 1 && busy("paintedvoid") == 0, "only <Voicing> while recording");

        if (!first) {
            t.shot("labels_1_voicing");
        }

        meet();

        // the painter has to wait for the recorder, so it must not count yet
        if (first) {
            command("give @s stick");
        }

        wait(2000);
        meet();
        T.check(busy("voidrecord") == 1 && busy("paintedvoid") == 0, "a waiting painter does not count");
        meet();

        if (first) {
            context.runOnClient(c -> TestCompat.screen().onClose());
            context.runOnClient(c -> TestCompat.open(null)); // the list
        }

        wait(1500);
        meet();
        T.check(busy("voidrecord") == 0 && busy("paintedvoid") == 1, "only <Drawing> while painting: " + busy("voidrecord") + ", " + busy("paintedvoid") + ", here: " + t.client(c -> String.valueOf(TestCompat.screen()) + ", recording " + T.recording(c)));

        if (!first) {
            t.shot("labels_2_drawing");
            context.runOnClient(TestCompat::leave);
            wait(1000);
            context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
            join();
            T.check(busy("paintedvoid") == 1, "still there after joining again");
        }

        meet();

        if (first) {
            context.runOnClient(c -> TestCompat.screen().onClose());
            wait(1000);

            // picking up the stick was a new sound
            if (isRecording()) {
                context.runOnClient(c -> TestCompat.screen().onClose());
            }
        }

        wait(first ? 1000 : 2500);
        meet();
        T.check(busy("voidrecord") == 0 && busy("paintedvoid") == 0, "gone afterwards");

        if (!first) {
            t.shot("labels_3_done");
        }

        meet();

        if (first) {
            open(PIG);
            wait(1000);
        } else {
            wait(1000);
            T.check(busy("voidrecord") == 1, "voicing again");
        }

        meet();

        if (first) {
            leave();
        } else {
            wait(2500);
            T.check(busy("voidrecord") == 0, "leaving in the middle takes it away");
            leave();
        }
    }

    /** Only loaded with Void Record, because the second player doesn't always have it. */
    private static final class Settings {
        static Object changed() {
            return com.voidrecord.audio.Tuning.old(5, 60, false);
        }

        static void send(String id) {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                    new com.voidrecord.net.Payloads.SetTuning(Identifier.withDefaultNamespace(id), com.voidrecord.audio.Tuning.old(5, 60, false)));
        }
    }

    /** Only loaded with Simple Voice Chat, because it needs its classes. */
    private static final class Voice {
        static int heard() {
            return VoiceListener.HEARD.get();
        }
    }

    private void open(String id) {
        context.runOnClient(c -> T.call(T.type("com.voidrecord.client.Hearing"), "choose", Identifier.withDefaultNamespace(id)));
    }

    private void mark(String name) {
        try {
            Files.writeString(shared.resolve(name), "");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private boolean marked(String name) {
        return Files.exists(shared.resolve(name));
    }

    private void leave() {
        context.runOnClient(TestCompat::leave);
        context.waitTicks(5);
        context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
    }

    /** The second player doesn't have the mod. */
    public static void withoutMod(ClientGameTestContext context) {
        Players p = new Players(context);
        p.join();
        p.meet();

        if (p.first) {
            p.prepare();
            p.command("voidrecord option required_match 0");
            p.command("voidrecord option ask_when 0");
            p.command("playsound minecraft:" + PIG + " neutral @a 0 -59 2");
            p.wait(1500);
            T.check(p.isRecording(), "the player with the mod gets the recorder");
            context.getInput().pressKey(InputConstants.KEY_R);
            p.wait(300);
            p.say(1);
            p.wait(1500);
            context.getInput().pressKey(InputConstants.KEY_R);
            p.wait(1200);
            p.t.button("Complete");
            p.wait(800);
            T.check(recorded(PIG), "recorded");
        }

        p.meet();
        T.check(p.t.client(c -> c.player != null && TestCompat.screen() == null), "still in the game");
        p.meet();
        p.leave();
        T.finish();
    }
}
