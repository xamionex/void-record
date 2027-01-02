package com.voidrecord.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.audio.SoundBuffer;
import com.voidrecord.client.ClientTakes;
import com.voidrecord.client.Hearing;
import com.voidrecord.client.Microphone;
import com.voidrecord.client.Playback;
import com.voidrecord.client.RestartsSounds;
import com.voidrecord.client.compat.SoundCompat;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//? if <1.21.6
/*import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;*/
//? if >=1.21.6
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin implements RestartsSounds {
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;
    @Shadow @Final private List<TickableSoundInstance> tickingSounds;

    @Shadow public abstract void stop(SoundInstance instance);
    @Shadow public abstract /*? if >=1.21.6 {*/SoundEngine.PlayResult/*?} else {*//*void*//*?}*/ play(SoundInstance instance);
    @Shadow private float calculateVolume(SoundInstance instance) { throw new AssertionError(); }

    /** After the subtitles, so those still show for sounds that nobody can hear yet. */
    //? if >=26.3 {
    @Inject(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getSource()Lnet/minecraft/sounds/SoundSource;"), cancellable = true)
    //?} else if >=1.21.6 {
    /*@Inject(method = "play", at = @At(value = "NEW", target = "net/minecraft/world/phys/Vec3"), cancellable = true)
    *///?} else
    /*@Inject(method = "play", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/audio/Listener;getGain()F"), cancellable = true)*/
    //? if >=1.21.6 {
    private void voidrecord$hear(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (Hearing.onPlay(instance)) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }
    //?} else {
    /*private void voidrecord$hear(SoundInstance instance, CallbackInfo ci) {
        if (Hearing.onPlay(instance)) ci.cancel();
    }
    *///?}

    /** Loops like the one of a minecart start silently and only get louder later. They play without being heard, so that they can be noticed then. */
    @ModifyExpressionValue(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;canStartSilent()Z"))
    private boolean voidrecord$startSilently(boolean original, @Local(argsOnly = true) SoundInstance instance) { return original || Hearing.isMutedLoop(instance) || Playback.mutes(instance); }

    @WrapOperation(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
    private float voidrecord$muteAtStart(SoundEngine engine, float volume, SoundSource source, Operation<Float> original, @Local(argsOnly = true) SoundInstance instance) {
        // the game stops here with sounds that can't be heard, but they can still be recorded later
        //? if <26.3
        /*if (Microphone.isGameQuiet()) Hearing.onPlay(instance);*/
        return Hearing.isMutedLoop(instance) || Playback.mutes(instance) ? 0 : original.call(engine, volume, source);
    }

    /** Called every tick for loops. */
    @ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
    private float voidrecord$mute(float volume, SoundInstance instance) {
        if (!Hearing.isMutedLoop(instance)) return Playback.mutes(instance) ? 0 : volume;
        if (volume > 0) Hearing.notice(instance);
        return 0;
    }

    @Override
    public void voidrecord$restart(Identifier key) {
        for (SoundInstance instance : List.copyOf(instanceToChannel.keySet())) {
            if (!(instance instanceof TickableSoundInstance loop) || !instance.isLooping() || loop.isStopped() || !SoundCompat.key(instance).equals(key)) continue;
            stop(instance);
            tickingSounds.remove(loop);
            play(instance);
        }
    }

    @Override
    public void voidrecord$refreshVolumes() {
        instanceToChannel.forEach((instance, handle) -> {
            float volume = calculateVolume(instance);
            handle.execute(channel -> channel.setVolume(volume));
        });
    }

    @WrapOperation(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundBufferLibrary;getCompleteBuffer(Lnet/minecraft/resources/Identifier;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<SoundBuffer> voidrecord$playTake(SoundBufferLibrary library, Identifier file, Operation<CompletableFuture<SoundBuffer>> original,
                                                               @Local(argsOnly = true) SoundInstance instance) {
        Identifier take = ClientTakes.fileFor(instance);
        return original.call(library, take == null ? file : take);
    }

    @WrapOperation(method = "play", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundBufferLibrary;getStream(Lnet/minecraft/resources/Identifier;Z)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<AudioStream> voidrecord$streamTake(SoundBufferLibrary library, Identifier file, boolean looping, Operation<CompletableFuture<AudioStream>> original,
                                                                 @Local(argsOnly = true) SoundInstance instance) {
        Identifier take = ClientTakes.fileFor(instance);
        return take == null ? original.call(library, file, looping) : CompletableFuture.completedFuture(Playback.stream(take, looping));
    }

    @ModifyReturnValue(method = "calculatePitch", at = @At("RETURN"))
    private float voidrecord$steady(float pitch, SoundInstance instance) { return ClientTakes.isSteady(instance) ? 1 : pitch; }

    @ModifyReturnValue(method = "calculateVolume(FLnet/minecraft/sounds/SoundSource;)F", at = @At("RETURN"))
    private float voidrecord$quiet(float volume) { return Microphone.isGameQuiet() ? 0 : volume; }
}
