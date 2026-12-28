package com.voidrecord.net;

import com.voidrecord.RecordOption;
import com.voidrecord.Voice;
import com.voidrecord.VoidRecord;
import com.voidrecord.audio.Effect;
import com.voidrecord.audio.Take;
import com.voidrecord.audio.Tuning;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Payloads {
    private Payloads() {}

    /** The longest recording, and some room for the rest. */
    public static final int MAX_BYTES = Take.MAX_BYTES + 4096;

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(VoidRecord.MOD_ID, name));
    }

    private static void writeTake(RegistryFriendlyByteBuf buf, Take take) {
        buf.writeVarInt(take.rate());
        buf.writeVarInt(take.length());
        buf.writeByteArray(take.data());
    }

    private static Take readTake(RegistryFriendlyByteBuf buf) {
        return new Take(buf.readVarInt(), buf.readVarInt(), buf.readByteArray(Take.MAX_BYTES));
    }

    /** Server -> client: the options of this world, and whether this player can change them. */
    public record Options(int[] values, boolean editable) implements CustomPacketPayload {
        public static final Type<Options> ID = id("options");
        public static final StreamCodec<RegistryFriendlyByteBuf, Options> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeVarIntArray(p.values); buf.writeBoolean(p.editable); },
                buf -> new Options(buf.readVarIntArray(64), buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: the effects that players can use. Client -> server: change them, which only works for the host and operators. */
    public record AllowedEffects(Set<Effect.Kind> kinds) implements CustomPacketPayload {
        public static final Type<AllowedEffects> ID = id("allowed_effects");
        // by name, because other versions have other effects
        public static final StreamCodec<RegistryFriendlyByteBuf, AllowedEffects> CODEC = StreamCodec.ofMember(
                (p, buf) -> buf.writeUtf(String.join(",", p.kinds.stream().map(Enum::name).toList()), 1024),
                buf -> new AllowedEffects(Effect.kinds(List.of(buf.readUtf(1024).split(",")))));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: everything that's recorded already. The recordings themselves follow bit by bit. */
    public record Known(Map<Identifier, Voice> voices) implements CustomPacketPayload {
        public static final Type<Known> ID = id("known");
        public static final StreamCodec<RegistryFriendlyByteBuf, Known> CODEC = StreamCodec.ofMember(
                (p, buf) -> {
                    buf.writeVarInt(p.voices.size());
                    p.voices.forEach((key, voice) -> { buf.writeIdentifier(key); voice.write(buf); });
                },
                buf -> {
                    Map<Identifier, Voice> voices = new LinkedHashMap<>();
                    for (int i = buf.readVarInt(); i > 0; i--) voices.put(buf.readIdentifier(), Voice.read(buf));
                    return new Known(voices);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: a finished recording. */
    public record SyncTake(Identifier key, Voice voice, Take take) implements CustomPacketPayload {
        public static final Type<SyncTake> ID = id("sync_take");
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncTake> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); p.voice.write(buf); writeTake(buf, p.take); },
                buf -> new SyncTake(buf.readIdentifier(), Voice.read(buf), readTake(buf)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: this sound is yours, open the recorder. */
    public record OpenRecorder(Identifier key) implements CustomPacketPayload {
        public static final Type<OpenRecorder> ID = id("open_recorder");
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenRecorder> CODEC = StreamCodec.ofMember(
                (p, buf) -> buf.writeIdentifier(p.key), buf -> new OpenRecorder(buf.readIdentifier()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: can I record this? A do-over also works for sounds that are recorded already. */
    public record RequestRecord(Identifier key, boolean doOver) implements CustomPacketPayload {
        public static final Type<RequestRecord> ID = id("request_record");
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestRecord> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); buf.writeBoolean(p.doOver); },
                buf -> new RequestRecord(buf.readIdentifier(), buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: here is my recording. Versions before 1.4.0 have the effects in it. */
    public record SubmitTake(Identifier key, float score, Take take) implements CustomPacketPayload {
        public static final Type<SubmitTake> ID = id("submit_take");
        public static final StreamCodec<RegistryFriendlyByteBuf, SubmitTake> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); buf.writeFloat(p.score); writeTake(buf, p.take); },
                buf -> new SubmitTake(buf.readIdentifier(), buf.readFloat(), readTake(buf)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: here is my recording, and how to play it. Its effects aren't in it, so that they can be changed later. */
    public record SubmitTuned(Identifier key, float score, Take take, Tuning tuning) implements CustomPacketPayload {
        public static final Type<SubmitTuned> ID = id("submit_tuned");
        public static final StreamCodec<RegistryFriendlyByteBuf, SubmitTuned> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); buf.writeFloat(p.score); writeTake(buf, p.take); p.tuning.write(buf); },
                buf -> new SubmitTuned(buf.readIdentifier(), buf.readFloat(), readTake(buf), Tuning.read(buf)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: I closed the recorder without finishing. */
    public record CancelRecord(Identifier key) implements CustomPacketPayload {
        public static final Type<CancelRecord> ID = id("cancel_record");
        public static final StreamCodec<RegistryFriendlyByteBuf, CancelRecord> CODEC = StreamCodec.ofMember(
                (p, buf) -> buf.writeIdentifier(p.key), buf -> new CancelRecord(buf.readIdentifier()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: change an option. Only works for the host and operators, like the two after it. */
    public record SetOption(RecordOption option, int value) implements CustomPacketPayload {
        public static final Type<SetOption> ID = id("set_option");
        public static final StreamCodec<RegistryFriendlyByteBuf, SetOption> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeEnum(p.option); buf.writeVarInt(p.value); },
                buf -> new SetOption(buf.readEnum(RecordOption.class), buf.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: which worlds have recordings to bring over? */
    public record FindImports() implements CustomPacketPayload {
        public static final Type<FindImports> ID = id("find_imports");
        public static final StreamCodec<RegistryFriendlyByteBuf, FindImports> CODEC = StreamCodec.unit(new FindImports());
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: bring the recordings of this world over. */
    public record RunImport(String world, boolean clean) implements CustomPacketPayload {
        public static final Type<RunImport> ID = id("run_import");
        public static final StreamCodec<RegistryFriendlyByteBuf, RunImport> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeUtf(p.world); buf.writeBoolean(p.clean); },
                buf -> new RunImport(buf.readUtf(), buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /**
     * A world with recordings to bring over.
     * @param world its name, with SOUND_MIMIC after it if they were made with that
     * @param files how many recordings there are
     * @param sounds how many sounds they would fill that nobody has recorded here yet
     */
    public record Source(String world, boolean current, int files, int sounds) {
        public static final String SOUND_MIMIC = " (Sound Mimic)";

        public boolean isSoundMimic() { return world.endsWith(SOUND_MIMIC); }
    }

    /** Server -> client: the answer to FindImports. */
    public record Imports(List<Source> sources) implements CustomPacketPayload {
        public static final Type<Imports> ID = id("imports");
        public static final StreamCodec<RegistryFriendlyByteBuf, Imports> CODEC = StreamCodec.ofMember(
                (p, buf) -> {
                    buf.writeVarInt(p.sources.size());
                    for (Source s : p.sources) { buf.writeUtf(s.world); buf.writeBoolean(s.current); buf.writeVarInt(s.files); buf.writeVarInt(s.sounds); }
                },
                buf -> {
                    List<Source> sources = new ArrayList<>();
                    for (int i = buf.readVarInt(); i > 0; i--) sources.add(new Source(buf.readUtf(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt()));
                    return new Imports(sources);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: how the import went. Broken are the names of files that didn't work. */
    public record ImportDone(int sounds, int kept, List<String> broken) implements CustomPacketPayload {
        public static final Type<ImportDone> ID = id("import_done");
        public static final StreamCodec<RegistryFriendlyByteBuf, ImportDone> CODEC = StreamCodec.ofMember(
                (p, buf) -> {
                    buf.writeVarInt(p.sounds);
                    buf.writeVarInt(p.kept);
                    buf.writeVarInt(p.broken.size());
                    p.broken.forEach(buf::writeUtf);
                },
                buf -> {
                    int sounds = buf.readVarInt(), kept = buf.readVarInt();
                    List<String> broken = new ArrayList<>();
                    for (int i = buf.readVarInt(); i > 0; i--) broken.add(buf.readUtf());
                    return new ImportDone(sounds, kept, broken);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: I opened or closed the recorder. */
    public record Busy(boolean busy) implements CustomPacketPayload {
        public static final Type<Busy> ID = id("busy");
        public static final StreamCodec<RegistryFriendlyByteBuf, Busy> CODEC = StreamCodec.ofMember(
                (p, buf) -> buf.writeBoolean(p.busy), buf -> new Busy(buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: another player did that. */
    public record PlayerBusy(UUID player, boolean busy) implements CustomPacketPayload {
        public static final Type<PlayerBusy> ID = id("player_busy");
        public static final StreamCodec<RegistryFriendlyByteBuf, PlayerBusy> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeUUID(p.player); buf.writeBoolean(p.busy); },
                buf -> new PlayerBusy(buf.readUUID(), buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: play this recording differently. */
    public record SetTuning(Identifier key, Tuning tuning) implements CustomPacketPayload {
        public static final Type<SetTuning> ID = id("set_tuning_3");
        public static final StreamCodec<RegistryFriendlyByteBuf, SetTuning> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); p.tuning.write(buf); },
                buf -> new SetTuning(buf.readIdentifier(), Tuning.read(buf)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: how to play these recordings. All others are played as they are. */
    public record Tunings(Map<Identifier, Tuning> tunings) implements CustomPacketPayload {
        public static final Type<Tunings> ID = id("tunings_3");
        public static final StreamCodec<RegistryFriendlyByteBuf, Tunings> CODEC = StreamCodec.ofMember(
                (p, buf) -> {
                    buf.writeVarInt(p.tunings.size());
                    p.tunings.forEach((key, tuning) -> { buf.writeIdentifier(key); tuning.write(buf); });
                },
                buf -> {
                    Map<Identifier, Tuning> tunings = new LinkedHashMap<>();
                    for (int i = buf.readVarInt(); i > 0; i--) tunings.put(buf.readIdentifier(), Tuning.read(buf));
                    return new Tunings(tunings);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: the same for 1.3. */
    public record SetTuning2(Identifier key, Tuning tuning) implements CustomPacketPayload {
        public static final Type<SetTuning2> ID = id("set_tuning_2");
        public static final StreamCodec<RegistryFriendlyByteBuf, SetTuning2> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); p.tuning.writeOld(buf, true); },
                buf -> new SetTuning2(buf.readIdentifier(), Tuning.readOld(buf, true)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: the same for 1.3. */
    public record Tunings2(Map<Identifier, Tuning> tunings) implements CustomPacketPayload {
        public static final Type<Tunings2> ID = id("tunings_2");
        public static final StreamCodec<RegistryFriendlyByteBuf, Tunings2> CODEC = StreamCodec.ofMember(
                (p, buf) -> {
                    buf.writeVarInt(p.tunings.size());
                    p.tunings.forEach((key, tuning) -> { buf.writeIdentifier(key); tuning.writeOld(buf, true); });
                },
                buf -> {
                    Map<Identifier, Tuning> tunings = new LinkedHashMap<>();
                    for (int i = buf.readVarInt(); i > 0; i--) tunings.put(buf.readIdentifier(), Tuning.readOld(buf, true));
                    return new Tunings2(tunings);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Client -> server: the same for versions before 1.3.0. */
    public record SetTuning1(Identifier key, Tuning tuning) implements CustomPacketPayload {
        public static final Type<SetTuning1> ID = id("set_tuning");
        public static final StreamCodec<RegistryFriendlyByteBuf, SetTuning1> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); p.tuning.writeOld(buf, false); },
                buf -> new SetTuning1(buf.readIdentifier(), Tuning.readOld(buf, false)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** Server -> client: the same for versions before 1.3.0. */
    public record Tunings1(Map<Identifier, Tuning> tunings) implements CustomPacketPayload {
        public static final Type<Tunings1> ID = id("tunings");
        public static final StreamCodec<RegistryFriendlyByteBuf, Tunings1> CODEC = StreamCodec.ofMember(
                (p, buf) -> {
                    buf.writeVarInt(p.tunings.size());
                    p.tunings.forEach((key, tuning) -> { buf.writeIdentifier(key); tuning.writeOld(buf, false); });
                },
                buf -> {
                    Map<Identifier, Tuning> tunings = new LinkedHashMap<>();
                    for (int i = buf.readVarInt(); i > 0; i--) tunings.put(buf.readIdentifier(), Tuning.readOld(buf, false));
                    return new Tunings1(tunings);
                });
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /**
     * Client -> server: I heard this, and nobody has recorded it yet. The closest player gets to do that.
     * @param distance how far away it was
     * @param ready false if something like a chest is still open, then a request follows once it's closed
     */
    public record Heard(Identifier key, float distance, boolean ready) implements CustomPacketPayload {
        public static final Type<Heard> ID = id("heard");
        public static final StreamCodec<RegistryFriendlyByteBuf, Heard> CODEC = StreamCodec.ofMember(
                (p, buf) -> { buf.writeIdentifier(p.key); buf.writeFloat(p.distance); buf.writeBoolean(p.ready); },
                buf -> new Heard(buf.readIdentifier(), buf.readFloat(), buf.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }
}
