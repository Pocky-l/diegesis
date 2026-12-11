package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;

/**
 * Draws the model of a player working at a station where it stands at the station, turned to it: only the drawing moves, the
 * player stays where they are. Done where every entity is drawn from, so the model, its shadow and its name go together, and
 * a mod that draws the player its own way moves with them.
 *
 * <p>The shadow is cast where the model stands, on the ground there: the game would lay the blocks under the player under the
 * model, and lift it with every hop and dip of the model, so it floated or sank into the ground.
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Shadow
    @Final
    private static RenderType SHADOW_RENDER_TYPE;
    @Shadow
    private boolean shouldRenderShadow;
    @Shadow
    private Level level;
    /** Whether the game was to cast the shadow of the model being drawn: then it is cast here, under the model. */
    @Unique
    private boolean diegesis$castsShadow;

    @Shadow
    private static void renderBlockShadow(PoseStack.Pose pose, VertexConsumer consumer, ChunkAccess chunk, LevelReader level, BlockPos pos,
            double x, double y, double z, float size, float weight) {
        throw new AssertionError();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private <E extends Entity> void diegesis$turnToStation(E entity, double x, double y, double z, float rotationYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        BodyAnimator.get().setDrawing(entity);
        BodyAnimator.get().beforeDraw(entity);
        diegesis$castsShadow = false;
        if (shouldRenderShadow && BodyAnimator.get().shadowOffset(entity) != null) {
            diegesis$castsShadow = true;
            shouldRenderShadow = false;
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private <E extends Entity> void diegesis$turnBack(E entity, double x, double y, double z, float rotationYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        BodyAnimator.get().afterDraw(entity);
        BodyAnimator.get().setDrawing(null);
        if (diegesis$castsShadow) {
            diegesis$castsShadow = false;
            shouldRenderShadow = true;
            diegesis$shadow(entity, x, y, z, partialTicks, poseStack, buffer);
        }
        BodyAnimator.get().drawStool(entity, poseStack, buffer, packedLight, x, y, z, partialTicks);
        BodyAnimator.get().drawBook(entity, poseStack, buffer, packedLight, x, y, z, partialTicks);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double diegesis$drawnX(double x, Entity entity) {
        Vec3 offset = diegesis$offset(entity);
        return offset == null ? x : x + offset.x;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double diegesis$drawnY(double y, Entity entity) {
        Vec3 offset = diegesis$offset(entity);
        return offset == null ? y : y + offset.y;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private double diegesis$drawnZ(double z, Entity entity) {
        Vec3 offset = diegesis$offset(entity);
        return offset == null ? z : z + offset.z;
    }

    /** How far off its player a model is drawn: at a station, or a step up to a thing its hand reaches for. */
    @Unique
    private static Vec3 diegesis$offset(Entity entity) {
        Vec3 offset = BodyAnimator.get().offset(entity);
        return offset != null ? offset : com.pockyl.diegesis.impl.client.motion.Motions.get().offset(entity);
    }

    /** A model drawn away from its player is in view where it is drawn, not where the player's own box is. */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private <E extends Entity> void diegesis$seenWhereDrawn(E entity, Frustum frustum, double camX, double camY, double camZ,
            CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            if (com.pockyl.diegesis.impl.client.motion.Motions.get().hides(entity)) {
                cir.setReturnValue(false);
            }
            return;
        }
        Vec3 offset = BodyAnimator.get().offset(entity);
        if (offset != null && offset.lengthSqr() > 1.0e-4
                && frustum.isVisible(entity.getBoundingBoxForCulling().move(offset).inflate(0.5))) {
            cir.setReturnValue(true);
        }
    }

    /**
     * The game's shadow of {@code entity}, cast on the blocks under its model's feet ({@code x}, {@code y}, {@code z}: where the
     * model was drawn, from the camera) instead of under the player. It fades as the model leaves the ground, as the game's
     * fades with a jump, but stays where the ground is.
     */
    @Unique
    private <E extends Entity> void diegesis$shadow(E entity, double x, double y, double z, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer) {
        EntityRenderDispatcher self = (EntityRenderDispatcher) (Object) this;
        EntityRendererAccessor renderer = (EntityRendererAccessor) self.getRenderer(entity);
        Vec3 ground = BodyAnimator.get().shadowOffset(entity);
        Vec3 drawn = BodyAnimator.get().offset(entity);
        // As large as the player, as LivingEntityRenderer gives it.
        float radius = renderer.diegesis$shadowRadius() * (entity instanceof LivingEntity living ? living.getScale() : 1.0F);
        if (ground == null || drawn == null || !self.options.entityShadows().get() || radius <= 0.0F
                || entity.isInvisible()) {
            return;
        }
        double feetX = Mth.lerp(partialTicks, entity.xOld, entity.getX()) + ground.x;
        double feetY = Mth.lerp(partialTicks, entity.yOld, entity.getY()) + ground.y;
        double feetZ = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) + ground.z;
        float weight = (float) ((1.0 - self.distanceToSqr(feetX, feetY, feetZ) / 256.0) * renderer.diegesis$shadowStrength());
        if (weight <= 0.0F) {
            return;
        }
        float size = Math.min(radius, 32.0F);
        float air = BodyAnimator.get().airborne(entity);
        poseStack.pushPose();
        poseStack.translate(x + ground.x - drawn.x, y + ground.y - drawn.y, z + ground.z - drawn.z);
        // As the game's renderShadow, from the feet on the ground; the height off it only fades the shadow.
        float depth = Math.min(weight / 0.5F, size);
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer consumer = buffer.getBuffer(SHADOW_RENDER_TYPE);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int bz = Mth.floor(feetZ - size); bz <= Mth.floor(feetZ + size); bz++) {
            for (int bx = Mth.floor(feetX - size); bx <= Mth.floor(feetX + size); bx++) {
                at.set(bx, 0, bz);
                ChunkAccess chunk = level.getChunk(at);
                for (int by = Mth.floor(feetY - depth); by <= Mth.floor(feetY); by++) {
                    at.setY(by);
                    float strength = weight - (float) (feetY + air - by) * 0.5F;
                    renderBlockShadow(pose, consumer, chunk, level, at, feetX, feetY, feetZ, size, strength);
                }
            }
        }
        poseStack.popPose();
    }
}
