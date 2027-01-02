package com.voidrecord.client;

import com.voidrecord.client.compat.ClientCompat;
import com.voidrecord.client.compat.SoundCompat;
import com.voidrecord.RecordOption;
import com.voidrecord.SoundKeys;
import com.voidrecord.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Notices sounds that nobody has recorded yet, and opens the recorder for them. */
public final class Hearing {
    /** After closing the recorder without finishing, the same sound won't open it again for this long. */
    private static final long SNOOZE = 30_000;
    /** How long the player can't record what they left to someone else. */
    private static final long PASS = 120_000;
    /** How long to wait before asking the server for the same sound again, for example because someone else is recording it. */
    private static final long ASK_AGAIN = 10_000;
    private static final long AFTER_JOINING = 3_000;
    /** The server doesn't answer when it says no. */
    private static final long ANSWER_TIME = 2_000;
    private static final int MAX_MISSED = 8;
    /** Thunder and other sounds that are louder than this are meant for everyone, so they're never too far away. */
    private static final float EVERYWHERE = 4;
    /** Other mods can open screens of their own at the same time, like Void Paint. Those come first. */
    private static final int WAIT_TICKS = 8;

    private static final Set<Identifier> HEARD = new LinkedHashSet<>();
    private static final Map<Identifier, Long> snoozedUntil = new HashMap<>();
    /** What the player left to someone else. */
    private static final Map<Identifier, Long> passedUntil = new HashMap<>();
    /** Sounds from while a screen was open, like the one of a chest. They get their turn once it's closed. With how far away they were. */
    private static final Map<Identifier, Float> MISSED = new LinkedHashMap<>();
    /** The other sounds of the mob that was heard, see VOICE_ALL_MOB_NOISES. */
    private static final Set<Identifier> QUEUE = new LinkedHashSet<>();
    /** How many sounds of the mob there are to record, with those that are done. */
    private static int queueTotal;
    /** The last sound of the queue that the server was asked for. */
    private static Identifier fromQueue;
    private static long quietUntil, askedUntil;
    /** A recorder that has to wait until no other screen is open. */
    private static RecordScreen waiting;
    private static int waited;
    /** The player chose this sound in the list, so it opens at once and goes back to the list afterwards. */
    private static Identifier chosen;
    /** What the player hit or used last. */
    private static Vec3 target;
    private static long targetTime;

    private Hearing() {}

    static Set<Identifier> heard() { return HEARD; }

    /** How many sounds come after this one. */
    static int queued() { return (int) QUEUE.stream().filter(key -> !ClientTakes.isRecorded(key)).count(); }

    /** For example "2 of 7", or null if nothing is queued. */
    static String progress() { return queueTotal < 2 ? null : queueTotal - queued() + " of " + queueTotal; }

    /** The game is about to play this. @return whether it has to stay silent */
    public static boolean onPlay(SoundInstance instance) {
        Minecraft client = Minecraft.getInstance();
        Identifier key = SoundCompat.key(instance);
        if (!ClientOptions.isActive() || client.level == null || instance instanceof Playback.Preview || !SoundKeys.isValid(key)) return false;
        Sound sound = instance.getSound();
        if (sound.getLocation().getPath().equals("empty")) return false;
        // the pitch and volume of loops can change all the time
        if (!instance.isLooping() && client.isSameThread()) GameSound.heard(instance);
        if (ClientTakes.isRecorded(key)) return !ClientTakes.hasArrived(key) && ClientOptions.is(RecordOption.SILENCE_UNRECORDED) && !isMutedLoop(instance);
        if (SoundKeys.isMusicOrMenu(key) && !ClientOptions.is(RecordOption.INCLUDE_MUSIC_AND_MENUS)) return false;
        notice(instance);
        return ClientOptions.is(RecordOption.SILENCE_UNRECORDED) && !isMutedLoop(instance);
    }

    /** Must this be silent although the game goes on playing it? */
    public static boolean isMutedLoop(SoundInstance instance) {
        if (!(instance instanceof TickableSoundInstance) || !ClientOptions.isActive() || !ClientOptions.is(RecordOption.SILENCE_UNRECORDED)) return false;
        Identifier key = SoundCompat.key(instance);
        return !ClientTakes.hasArrived(key) && SoundKeys.isValid(key)
                && (ClientTakes.isRecorded(key) || ClientOptions.is(RecordOption.INCLUDE_MUSIC_AND_MENUS) || !SoundKeys.isMusicOrMenu(key));
    }

