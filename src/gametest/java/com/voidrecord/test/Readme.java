package com.voidrecord.test;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.test.compat.TestCompat;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.platform.InputConstants;
import com.voidrecord.RecordOption;
import com.voidrecord.RecordServer;
import com.voidrecord.Voice;
import com.voidrecord.VoidRecord;
import com.voidrecord.audio.Pcm;
import com.voidrecord.audio.Take;
import com.voidrecord.client.DoOverScreen;
import com.voidrecord.client.RecordScreen;

import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.Identifier;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Takes the images of the README: 1920x1080 with GUI scale 3, as PNG files, in the same village as the ones of Void Paint.
 * The "voice" is the original sound, changed until it's about as far away from it as a good imitation.
 */
public class Readme {
    private static void run(TestSingleplayerContext world, String commands) {
        commands.lines().map(String::strip).filter(c -> !c.isEmpty()).forEach(world.getServer()::runCommand);
    }

    /** Lower, slower, with a trembling voice and some breath. */
    private static Pcm imitate(Pcm in) {
        float[] s = in.samples(), out = new float[(int) (s.length * 1.18)];
        Random random = new Random(4);

        for (int i = 0; i < out.length; i++) {
            double at = i / 1.18 + 14 * Math.sin(i * 0.0011);
            int j = Math.clamp((int) at, 0, s.length - 2);
            float v = (float) (s[j] + (s[j + 1] - s[j]) * (at - Math.floor(at)));
            out[i] = (float) Math.tanh(v * 2.4) * 0.45f + v * (float) random.nextGaussian() * 0.35f;
        }

        return new Pcm(in.rate(), out);
    }

    private static RecordScreen open(ClientGameTestContext context, TestSingleplayerContext world, String sound) {
        run(world, "execute as @a at @s anchored eyes run playsound " + sound + " neutral @a ^ ^ ^2");
        context.waitFor(c -> ClientCompat.screen() instanceof RecordScreen r && r.isReady(), 200);
        return context.computeOnClient(c -> (RecordScreen) ClientCompat.screen());
    }

    private static void clean(ClientGameTestContext context) {
        context.runOnClient(client -> {
            TestCompat.hud(client).getChat().clearMessages(true);
            TestCompat.clearToasts(client);
        });
        context.waitTicks(3);
    }

