package com.voidrecord.test;

import com.voidrecord.test.compat.Speed;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Runs all tests for one player, or those whose whole name matches -Dvoidrecord.test. A failed one doesn't stop the others. */
public class VoidRecordClientTest implements FabricClientGameTest {
    private static final String CHOSEN = System.getProperty("voidrecord.test");
    private static final boolean WITH_PAINT = FabricLoader.getInstance().isModLoaded("paintedvoid");

    /** @param alone whether it's one of those that run without being chosen */
    private record Test(Consumer<ClientGameTestContext> run, boolean alone) {}

    /** These aren't method references, because Java would load all classes of the tests for those, and some need the mod (see withoutMod). */
    private static Map<String, Test> all() {
        Map<String, Test> all = new LinkedHashMap<>();
        // the first two are what players see at the first start
        all.put("setup", new Test(c -> Solo.setup(c), true));
        all.put("tutorial", new Test(c -> Styling.tutorial(c), true));
        all.put("recording", new Test(c -> Solo.recording(c), true));
        all.put("menus", new Test(c -> Solo.menus(c), true));
        all.put("effectOptions", new Test(c -> Solo.effectOptions(c), true));
        all.put("importing", new Test(c -> Solo.importing(c), true));
        all.put("importingOurs", new Test(c -> Solo.importingOurs(c), true));
        all.put("withoutOriginal", new Test(c -> Solo.withoutOriginal(c), true));
        all.put("silent", new Test(c -> Solo.silent(c), true));
        all.put("mobNoises", new Test(c -> Solo.mobNoises(c), true));
        all.put("together", new Test(c -> Solo.together(c), WITH_PAINT));
        all.put("styles", new Test(c -> Styling.styles(c), true));
        all.put("readmeImages", new Test(c -> Readme.readmeImages(c), false));
        all.put("twoPlayers", new Test(c -> Players.twoPlayers(c), false));
        all.put("withoutMod", new Test(c -> Players.withoutMod(c), false));
        all.put("labels", new Test(c -> Players.labels(c), false));
        all.put("closest", new Test(c -> Players.closest(c), false));
        all.put("oneMob", new Test(c -> Players.oneMob(c), false));
        all.put("olderPlayer", new Test(c -> Players.olderPlayer(c), false));
        all.put("olderServer", new Test(c -> Players.olderServer(c), false));
        all.put("recentServer", new Test(c -> Players.recentServer(c), false));
        return all;
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        Speed.fast = false; // sound takes as long as it does
        List<String> failed = new ArrayList<>();
        all().forEach((name, test) -> {
            if (CHOSEN == null ? !test.alone : !name.matches(CHOSEN)) return;
            T.log("test " + name);
            if (!name.equals("setup")) T.skipOnboarding(context);
            try {
                test.run.accept(context);
            } catch (Throwable e) {
                T.log("FAIL " + name + ": " + e);
                e.printStackTrace();
                T.FAILURES.clear();
                failed.add(name);
            }
        });
        if (!failed.isEmpty()) throw new AssertionError("Failed: " + String.join(", ", failed));
    }
}
