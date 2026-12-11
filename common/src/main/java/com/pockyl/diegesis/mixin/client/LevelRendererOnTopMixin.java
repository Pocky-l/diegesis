package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.render.SceneRenderer;

/**
 * A pass of the frame after the whole level (terrain, entities, water, particles, clouds, weather, and the see-through
 * targets put together under Fabulous), before the late debug shapes: what tracked hands work with is drawn there over
 * everything ({@link SceneRenderer#renderOnTop}). The level's submits are all drawn by then, so it draws at once.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererOnTopMixin {
    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Inject(method = "addLateDebugPass", at = @At("HEAD"))
    private void diegesis$onTopPass(FrameGraphBuilder frameGraphBuilder, CameraRenderState cameraRenderState, GpuBufferSlice shaderFog,
            Matrix4fc modelViewMatrix, CallbackInfo ci) {
        FramePass pass = frameGraphBuilder.addPass("diegesis_on_top");
        targets.main = pass.readsAndWrites(targets.main);
        ResourceHandle<RenderTarget> main = targets.main;
        pass.executes(() -> {
            RenderSystem.setShaderFog(shaderFog);
            RenderSystem.outputColorTextureOverride = main.get().getColorTextureView();
            RenderSystem.outputDepthTextureOverride = main.get().getDepthTextureView();
            try {
                SceneRenderer.renderOnTop();
            } finally {
                RenderSystem.outputColorTextureOverride = null;
                RenderSystem.outputDepthTextureOverride = null;
            }
        });
    }
}
