package com.voidrecord;

import com.voidrecord.audio.Effect;
import com.voidrecord.audio.Effects;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import com.voidrecord.net.Payloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Util;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.*;

/** Server side: who records what, saving recordings, and telling everyone about them. */
public final class RecordServer {
    /** How much each player gets per tick after joining, so that hundreds of recordings don't hold up everything else. */
    private static final int BYTES_PER_TICK = 64 * 1024;

    private final MinecraftServer server;
    private final Storage storage;
    private final Map<Identifier, Take> takes = new LinkedHashMap<>();
    /** The newest ones are last, which players use to sort them. */
    private final Map<Identifier, Voice> voices = new LinkedHashMap<>();
    private final Map<Identifier, Tuning> tunings = new LinkedHashMap<>();
    /** See finished(). */
    private final Map<Identifier, Take> finished = new HashMap<>();
    /** What every player has the recorder open for. Nobody else can record that at the same time. */
    private final Map<UUID, Identifier> active = new HashMap<>();
    private final Contest contest = new Contest();
    /** Players who have the screen open right now. Active ones can still be waiting for another screen to close. */
    private final Set<UUID> busy = new HashSet<>();
    /** Recordings that players still have to get. */
    private final Map<UUID, Deque<Identifier>> unsent = new HashMap<>();
    private final int[] options;
    private Set<Effect.Kind> allowedEffects;
    private boolean importing;

    public RecordServer(MinecraftServer server) {
        this.server = server;
        this.storage = new Storage(worldFolder().resolve(Storage.FOLDER));
        this.options = storage.loadOptions();
        this.allowedEffects = storage.loadAllowedEffects();
        storage.load(takes, voices);
        tunings.putAll(storage.loadTunings());
        tunings.keySet().retainAll(takes.keySet());
    }

    private Path worldFolder() { return server.getWorldPath(LevelResource.ROOT); }

    // ---------------------------------------------------------------- options

    public int get(RecordOption option) { return options[option.ordinal()]; }

    public boolean is(RecordOption option) { return get(option) != 0; }

    public void setOption(RecordOption option, int value) {
        int clamped = option.clamp(value);
        if (get(option) == clamped) return;
        options[option.ordinal()] = clamped;
        storage.saveOptions(options, allowedEffects);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendOptions(p);
    }

    /** Finished recordings keep the effects they have. */
    public void setAllowedEffects(Set<Effect.Kind> kinds) {
        if (allowedEffects.equals(kinds)) return;
        allowedEffects = Set.copyOf(kinds);
        storage.saveOptions(options, allowedEffects);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendAllowedEffects(p);
    }

