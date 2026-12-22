package com.pockyl.diegesis.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.hands.HandTyping;

/**
 * With no screen open Vivecraft's keyboard warns in the chat that the letters go nowhere, or presses the game's keys with them.
 * While they go to a station or a mod's {@code TypeSink} it does neither; the letter itself comes as a character. Nothing without
 * Vivecraft.
 */
@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.provider.InputSimulator", remap = false)
abstract class VivecraftTypingMixin {
    @Inject(method = "pressKeyForBind", at = @At("HEAD"), cancellable = true, require = 0)
    private static void diegesis$typed(int code, CallbackInfo ci) {
        if (HandTyping.isOpen()) {
            ci.cancel();
        }
    }
}
