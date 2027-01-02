package com.voidrecord.test;

import com.voidrecord.test.compat.TestCompat;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;

import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Helpers for all tests. */
final class T {
    static final List<String> FAILURES = new ArrayList<>();
    final ClientGameTestContext context;
    final TestInput input;

    T(ClientGameTestContext context) {
        this.context = context;
        this.input = context.getInput();
    }

    static void log(String message) {
        System.out.println("[voidrecord-test] " + message);
    }

    static void check(boolean condition, String what) {
        log((condition ? "ok   " : "FAIL ") + what);

        if (!condition) {
            FAILURES.add(what);
        }
    }

    static void finish() {
        if (!FAILURES.isEmpty()) {
            String all = String.join("; ", FAILURES);
            FAILURES.clear();
            throw new AssertionError("Failed checks: " + all);
        }
    }

    @SuppressWarnings("unchecked")
    static <V> V get(Object target, String field) {
        try {
            Class<?> type = target instanceof Class<?> c ? c : target.getClass();

            while (true) {
                try {
                    Field f = type.getDeclaredField(field);
                    f.setAccessible(true);
                    return (V) f.get(target instanceof Class<?> ? null : target);
                } catch (NoSuchFieldException e) {
                    type = type.getSuperclass();

                    if (type == null) {
                        throw e;
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @SuppressWarnings("unchecked")
    static <V> V call(Object target, String method, Object... args) {
        try {
            Class<?> type = target instanceof Class<?> c ? c : target.getClass();

            for (Method m : type.getDeclaredMethods()) {
                if (m.getName().equals(method) && accepts(m, args)) {
                    m.setAccessible(true);
                    return (V) m.invoke(target instanceof Class<?> ? null : target, args);
                }
            }

            throw new AssertionError("No method " + method + " in " + type);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean accepts(Method method, Object[] args) {
        Class<?>[] types = method.getParameterTypes();

        if (types.length != args.length) {
            return false;
        }

        for (int i = 0; i < types.length; i++) {
            if (args[i] != null && !java.lang.invoke.MethodType.methodType(types[i]).wrap().returnType().isInstance(args[i])) {
                return false;
            }
        }

        return true;
    }

    /** A class that isn't public. */
    static Class<?> type(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }

    /** Sets a static field. */
    static void set(Class<?> type, String field, Object value) {
        try {
            Field f = type.getDeclaredField(field);
            f.setAccessible(true);
            f.set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Sets a field of an object. */
    static void set2(Object target, String field, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** As if the player has seen the setup and the tutorial already. Does nothing without the mod or with a version that didn't have them, see withoutMod and olderPlayer. */
    static void skipOnboarding(ClientGameTestContext context) {
        if (T.class.getClassLoader().getResource("com/voidrecord/client/SetupScreen.class") == null) return;
        context.runOnClient(c -> {
            Class<?> options = type("com.voidrecord.client.PersonalOptions");
            set(options, "setupDone", true);
            set(options, "tutorialDone", true);
            if (TestCompat.screen() != null && TestCompat.screen().getClass().getName().endsWith(".SetupScreen")) TestCompat.open(new net.minecraft.client.gui.screens.TitleScreen());
        });
    }

    /** The setting stays when a test ends, so every test has to choose. */
    void hud(boolean visible) { context.runOnClient(client -> TestCompat.showHud(client, visible)); }

    void shot(String name) {
        log("screenshot " + TestCompat.takeScreenshot(context, name));
    }

    /** Moves the mouse to a point in GUI coordinates. */
    void move(double x, double y) {
        double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
        input.setCursorPos(x * scale, y * scale);
        // Mouse movement is handled once per frame.
        context.waitTick();
    }

    void click(double x, double y) {
        click(x, y, InputConstants.MOUSE_BUTTON_LEFT);
    }

    void click(double x, double y, int button) {
        move(x, y);
        input.holdMouse(button);
        context.waitTick();
        input.releaseMouse(button);
        context.waitTick();
    }

    void drag(double fromX, double fromY, double toX, double toY, int steps) {
        move(fromX, fromY);
        input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();

        for (int i = 1; i <= steps; i++) {
            move(fromX + (toX - fromX) * i / steps, fromY + (toY - fromY) * i / steps);
        }

        input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTick();
    }

    <V> V client(java.util.function.Function<Minecraft, V> function) {
        return context.computeOnClient(function::apply);
    }

    /** The sound whose recorder is open, or null. */
    static String recording(Minecraft client) {
        return TestCompat.screen() instanceof com.voidrecord.client.RecordScreen screen ? screen.key().toString() : null;
    }

    /** Clicks the middle of the button with this label, or with one that starts with it. */
    void button(String label) {
        double[] at = client(c -> {
            for (boolean exact : new boolean[] {true, false}) {
                for (var child : allChildren(TestCompat.screen())) {
                    if (child instanceof net.minecraft.client.gui.components.AbstractWidget b && TestCompat.isVisible(b) && b.isActive()
                            && (exact ? b.getMessage().getString().equals(label) : b.getMessage().getString().startsWith(label))) {
                        return new double[] {b.getX() + b.getWidth() / 2.0, b.getY() + b.getHeight() / 2.0};
                    }
                }
            }

            return null;
        });

        if (at == null) {
            throw new AssertionError("No button " + label);
        }

        click(at[0], at[1]);
    }

    boolean hasButton(String label) {
        return client(c -> TestCompat.screen() != null && allChildren(TestCompat.screen()).stream().anyMatch(child -> child instanceof net.minecraft.client.gui.components.AbstractWidget b
                && TestCompat.isVisible(b) && b.getMessage().getString().startsWith(label)));
    }

    private static List<net.minecraft.client.gui.components.events.GuiEventListener> allChildren(net.minecraft.client.gui.components.events.ContainerEventHandler parent) {
        List<net.minecraft.client.gui.components.events.GuiEventListener> all = new ArrayList<>();

        for (var child : parent.children()) {
            all.add(child);

            if (child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler c) {
                all.addAll(allChildren(c));
            }
        }

        return all;
    }

    /** Joins a server that runs in another process. */
    void join(String address) {
        context.runOnClient(client -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(
                TestCompat.screen(), client, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address),
                new net.minecraft.client.multiplayer.ServerData("test", address, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.level != null && client.player != null && (TestCompat.screen() == null || recording(client) != null), 1200);
        context.waitTicks(20);
    }

    void leave() {
        context.runOnClient(TestCompat::leave);
        context.waitTicks(5);
        context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
    }
}
