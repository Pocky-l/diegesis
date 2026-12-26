package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.pockyl.diegesis.impl.client.body.BodyAnimator;
import com.pockyl.diegesis.impl.client.focus.EndedSetup;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.motion.Beds;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Moves the camera to the station while the player works at it. Neither loader has a camera position event on 1.21.1
 * (NeoForge's ViewportEvent only turns the camera). Runs after vanilla and other mods placed the camera, and only while
 * focused, so third-person and camera mods keep working the rest of the time. Its priority makes it the last hook at the
 * end of the setup: camera mods that place the camera there too (Perspective API, under Leawind's Third Person) ran after it
 * and turned the station's view away. Their pose is where the flight starts and ends. A mod that ends the setup early (Leawind's
 * Third Person 2.x cancels it before its last step) skips the end: the game renderer then calls {@link #diegesis$endSetup()}.
 */
@Mixin(value = Camera.class, priority = 2000)
abstract class CameraMixin implements EndedSetup {
    /** Blocks between the camera and the eyes before the player's body is drawn. */
    private static final double BODY_CLEARANCE = 0.75;

    /** The entity of the setup under way, until its end ran; null once it did. */
    @Unique
    private Entity diegesis$setupEntity;

    @Unique
    private boolean diegesis$setupDetached;

    @Shadow
    private boolean detached;

    @Shadow
    @Final
    private Quaternionf rotation;

    @Shadow
    @Final
    private Vector3f forwards;

    @Shadow
    @Final
    private Vector3f up;

    @Shadow
    @Final
    private Vector3f left;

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
        float eyeYaw = getYRot();
        float eyePitch = getXRot();
        // The turn as the game and camera mods left it: a tilt they add (Aeronautics Camera Sync leans the view with a Sable ship)
        // is in it, not in the yaw and pitch.
        Quaternionf eyeRotation = new Quaternionf(rotation);
        FocusController.CameraPose pose = focus.cameraPose(eye, eyeYaw, eyePitch);
        if (pose == null) {
            return;
        }
        setRotation(pose.yaw(), pose.pitch());
        keepTilt(eyeRotation, eyeYaw, eyePitch, focus.eyeShare());
        setPosition(pose.position());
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

    /**
     * The eye's tilt, as much as the flight is still (or again) at the eye: the flight in starts from the tilted view and the
     * flight back ends in it, instead of the view jumping level on leaving and tilting back after landing.
     */
    private void keepTilt(Quaternionf eyeRotation, float eyeYaw, float eyePitch, float share) {
        if (share <= 0.0F) {
            return;
        }
        Quaternionf level = new Quaternionf().rotationYXZ((float) Math.PI - eyeYaw * Mth.DEG_TO_RAD, -eyePitch * Mth.DEG_TO_RAD, 0.0F);
        Quaternionf tilt = eyeRotation.mul(level.conjugate(), new Quaternionf());
        if (Math.abs(Math.abs(tilt.w) - 1.0F) < 1.0E-6F) {
            return;
        }
        Quaternionf turn = new Quaternionf().slerp(tilt, share).mul(rotation);
        rotation.set(turn);
        forwards.set(0.0F, 0.0F, -1.0F).rotate(turn);
        up.set(0.0F, 1.0F, 0.0F).rotate(turn);
        left.set(-1.0F, 0.0F, 0.0F).rotate(turn);
    }

    /** On the way to bed, what the camera looks at from outside; before the game moves the camera back from it. */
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
        float eyeYaw = getYRot();
        float eyePitch = getXRot();
        double[] moved = Beds.get().view(entity, getPosition(), eyeYaw, eyePitch, detachedView);
        if (moved != null) {
            Quaternionf eyeRotation = new Quaternionf(rotation);
            setRotation((float) moved[1], (float) moved[0]);
            keepTilt(eyeRotation, eyeYaw, eyePitch, 1.0F);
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
        float eyeYaw = getYRot();
        float eyePitch = getXRot();
        Quaternionf eyeRotation = new Quaternionf(rotation);
        setRotation(eyeYaw + moved[1], eyePitch + moved[0]);
        keepTilt(eyeRotation, eyeYaw, eyePitch, 1.0F);
        setPosition(getPosition().add(new Vec3(getLookVector()).scale(moved[3])).add(0.0, moved[4], 0.0));
    }
}