    /** The player would hear this now, so it may open the recorder. */
    public static void notice(SoundInstance instance) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        Identifier key = SoundCompat.key(instance);
        if (!client.isSameThread() || player == null || ClientTakes.isRecorded(key) || !isAudible(client, instance) || !isWanted(key)) return;
        HEARD.add(key);
        if (!player.isAlive() || player.isSpectator() || isSnoozed(key) || !matches(client, instance)) return;
        float distance = isEverywhere(instance) ? 0 : (float) player.getEyePosition().distanceTo(position(instance));
        if (isBusy(client)) {
            // whoever opens a chest is usually the closest one to it, so the server has to know about them before it's closed
            boolean soon = waiting == null && ClientCompat.screen() instanceof AbstractContainerScreen;
            if (MISSED.put(key, distance) == null && soon && ClientPlayNetworking.canSend(Payloads.Heard.ID)) ClientPlayNetworking.send(new Payloads.Heard(key, distance, false));
            if (MISSED.size() > MAX_MISSED) MISSED.remove(MISSED.keySet().iterator().next());
        } else if (Util.getMillis() >= quietUntil) ask(key, distance);
    }

    private static Vec3 position(SoundInstance instance) { return new Vec3(instance.getX(), instance.getY(), instance.getZ()); }

    /** Sounds that are everywhere, like the ones of menus, or right where the player is. */
    private static boolean isEverywhere(SoundInstance instance) {
        return instance.isRelative() || instance.getAttenuation() == SoundInstance.Attenuation.NONE;
    }

    private static boolean isAudible(Minecraft client, SoundInstance instance) {
        float volume = instance.getVolume();
        if (volume <= 0 || SoundCompat.isOff(instance.getSource())) return false;
        return isEverywhere(instance) || client.player != null
                && client.player.getEyePosition().distanceTo(position(instance)) < SoundCompat.reach(instance.getSound(), volume);
    }

    /** There is nothing to imitate for some sounds. */
    private static boolean isWanted(Identifier key) { return ClientOptions.is(RecordOption.SOUNDS_WITHOUT_ORIGINAL) || Originals.exists(key); }

    private static boolean isSnoozed(Identifier key) { return Math.max(snoozedUntil.getOrDefault(key, 0L), passedUntil.getOrDefault(key, 0L)) > Util.getMillis(); }

    private static boolean isBusy(Minecraft client) {
        return ClientCompat.screen() != null || ClientCompat.isLoading() || waiting != null || Util.getMillis() < askedUntil;
    }

    private static boolean matches(Minecraft client, SoundInstance instance) {
        LocalPlayer player = client.player;
        Vec3 at = position(instance), eyes = player.getEyePosition();
        return switch (ClientOptions.get(RecordOption.ASK_WHEN)) {
            case RecordOption.IN_VIEW -> !isEverywhere(instance) && isNear(eyes, at) && isInView(client, player, eyes, at);
            case RecordOption.OWN_ACTIONS -> isOwn(player, instance, at);
            default -> isEverywhere(instance) || instance.getVolume() > EVERYWHERE || isNear(eyes, at);
        };
    }

    private static boolean isNear(Vec3 eyes, Vec3 at) { return eyes.distanceTo(at) <= ClientOptions.get(RecordOption.NEAR_DISTANCE); }

    private static boolean isInView(Minecraft client, LocalPlayer player, Vec3 eyes, Vec3 at) {
        Vec3 way = at.subtract(eyes);
        double distance = way.length();
        if (distance < 0.5) return true;
        // the screen is wider than it is high, and this is a circle around its middle
        double angle = Math.toRadians(Math.min(85, client.options.fov().get() * 0.65));
        if (way.scale(1 / distance).dot(player.getViewVector(1)) < Math.cos(angle)) return false;
        // sounds of blocks come from inside of them
        HitResult wall = player.level().clip(new ClipContext(eyes, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return wall.getType() == HitResult.Type.MISS || wall.getLocation().distanceTo(at) < 1.5;
    }

    /** Nothing says who caused a sound, so it goes by where it comes from: the player, or what they hit or used just now. */
    private static boolean isOwn(LocalPlayer player, SoundInstance instance, Vec3 at) {
        if (isEverywhere(instance)) return instance.getSource() == SoundSource.PLAYERS;
        if (target != null && Util.getMillis() - targetTime < 600 && target.distanceTo(at) < 2) return true;
        return (instance.getSource() == SoundSource.PLAYERS || SoundCompat.key(instance).getPath().startsWith("block.")) && player.position().distanceTo(at) < 1.6;
    }

    private static void ask(Identifier key, float distance) {
        send(key, ClientPlayNetworking.canSend(Payloads.Heard.ID) ? new Payloads.Heard(key, distance, true) : new Payloads.RequestRecord(key, false));
    }

    private static void send(Identifier key, CustomPacketPayload request) {
        if (!ClientPlayNetworking.canSend(request.type())) return;
        MISSED.remove(key);
        QUEUE.remove(key);
        askedUntil = Util.getMillis() + ANSWER_TIME;
        snoozedUntil.put(key, Util.getMillis() + ASK_AGAIN);
        ClientPlayNetworking.send(request);
    }

    /** From the list. */
    static void choose(Identifier key) {
        if (waiting != null) waiting.cancel(); // only one at a time
        waiting = null;
        Minecraft client = Minecraft.getInstance();
        ClientCompat.open(null);
        long left = passedUntil.getOrDefault(key, 0L) - Util.getMillis();
        if (left > 0) {
            long seconds = left / 1000 + 1;
            ClientCompat.overlay(Component.literal(String.format("You let someone else record %s. You can again in %d:%02d.",
                    SoundKeys.displayName(key), seconds / 60, seconds % 60)).withStyle(ChatFormatting.GRAY));
            return;
        }
        chosen = key;
        send(key, new Payloads.RequestRecord(key, true));
    }

    /** The server lets us record this. */
    static void onOpen(Identifier key) {
        askedUntil = 0;
        boolean fromList = key.equals(chosen);
        chosen = null;
        if (!fromList && ClientOptions.is(RecordOption.VOICE_ALL_MOB_NOISES))
            for (Identifier other : SoundKeys.ofSameMob(key)) if (!other.equals(key) && !ClientTakes.isRecorded(other) && !isSnoozed(other) && isWanted(other)) QUEUE.add(other);
        if (!fromList && (queueTotal == 0 || !key.equals(fromQueue))) queueTotal = queued() + 1;
        waiting = new RecordScreen(key, fromList);
        waited = fromList ? WAIT_TICKS : 0;
    }

    /** Something else took the place of the recorder, so it comes back afterwards. */
    static void onReplaced(RecordScreen screen) {
        waiting = screen;
        waited = 0;
    }

    /** The player lets someone else record this. If it's a mob with more sounds to record, they get those too. Comes before onClosed. */
    static void pass(Identifier key) {
        long until = Util.getMillis() + PASS;
        passedUntil.put(key, until);
        for (Identifier other : QUEUE) passedUntil.put(other, until);
    }

    static void onClosed(Identifier key, boolean finished) {
        long now = Util.getMillis();
        // the noises of a mob follow right after each other, and the break comes after the last one
        boolean goesOn = finished && queued() > 0;
        quietUntil = goesOn ? now : now + ClientOptions.get(RecordOption.BREAK_SECONDS) * 1000L;
        if (goesOn) return;
        queueTotal = 0;
        if (finished) return;
        snoozedUntil.put(key, now + SNOOZE);
        // some mobs have dozens of sounds, so this skips all of them
        for (Identifier other : QUEUE) snoozedUntil.put(other, now + SNOOZE);
        QUEUE.clear();
    }

    static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) return;
        if (ClientCompat.isSwinging(player) || client.options.keyAttack.isDown() || client.options.keyUse.isDown()) {
            if (client.hitResult != null && client.hitResult.getType() != HitResult.Type.MISS) {
                target = client.hitResult.getLocation();
                targetTime = Util.getMillis();
            }
        }
        if (waiting == null) {
            askForMissed(client, player);
            return;
        }
        if (!player.isAlive()) {
            waiting.cancel();
            waiting = null;
        } else if (ClientCompat.screen() != null) {
            waited = 0;
        } else if (waited++ >= WAIT_TICKS) {
            RecordScreen screen = waiting;
            waiting = null;
            ClientCompat.open(screen);
        }
    }

    private static void askForMissed(Minecraft client, LocalPlayer player) {
        if (QUEUE.isEmpty() && MISSED.isEmpty() || isBusy(client) || !player.isAlive() || Util.getMillis() < quietUntil) return;
        boolean queued = !QUEUE.isEmpty();
        Identifier key = (queued ? QUEUE : MISSED.keySet()).iterator().next();
        fromQueue = queued ? key : null;
        QUEUE.remove(key);
        Float distance = MISSED.remove(key);
        // the rest of a mob belongs to the player who started with it
        if (!ClientTakes.isRecorded(key) && !isSnoozed(key)) ask(key, queued ? 0 : distance);
    }

    /** Joining a world: forget everything from the one before. */
    static void reset() {
        HEARD.clear();
        GameSound.clear();
        MISSED.clear();
        QUEUE.clear();
        queueTotal = 0;
        askedUntil = 0;
        snoozedUntil.clear();
        passedUntil.clear();
        waiting = null;
        chosen = null;
        target = null;
        quietUntil = Util.getMillis() + AFTER_JOINING;
    }
}