    private void sendAllowedEffects(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, Payloads.AllowedEffects.ID)) ServerPlayNetworking.send(player, new Payloads.AllowedEffects(allowedEffects));
    }

    /**
     * Takes out what isn't allowed, and tells the player.
     * @param before what the recording had already, which can stay
     */
    private Effects permitted(ServerPlayer player, Effects wanted, Effects before) {
        List<Effect.Kind> had = new ArrayList<>(before.list().stream().map(Effect::kind).toList());
        List<Effect> kept = new ArrayList<>();
        Set<String> refused = new LinkedHashSet<>();
        for (Effect effect : wanted.list()) {
            if (allowedEffects.contains(effect.kind()) || had.remove(effect.kind())) kept.add(effect);
            else refused.add(effect.kind().title);
        }
        if (!refused.isEmpty())
            player.sendOverlayMessage(Component.literal("Not allowed in this world: " + String.join(", ", refused)).withStyle(ChatFormatting.GRAY));
        return new Effects(kept);
    }

    /** Only the host of a world and operators can change the options. */
    public boolean canChangeOptions(ServerPlayer player) {
        return server.isSingleplayerOwner(player.nameAndId()) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    private void sendOptions(ServerPlayer player) { send(player, new Payloads.Options(options.clone(), canChangeOptions(player))); }

    // ---------------------------------------------------------------- players

    private static boolean hasMod(ServerPlayer player) { return ServerPlayNetworking.canSend(player, Payloads.OpenRecorder.ID); }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (hasMod(player)) ServerPlayNetworking.send(player, payload);
    }

    /** A player opened or closed the recorder. */
    public void onBusy(ServerPlayer player, boolean isBusy) { setBusy(player.getUUID(), isBusy); }

    private void setBusy(UUID id, boolean isBusy) {
        if (isBusy ? !busy.add(id) : !busy.remove(id)) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendBusy(p, id, isBusy);
    }

    /** Older versions of the mod don't know this message. */
    private static void sendBusy(ServerPlayer to, UUID id, boolean isBusy) {
        if (ServerPlayNetworking.canSend(to, Payloads.PlayerBusy.ID)) ServerPlayNetworking.send(to, new Payloads.PlayerBusy(id, isBusy));
    }

    public void onJoin(ServerPlayer player) {
        if (!hasMod(player)) return;
        for (UUID id : busy) sendBusy(player, id, true);
        send(player, new Payloads.Known(new LinkedHashMap<>(voices)));
        if (!tunings.isEmpty()) sendTunings(player, new LinkedHashMap<>(tunings));
        sendOptions(player);
        sendAllowedEffects(player);
        unsent.put(player.getUUID(), new ArrayDeque<>(takes.keySet()));
    }

    public void onLeave(ServerPlayer player) {
        setBusy(player.getUUID(), false);
        active.remove(player.getUUID());
        contest.leave(player.getUUID());
        unsent.remove(player.getUUID());
    }

    public void tick() {
        for (UUID id : active.keySet()) contest.renew(id, server.getTickCount());
        contest.finished(server.getTickCount()).forEach(this::decide);
        if (unsent.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Deque<Identifier> queue = unsent.get(player.getUUID());
            for (int bytes = 0; queue != null && !queue.isEmpty() && bytes < BYTES_PER_TICK; ) {
                Identifier key = queue.poll();
                bytes += takes.get(key).data().length;
                sendTake(player, key);
            }
        }
        unsent.values().removeIf(Deque::isEmpty);
    }

    /** @return whether the damage counts */
    public boolean onDamage(LivingEntity victim, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true; // the void and /kill
        return !(victim instanceof ServerPlayer && is(RecordOption.INVULNERABLE_WHILE_RECORDING) && active.containsKey(victim.getUUID()));
    }

    // ---------------------------------------------------------------- recording

    private boolean canRecord(Identifier key) {
        return SoundKeys.isValid(key) && (is(RecordOption.INCLUDE_MUSIC_AND_MENUS) || !SoundKeys.isMusicOrMenu(key) || takes.containsKey(key));
    }

    /** Recording it again and its settings can be only for the player who made it. */
    private boolean canChange(ServerPlayer player, Identifier key) {
        Voice voice = voices.get(key);
        return voice == null || !is(RecordOption.ONLY_OWN_DO_OVERS) || voice.isBy(player.getName().getString());
    }

    /** From the list of sounds, or from versions of the mod that don't say how far away it was. */
    public void onRequest(ServerPlayer player, Identifier key, boolean doOver) {
        if (!doOver) {
            onHeard(player, key, Float.MAX_VALUE, true);
            return;
        }
        if (!hasMod(player) || !canRecord(key)) return;
        if (!canChange(player, key)) {
            player.sendOverlayMessage(Component.literal("Only " + voices.get(key).player() + " can record " + SoundKeys.displayName(key) + " again.").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!tellIfTaken(player, key)) open(player, key);
    }

    /** Someone heard a sound that nobody has recorded yet. */
    public void onHeard(ServerPlayer player, Identifier key, float distance, boolean ready) {
        if (!hasMod(player) || !canRecord(key) || takes.containsKey(key) || ready && tellIfTaken(player, key)) return;
        UUID id = player.getUUID(), keptFor = contest.keptFor(key, server.getTickCount());
        if (keptFor != null && !keptFor.equals(id)) return;
        boolean alone = server.getPlayerList().getPlayers().stream().filter(RecordServer::hasMod).count() == 1;
        if (keptFor == null && !alone) contest.add(key, new Contest.Listener(id, distance >= 0 ? distance : Float.MAX_VALUE, ready), server.getTickCount());
        else if (ready) openHeard(player, key);
    }

    /** With VOICE_ALL_MOB_NOISES one player gets everything from a mob, and asks for the rest one by one. */
    private void openHeard(ServerPlayer player, Identifier key) {
        open(player, key);
        if (!is(RecordOption.VOICE_ALL_MOB_NOISES) || !key.equals(active.get(player.getUUID()))) return;
        long now = server.getTickCount();
        for (Identifier other : SoundKeys.ofSameMob(key))
            if (!other.equals(key) && !takes.containsKey(other) && contest.keptFor(other, now) == null) contest.keep(other, player.getUUID(), now);
    }

    /** The closest one who isn't recording something else gets it. */
    private void decide(Identifier key, List<Contest.Listener> listeners) {
        if (takes.containsKey(key) || active.containsValue(key)) return;
        UUID keptFor = contest.keptFor(key, server.getTickCount());
        for (Contest.Listener l : listeners) {
            if (keptFor != null && !keptFor.equals(l.player())) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(l.player());
            if (player == null || active.containsKey(l.player())) continue;
            if (!l.ready()) {
                contest.keep(key, l.player(), server.getTickCount());
                return;
            }
            openHeard(player, key);
            for (Contest.Listener other : listeners) {
                ServerPlayer p = server.getPlayerList().getPlayer(other.player());
                if (p != null && other.ready()) tellIfTaken(p, key);
            }
            return;
        }
    }

    /** @return whether someone else is recording this right now */
    private boolean tellIfTaken(ServerPlayer player, Identifier key) {
        for (var e : active.entrySet()) {
            if (!e.getValue().equals(key) || e.getKey().equals(player.getUUID())) continue;
            ServerPlayer other = server.getPlayerList().getPlayer(e.getKey());
            String who = other != null ? other.getName().getString() : "Someone";
            player.sendOverlayMessage(Component.literal(who + " is recording " + SoundKeys.displayName(key) + " right now!").withStyle(ChatFormatting.GRAY));
            return true;
        }
        return false;
    }

    private void open(ServerPlayer player, Identifier key) {
        UUID id = player.getUUID();
        // only one recorder at a time
        if (active.containsKey(id) && !key.equals(active.get(id))) return;
        contest.release(key);
        active.put(id, key);
        send(player, new Payloads.OpenRecorder(key));
    }

    public void onSubmit(ServerPlayer player, Identifier key, float score, Take take, Tuning tuning) {
        if (!key.equals(active.get(player.getUUID()))) return; // not yours to record
        active.remove(player.getUUID());
        int required = get(RecordOption.REQUIRED_MATCH);
        if (!take.isValid() || !Float.isFinite(score) || required > 0 && score < required) return;
        String name = player.getName().getString();
        put(key, new Voice(name, required > 0 ? Math.clamp(score, 0, 100) : Voice.UNSCORED), take,
                new Tuning(permitted(player, tuning.effects(), Effects.NONE), is(RecordOption.TOGGLE_GAME_EFFECTS) ? tuning.steady() : !is(RecordOption.GAME_EFFECTS)));
        server.getPlayerList().broadcastSystemMessage(Component.literal(name + " recorded ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(SoundKeys.displayName(key)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal("!").withStyle(ChatFormatting.YELLOW)), false);
    }

    private void put(Identifier key, Voice voice, Take take, Tuning tuning) {
        // so that it's the last one again
        takes.remove(key);
        voices.remove(key);
        takes.put(key, take);
        voices.put(key, voice);
        storage.save(key, voice, take);
        saveTuning(key, tuning);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Deque<Identifier> queue = unsent.get(p.getUUID());
            if (queue != null) queue.remove(key);
            sendTake(p, key);
        }
    }

    private Tuning tuning(Identifier key) { return tunings.getOrDefault(key, Tuning.NONE); }

    private void saveTuning(Identifier key, Tuning tuning) {
        finished.remove(key);
        if (tuning.equals(tuning(key))) return;
        if (tuning.equals(Tuning.NONE)) tunings.remove(key);
        else tunings.put(key, tuning);
        storage.saveTunings(tunings);
    }

    /** The same players can do this who can record it again. */
    public void onTune(ServerPlayer player, Identifier key, Tuning tuning) { tune(player, key, tuning, tuning(key).effects()); }

    private void tune(ServerPlayer player, Identifier key, Tuning tuning, Effects before) {
        if (!takes.containsKey(key)) return;
        // their game has changed it already
        if (!canChange(player, key)) {
            sendTuning(player, key);
            return;
        }
        Tuning changed = new Tuning(permitted(player, tuning.effects(), before), is(RecordOption.TOGGLE_GAME_EFFECTS) ? tuning.steady() : tuning(key).steady());
        if (changed.equals(tuning(key))) {
            sendTuning(player, key);
            return;
        }
        saveTuning(key, changed);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendTuning(p, key);
    }

    /**
     * From a version before 1.4.0, where the effects seem to be part of the recording. So these come after them.
     * @param steady null if that version doesn't know about it
     */
    public void onOldTune(ServerPlayer player, Identifier key, Effects more, Boolean steady) {
        List<Effect> list = new ArrayList<>(tuning(key).effects().list());
        // their pitch slider is this effect, so it goes with the other one
        if (allowedEffects.contains(Effect.Kind.PITCH)) list.add(Effect.of(Effect.Kind.TAPE));
        Effects before = new Effects(list);
        list = new ArrayList<>(tuning(key).effects().list());
        list.addAll(more.list());
        tune(player, key, new Tuning(new Effects(list), steady == null ? tuning(key).steady() : steady), before);
    }

    /** With its effects, for players with a version that can't do that. */
    private Take finished(Identifier key) {
        return tuning(key).effects().isEmpty() ? takes.get(key) : finished.computeIfAbsent(key, k -> Take.of(tuning(k).apply(takes.get(k).toPcm())));
    }

    private static boolean knowsEffects(ServerPlayer player) { return ServerPlayNetworking.canSend(player, Payloads.Tunings.ID); }

    /** How to play it always comes after it, also if it has no effects, because the recording before it could have had some. */
    private void sendTake(ServerPlayer to, Identifier key) {
        send(to, new Payloads.SyncTake(key, voices.get(key), knowsEffects(to) ? takes.get(key) : finished(key)));
        sendTunings(to, Map.of(key, tuning(key)));
    }

    private void sendTuning(ServerPlayer to, Identifier key) {
        if (knowsEffects(to)) sendTunings(to, Map.of(key, tuning(key)));
        else sendTake(to, key);
    }

    /** Versions before 1.3.0 would do nothing with it. */
    private static void sendTunings(ServerPlayer to, Map<Identifier, Tuning> tunings) {
        if (knowsEffects(to)) ServerPlayNetworking.send(to, new Payloads.Tunings(tunings));
        else if (ServerPlayNetworking.canSend(to, Payloads.Tunings2.ID)) ServerPlayNetworking.send(to, new Payloads.Tunings2(tunings));
    }

    /** This also skips the rest of a mob, so that others can record it. */
    public void onCancel(ServerPlayer player, Identifier key) {
        active.remove(player.getUUID(), key);
        contest.releaseAll(player.getUUID());
    }

    // ---------------------------------------------------------------- import

    private Importer importer() { return new Importer(worldFolder(), !server.isDedicatedServer()); }

    /** The files are read on another thread, because there can be hundreds of them. */
    public void onFindImports(ServerPlayer player) {
        if (!canChangeOptions(player)) return;
        Set<Identifier> taken = Set.copyOf(takes.keySet());
        Util.ioPool().execute(() -> {
            List<Payloads.Source> sources = importer().sources(taken);
            server.execute(() -> send(player, new Payloads.Imports(sources)));
        });
    }

    public void onImport(ServerPlayer player, String world, boolean clean) {
        if (!canChangeOptions(player) || importing) return;
        importing = true;
        Set<Identifier> taken = Set.copyOf(takes.keySet());
        Util.ioPool().execute(() -> {
            Importer.Result result = new Importer.Result();
            try {
                result = importer().read(world, clean, taken);
            } catch (RuntimeException e) {
                VoidRecord.LOGGER.error("Could not import the recordings of {}", world, e);
            }
            Importer.Result done = result;
            server.execute(() -> finishImport(player, done));
        });
    }

    private void finishImport(ServerPlayer player, Importer.Result result) {
        importing = false;
        int kept = 0;
        for (var e : result.takes.entrySet()) {
            // someone may have recorded it in the meantime, and those always stay
            if (takes.containsKey(e.getKey())) {
                kept++;
                continue;
            }
            Importer.Import made = e.getValue();
            takes.put(e.getKey(), made.take());
            voices.put(e.getKey(), made.voice());
            storage.save(e.getKey(), made.voice(), made.take());
            if (!made.tuning().equals(Tuning.NONE)) tunings.put(e.getKey(), made.tuning());
            for (ServerPlayer p : server.getPlayerList().getPlayers())
                if (hasMod(p)) unsent.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>()).add(e.getKey());
        }
        storage.saveTunings(tunings);
        send(player, new Payloads.ImportDone(result.takes.size() - kept, kept, result.broken));
    }

    public int count() { return takes.size(); }
}
