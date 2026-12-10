package com.pockyl.diegesis.impl.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import com.pockyl.diegesis.impl.client.render.SceneRenderer;

/**
 * The ghost of a tracked hand gone deeper than the surface its drawn hand rests on ({@link HandSolid}): the player's own
 * arm in their skin, see-through and seen through the block, where the real hand is, the clearer the deeper it is.
 */
public final class HandGhost {
    /** Under the surface by less than this (blocks) no ghost is drawn; by this much and more it is at its clearest. */
    private static final double FROM = 0.02;
    private static final double FULL = 0.1;
    /** How clear the ghost is at its clearest. */
    private static final float CLEAREST = 0.55F;
    /** Where along the arm the palm is, in model pixels from the shoulder end's pivot, and how big the arm is drawn. */
    private static final float PALM_ALONG = 9.0F;
    private static final float SCALE = 0.9F;
    /** The ghost is the hand: the arm is unseen up to this share of its way from the shoulder, and clear from the next on. */
    private static final float FADE_FROM = 0.55F;
    private static final float FADE_TO = 0.85F;

    /** How many ghosts the last frame drew, for the test driver. */
    public static int drawn;

    private HandGhost() {
    }

    /**
     * @param poseStack the level's pose: the camera's turn, no translation
     * @param camera    where the camera is
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 camera) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!Hands.isActive() || player == null
                || !(minecraft.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        drawn = 0;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        boolean slim = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        for (InteractionHand hand : InteractionHand.values()) {
            double depth = HandSolid.depth(hand);
            HandPose pose = Hands.pose(hand);
            if (depth < FROM || pose == null) {
                continue;
            }
            float alpha = CLEAREST * Mth.clamp((float) ((depth - FROM) / (FULL - FROM)), 0.0F, 1.0F);
            boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
            ModelPart arm = right ? model.rightArm : model.leftArm;
            ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
            float middle = (right ? -1.0F : 1.0F) * (slim ? 0.5F : 1.0F);
            Vec3 palm = pose.position();
            poseStack.pushPose();
            poseStack.translate(palm.x - camera.x, palm.y - camera.y, palm.z - camera.z);
            poseStack.mulPose(new Quaternionf(pose.rotation()));
            // The arm's length runs from the shoulder to the hand along the way the hand points; the model stands upside down.
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.scale(-SCALE, -SCALE, SCALE);
            // A model part's pixels are sixteenths of a block.
            poseStack.translate(-middle / 16.0F, -PALM_ALONG / 16.0F, 0.0F);
            org.joml.Matrix4f placed = poseStack.last().pose();
            org.joml.Vector3f shoulder = placed.transformPosition(new org.joml.Vector3f(middle / 16.0F, -2.0F / 16.0F, 0.0F));
            org.joml.Vector3f end = placed.transformPosition(new org.joml.Vector3f(middle / 16.0F, 10.0F / 16.0F, 0.0F));
            VertexConsumer consumer = new com.pockyl.diegesis.impl.client.body.HandsRenderer.Fading(
                    buffers.getBuffer(SceneRenderer.ghostHand(player.getSkin().texture())), shoulder, end, FADE_FROM, FADE_TO);
            draw(arm, poseStack, consumer, alpha);
            if (player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
                draw(sleeve, poseStack, consumer, alpha);
            }
            poseStack.popPose();
            drawn++;
        }
    }

    /** One part at the pose's origin, unturned, then back as the model had it. */
    private static void draw(ModelPart part, PoseStack poseStack, VertexConsumer consumer, float alpha) {
        PartPose kept = part.storePose();
        boolean visible = part.visible;
        part.loadPose(PartPose.ZERO);
        part.visible = true;
        part.render(poseStack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                net.minecraft.util.FastColor.ARGB32.colorFromFloat(alpha, 1.0F, 1.0F, 1.0F));
        part.loadPose(kept);
        part.visible = visible;
    }
}
