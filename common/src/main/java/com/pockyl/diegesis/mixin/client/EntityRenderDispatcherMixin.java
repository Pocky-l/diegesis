package com.pockyl.diegesis.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Draws the model of a player working at a station where it stands at the station, turned to it: only the drawing moves, the
 * player stays where they are. Done where every entity is read for drawing, so the model, its shadow and its name go
 * together, and a mod that draws the player from the same render state moves with them.
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "extractEntity", at = @At("HEAD"))
    private <E extends Entity> void diegesis$turnToStation(E entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        BodyAnimator.get().beforeDraw(entity);
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
            com.pockyl.diegesis.impl.client.entity.EntityPoses.get().beginDraw(living, partialTick);
        }
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private <E extends Entity> void diegesis$standAtStation(E entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        BodyAnimator.get().afterDraw(entity);
        BodyAnimator.get().extracted(entity, cir.getReturnValue());
        Motions.get().extracted(entity, cir.getReturnValue());
        com.pockyl.diegesis.impl.client.entity.EntityPoses.get().extracted(entity, cir.getReturnValue(), partialTick);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private <S extends EntityRenderState> void diegesis$stoolUnderIt(S state, CameraRenderState camera, double x, double y, double z,
            PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo ci) {
        BodyAnimator.get().drawStool(state, poseStack, collector, x, y, z);
        BodyAnimator.get().drawBook(state, poseStack, collector, x, y, z);
    }

    /** A model drawn away from its player is in view where it is drawn, not where the player's own box is. */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private <E extends Entity> void diegesis$seenWhereDrawn(E entity, Frustum frustum, double camX, double camY, double camZ,
            float partialTick, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            if (Motions.get().hides(entity)) {
                cir.setReturnValue(false);
            }
            return;
        }
        Vec3 offset = BodyAnimator.get().offset(entity);
        // Only players have a model at a station, and a player is culled by its own box.
        if (offset != null && offset.lengthSqr() > 1.0e-4 && frustum.isVisible(entity.getBoundingBox().move(offset).inflate(0.5))) {
            cir.setReturnValue(true);
        }
    }
}
