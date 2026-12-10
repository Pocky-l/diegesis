package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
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
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private <E extends Entity> void diegesis$turnToStation(E entity, double x, double y, double z, float rotationYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        BodyAnimator.get().setDrawing(entity);
        BodyAnimator.get().beforeDraw(entity);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private <E extends Entity> void diegesis$turnBack(E entity, double x, double y, double z, float rotationYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        BodyAnimator.get().afterDraw(entity);
        BodyAnimator.get().setDrawing(null);
        BodyAnimator.get().drawStool(entity, poseStack, buffer, packedLight, x, y, z, partialTicks);
        BodyAnimator.get().drawBook(entity, poseStack, buffer, packedLight, x, y, z, partialTicks);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double diegesis$drawnX(double x, Entity entity) {
        Vec3 offset = BodyAnimator.get().offset(entity);
        return offset == null ? x : x + offset.x;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double diegesis$drawnY(double y, Entity entity) {
        Vec3 offset = BodyAnimator.get().offset(entity);
        return offset == null ? y : y + offset.y;
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private double diegesis$drawnZ(double z, Entity entity) {
        Vec3 offset = BodyAnimator.get().offset(entity);
        return offset == null ? z : z + offset.z;
    }

    /** A model drawn away from its player is in view where it is drawn, not where the player's own box is. */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private <E extends Entity> void diegesis$seenWhereDrawn(E entity, Frustum frustum, double camX, double camY, double camZ,
            CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            return;
        }
        Vec3 offset = BodyAnimator.get().offset(entity);
        if (offset != null && offset.lengthSqr() > 1.0e-4
                && frustum.isVisible(entity.getBoundingBoxForCulling().move(offset).inflate(0.5))) {
            cir.setReturnValue(true);
        }
    }
}
