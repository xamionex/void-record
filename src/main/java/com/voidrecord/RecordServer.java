package com.voidrecord;

import com.voidrecord.audio.Take;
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
    private final Map<Identifier, Voice> voices = new LinkedHashMap<>();
    /** What every player has the recorder open for. Nobody else can record that at the same time. */
    private final Map<UUID, Identifier> active = new HashMap<>();
    /** Recordings that players still have to get. */
    private final Map<UUID, Deque<Identifier>> unsent = new HashMap<>();
    private final int[] options;
    private boolean importing;

    public RecordServer(MinecraftServer server) {
        this.server = server;
        this.storage = new Storage(worldFolder());
        this.options = storage.loadOptions();
        storage.load(takes, voices);
    }

    private Path worldFolder() { return server.getWorldPath(LevelResource.ROOT); }

    // ---------------------------------------------------------------- options

    public int get(RecordOption option) { return options[option.ordinal()]; }

    public boolean is(RecordOption option) { return get(option) != 0; }

    public void setOption(RecordOption option, int value) {
        int clamped = option.clamp(value);
        if (get(option) == clamped) return;
        options[option.ordinal()] = clamped;
        storage.saveOptions(options);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendOptions(p);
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

    public void onJoin(ServerPlayer player) {
        if (!hasMod(player)) return;
        send(player, new Payloads.Known(new LinkedHashMap<>(voices)));
        sendOptions(player);
        unsent.put(player.getUUID(), new ArrayDeque<>(takes.keySet()));
    }

    public void onLeave(ServerPlayer player) {
        active.remove(player.getUUID());
        unsent.remove(player.getUUID());
    }

    public void tick() {
        if (unsent.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Deque<Identifier> queue = unsent.get(player.getUUID());
            for (int bytes = 0; queue != null && !queue.isEmpty() && bytes < BYTES_PER_TICK; ) {
                Identifier key = queue.poll();
                bytes += takes.get(key).data().length;
                send(player, new Payloads.SyncTake(key, voices.get(key), takes.get(key)));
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

    public void onRequest(ServerPlayer player, Identifier key, boolean doOver) {
        UUID id = player.getUUID();
        if (!hasMod(player) || !canRecord(key) || !doOver && takes.containsKey(key)) return;
        for (var e : active.entrySet()) {
            if (!e.getValue().equals(key) || e.getKey().equals(id)) continue;
            ServerPlayer other = server.getPlayerList().getPlayer(e.getKey());
            String who = other != null ? other.getName().getString() : "Someone";
            player.sendOverlayMessage(Component.literal(who + " is recording " + SoundKeys.displayName(key) + " right now!").withStyle(ChatFormatting.GRAY));
            return;
        }
        // only one recorder at a time
        if (active.containsKey(id) && !key.equals(active.get(id))) return;
        active.put(id, key);
        send(player, new Payloads.OpenRecorder(key));
    }

    public void onSubmit(ServerPlayer player, Identifier key, float score, Take take) {
        if (!key.equals(active.get(player.getUUID()))) return; // not yours to record
        active.remove(player.getUUID());
        int required = get(RecordOption.REQUIRED_MATCH);
        if (!take.isValid() || !Float.isFinite(score) || required > 0 && score < required) return;
        String name = player.getName().getString();
        put(key, new Voice(name, required > 0 ? Math.clamp(score, 0, 100) : Voice.UNSCORED), take);
        server.getPlayerList().broadcastSystemMessage(Component.literal(name + " recorded ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(SoundKeys.displayName(key)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal("!").withStyle(ChatFormatting.YELLOW)), false);
    }

    private void put(Identifier key, Voice voice, Take take) {
        takes.put(key, take);
        voices.put(key, voice);
        storage.save(key, voice, take);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Deque<Identifier> queue = unsent.get(p.getUUID());
            if (queue != null) queue.remove(key);
            send(p, new Payloads.SyncTake(key, voice, take));
        }
    }

    public void onCancel(ServerPlayer player, Identifier key) { active.remove(player.getUUID(), key); }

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
            for (ServerPlayer p : server.getPlayerList().getPlayers())
                if (hasMod(p)) unsent.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>()).add(e.getKey());
        }
        send(player, new Payloads.ImportDone(result.takes.size() - kept, kept, result.broken));
    }

    public int count() { return takes.size(); }
}
