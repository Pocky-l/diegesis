package com.pockyl.diegesis.impl.client.book;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.pockyl.diegesis.api.client.book.BookBody;
import com.pockyl.diegesis.platform.ClientPlatform;

/** Draws a {@link BookBody} opened as {@link BookModel} opens: each cover about its edge of the spine, the pages rising onto them. */
public final class BookBodyPainter {
    private static final float MIDDLE = 8.0F;

    private BookBodyPainter() {
    }

    /**
     * In the space {@link BookModel} is drawn in, a pixel of the body to a unit: the spine at the origin, the shut book along +x, its
     * front on +z.
     *
     * @param angle radians each cover has turned from shut
     */
    public static void paint(BookBody body, float angle, PoseStack poseStack, MultiBufferSource buffers, int light) {
        float rise = Mth.sin(angle) * body.pages();
        VertexConsumer consumer = buffers.getBuffer(Sheets.cutoutBlockSheet());
        part(body, body.spine(), 0.0F, 0.0F, 0.0F, poseStack, consumer, light);
        part(body, body.frontCover(), 0.0F, body.pages(), -angle, poseStack, consumer, light);
        part(body, body.backCover(), 0.0F, -body.pages(), angle, poseStack, consumer, light);
        part(body, body.frontPages(), rise, 0.0F, -angle, poseStack, consumer, light);
        part(body, body.backPages(), rise, 0.0F, angle, poseStack, consumer, light);
    }

    /** From where a shut book stands in its model, in blocks, to the space it is drawn in: in the model its spine is towards +x and its front to the north. */
    public static Matrix4f standing(float hinge) {
        return new Matrix4f().rotationY(Mth.PI).translate(-hinge, -MIDDLE, -MIDDLE).scale(16.0F);
    }

    /** One part, turned by {@code turn} about the upright line at {@code x} 0 and {@code pivot} along z, then moved off the spine. */
    private static void part(BookBody body, ResourceLocation id, float rise, float pivot, float turn, PoseStack poseStack,
            VertexConsumer consumer, int light) {
        poseStack.pushPose();
        poseStack.translate(rise, 0.0F, pivot);
        poseStack.mulPose(new Quaternionf().rotationY(turn));
        poseStack.translate(0.0F, 0.0F, -pivot);
        poseStack.mulPoseMatrix(standing(body.hinge()));
        // The game leaves the normals out of that one; the scale is even and stays out of them.
        poseStack.last().normal().rotateY(Mth.PI);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), consumer, null,
                ClientPlatform.INSTANCE.getModel(id), 1.0F, 1.0F, 1.0F, light, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
}
