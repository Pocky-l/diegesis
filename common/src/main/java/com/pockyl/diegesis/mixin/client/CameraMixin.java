package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.focus.EndedSetup;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.focus.StationCamera;
import com.pockyl.diegesis.impl.client.motion.Beds;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Moves the camera to the station while the player works at it. Neither loader has a camera position event on 1.20.1
 * (Forge's ViewportEvent only turns the camera). Runs after vanilla and other mods placed the camera, and only while
 * focused, so third-person and camera mods keep working the rest of the time. Its priority makes it the last hook at the
 * end of the setup: camera mods that place the camera there too (Perspective API, under Leawind's Third Person) ran after it
 * and turned the station's view away. Their pose is where the flight starts and ends. A mod that moves the camera later, in
 * Forge's angles event (Leawind's Third Person 2.2.0 on Forge), gets the station's camera put back after it ({@link StationCamera}).
 * A mod that ends the setup early (Leawind's Third Person 2.x on Fabric cancels it before its last step) skips the end: the
 * game renderer then calls {@link #diegesis$endSetup()}.
 */
@Mixin(value = Camera.class, priority = 2000)
abstract class CameraMixin implements StationCamera, EndedSetup {
    /** Blocks between the camera and the eyes before the player's body is drawn. */
    private static final double BODY_CLEARANCE = 0.75;

    /** The entity of the setup under way, until its end ran; null once it did. */
    @Unique
    private Entity diegesis$setupEntity;

    @Unique
    private boolean diegesis$setupDetached;

    /** Where this frame's setup placed the station's camera; null when it placed none. */
    @Unique
    private Vec3 diegesis$stationPosition;

    @Unique
    private float diegesis$stationYaw;

    @Unique
    private float diegesis$stationPitch;

    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    public abstract Vector3f getLookVector();

    @Shadow
    public abstract float getXRot();

    @Shadow
    public abstract float getYRot();

    @Inject(method = "setup", at = @At("HEAD"))
    private void diegesis$beginSetup(BlockGetter level, Entity entity, boolean detachedView, boolean thirdPersonReverse, float partialTick,
            CallbackInfo ci) {
        diegesis$setupEntity = entity;
        diegesis$setupDetached = detachedView;
        diegesis$stationPosition = null;
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void diegesis$focusCamera(BlockGetter level, Entity entity, boolean detachedView, boolean thirdPersonReverse, float partialTick,
            CallbackInfo ci) {
        diegesis$setupEntity = null;
        diegesis$placeAfterSetup(entity, detachedView);
    }

    @Override
    public void diegesis$endSetup() {
        Entity entity = diegesis$setupEntity;
        if (entity != null) {
            diegesis$setupEntity = null;
            diegesis$placeAfterSetup(entity, diegesis$setupDetached);
        }
    }

    /** What the end of the setup does: the frame's stances, and the camera at the station while one is worked at. */
    @Unique
    private void diegesis$placeAfterSetup(Entity entity, boolean detachedView) {
        // Once a frame, before anything is drawn: the models of the players at stations take this frame's stance.
        BodyAnimator.get().frame();
        Motions.get().frame();
        FocusController focus = FocusController.get();
        if (!focus.isActive()) {
            diegesis$giveInMotion(detachedView);
            diegesis$goToBed(entity, detachedView);
            return;
        }
        focus.frame();
        if (!focus.isActive()) {
            BodyAnimator.get().landed();
        }
        Vec3 eye = getPosition();
        FocusController.CameraPose pose = focus.cameraPose(eye, getYRot(), getXRot());
        if (pose == null) {
            return;
        }
        setRotation(pose.yaw(), pose.pitch());
        setPosition(pose.position());
        diegesis$stationPosition = pose.position();
        diegesis$stationYaw = pose.yaw();
        diegesis$stationPitch = pose.pitch();
        // Detached draws the player's own body - but only once the camera is out of the head, never from inside it, and
        // never when the scene hides it: by default it does, the body would stand between the player and their work. The head
        // is where the model is drawn: walked up to the station, its player's own place is empty, and a camera going round
        // through that place must not take the model away.
        Vec3 head = eye;
        com.pockyl.diegesis.impl.client.body.BodyAnimation drawn = BodyAnimator.get().of(entity);
        if (drawn != null) {
            head = eye.add(drawn.offset());
        }
        detached = !focus.options().hidePlayer() && BodyAnimator.get().drawsSelf(focus, detachedView,
                pose.position().distanceToSqr(head) > BODY_CLEARANCE * BODY_CLEARANCE);
        if (detached && focus.station() != null && focus.station().isHeld()) {
            // A held scene's camera is the player's own eyes, also from a third-person view: never draw the head round it. Turned
            // round the scene ({@code camera.orbit}) it stays within a block of them: the body would stand huge in the shot, the
            // item in its hand drawn a second time, so it is never drawn at a held station.
            detached = false;
        }
    }

    /** On the way to bed, what the camera looks at from outside; before the game moves the camera back from it. */
    @Override
    public boolean diegesis$restoreStationView() {
        if (diegesis$stationPosition == null) {
            return false;
        }
        setRotation(diegesis$stationYaw, diegesis$stationPitch);
        setPosition(diegesis$stationPosition);
        return true;
    }

    @Override
    public float diegesis$stationYaw() {
        return diegesis$stationYaw;
    }

    @Override
    public float diegesis$stationPitch() {
        return diegesis$stationPitch;
    }

    @Inject(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", ordinal = 0,
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$toBedFromOutside(BlockGetter level, Entity entity, boolean detachedView, boolean thirdPersonReverse, float partialTick,
            CallbackInfo ci) {
        double[] moved = Beds.get().pivot(entity, getPosition(), getYRot(), getXRot(), detachedView);
        if (moved != null) {
            setRotation((float) moved[1], (float) moved[0]);
            setPosition(new Vec3(moved[2], moved[3], moved[4]));
        }
    }

    /** On the way to bed and up again, the player's own eyes. */
    @Unique
    private void diegesis$goToBed(Entity entity, boolean detachedView) {
        double[] moved = Beds.get().view(entity, getPosition(), getYRot(), getXRot(), detachedView);
        if (moved != null) {
            setRotation((float) moved[1], (float) moved[0]);
            setPosition(new Vec3(moved[2], moved[3], moved[4]));
        }
    }

    /** The player's own eyes give a little with a motion of their hand: a lean to the thing, a dip as it lands. */
    @Unique
    private void diegesis$giveInMotion(boolean detachedView) {
        float[] moved = detachedView ? null : Motions.get().camera(getYRot(), getXRot(), getPosition());
        if (moved == null) {
            return;
        }
        setRotation(getYRot() + moved[1], getXRot() + moved[0]);
        setPosition(getPosition().add(new Vec3(getLookVector()).scale(moved[3])).add(0.0, moved[4], 0.0));
    }
}