    public static void readmeImages(ClientGameTestContext context) {
        T t = new T(context);
        t.hud(true);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(c -> c.options.guiScale().set(3));

        try (TestSingleplayerContext world = TestCompat.world(context).create()) {
            TestCompat.waitForChunks(context, world);
            RecordServer server = T.get(VoidRecord.class, "recordServer");
            world.getServer().runOnServer(s -> {
                server.setOption(RecordOption.ASK_WHEN, RecordOption.IN_VIEW);
                server.setOption(RecordOption.BREAK_SECONDS, 0);
            });
            run(world, """
                    gamerule spawn_mobs false
                    gamerule advance_time false
                    gamerule advance_weather false
                    gamerule block_drops false
                    gamerule random_tick_speed 0
                    gamerule send_command_feedback false
                    time set 4000
                    kill @e[type=!player]
                    gamemode creative @a
                    """);
            run(world, """
                    fill 3 -61 12 9 -57 17 oak_planks hollow
                    fill 3 -60 12 9 -60 17 stone_bricks outline
                    fill 4 -60 13 8 -58 16 air
                    fill 3 -60 12 3 -57 12 oak_log
                    fill 9 -60 12 9 -57 12 oak_log
                    fill 3 -60 17 3 -57 17 oak_log
                    fill 9 -60 17 9 -57 17 oak_log
                    setblock 6 -60 12 oak_door[half=lower,facing=south]
                    setblock 6 -59 12 oak_door[half=upper,facing=south]
                    setblock 4 -59 12 glass
                    setblock 8 -59 12 glass
                    fill 3 -59 14 3 -59 15 glass
                    fill 2 -57 11 10 -57 11 brick_stairs[facing=south]
                    fill 2 -56 12 10 -56 12 brick_stairs[facing=south]
                    fill 2 -55 13 10 -55 13 brick_stairs[facing=south]
                    fill 2 -54 14 10 -54 14 brick_stairs[facing=south]
                    fill 2 -57 18 10 -57 18 brick_stairs[facing=north]
                    fill 2 -56 17 10 -56 17 brick_stairs[facing=north]
                    fill 2 -55 16 10 -55 16 brick_stairs[facing=north]
                    fill 2 -54 15 10 -54 15 brick_stairs[facing=north]
                    fill 3 -56 13 3 -56 16 oak_planks
                    fill 9 -56 13 9 -56 16 oak_planks
                    fill 3 -55 14 3 -55 15 oak_planks
                    fill 9 -55 14 9 -55 15 oak_planks
                    fill 8 -56 16 8 -52 16 stone_bricks
                    setblock 5 -58 11 wall_torch[facing=north]
                    setblock 7 -58 11 wall_torch[facing=north]
                    fill 6 -61 3 6 -61 11 dirt_path
                    fill -9 -61 6 -2 -61 14 sand
                    fill -10 -61 8 -1 -61 12 sand
                    fill -9 -63 7 -2 -63 13 sand
                    fill -8 -61 7 -3 -62 13 water
                    fill -9 -61 8 -9 -62 12 water
                    fill -2 -61 9 -2 -62 11 water
                    place feature oak -6 -60 19
                    place feature oak 14 -60 20
                    place feature oak -14 -60 13
                    place feature oak 0 -60 25
                    place feature oak 17 -60 11
                    place feature oak -13 -60 27
                    fill 11 -60 10 15 -60 10 oak_fence
                    fill 11 -60 10 11 -60 14 oak_fence
                    """);
            String[] plants = {"poppy", "dandelion", "cornflower", "short_grass", "short_grass", "poppy", "short_grass", "dandelion", "short_grass"};
            int[][] places = {{4, 7}, {8, 6}, {2, 5}, {3, 9}, {-1, 4}, {9, 9}, {8, 10}, {4, 4}, {10, 5}, {0, 13}, {1, 11}, {-4, 4}, {-7, 4}, {-11, 6}, {2, 14}, {12, 7}, {1, 3}, {5, 10}, {-12, 10}, {3, 6}, {13, 5}, {8, 3}, {-2, 16}, {1, 18}};

            for (int i = 0; i < places.length; i++) {
                run(world, "setblock " + places[i][0] + " -60 " + places[i][1] + " " + plants[(i * 4 + i / 3) % plants.length]);
            }

            run(world, """
                    kill @e[type=item]
                    summon pig 1.6 -60 6 {NoAI:1b,Silent:1b,Rotation:[150f,0f]}
                    summon cow -0.8 -60 7.5 {NoAI:1b,Silent:1b,Rotation:[215f,0f]}
                    tp @a 0.5 -60 2.5 -12 8
                    """);
            context.waitTicks(100);

            if (t.client(c -> ClientCompat.screen()) != null) {
                context.runOnClient(c -> ClientCompat.screen().onClose());
                context.waitTicks(5);
            }

            TestCompat.waitForChunks(context, world);

            RecordScreen pig = open(context, world, "entity.pig.ambient");
            context.getInput().pressKey(InputConstants.KEY_R);
            context.waitTicks(8);
            Audio.say(imitate(T.<List<Pcm>>get(pig, "originals").get(1)));
            context.waitTicks(45);
            context.getInput().pressKey(InputConstants.KEY_R);
            context.waitTicks(30);
            T.check(pig.isComplete(), "the pig gets " + pig.score());
            clean(context);
            t.shot("recorder");
            Styling.style(t, "MODERN", true);
            clean(context);
            t.shot("recorder-modern");
            Styling.style(t, "MINECRAFT", true);
            t.button("Complete");
            context.waitTicks(10);

            RecordScreen cow = open(context, world, "entity.cow.ambient");
            context.getInput().pressKey(InputConstants.KEY_R);
            context.waitTicks(16);
            Audio.say(imitate(T.<List<Pcm>>get(cow, "originals").get(1)));
            context.waitTicks(40);
            clean(context);
            t.shot("recording");
            context.runOnClient(c -> ClientCompat.screen().onClose());

            String[] sounds = {"block.grass.break 61.4 Alex", "block.wood.place 52.9 Steve", "block.wooden_door.open 48.3 Alex", "entity.chicken.ambient 71.2 Steve", "entity.creeper.primed 66 Alex",
                    "entity.experience_orb.pickup 57.7 Player0", "entity.generic.eat 80.4 Steve", "entity.sheep.ambient 74.5 Alex", "entity.zombie.ambient 63.8 Player0", "item.bucket.fill 45.1 Steve"};
            world.getServer().runOnServer(s -> {
                server.setOption(RecordOption.ASK_WHEN, RecordOption.NEAR);
                server.setOption(RecordOption.BREAK_SECONDS, RecordOption.BREAK_SECONDS.byDefault);

                for (String line : sounds) {
                    String[] p = line.split(" ");
                    T.call(server, "put", Identifier.withDefaultNamespace(p[0]), new Voice(p[2], Float.parseFloat(p[1])), Take.of(new Pcm(32000, new float[8000])), com.voidrecord.audio.Tuning.NONE);
                }
            });
            context.waitTicks(20);
            clean(context);
            context.runOnClient(c -> ClientCompat.open(new DoOverScreen(new PauseScreen(true))));
            context.waitTicks(5);
            t.shot("do-over");
            t.button("Void Record Options");
            t.move(20, 300);
            context.waitTicks(5);
            t.shot("options");
            t.button("Run Setup Again");
            context.waitTicks(3);
            t.button("Record a Test");
            context.waitTicks(16);
            Audio.say(imitate(T.<List<Pcm>>get(cow, "originals").get(1)));
            context.waitTicks(16);
            t.button("Stop");
            t.button("Play Back");
            t.move(20, 300);
            context.waitTicks(3);
            t.shot("setup");
            t.button("Next");
            context.waitTicks(3);
            t.button("Glass");
            t.move(20, 300);
            context.waitTicks(3);
            t.shot("styles");
            Styling.style(t, "MINECRAFT", true);
            context.runOnClient(c -> ClientCompat.open(null));
        }

        context.runOnClient(c -> c.options.guiScale().set(2));
        context.getInput().resizeWindow(1280, 720);
        T.finish();
    }
}
