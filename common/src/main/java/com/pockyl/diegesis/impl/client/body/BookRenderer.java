package com.pockyl.diegesis.impl.client.body;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3fc;

import com.pockyl.diegesis.impl.body.BodyMath;

/**
 * The book in the hands of a model that reads ({@code player.book}): the game's own book model, as it lies on an enchanting
 * table, small enough for two hands, shut while it is taken out and put away and open while it is read, a page turned now and
 * then.
 */
final class BookRenderer {
    /** The book's size against the game's own, which is a tome as big as the model's chest. */
    private static final float SCALE = 0.7F;
    /** A page is turned this often (seconds), and takes this share of that time. */
    private static final float PAGE_EVERY = 4.5F;
    private static final float PAGE_TURNS = 0.17F;

    private static BookModel model;

    private BookRenderer() {
    }

    /** Forgets the baked model: the game's models were loaded anew. */
    static void reload() {
        model = null;
    }

    /**
     * @param poseStack at the drawn model's feet
     * @param yaw       the way the model faces, degrees
     */
    static void draw(PoseStack poseStack, MultiBufferSource buffers, int light, float yaw, BodyAnimation animation) {
        if (model == null) {
            model = new BookModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.BOOK));
        }
        Vector3fc at = animation.bookAt();
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.scale(BodyMath.PIXEL, BodyMath.PIXEL, BodyMath.PIXEL);
        poseStack.translate(at.x(), at.y(), at.z());
        // The pages look along the book's own x: turned to the reader behind it, then tipped up to their eyes.
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(animation.bookTilt()));
        float scale = 16.0F * SCALE * animation.bookSize();
        poseStack.scale(scale, scale, scale);
        float open = animation.bookOpen();
        float page = animation.clock() / PAGE_EVERY;
        float turned = BodyMath.smoothstep(0.0F, PAGE_TURNS, page - Mth.floor(page)) * BodyMath.smoothstep(0.9F, 1.0F, open);
        model.setupAnim(animation.clock() * 20.0F, Mth.lerp(turned, 0.03F, 0.97F), 0.97F, open);
        VertexConsumer consumer = buffers.getBuffer(RenderType.entitySolid(animation.bookTexture()));
        model.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
    }
}
