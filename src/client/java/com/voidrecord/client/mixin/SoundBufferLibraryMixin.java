package com.voidrecord.client.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.voidrecord.VoidRecord;
import com.voidrecord.client.Playback;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Recordings are kept together with the normal sounds, so the game also drops them when the audio device changes. */
@Mixin(SoundBufferLibrary.class)
public class SoundBufferLibraryMixin {
    @Shadow @Final private Map<Identifier, CompletableFuture<SoundBuffer>> cache;

    @Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
    private void voidrecord$loadTake(Identifier file, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
        if (file.getNamespace().equals(VoidRecord.MOD_ID))
            cir.setReturnValue(cache.computeIfAbsent(file, f -> CompletableFuture.supplyAsync(() -> Playback.buffer(f), Util.nonCriticalIoPool())));
    }
}
