package com.pockyl.diegesis.impl.client.body;

import com.pockyl.diegesis.impl.Clamp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.impl.client.ClientStation;

/**
 * The working player's own hands in the scene ({@code player.self: "hands"}): the arms of their model, in their skin with its
 * sleeves, slim or wide as the skin is, doing what everyone else sees them do, without the body that would hide the work.
 * Drawn with the scene, from the game's own model parts.
 *
 * <p>An arm without its body must not end in a cut-off shoulder hanging in the air: each arm fades out towards its shoulder,
 * so a hand and a forearm come into the picture out of nothing, and an arm is there only while it works.
 */
public final class HandsRenderer {
    /** The game draws the player's model at this size, lowered by this much (blocks) in its own flipped space. */
    private static final float MODEL_SCALE = 0.9375F;
    private static final float MODEL_DROP = 1.501F;
    /** The arm's box along the part's own y, pixels: from above the joint to the palm. */
    private static final float ARM_TOP = -2.0F;
    private static final float ARM_END = 10.0F;
    /** The share of the arm's length, from the shoulder, where it is still unseen, and from where it is whole. */
    private static final float FADE_FROM = 0.22F;
    private static final float FADE_TO = 0.68F;

    private HandsRenderer() {
    }

    /**
     * @param poseStack the level's pose: the camera's turn, no translation
     * @param camera    where the camera is
     */
    public static void draw(ClientStation station, PoseStack poseStack, Vec3 camera, SceneBuffers buffers) {
        BodyAnimation animation = BodyAnimator.get().ownHands(station);
        if (animation == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        AbstractClientPlayer player = animation.player();
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        if (!(minecraft.getEntityRenderDispatcher().getRenderer(player) instanceof AvatarRenderer<?> renderer)) {
            return;
        }
        PlayerModel model = renderer.getModel();
        // The sleeves hang on the arms: they are drawn with them and go where they go.
        ModelPart[] arms = {model.rightArm, model.leftArm};
        ModelPart[] sleeves = {model.rightSleeve, model.leftSleeve};
        boolean[] shown = new boolean[arms.length + sleeves.length];
        for (int i = 0; i < arms.length; i++) {
            shown[i] = arms[i].visible;
            shown[arms.length + i] = sleeves[i].visible;
            arms[i].resetPose();
            arms[i].visible = true;
        }
        model.rightSleeve.visible = player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
        model.leftSleeve.visible = player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        animation.applyArms(model);

        Vec3 root = player.getPosition(partialTick).add(animation.offset());
        float yaw = animation.turns() ? animation.yaw() : Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        poseStack.pushPose();
        poseStack.translate(root.x - camera.x, root.y - camera.y, root.z - camera.z);
        poseStack.rotate(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.scale(-MODEL_SCALE, -MODEL_SCALE, MODEL_SCALE);
        poseStack.translate(0.0F, -MODEL_DROP, 0.0F);
        int light = LightCoordsUtil.getLightCoords(player.level(), BlockPos.containing(root.x, root.y + 1.2, root.z));
        VertexConsumer consumer = buffers.getBuffer(RenderTypes.entityTranslucentCull(player.getSkin().body().texturePath()));
        // They come into the picture with the stance, each as it sets to work.
        float stance = Clamp.clamp(animation.weight() * 1.5F, 0.0F, 1.0F);
        for (int i = 0; i < arms.length; i++) {
            boolean right = i == 0;
            float alpha = stance * Clamp.clamp(animation.armAtWork(right) * 1.4F, 0.0F, 1.0F);
            if (alpha < 0.02F) {
                continue;
            }
            ModelPart arm = arms[i];
            poseStack.pushPose();
            arm.translateAndRotate(poseStack);
            Matrix4f placed = poseStack.last().pose();
            float middle = (right ? -1.0F : 1.0F) / 16.0F;
            Vector3f shoulder = placed.transformPosition(new Vector3f(middle, ARM_TOP / 16.0F, 0.0F));
            Vector3f palm = placed.transformPosition(new Vector3f(middle, ARM_END / 16.0F, 0.0F));
            poseStack.popPose();
            arm.render(poseStack, new Fading(consumer, shoulder, palm), light, OverlayTexture.NO_OVERLAY,
                    Math.round(alpha * 255.0F) << 24 | 0xFFFFFF);
        }
        poseStack.popPose();
        for (int i = 0; i < arms.length; i++) {
            arms[i].resetPose();
            arms[i].visible = shown[i];
            sleeves[i].visible = shown[arms.length + i];
        }
    }

    /** Passes an arm's vertices on, the nearer to the shoulder the fainter. */
    public static final class Fading implements VertexConsumer {
        private final VertexConsumer to;
        private final Vector3f shoulder;
        private final Vector3f along;
        private final float fadeFrom;
        private final float fadeTo;

        Fading(VertexConsumer to, Vector3f shoulder, Vector3f palm) {
            this(to, shoulder, palm, FADE_FROM, FADE_TO);
        }

        /** Unseen up to {@code fadeFrom} of the way from the shoulder to the palm, in full from {@code fadeTo} on. */
        public Fading(VertexConsumer to, Vector3f shoulder, Vector3f palm, float fadeFrom, float fadeTo) {
            this.to = to;
            this.shoulder = shoulder;
            this.fadeFrom = fadeFrom;
            this.fadeTo = fadeTo;
            along = new Vector3f(palm).sub(shoulder);
            along.div(Math.max(along.lengthSquared(), 1.0e-6F));
        }

        private float seen(float x, float y, float z) {
            float share = (x - shoulder.x) * along.x + (y - shoulder.y) * along.y + (z - shoulder.z) * along.z;
            float t = Clamp.clamp((share - fadeFrom) / (fadeTo - fadeFrom), 0.0F, 1.0F);
            return t * t * (3.0F - 2.0F * t);
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY,
                float normalZ) {
            int alpha = Math.round((color >>> 24) * seen(x, y, z));
            to.addVertex(x, y, z, alpha << 24 | color & 0xFFFFFF, u, v, overlay, light, normalX, normalY, normalZ);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            to.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            to.setColor(argb);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            to.setUv3(u, v);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            to.setLineWidth(width);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }
}
