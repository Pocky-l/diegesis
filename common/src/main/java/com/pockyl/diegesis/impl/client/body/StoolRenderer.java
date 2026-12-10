package com.pockyl.diegesis.impl.client.body;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.pockyl.diegesis.impl.body.BodyMath;

/**
 * The stool under a model that has risen to its work ({@code player.reach.rise}): as high as the model is off the ground, so
 * it stands on something it put there instead of hanging in the air. A seat on four legs, in the game's own oak planks.
 */
public final class StoolRenderer {
    private static final ResourceLocation TEXTURE = new ResourceLocation("minecraft", "textures/block/oak_planks.png");
    /** Below this height (pixels) there is no stool: the model is as good as on the ground. */
    private static final float MIN_HEIGHT = 0.75F;
    /** The seat: half its width and depth, and its thickness, pixels. */
    private static final float HALF_WIDTH = 5.0F;
    private static final float HALF_DEPTH = 3.0F;
    private static final float SEAT = 2.0F;
    /** A leg's thickness, and how far in from the seat's edge it stands, pixels. */
    private static final float LEG = 2.0F;
    private static final float LEG_INSET = 0.5F;

    private StoolRenderer() {
    }

    /**
     * @param poseStack at the model's feet on the ground
     * @param yaw       the way the model faces, degrees
     * @param height    how far the model is off the ground, model pixels
     */
    public static void draw(PoseStack poseStack, MultiBufferSource buffers, int light, float yaw, float height) {
        if (height < MIN_HEIGHT) {
            return;
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.scale(BodyMath.PIXEL, BodyMath.PIXEL, BodyMath.PIXEL);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        float seat = Math.min(SEAT, height);
        box(consumer, pose, light, -HALF_WIDTH, height - seat, -HALF_DEPTH, HALF_WIDTH, height, HALF_DEPTH);
        float legTop = height - seat;
        if (legTop > 0.05F) {
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    float x = sx * (HALF_WIDTH - LEG_INSET - LEG * 0.5F);
                    float z = sz * (HALF_DEPTH - LEG_INSET - LEG * 0.5F);
                    box(consumer, pose, light, x - LEG * 0.5F, 0.0F, z - LEG * 0.5F, x + LEG * 0.5F, legTop, z + LEG * 0.5F);
                }
            }
        }
        poseStack.popPose();
    }

    private static void box(VertexConsumer consumer, PoseStack.Pose pose, int light, float x0, float y0, float z0, float x1, float y1,
            float z1) {
        float w = (x1 - x0) / 16.0F;
        float h = (y1 - y0) / 16.0F;
        float d = (z1 - z0) / 16.0F;
        quad(consumer, pose, light, 0.0F, 1.0F, 0.0F, w, d, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(consumer, pose, light, 0.0F, -1.0F, 0.0F, w, d, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        quad(consumer, pose, light, 0.0F, 0.0F, -1.0F, w, h, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        quad(consumer, pose, light, 0.0F, 0.0F, 1.0F, w, h, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        quad(consumer, pose, light, -1.0F, 0.0F, 0.0F, d, h, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
        quad(consumer, pose, light, 1.0F, 0.0F, 0.0F, d, h, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
    }

    /** One face: four corners in turn, the texture laid over it at its own size ({@code u} by {@code v} of the sheet). */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, int light, float nx, float ny, float nz, float u, float v,
            float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        Matrix4f at = pose.pose();
        Matrix3f normal = pose.normal();
        vertex(consumer, at, normal, light, ax, ay, az, 0.0F, 0.0F, nx, ny, nz);
        vertex(consumer, at, normal, light, bx, by, bz, 0.0F, v, nx, ny, nz);
        vertex(consumer, at, normal, light, cx, cy, cz, u, v, nx, ny, nz);
        vertex(consumer, at, normal, light, dx, dy, dz, u, 0.0F, nx, ny, nz);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f at, Matrix3f normal, int light, float x, float y, float z, float u,
            float v, float nx, float ny, float nz) {
        consumer.vertex(at, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(normal, nx, ny, nz).endVertex();
    }
}
