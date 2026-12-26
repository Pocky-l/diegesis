package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.focus.EndedSetup;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.motion.Motions;
import com.pockyl.diegesis.impl.client.render.SceneRenderer;
import com.pockyl.diegesis.impl.client.render.SmoothPass;

/**
 * The scene's field of view while the player works at a station (Fabric has no FOV event; one hook for both loaders), and no
 * first-person hand in the picture: the camera is somewhere else, and with a hidden body it stays undetached.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    /**
     * The end of the camera's setup, if a camera mod returned from the setup before it (Leawind's Third Person 2.x): the station's
     * camera, the flight and the frame's stances would wait for a setup that never ends while that mod's view is on.
     */
    @Inject(method = "updateCamera", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;ZZF)V",
            shift = At.Shift.AFTER))
    private void diegesis$endCameraSetup(CallbackInfo ci) {
        ((EndedSetup) ((GameRenderer) (Object) this).getMainCamera()).diegesis$endSetup();
    }

    /**
     * The station's field of view, set where {@code renderLevel} stores the one {@code getFov} worked out (its second float, after
     * the partial tick), before the projection and the culling frustum are made from it. A hook on what {@code getFov} returns
     * was not enough: FOV and zoom mods change that value too, and whichever ran last decided, so at a station the player's FOV
     * setting could come back and show the station far away. What the game and those mods worked out is the player's own view,
     * where flights start and end.
     */
    @ModifyVariable(method = "renderLevel", at = @At(value = "STORE", ordinal = 0), ordinal = 1)
    private float diegesis$focusFov(float fov) {
        FocusController focus = FocusController.get();
        float drawn = focus.isActive() ? (float) focus.fov(fov) : fov;
        Motions.get().setFov(drawn);
        return drawn;
    }

    /** The station held before the face, over the finished level: right before the game clears the depth for the first-person hand. */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;"
                    + "Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;"
                    + "Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
            shift = At.Shift.AFTER))
    private void diegesis$heldOverLevel(CallbackInfo ci) {
        SceneRenderer.renderHeld();
    }

    /** A motion of the player's hand leans the picture over a little: the game's camera has no roll. */
    @Inject(method = "bobHurt", at = @At("HEAD"))
    private void diegesis$leanInMotion(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        float roll = Motions.get().roll();
        if (roll != 0.0F && !FocusController.get().isActive()) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        }
    }

    /** Nor the outline of the block the player looked at: it stayed while the HUD slid away. */
    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void diegesis$noOutlineAtStation(CallbackInfoReturnable<Boolean> cir) {
        if (FocusController.get().isActive()) {
            cir.setReturnValue(false);
        }
    }

    /**
     * Once it has gone down ({@code ItemInHandRendererMixin}). First, on the depth just cleared for the hand, what a scene shows over
     * everything (a recipe book hung before the camera): no block beside the station covers it ({@code SmoothPass}).
     */
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void diegesis$noHandAtStation(float partialTick, boolean sleeping, Matrix4f projectionMatrix, CallbackInfo ci) {
        SmoothPass.drawOverLevel();
        if (FocusController.get().isHandGone()) {
            ci.cancel();
        }
    }
}
