package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.hands.HandTyping;

/**
 * Typing with no screen open ({@link HandTyping}): the game gives letters to its open screen only and keys to its key bindings, so
 * a search at a station worked by tracked hands got none and the player walked about by the letters.
 */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void diegesis$key(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (window == minecraft.getWindow().getWindow() && HandTyping.key(key, scanCode, action, modifiers)) {
            ci.cancel();
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void diegesis$typed(long window, int codePoint, int modifiers, CallbackInfo ci) {
        if (window == minecraft.getWindow().getWindow() && HandTyping.typed(codePoint, modifiers)) {
            ci.cancel();
        }
    }
}
