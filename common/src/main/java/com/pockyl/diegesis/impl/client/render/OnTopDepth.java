package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.util.Optional;

import com.pockyl.diegesis.mixin.client.RenderPipelinesAccessor;
import com.pockyl.diegesis.mixin.client.RenderTypeAccessor;

/**
 * Makes room in the frame's depth for a thing that is seen over everything for tracked hands (the inventory board, a recipe
 * book hung in the air): over the box it fills, the depth the level wrote (a block in front of it, water, glass) is
 * cleared to the farthest there is, as if nothing stood there. What is in the box is then drawn with the ordinary depth
 * test, so it covers the blocks and keeps its own order, two such things overlapping each other included (the box's own
 * far side would have hidden a book behind the board's empty margin); a hand, a held thing or the VR mod's controller drawn
 * after it in front of it is still seen, behind it hidden. Called after the whole level, so nothing of the world is drawn
 * over it again.
 * <p>
 * Minecraft 26.1.2 has no depth range to set: the box is drawn with its points moved onto the far plane along their line of
 * sight (their depth row made the same as their w row before the projection), writing depth whatever was there, and no
 * colour.
 */
public final class OnTopDepth {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelinesAccessor.diegesis$debugFilledSnippet())
            .withLocation(Identifier.fromNamespaceAndPath("diegesis", "pipeline/on_top_depth"))
            .withCull(false)
            .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
            .build();
    private static final RenderType TYPE = RenderTypeAccessor.diegesis$create("diegesis_on_top_depth",
            RenderSetup.builder(PIPELINE).createRenderSetup());

    /** Share of the way to the far plane the cleared depth stands at: a few hundred blocks away at the game's near plane. */
    private static final float NEAR_FAR = 0.9999F;

    /** The projection of the frame's eye, from the level's submits ({@link #frame}). */
    private static final Matrix4f PROJECTION = new Matrix4f();

    private OnTopDepth() {
    }

    /** Keeps the projection the level of this frame's eye is drawn with. */
    static void frame(Matrix4fc projection) {
        PROJECTION.set(projection);
    }

    /**
     * Clears the depth over the box {@code from}-{@code to} in {@code pose}'s space (the level's, camera at the origin, not
     * turned: the frame's view is the model-view matrix), as it is seen from the camera. Draws at once; nothing is buffered.
     */
    public static void clear(Matrix4f pose, float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        Matrix4f projected = new Matrix4f(PROJECTION).mul(RenderSystem.getModelViewMatrix());
        Matrix4f toClip = new Matrix4f(projected).mul(pose);
        // Clip z = clip w, a hair less: every point lands just before the far plane where it is seen (exactly on it, a
        // rounding step past would clip the face away).
        toClip.m02(toClip.m03() * NEAR_FAR);
        toClip.m12(toClip.m13() * NEAR_FAR);
        toClip.m22(toClip.m23() * NEAR_FAR);
        toClip.m32(toClip.m33() * NEAR_FAR);
        Matrix4f onFar = projected.invert().mul(toClip);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float x0 = fromX;
        float y0 = fromY;
        float z0 = fromZ;
        float x1 = toX;
        float y1 = toY;
        float z1 = toZ;
        face(builder, onFar, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        face(builder, onFar, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(builder, onFar, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1);
        face(builder, onFar, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        face(builder, onFar, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        face(builder, onFar, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        MeshData mesh = builder.build();
        if (mesh != null) {
            TYPE.draw(mesh);
        }
    }

    private static void face(BufferBuilder builder, Matrix4f pose, float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz) {
        // No colour is written; transparent besides, should a shader pack write it anyway.
        builder.addVertex(pose, ax, ay, az).setColor(0);
        builder.addVertex(pose, bx, by, bz).setColor(0);
        builder.addVertex(pose, cx, cy, cz).setColor(0);
        builder.addVertex(pose, dx, dy, dz).setColor(0);
    }
}
