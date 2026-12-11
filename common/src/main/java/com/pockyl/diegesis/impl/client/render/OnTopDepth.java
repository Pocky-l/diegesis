package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * Makes room in the frame's depth for a thing that is seen over everything for tracked hands (the inventory board, a recipe
 * book hung in the air): over the box it fills, the depth the level wrote (a block in front of it, water, glass) is
 * cleared to the farthest there is, as if nothing stood there. What is in the box is then drawn with the ordinary depth
 * test, so it covers the blocks and keeps its own order, two such things overlapping each other included (the box's own
 * far side would have hidden a book behind the board's empty margin); a hand, a held thing or the VR mod's controller drawn
 * after it in front of it is still seen, behind it hidden. Called after the whole level, so nothing of the world is drawn
 * over it again.
 */
public final class OnTopDepth {
    private static final float[] RANGE = new float[2];

    private OnTopDepth() {
    }

    /**
     * Clears the depth over the box {@code from}-{@code to} in {@code pose}'s space (the level's, camera at the origin), as
     * it is seen from the camera. Draws at once; nothing is buffered.
     */
    public static void clear(Matrix4f pose, float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        GL11.glGetFloatv(GL11.GL_DEPTH_RANGE, RANGE);
        float near = RANGE[0];
        float far = RANGE[1];
        RenderSystem.colorMask(false, false, false, false);
        // Shader packs ignore the colour mask (interaction.md, fading blocks): the blend keeps the colour as it is there too.
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionShader);
        try {
            // The box's whole outline to the farthest depth, whatever was there.
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            GL11.glDepthRange(far, far);
            draw(pose, fromX, fromY, fromZ, toX, toY, toZ);
        } finally {
            GL11.glDepthRange(near, far);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.colorMask(true, true, true, true);
        }
    }

    private static void draw(Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        face(builder, pose, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        face(builder, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(builder, pose, x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1);
        face(builder, pose, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        face(builder, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        face(builder, pose, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        BufferUploader.drawWithShader(builder.end());
    }

    private static void face(BufferBuilder builder, Matrix4f pose, float ax, float ay, float az, float bx, float by, float bz,
            float cx, float cy, float cz, float dx, float dy, float dz) {
        builder.vertex(pose, ax, ay, az).endVertex();
        builder.vertex(pose, bx, by, bz).endVertex();
        builder.vertex(pose, cx, cy, cz).endVertex();
        builder.vertex(pose, dx, dy, dz).endVertex();
    }
}
