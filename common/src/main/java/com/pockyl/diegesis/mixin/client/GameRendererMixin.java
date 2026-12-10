package com.pockyl.diegesis.mixin.client;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.render.SmoothPass;

/**
 * No first-person hand in the picture while the player works at a station: the camera is somewhere else, and with a hidden body it
 * stays undetached. (The scene's field of view is set where the camera works it out, {@code CameraMixin}.)
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    /** Nor the outline of the block the player looked at: it stayed while the HUD slid away. */
    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void diegesis$noOutlineAtStation(CallbackInfoReturnable<Boolean> cir) {
        if (FocusController.get().isActive()) {
            cir.setReturnValue(false);
        }
    }

    /**
     * Once it has gone down ({@code FirstPersonHandsMixin}). First, on the depth just cleared for the hand, what a scene shows over
     * everything (a recipe book hung before the camera): no block beside the station covers it ({@code SmoothPass}).
     */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void diegesis$noHandAtStation(CameraRenderState cameraState, PlayerRenderState playerState, GpuTextureView depthTextureView,
            CallbackInfo ci) {
        SmoothPass.drawOverLevel(depthTextureView);
        if (FocusController.get().isHandGone()) {
            ci.cancel();
        }
    }
}
