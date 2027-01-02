package com.voidrecord.test;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.test.compat.TestCompat;
import com.voidrecord.client.OptionsScreen;
import com.voidrecord.client.RecordScreen;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Pictures of the most important screens in every style. */
public final class Styling {
    private Styling() {
    }

    private static final String[] STYLES = {"MINECRAFT", "MODERN", "SLEEK", "GLASS", "RETRO", "NEON", "CONTRAST"};

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void style(T t, String name, boolean dark) {
        t.context.runOnClient(c -> T.call(T.type("com.voidrecord.client.style.Styles"), "set", Enum.valueOf((Class) T.type("com.voidrecord.client.style.Style"), name), dark));
        t.context.waitTick();
    }

    /** Needs -Ponboarding. */
    public static void tutorial(ClientGameTestContext context) {
        T t = new T(context);
        t.hud(true);
        Class<?> options = T.type("com.voidrecord.client.PersonalOptions");
        context.runOnClient(c -> {
            T.set(options, "setupDone", true);
            ClientCompat.open(new net.minecraft.client.gui.screens.TitleScreen());
        });

        try (TestSingleplayerContext world = TestCompat.world(context).create()) {
            TestCompat.waitForChunks(context, world);
            com.voidrecord.RecordServer server = T.get(com.voidrecord.VoidRecord.class, "recordServer");
            world.getServer().runOnServer(m -> {
                server.setOption(com.voidrecord.RecordOption.ASK_WHEN, com.voidrecord.RecordOption.IN_VIEW);
                server.setOption(com.voidrecord.RecordOption.BREAK_SECONDS, 0);
            });
            world.getServer().runCommand(TestCompat.command("gamerule spawn_mobs false"));
            world.getServer().runCommand(TestCompat.command("kill @e[type=!player]"));
            context.waitTicks(40);
            int[][] windows = {{1920, 1080, 2}, {1280, 720, 2}, {640, 480, 2}};
            String[] sounds = {"cow", "pig", "sheep"};

            for (int i = 0; i < 3; i++) {
                int[] size = windows[i];
                context.getInput().resizeWindow(size[0], size[1]);
                context.runOnClient(c -> {
                    c.options.guiScale().set(size[2]);
                    T.set(options, "tutorialDone", false);
                });
                context.waitTicks(3);
                world.getServer().runCommand(TestCompat.command("execute as @a at @s anchored eyes run playsound entity." + sounds[i] + ".ambient neutral @a ^ ^ ^2"));
                context.waitFor(c -> ClientCompat.screen() instanceof RecordScreen r && r.isReady(), 200);
                RecordScreen screen = context.computeOnClient(c -> (RecordScreen) ClientCompat.screen());
                Object tutorial = T.get(screen, "tutorial");
                int steps = T.<java.util.List<?>>get(tutorial, "steps").size();
                t.move(3, 3);
                context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
                context.waitTick();
                T.check(!screen.isRecording(), "the question comes before everything else");

                for (int step = 0; step < steps; step++) {
                    context.waitTicks(2);
                    t.shot("tutorial_" + i + "_" + step);
                    net.minecraft.client.gui.components.Button next = T.get(tutorial, "next");
                    String label = next.getMessage().getString();
                    T.check(label.equals((step == 0 ? "Yes" : "Got it!") + " (" + (step + 1) + "/" + steps + ")"), "the button says " + label);
                    t.click(next.getX() + 5, next.getY() + 5);
                }

                T.check(T.<Boolean>get(options, "tutorialDone") && !screen.isRecording(), "done after the last one");
                context.runOnClient(c -> ClientCompat.screen().onClose());
                context.waitTicks(10);
            }
        }

        context.runOnClient(c -> c.options.guiScale().set(0));
        T.finish();
    }

    public static void styles(ClientGameTestContext context) {
        T t = new T(context);
        t.hud(true);
        context.getInput().resizeWindow(1280, 720);

        try (TestSingleplayerContext world = TestCompat.world(context).create()) {
            TestCompat.waitForChunks(context, world);
            com.voidrecord.RecordServer server = T.get(com.voidrecord.VoidRecord.class, "recordServer");
            world.getServer().runOnServer(m -> {
                server.setOption(com.voidrecord.RecordOption.ASK_WHEN, com.voidrecord.RecordOption.IN_VIEW);
                server.setOption(com.voidrecord.RecordOption.BREAK_SECONDS, 0);
            });
            world.getServer().runCommand(TestCompat.command("gamerule spawn_mobs false"));
            world.getServer().runCommand(TestCompat.command("kill @e[type=!player]"));
            world.getServer().runCommand(TestCompat.command("gamemode creative @a"));
            context.waitTicks(40);
            world.getServer().runCommand(TestCompat.command("execute as @a at @s anchored eyes run playsound entity.cow.ambient neutral @a ^ ^ ^2"));
            context.waitFor(c -> ClientCompat.screen() instanceof RecordScreen r && r.isReady(), 200);
            var recorder = context.computeOnClient(c -> ClientCompat.screen());

            for (String style : STYLES) {
                for (boolean dark : new boolean[] {true, false}) {
                    if (style.equals("MINECRAFT") && !dark) continue;
                    style(t, style, dark);
                    String name = style.toLowerCase() + (dark ? "_dark_" : "_light_");
                    context.runOnClient(c -> ClientCompat.open(recorder));
                    context.waitTicks(4);
                    t.shot(name + "record");
                    context.runOnClient(c -> ClientCompat.open(new OptionsScreen(null)));
                    context.waitTicks(4);
                    t.shot(name + "options");
                }
            }

            context.runOnClient(c -> ClientCompat.open(null));
        }

        style(t, "MINECRAFT", true);
        T.finish();
    }
}
