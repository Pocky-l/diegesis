package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.NodePainter;
import com.pockyl.diegesis.impl.client.focus.FocusScreen;

/**
 * What a {@link NodePainter#smooth() smooth} painter draws, and what a scene marks to be seen over everything. Before Minecraft 26.x
 * it was kept from the level render and drawn over the finished frame from the focus screen, four times as fine each way; that pass
 * worked on OpenGL's state directly, which the game's new renderer (OpenGL or Vulkan) no longer allows. Here it is painted with the
 * scene into buffers of its own and drawn after the level, where the game draws the first-person hand: on a depth cleared for it,
 * so a block beside the station never covers it (a recipe book hung before the camera went into the wall next to a loom). It has no
 * smoothing yet: the edges are as fine as the screen.
 */
public final class SmoothPass {
    private static final RecordedBuffers KEPT = new RecordedBuffers();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW = new Matrix4f();
    private static PerspectiveProjectionMatrixBuffer projectionBuffer;
    /** Something was kept this frame. */
    private static boolean kept;
    /** Drawing over the level failed once: painters are drawn with the scene from then on. */
    private static boolean broken;

    private SmoothPass() {
    }

    /** A new level frame: what was kept and not drawn is dropped. {@code view}: the level's model-view matrix, the camera's turn. */
    static void begin(Matrix4f projection, Matrix4f view) {
        if (kept) {
            KEPT.clear();
            kept = false;
        }
        PROJECTION.set(projection);
        VIEW.set(view);
    }

    /**
     * Paints {@code painter} into the buffers drawn over the level, at the pose it has now; false when it cannot be drawn there this
     * frame and must be drawn with the scene.
     */
    static boolean defer(NodePainter painter, PoseStack poseStack, int light) {
        if (broken || !(Minecraft.getInstance().screen instanceof FocusScreen)) {
            return false;
        }
        painter.paint(poseStack, KEPT, light);
        kept = true;
        return true;
    }

    /**
     * Draws what was kept, after the level and before the first-person hand, on the depth the game has just cleared for the
     * hand. The level's projection and the camera's turn, as the scene was painted in; the hand's are put back after.
     */
    public static void drawOverLevel() {
        if (!kept) {
            return;
        }
        kept = false;
        if (broken) {
            KEPT.clear();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        FeatureRenderDispatcher dispatcher = minecraft.gameRenderer.getFeatureRenderDispatcher();
        // What the frame still holds goes first, as the hand's pass would draw it, with the hand's projection. The features leave
        // some types in the game's buffers: they are drawn only at the end of a batch, so each pass ends its own.
        dispatcher.renderAllFeatures();
        minecraft.renderBuffers().bufferSource().endBatch();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix().mul(VIEW);
        RasterState.clean();
        try {
            if (projectionBuffer == null) {
                projectionBuffer = new PerspectiveProjectionMatrixBuffer("diegesis over the level");
            }
            RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(PROJECTION), ProjectionType.PERSPECTIVE);
            KEPT.submitInOrder(minecraft.gameRenderer.getSubmitNodeStorage(), 0);
            dispatcher.renderAllFeatures();
            minecraft.renderBuffers().bufferSource().endBatch();
        } catch (RuntimeException e) {
            broken = true;
            KEPT.clear();
            DiegesisMod.LOGGER.error("Drawing over the level failed; smooth painters are drawn with the scene from now on", e);
        } finally {
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
            RasterState.restore();
        }
    }

    /** The focus screen's frame: nothing is left to draw there, everything was drawn over the level. */
    public static void draw() {
    }

    /** The focus screen closed. */
    public static void release() {
        KEPT.clear();
        kept = false;
    }
}
