package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL45C;

/**
 * The GL state the smooth painters are drawn in, made the game's own whatever another mod left behind. The game never sets
 * the depth range, the clip control, which way a face looks to the camera, which side is culled, how polygons are filled, how
 * colours blend or the scissor and stencil tests, because it never changes them: a mod that changed one for its own drawing
 * and left it so changed every painter's draw. Hands-On Delight GH #63 (a big pack, not reproduced with its mods one by one):
 * once the station was open, the book's pages and everything on them were gone and only its covers were drawn. A depth range
 * left reversed draws exactly that (what lies nearer fails the depth test against the covers drawn first), and a face winding
 * left turned hides the whole book. {@link #clean()} keeps what was there and sets the game's values, {@link #restore()} puts
 * it back for the mod that set it. The states the game does set are put in step with its own record of them: one a mod
 * changed straight through GL (an LOD renderer sets depth and culling so) would otherwise stay wrong for every render type
 * that asks for it.
 */
final class RasterState {
    private static final int[] POLYGON_MODE = new int[2];
    private static final double[] DEPTH_RANGE = new double[2];
    private static boolean kept;
    private static int frontFace;
    private static int cullFace;
    private static int polygonMode;
    private static int blendRgb;
    private static int blendAlpha;
    private static boolean scissor;
    private static boolean stencil;
    private static double depthNear;
    private static double depthFar;
    private static boolean clipControl;
    private static int clipOrigin;
    private static int clipDepth;

    private RasterState() {
    }

    /** Keeps the state the painters must not inherit and sets the game's own; called before they draw. */
    static void clean() {
        frontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);
        cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        GL11.glGetIntegerv(GL11.GL_POLYGON_MODE, POLYGON_MODE);
        polygonMode = POLYGON_MODE[0];
        blendRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
        blendAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        GL11.glGetDoublev(GL11.GL_DEPTH_RANGE, DEPTH_RANGE);
        depthNear = DEPTH_RANGE[0];
        depthFar = DEPTH_RANGE[1];
        clipControl = GL.getCapabilities().glClipControl != 0L;
        if (clipControl) {
            clipOrigin = GL11.glGetInteger(GL45C.GL_CLIP_ORIGIN);
            clipDepth = GL11.glGetInteger(GL45C.GL_CLIP_DEPTH_MODE);
        }
        kept = true;

        GL11.glFrontFace(GL11.GL_CCW);
        GL11.glCullFace(GL11.GL_BACK);
        GlStateManager._polygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_FILL);
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_STENCIL_TEST);
        GL11.glDepthRange(0.0, 1.0);
        if (clipControl) {
            GL45C.glClipControl(GL20.GL_LOWER_LEFT, GL45C.GL_NEGATIVE_ONE_TO_ONE);
        }

        // Each set to another value and back: a call that differs from the record always reaches GL, so both agree after.
        RenderSystem.disableCull();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.disableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ZERO);
        RenderSystem.defaultBlendFunc();
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enablePolygonOffset();
        RenderSystem.disablePolygonOffset();
        RenderSystem.enableColorLogicOp();
        RenderSystem.disableColorLogicOp();
    }

    /** Puts back what {@link #clean()} kept; called once the painters are drawn and laid over the frame. */
    static void restore() {
        if (!kept) {
            return;
        }
        kept = false;
        GL11.glFrontFace(frontFace);
        GL11.glCullFace(cullFace);
        GlStateManager._polygonMode(GL11.GL_FRONT_AND_BACK, polygonMode);
        GL20.glBlendEquationSeparate(blendRgb, blendAlpha);
        if (scissor) {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }
        if (stencil) {
            GL11.glEnable(GL11.GL_STENCIL_TEST);
        }
        GL11.glDepthRange(depthNear, depthFar);
        if (clipControl) {
            GL45C.glClipControl(clipOrigin, clipDepth);
        }
    }
}
