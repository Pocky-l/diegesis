package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.NodePainter;
import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.impl.client.focus.FocusScreen;

import java.util.Optional;
import java.util.OptionalDouble;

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
    private static final SubmitNodeStorage SUBMITS = new SubmitNodeStorage();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW = new Matrix4f();
    private static ProjectionMatrixBuffer projectionBuffer;
    /** Something was kept this frame. */
    private static boolean kept;
    /** Drawing over the level failed once: painters are drawn with the scene from then on. */
    private static boolean broken;
    /**
     * What tracked hands work with, seen over everything ({@code SceneRenderer.renderOnTop}): the inventory board and a book hung
     * in the air, then the hands' parts, tested against them.
     */
    private static final RecordedBuffers ON_TOP = new RecordedBuffers();
    private static final RecordedBuffers ON_TOP_HANDS = new RecordedBuffers();
    private static boolean onTopKept;
    /** Level frames in a row whose hands' things were kept and never drawn over the level. */
    private static int onTopMissed;
    /** The frames never reach the hand's pass (a VR mod drawing its own): what hangs for the hands is drawn with the scene. */
    private static boolean onTopUnreached;
    private static final int ON_TOP_MISSES = 10;
    /** The held station ({@code SceneRenderer.submitHeld}) waits for this frame's pass; frames in a row it waited in vain, and gave up. */
    private static boolean heldKept;
    private static int heldMissed;
    private static boolean heldUnreached;
    /** The held station's orders end before these ({@code SceneRenderer.ORDER_COUNTS}). */
    private static final int ORDER_PAINTERS = 2000;
    private static final int ORDER_ON_TOP = 3000;
    private static final int ORDER_HANDS = 4000;

    private SmoothPass() {
    }

    /** A new level frame: what was kept and not drawn is dropped. {@code view}: the level's model-view matrix, the camera's turn. */
    static void begin(Matrix4f projection, Matrix4f view) {
        if (kept) {
            KEPT.clear();
            kept = false;
        }
        if (onTopKept) {
            ON_TOP.clear();
            ON_TOP_HANDS.clear();
            onTopKept = false;
            if (++onTopMissed >= ON_TOP_MISSES && !onTopUnreached) {
                onTopUnreached = true;
                DiegesisMod.LOGGER.info("The frame never reaches the first-person hand's pass: what tracked hands work with is drawn with the scene");
            }
        }
        if (heldKept) {
            heldKept = false;
            if (++heldMissed >= ON_TOP_MISSES && !heldUnreached) {
                heldUnreached = true;
                DiegesisMod.LOGGER.info("The frame never reaches the first-person hand's pass: a held station is drawn with the level");
            }
        }
        PROJECTION.set(projection);
        VIEW.set(view);
    }

    /**
     * Paints {@code painter} into the buffers drawn over the level, at the pose it has now; false when it cannot be drawn there this
     * frame and must be drawn with the scene.
     */
    static boolean defer(NodePainter painter, PoseStack poseStack, int light) {
        if (broken || !(Minecraft.getInstance().gui.screen() instanceof FocusScreen)) {
            return false;
        }
        painter.paint(poseStack, KEPT, light);
        kept = true;
        return true;
    }

    /** Whether a held station can be drawn over the level this frame ({@link #keepHeld}). */
    static boolean drawsHeld() {
        return !broken && !heldUnreached;
    }

    /** The held station was kept from the level: it is drawn over it, under everything else kept here. */
    static void keepHeld() {
        heldKept = true;
    }

    /** Whether what tracked hands work with can be drawn over the level this frame ({@link #onTop}). */
    static boolean drawsOnTop() {
        return !broken && !onTopUnreached;
    }

    /** The buffers of what hangs for tracked hands, drawn over the level after the smooth painters; see {@link #drawsOnTop}. */
    static SceneBuffers onTop() {
        onTopKept = true;
        return ON_TOP;
    }

    /** The buffers of the tracked hands' own parts, drawn over the level after {@link #onTop}'s. */
    static SceneBuffers onTopHands() {
        onTopKept = true;
        return ON_TOP_HANDS;
    }

    /**
     * Draws what was kept, after the level and before the first-person hand, on {@code depth}, which the game has just cleared for
     * the hand. The level's projection and the camera's turn, as the scene was painted in; the hand's are put back after.
     */
    public static void drawOverLevel(GpuTextureView depth) {
        if (!kept && !onTopKept && !heldKept) {
            return;
        }
        kept = false;
        boolean held = heldKept;
        heldKept = false;
        if (held) {
            heldMissed = 0;
        }
        if (onTopKept) {
            onTopKept = false;
            onTopMissed = 0;
        }
        if (broken) {
            KEPT.clear();
            ON_TOP.clear();
            ON_TOP_HANDS.clear();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix().mul(VIEW);
        RasterState.clean();
        try {
            if (projectionBuffer == null) {
                projectionBuffer = new ProjectionMatrixBuffer("diegesis over the level");
            }
            RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(PROJECTION), ProjectionType.PERSPECTIVE);
            if (held) {
                SceneRenderer.submitHeld(SUBMITS);
            }
            KEPT.submitInOrder(SUBMITS, ORDER_PAINTERS);
            ON_TOP.submitInOrder(SUBMITS, ORDER_ON_TOP);
            ON_TOP_HANDS.submitInOrder(SUBMITS, ORDER_HANDS);
            FeatureRenderDispatcher dispatcher = minecraft.gameRenderer.featureRenderDispatcher();
            try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(SUBMITS);
                    RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Diegesis over the level", RenderPassLayouts.COLOR_DEPTH,
                            minecraft.gameRenderer.mainRenderTarget().getColorTextureView(), Optional.empty(), depth, OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        } catch (RuntimeException e) {
            broken = true;
            KEPT.clear();
            ON_TOP.clear();
            ON_TOP_HANDS.clear();
            DiegesisMod.LOGGER.error("Drawing over the level failed; smooth painters and a held station are drawn with the level from now on", e);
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
