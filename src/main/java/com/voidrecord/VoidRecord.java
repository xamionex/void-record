package com.voidrecord;

import com.voidrecord.compat.Compat;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.voidrecord.audio.Tuning;
import com.voidrecord.net.Payloads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.BooleanSupplier;

public class VoidRecord implements ModInitializer {
    public static final String MOD_ID = "voidrecord";
    public static final Logger LOGGER = LoggerFactory.getLogger("Void Record");

    /** Is the player recording, and doesn't want others to hear that? The client knows. */
    public static BooleanSupplier voiceChatMuted = () -> false;

    private static RecordServer recordServer;

    private interface Handler<T> { void handle(RecordServer server, ServerPlayer player, T payload); }

    private static <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, Handler<T> handler) {
        ServerPlayNetworking.registerGlobalReceiver(type, (payload, ctx) -> {
            if (recordServer != null) handler.handle(recordServer, ctx.player(), payload);
        });
    }

    @Override
    public void onInitialize() {
        var toClient = PayloadTypeRegistry.clientboundPlay();
        toClient.register(Payloads.Options.ID, Payloads.Options.CODEC);
        toClient.register(Payloads.AllowedEffects.ID, Payloads.AllowedEffects.CODEC);
        toClient.register(Payloads.PlayerBusy.ID, Payloads.PlayerBusy.CODEC);
        toClient.register(Payloads.Known.ID, Payloads.Known.CODEC);
        toClient.register(Payloads.SyncTake.ID, Payloads.SyncTake.CODEC);
        toClient.register(Payloads.Tunings.ID, Payloads.Tunings.CODEC);
        toClient.register(Payloads.Tunings2.ID, Payloads.Tunings2.CODEC);
        toClient.register(Payloads.Tunings1.ID, Payloads.Tunings1.CODEC);
        toClient.register(Payloads.OpenRecorder.ID, Payloads.OpenRecorder.CODEC);
        toClient.register(Payloads.Imports.ID, Payloads.Imports.CODEC);
        toClient.register(Payloads.ImportDone.ID, Payloads.ImportDone.CODEC);
        var toServer = PayloadTypeRegistry.serverboundPlay();
        toServer.register(Payloads.RequestRecord.ID, Payloads.RequestRecord.CODEC);
        Compat.registerLarge(toServer, Payloads.SubmitTake.ID, Payloads.SubmitTake.CODEC, Payloads.MAX_BYTES);
        toServer.register(Payloads.CancelRecord.ID, Payloads.CancelRecord.CODEC);
        toServer.register(Payloads.Heard.ID, Payloads.Heard.CODEC);
        toServer.register(Payloads.SetTuning.ID, Payloads.SetTuning.CODEC);
        toServer.register(Payloads.SetTuning2.ID, Payloads.SetTuning2.CODEC);
        toServer.register(Payloads.SetTuning1.ID, Payloads.SetTuning1.CODEC);
        Compat.registerLarge(toServer, Payloads.SubmitTuned.ID, Payloads.SubmitTuned.CODEC, Payloads.MAX_BYTES);
        toServer.register(Payloads.Busy.ID, Payloads.Busy.CODEC);
        toServer.register(Payloads.SetOption.ID, Payloads.SetOption.CODEC);
        toServer.register(Payloads.AllowedEffects.ID, Payloads.AllowedEffects.CODEC);
        toServer.register(Payloads.FindImports.ID, Payloads.FindImports.CODEC);
        toServer.register(Payloads.RunImport.ID, Payloads.RunImport.CODEC);

        ServerLifecycleEvents.SERVER_STARTED.register(server -> recordServer = new RecordServer(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> recordServer = null);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (recordServer != null) recordServer.onJoin(handler.getPlayer());
        });
        // this one comes in on a network thread
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> {
            if (recordServer != null) recordServer.onLeave(handler.getPlayer());
        }));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (recordServer != null) recordServer.tick();
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> recordServer == null || recordServer.onDamage(entity, source));

        receive(Payloads.RequestRecord.ID, (server, player, p) -> server.onRequest(player, p.key(), p.doOver()));
        receive(Payloads.SubmitTake.ID, (server, player, p) -> server.onSubmit(player, p.key(), p.score(), p.take(), Tuning.NONE));
        receive(Payloads.SubmitTuned.ID, (server, player, p) -> server.onSubmit(player, p.key(), p.score(), p.take(), p.tuning()));
        receive(Payloads.CancelRecord.ID, (server, player, p) -> server.onCancel(player, p.key()));
        receive(Payloads.SetOption.ID, (server, player, p) -> {
            if (server.canChangeOptions(player)) server.setOption(p.option(), p.value());
        });
        receive(Payloads.AllowedEffects.ID, (server, player, p) -> {
            if (server.canChangeOptions(player)) server.setAllowedEffects(p.kinds());
        });
        receive(Payloads.Heard.ID, (server, player, p) -> server.onHeard(player, p.key(), p.distance(), p.ready()));
        receive(Payloads.SetTuning.ID, (server, player, p) -> server.onTune(player, p.key(), p.tuning()));
        receive(Payloads.SetTuning2.ID, (server, player, p) -> server.onOldTune(player, p.key(), p.tuning().effects(), p.tuning().steady()));
        receive(Payloads.SetTuning1.ID, (server, player, p) -> server.onOldTune(player, p.key(), p.tuning().effects(), null));
        receive(Payloads.Busy.ID, (server, player, p) -> server.onBusy(player, p.busy()));
        receive(Payloads.FindImports.ID, (server, player, p) -> server.onFindImports(player));
        receive(Payloads.RunImport.ID, (server, player, p) -> server.onImport(player, p.world(), p.clean()));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> dispatcher.register(command()));
    }

    /** /voidrecord shows how many sounds are recorded, /voidrecord option shows or changes an option. */
    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        var option = Commands.literal("option");
        for (RecordOption o : RecordOption.values()) {
            option.then(Commands.literal(o.id()).executes(ctx -> {
                if (recordServer == null) return 0;
                int value = recordServer.get(o);
                ctx.getSource().sendSuccess(() -> Component.literal(o.id() + " is " + value), false);
                return value;
            }).then(Commands.argument("value", IntegerArgument.integer(o.min, o.max)).executes(ctx -> {
                if (recordServer == null) return 0;
                // not in requires(), which can't check for the host of a world without cheats
                ServerPlayer player = ctx.getSource().getPlayer();
                if (player != null ? !recordServer.canChangeOptions(player) : !Compat.isOperator(ctx.getSource())) {
                    ctx.getSource().sendFailure(Component.literal("Only the host and operators can change these."));
                    return 0;
                }
                int value = IntegerArgument.getInteger(ctx, "value");
                recordServer.setOption(o, value);
                ctx.getSource().sendSuccess(() -> Component.literal(o.id() + " is now " + value), true);
                return 1;
            })));
        }
        return Commands.literal("voidrecord").executes(ctx -> {
            if (recordServer == null) return 0;
            int n = recordServer.count();
            ctx.getSource().sendSuccess(() -> Component.literal(n + " sounds are recorded in this world."), false);
            return n;
        }).then(option);
    }
}
