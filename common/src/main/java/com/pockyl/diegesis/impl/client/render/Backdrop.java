package com.pockyl.diegesis.impl.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import com.pockyl.diegesis.api.scene.CameraBackdrop;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;

/**
 * The world behind a shot darkened ({@code camera.backdrop}): one screen-wide sheet on a plane square to the view just behind
 * the shot's target, tested against the frame's depth without writing it, so only what lies further is shaded. Its shade is
 * {@code middle} in the middle of the screen and {@code edge} in the corners, soft in between, and comes with the camera.
 */
final class Backdrop {
    /** Cells of the sheet across and down: enough for a soft round shade. */
    private static final int COLUMNS = 24;
    private static final int ROWS = 14;
    /** Where the shade starts to deepen towards the corners, as a share of the way out from the middle. */
    private static final float FALLOFF_FROM = 0.3F;

    private Backdrop() {
    }

    static void draw(ClientStation station, CameraBackdrop backdrop, Matrix4f projection, Vec3 camera) {
        float shown = FocusController.get().arrival();
        if (shown <= 0.0F || backdrop.middle() <= 0.0F && backdrop.edge() <= 0.0F) {
            return;
        }
        Vector3fc target = FocusController.get().rig().target();
        Vec3 middle = station.toWorld(target.x(), target.y(), target.z());
        Vector3f look = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        double ahead = (middle.x - camera.x) * look.x() + (middle.y - camera.y) * look.y() + (middle.z - camera.z) * look.z();
        float distance = (float) Math.max(0.1, ahead + backdrop.behind() / 16.0);
        Vector4f clip = projection.transform(new Vector4f(0.0F, 0.0F, -distance, 1.0F));
        if (clip.w <= 0.0F) {
            return;
        }
        float depth = Mth.clamp(clip.z / clip.w, -1.0F, 1.0F);

        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int red = backdrop.color() >> 16 & 0xFF;
        int green = backdrop.color() >> 8 & 0xFF;
        int blue = backdrop.color() & 0xFF;
        try {
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int row = 0; row < ROWS; row++) {
                for (int column = 0; column < COLUMNS; column++) {
                    corner(builder, column, row, depth, backdrop, shown, red, green, blue);
                    corner(builder, column + 1, row, depth, backdrop, shown, red, green, blue);
                    corner(builder, column + 1, row + 1, depth, backdrop, shown, red, green, blue);
                    corner(builder, column, row + 1, depth, backdrop, shown, red, green, blue);
                }
            }
            BufferUploader.drawWithShader(builder.end());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
        }
    }

    private static void corner(BufferBuilder builder, int column, int row, float depth, CameraBackdrop backdrop, float shown, int red,
            int green, int blue) {
        float x = column * 2.0F / COLUMNS - 1.0F;
        float y = row * 2.0F / ROWS - 1.0F;
        // 0 in the middle, 1 in the corners.
        float out = Mth.clamp((float) Math.sqrt((x * x + y * y) / 2.0F), 0.0F, 1.0F);
        float t = Mth.clamp((out - FALLOFF_FROM) / (1.0F - FALLOFF_FROM), 0.0F, 1.0F);
        t = t * t * (3.0F - 2.0F * t);
        float alpha = Mth.lerp(t, backdrop.middle(), backdrop.edge()) * shown;
        builder.vertex(x, y, depth).color(red, green, blue, Math.round(alpha * 255.0F)).endVertex();
    }
}
