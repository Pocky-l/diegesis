package com.pockyl.diegesis.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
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
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.motion.Beds;
import com.pockyl.diegesis.impl.client.motion.Motions;

/**
 * Moves the camera to the station while the player works at it, and gives it the station's field of view, both after vanilla
 * and other mods had their say. Neither loader has a
 * camera position event (NeoForge's ViewportEvent only turns the camera). Since Minecraft 26.x the camera is placed once a frame by
 * {@code alignWithEntity}, before the frame's culling is worked out from it. Runs after vanilla and other mods placed the camera, and only while
 * focused, so third-person and camera mods keep working the rest of the time. Its priority makes it the last hook at the
 * end of the setup: camera mods that place the camera there too (Perspective API, under Leawind's Third Person) ran after it
 * and turned the station's view away. Their pose is where the flight starts and ends. A mod that ends the alignment early (as
 * Leawind's Third Person 2.x cancels the setup on 1.21.1) skips the end: {@code update} then runs it right after the call.
 */
@Mixin(value = Camera.class, priority = 2000)
abstract class CameraMixin {
    /** Blocks between the camera and the eyes before the player's body is drawn. */
    private static final double BODY_CLEARANCE = 0.75;

    @Shadow
    private Entity entity;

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
    private float fov;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract Vec3 position();

    @Shadow
    public abstract float xRot();

    @Shadow
    public abstract float yRot();

    /** Whether an alignment is under way and its end has not run yet. */
    @Unique
    private boolean diegesis$aligning;

    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void diegesis$beginAlign(float partialTicks, CallbackInfo ci) {
        diegesis$aligning = true;
    }

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void diegesis$focusCamera(float partialTicks, CallbackInfo ci) {
        diegesis$aligning = false;
        diegesis$placeAfterAlign();
    }

    /**
     * The end of the alignment, if a camera mod returned from it before its end: the station's camera, the flight and the frame's
     * stances would wait for an alignment that never ends while that mod's view is on. Before the culling is worked out.
     */
    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V",
            shift = At.Shift.AFTER))
    private void diegesis$endAlign(CallbackInfo ci) {
        if (diegesis$aligning) {
            diegesis$aligning = false;
            diegesis$placeAfterAlign();
        }
    }

    /** What the end of the alignment does: the frame's stances, and the camera at the station while one is worked at. */
    @Unique
    private void diegesis$placeAfterAlign() {
        // Once a frame, before anything is drawn: the models of the players at stations take this frame's stance.
        BodyAnimator.get().frame();
        Motions.get().frame();
        FocusController focus = FocusController.get();
        boolean detachedView = detached;
        if (!focus.isActive()) {
            diegesis$giveInMotion(detachedView);
            diegesis$goToBed(entity, detachedView);
            return;
        }
        focus.frame();
        if (!focus.isActive()) {
            BodyAnimator.get().landed();
        }
        Vec3 eye = position();
        float eyeYaw = yRot();
        float eyePitch = xRot();
        // The turn as the game and camera mods left it: a tilt they add is in it, not in the yaw and pitch.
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
        float toRadians = (float) (Math.PI / 180.0);
        Quaternionf level = new Quaternionf().rotationYXZ((float) Math.PI - eyeYaw * toRadians, -eyePitch * toRadians, 0.0F);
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

    /**
     * The station's field of view, set where the camera stores the one it worked out, before the frame's culling and projection
     * are made from it. A hook on what {@code calculateFov} returns was not enough: FOV and zoom mods change that value too, and
     * whichever ran last decided, so at a station the player's FOV setting could come back (90 showed the station far away).
     * What the game and those mods worked out is the player's own view, where flights start and end.
     */
    @Inject(method = "update", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Camera;fov:F", opcode = Opcodes.PUTFIELD,
            shift = At.Shift.AFTER))
    private void diegesis$focusFov(DeltaTracker deltaTracker, CallbackInfo ci) {
        FocusController focus = FocusController.get();
        if (focus.isActive()) {
            fov = (float) focus.fov(fov);
        }
        Motions.get().setFov(fov);
    }

    /** On the way to bed, what the camera looks at from outside; before the game moves the camera back from it. */
    @Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V",
            shift = At.Shift.AFTER), require = 0)
    private void diegesis$toBedFromOutside(float partialTicks, CallbackInfo ci) {
        // The camera's own "detached" is still the last frame's here.
        boolean detachedView = !Minecraft.getInstance().options.getCameraType().isFirstPerson();
        double[] moved = Beds.get().pivot(entity, position(), yRot(), xRot(), detachedView);
        if (moved != null) {
            setRotation((float) moved[1], (float) moved[0]);
            setPosition(new Vec3(moved[2], moved[3], moved[4]));
        }
    }

    /** On the way to bed and up again, the player's own eyes. */
    @Unique
    private void diegesis$goToBed(Entity entity, boolean detachedView) {
        float eyeYaw = yRot();
        float eyePitch = xRot();
        double[] moved = Beds.get().view(entity, position(), eyeYaw, eyePitch, detachedView);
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
        float[] moved = detachedView ? null : Motions.get().camera(yRot(), xRot(), position());
        if (moved == null) {
            return;
        }
        setRotation(yRot() + moved[1], xRot() + moved[0]);
        setPosition(position().add(new Vec3(forwards).scale(moved[3])).add(0.0, moved[4], 0.0));
    }
}
