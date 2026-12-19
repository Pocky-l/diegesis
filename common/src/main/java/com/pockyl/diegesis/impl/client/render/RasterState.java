package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.pockyl.diegesis.mixin.client.FrontendGpuDeviceAccessor;
import com.pockyl.diegesis.mixin.client.GlDeviceAccessor;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL45C;

/**
 * The GL state the smooth painters are drawn in over the level, made the game's own whatever another mod left behind. The game
 * never sets the depth range, which way a face looks to the camera or which side is culled, and sets the clip control once at
 * start: a mod that changed one for its own drawing and left it so changed every painter's draw. Hands-On Delight GH #63 (a big
 * pack, not reproduced with its mods one by one): once the station was open, the book's pages and everything on them were gone
 * and only its covers were drawn, which a depth range left reversed draws exactly. {@link #clean()} keeps what was there and sets
 * the game's values, {@link #restore()} puts it back for the mod that set it. Only on the OpenGL backend: under Vulkan no mod
 * leaves GL state behind.
 *
 * <p>The render pipelines set depth, culling, blending, colour writes and the scissor for each draw, but through
 * {@link GlStateManager}'s record of them: a value the record already holds never reaches GL, so one a mod changed straight
 * through GL (an LOD renderer sets depth and culling so) would stay wrong. Those are put in step with the record. Each pipeline
 * sets the polygon mode straight through GL, so it needs nothing. The stencil test is left alone: the game never uses it, and
 * NeoForge's stencil pipelines keep a record of it this code cannot reach, which a test put back behind it would leave wrong for
 * the game's own drawing after.
 */
final class RasterState {
    private static final String OPENGL = "OpenGL";
    private static final double[] DEPTH_RANGE = new double[2];
    private static boolean kept;
    private static int frontFace;
    private static int cullFace;
    private static double depthNear;
    private static double depthFar;
    private static boolean clipControl;
    private static int clipOrigin;
    private static int clipDepth;

    private RasterState() {
    }

    /** Keeps the state the painters must not inherit and sets the game's own; called before they draw. */
    static void clean() {
        DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
        if (!OPENGL.equals(device.backendName())) {
            return;
        }
        frontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);
        cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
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
        GL11.glDepthRange(0.0, 1.0);
        if (clipControl) {
            // The game's own: depth from 0 to 1 where it can (its reversed depth needs that), else as OpenGL starts.
            GL45C.glClipControl(GL20.GL_LOWER_LEFT, device.isZZeroToOne() ? GL45C.GL_ZERO_TO_ONE : GL45C.GL_NEGATIVE_ONE_TO_ONE);
        }

        // Each set to another value and back: a call that differs from the record always reaches GL, so both agree after.
        GlStateManager gl = stateManager();
        if (gl == null) {
            return;
        }
        gl._disableCull();
        gl._enableCull();
        gl._enableDepthTest();
        gl._disableDepthTest();
        gl._depthFunc(GL11.GL_ALWAYS);
        gl._depthFunc(GL11.GL_GEQUAL);
        gl._depthMask(false);
        gl._depthMask(true);
        gl._enableBlend(0);
        gl._disableBlend(0);
        gl._blendFuncSeparate(GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ZERO);
        gl._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        gl._blendEquationSeparate(GL14.GL_FUNC_SUBTRACT, GL14.GL_FUNC_SUBTRACT);
        gl._blendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
        gl._colorMask(ColorTargetState.WRITE_NONE);
        gl._colorMask(ColorTargetState.WRITE_ALL);
        gl._enablePolygonOffset();
        gl._disablePolygonOffset();
        // Since 26.4 the game keeps no record of the colour logic op and never uses it: off straight through GL.
        GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
        gl._enableScissorTest();
        gl._disableScissorTest();
    }

    /** The OpenGL device's GL state record (since 26.4 the device's own), or {@code null} behind a device of another kind. */
    private static GlStateManager stateManager() {
        if (RenderSystem.getDevice() instanceof FrontendGpuDeviceAccessor device && device.diegesis$backend() instanceof GlDeviceAccessor gl) {
            return gl.diegesis$stateManager();
        }
        return null;
    }

    /** Puts back what {@link #clean()} kept; called once the painters are drawn. */
    static void restore() {
        if (!kept) {
            return;
        }
        kept = false;
        GL11.glFrontFace(frontFace);
        GL11.glCullFace(cullFace);
        GL11.glDepthRange(depthNear, depthFar);
        if (clipControl) {
            GL45C.glClipControl(clipOrigin, clipDepth);
        }
    }
}
