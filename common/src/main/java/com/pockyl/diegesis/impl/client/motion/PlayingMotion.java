package com.pockyl.diegesis.impl.client.motion;

import com.pockyl.diegesis.impl.Clamp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

import com.pockyl.diegesis.DiegesisMod;
import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.api.client.motion.HandMotion;
import com.pockyl.diegesis.api.client.motion.MotionThing;
import com.pockyl.diegesis.impl.body.BodyMath;
import com.pockyl.diegesis.impl.client.render.ShaderShadows;

/** One {@link HandMotion} on its way. */
final class PlayingMotion {
    /** A thing whose outcome the world does not show yet waits this long, seconds. */
    private static final float WAITS = 1.0F;
    /** How long a bare hand takes from where the game draws it into a motion, and back there at its end. */
    private static final float SETS_OFF = 0.24F;
    private static final float COMES_HOME = 0.36F;
    /** A target nearer than this (blocks before the eye) begins to let the hand go, at the second it has; how long that takes at least. */
    private static final float LETS_GO = 0.7F;
    private static final float GONE = 0.2F;
    private static final float LETS_GO_IN = 0.2F;
    /** How long a hand takes from where the motion before left it into this one. */
    private static final float TAKES_OVER = 0.28F;
    /** How much quicker a thing the hand has left for another one goes the rest of its way. */
    private static final float LEFT_PACE = 1.6F;
    /** How long a thing the body's hand has left takes to be where the clip has it, seconds. */
    private static final float LEAVES = 0.2F;
    /** How far (blocks) off the palm the body's hand holds a thing, and how much farther once it lets go. */
    private static final double HOLDS_WITHIN = 0.3;
    private static final double LET_FLY = 4.0;
    /** How long the camera of a motion that lost its hand takes to be gone. */
    private static final float CAMERA_GOES = 0.4F;
    // Blocks, from the eye: where the fist rests (about where a held item is), where the arm comes from.
    private static final Vector3f REST = new Vector3f(0.5F, -0.45F, 0.8F);
    private static final Vector3f SHOULDER = new Vector3f(0.62F, -1.0F, 0.0F);
    /** How far down the fist of an arm that is not raised is. */
    private static final float LOWERED = 0.75F;
    /** The arm is as long as the game's: from the middle of its fist back to its end, and on to its fingertips. */
    private static final float ARM_BEHIND = 10.0F / 16.0F;
    private static final float FINGERS = 2.0F / 16.0F;
    /** How high in the picture (up, for one forward) a hand goes freely, the share it goes past that, and how soon it is slowed. */
    private static final float HIGHEST = -0.1F;
    private static final float HIGHER = 0.3F;
    private static final float HIGHER_HOLDING = 0.5F;
    private static final float SOFTLY = 0.1F;
    /** The nearest to the eye, of where it would be, that a hand is brought to keep the arm's end out of the picture. */
    private static final float DRAWN_IN = 0.55F;
    /** How far down the picture of the own hands goes, for one forward: the game draws them with a field of view of 70 degrees. */
    private static final float PICTURE_ENDS = 0.7F;
    /** Half the arm's width and a little more, seen across. */
    private static final float ARM_HALF = 0.16F;
    /** How far the own hand goes: this share of the way to the target, between these. Nearer the eye, it is never in it. */
    private static final float HAND_SHARE = 0.6F;
    private static final float NEAREST = 0.55F;
    private static final float FARTHEST = 1.0F;
    /** The turn (radians) and the middle of the fist (pixels from the shoulder) of the arm as the game draws it for the hand. */
    private static final float ARM_TILT = 0.1F;
    private static final float FIST = 8.0F;

    private final HandMotion motion;
    private final MotionClip clip;
    private final boolean waits;
    /** Whether the player stood in a block it draws as it was. */
    private final boolean within;
    /** The blocks drawn as they were, until the hand is there. */
    private final Map<HandMotion.Look, UnaryOperator<BlockState>> held = new IdentityHashMap<>();
    private final Set<String> passed = new HashSet<>();
    /** Where the hand was when this motion took it over from another; null when it was free. */
    private Vector3f from;
    private Vector3f fist;
    /** Where the fist would be without holding on to the thing: what the thing is held from. */
    private Vector3f path;
    /** How far on its way the thing was when the body's hand last held it. */
    private float left;
    private float arrived;
    /** How far the hand can be on its target, 0 to 1: not on one the player turns away from or walks past. */
    private float near = 1.0F;
    private float wantedNear = 1.0F;
    /** Whether it began with a hand the game drew bare; null before that hand is drawn. */
    private Boolean bare;
    private float time;
    /** Seconds since it began, whatever its speed. */
    private float age;
    /** Seconds since another motion took the hand over; negative while this one has it. */
    private float taken = -1.0F;
    /** Whether it stays at its end: not yet, now, no more. */
    private static final int NOT_YET = 0;
    private static final int STAYS = 1;
    private static final int STAYED = 2;
    private int stay = NOT_YET;
    private boolean stayedNow;
    /** Whether another mod was seen to draw the hand, for a motion that gives way. */
    private boolean leavesHand;
    boolean soundTaken;

    /** @param waits whether the world waits for the hand: not for one that is not seen */
    PlayingMotion(HandMotion motion, MotionClip clip, boolean waits) {
        this.motion = motion;
        this.clip = clip;
        this.waits = waits;
        if (waits) {
            for (HandMotion.Look wanted : motion.looks()) {
                BlockState now = motion.player().level().getBlockState(wanted.pos());
                UnaryOperator<BlockState> look = state -> (wanted.over() == null ? state.is(now.getBlock()) : wanted.over().test(state))
                        ? wanted.as().apply(state) : state;
                held.put(wanted, look);
                BlockLooks.hold(wanted.pos(), look);
            }
        }
        within = isWithin();
    }

    /** Whether the player is in one of the blocks drawn as they were: walks through the door that is not seen to open yet. */
    private boolean isWithin() {
        for (HandMotion.Look look : held.keySet()) {
            if (new AABB(look.pos()).intersects(player().getBoundingBox())) {
                return true;
            }
        }
        return false;
    }

    HandMotion motion() {
        return motion;
    }

    AbstractClientPlayer player() {
        return motion.player();
    }

    HumanoidArm arm() {
        return motion.arm();
    }

    /** Whether another mod draws the hand of a motion that gives way: once it does, the motion leaves it the hand to its end. */
    boolean leavesHand() {
        leavesHand |= OwnHands.drawnElsewhere(motion.hand());
        return leavesHand;
    }

    boolean hasHand() {
        return taken < 0.0F && time < clip.seconds();
    }

    Vector3f fist() {
        return fist;
    }

    /** Another motion has the hand now; this one's thing goes on by itself. */
    void takenOver() {
        if (taken < 0.0F) {
            taken = 0.0F;
        }
    }

    void startFrom(Vector3f hand) {
        from = hand;
    }

    boolean has(String mark) {
        return passed.contains(mark);
    }

    float at(String track) {
        return clip.at(track, time);
    }

    /** 1 on the right, -1 on the left. */
    private float side() {
        return arm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
    }

    /** True when it is over. */
    boolean step(float dt) {
        age += dt;
        time += (taken < 0.0F ? dt : dt * LEFT_PACE) * motion.speed();
        if (taken >= 0.0F) {
            taken += dt;
        }
        if (motion.stays() != null && stay != STAYED && taken < 0.0F && time >= clip.seconds()) {
            boolean more = motion.stays().getAsBoolean();
            if (more || stay == STAYS) {
                // Still the last moment of it, also in the frame that says no: what comes after takes the hand over from here.
                time = Math.nextDown(clip.seconds());
            }
            stay = more ? STAYS : STAYED;
            stayedNow = !more && time < clip.seconds();
        }
        near = Clamp.clamp(wantedNear, near - dt / LETS_GO_IN, near + dt / LETS_GO_IN);
        if (!within && !held.isEmpty() && isWithin()) {
            release(null);
        }
        Set<String> names = new HashSet<>(motion.marks().keySet());
        for (HandMotion.Look look : held.keySet()) {
            names.add(look.until());
        }
        if (motion.sounds() != null) {
            names.add(motion.sounds().until());
        }
        if (motion.drops() != null) {
            names.add(motion.drops());
        }
        for (String name : names) {
            if (time >= clip.mark(name) && passed.add(name)) {
                pass(name);
            }
        }
        return time >= clip.seconds() && (motion.landed().getAsBoolean() || time >= clip.seconds() + WAITS);
    }

    /** Whether it stayed at its end, until this frame. */
    boolean stayedUntilNow() {
        boolean now = stayedNow;
        stayedNow = false;
        return now;
    }

    /** Whether the hand is where the game draws it bare: the motion only stays at its end for the body's sake. */
    boolean isHome() {
        return stay != NOT_YET && endsBare();
    }

    private void pass(String name) {
        release(name);
        for (Runnable what : motion.marks().getOrDefault(name, List.of())) {
            try {
                what.run();
            } catch (RuntimeException e) {
                DiegesisMod.LOGGER.error("Motion {} failed at {}", motion.clip(), name, e);
            }
        }
    }

    /** Ends it where it is: the world is drawn as it is again. */
    void stop() {
        release(null);
    }

    /** Draws as they are the blocks that waited for a mark; all of them at null. */
    private void release(String mark) {
        held.entrySet().removeIf(each -> {
            boolean now = mark == null || each.getKey().until().equals(mark);
            if (now) {
                BlockLooks.release(each.getKey().pos(), each.getValue());
            }
            return now;
        });
    }

    /** Whether what the block at {@code pos} itself does (a bell's swing, a note) waits for this hand. */
    boolean holdsBlockEvent(BlockPos pos) {
        if (holdsEvents()) {
            for (HandMotion.Look look : motion.looks()) {
                if (look.pos().equals(pos)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether what a block does at the target (the game's level events) waits for this hand. */
    boolean holdsEvents() {
        return waits && motion.sounds() != null && motion.sounds().events().isEmpty() && !has(motion.sounds().until());
    }

    /** Whether an item that came into the world {@code ticks} ago, thrown out by the target's block, waits for this hand. */
    boolean holdsDrop(int ticks) {
        return waits && motion.drops() != null && !has(motion.drops()) && ticks <= age * 20.0F + 1.0F;
    }

    /** Whether {@code event}, a sound of a block, waits for this hand. */
    boolean holds(SoundEvent event, boolean block) {
        HandMotion.Sounds wanted = motion.sounds();
        return waits && wanted != null && !soundTaken && !has(wanted.until())
                && (wanted.events().isEmpty() ? block : wanted.events().contains(event));
    }

    /** Whether the motion waits for {@code event} by name. */
    boolean names(SoundEvent event) {
        return motion.sounds() != null && motion.sounds().events().contains(event);
    }

    // ------------------------------------------------------------------------------------------------ the target

    private Vec3 outwards() {
        return Vec3.atLowerCornerOf(motion.face().getUnitVec3i());
    }

    /** Where the thing is with its way behind it: on the target, as far out of its face as the clip has it. */
    Vec3 goal() {
        Vec3 target = motion.way() == null ? motion.target() : motion.way().apply(at("target.move"));
        return target.add(outwards().scale(at("thing.out") / 16.0));
    }

    /** The target's axes: right, up and out of its face. */
    private Quaternionf goalTurn() {
        Vec3 out = outwards();
        if (motion.face().getAxis().isHorizontal()) {
            return new Quaternionf().rotationY((float) Math.atan2(out.x, out.z));
        }
        return new Quaternionf().rotationY((180.0F - motion.yaw()) * Mth.DEG_TO_RAD)
                .rotateX(out.y > 0.0 ? -Mth.HALF_PI : Mth.HALF_PI);
    }

    // ------------------------------------------------------------------------------------------------ the own hand

    /** The own hand is drawn now, with {@code stack} in it as the game has it. */
    void seen(ItemStack stack) {
        if (bare == null) {
            bare = motion.hand() == InteractionHand.MAIN_HAND && stack.isEmpty();
        }
    }

    /** Whether the arm begins where the game draws the bare hand, with nothing to put away first. */
    boolean startsBare() {
        return bare != null && bare;
    }

    /** Whether the game draws the bare hand once this is over: the arm comes back to it. */
    boolean endsBare() {
        return motion.hand() == InteractionHand.MAIN_HAND && player().getMainHandItem().isEmpty();
    }

    /** How far the arm is from where the game draws the bare hand, 0 to 1. */
    private float away() {
        float out = from == null && startsBare() ? BodyMath.smoothstep(0.0F, SETS_OFF, time) : 1.0F;
        return endsBare() ? Math.min(out, 1.0F - BodyMath.smoothstep(clip.seconds() - COMES_HOME, clip.seconds(), time)) : out;
    }

    /** How far under the picture the arm is, 0 to 1: one that begins or ends in it never goes there. */
    private float lowered() {
        boolean stays = time < clip.seconds() * 0.5F ? from != null || startsBare() : endsBare();
        return stays ? 0.0F : 1.0F - at("hand.raise");
    }

    /** Where the own fist is in the hand's picture: right, up, forward. */
    Vector3f moveFist(MotionView view) {
        float side = side();
        Vector3f goal = view.toView(goal());
        Vector3f target = view.toHand(goal, Clamp.clamp(goal.z * HAND_SHARE, NEAREST, FARTHEST));
        wantedNear = BodyMath.smoothstep(GONE, LETS_GO, goal.z);
        // The fingertips are on the target, not the middle of the fist.
        target.sub(armTo(target).mul(FINGERS));
        float way = at("hand.reach") * near;
        Vector3f at = new Vector3f(REST.x * side, REST.y, REST.z).lerp(target, way);
        at.y -= lowered() * LOWERED;
        path = new Vector3f(at);
        float hold = at("hand.hold") * near;
        if (hold > 0.0F) {
            // On the thing, wherever it is on its way: as far off its middle as it was taken in the hand.
            Vector3f thing = view.toView(thingAt(view, true, null, Clamp.clamp(at("thing.reach"), 0.0F, 1.0F), 0.0F));
            Vector3f on = view.toHand(thing, Mth.lerp(way, REST.z, target.z)).sub(grip());
            at.x = Mth.lerp(hold, at.x, on.x);
            at.y = Mth.lerp(hold, at.y, on.y);
        }
        at.add(at("hand.x") * side, at("hand.y"), at("hand.z"));
        if (from != null && time < TAKES_OVER) {
            at.set(new Vector3f(from).lerp(at, BodyMath.smoothstep(0.0F, TAKES_OVER, time)));
        }
        // Up in the picture it stays a little under what it is at, so that it is not drawn in far and covers it.
        float over = at.y - HIGHEST * at.z;
        if (over > 0.0F) {
            at.y -= over * (1.0F - Mth.lerp(hold, HIGHER, HIGHER_HOLDING)) * Math.min(1.0F, over / SOFTLY);
        }
        drawIn(at);
        fist = at;
        return at;
    }

    /** The thing's place off the fist that holds it: right, up, forward. */
    private Vector3f grip() {
        return new Vector3f(at("grip.x") * side(), at("grip.y"), at("grip.z"));
    }

    /** How far what the hand held is put away, 0 to 1; the arm comes with the thing once it is. */
    float stowed() {
        return from != null || startsBare() ? 1.0F : Clamp.clamp(at("hand.stow"), 0.0F, 1.0F);
    }

    /** Where the own arm comes from: right, up, forward. */
    private Vector3f shoulder() {
        return new Vector3f((SHOULDER.x + at("hand.elbow")) * side(), SHOULDER.y, SHOULDER.z);
    }

    /** The way the arm goes to a fist {@code at}, one long. */
    private Vector3f armTo(Vector3f at) {
        return new Vector3f(at).sub(shoulder()).normalize();
    }

    /** Brings a hand up in the picture nearer to the eye, seen at the same place, until the arm's end is under the picture. */
    private void drawIn(Vector3f at) {
        if (endHidden(at)) {
            return;
        }
        float least = DRAWN_IN;
        float most = 1.0F;
        for (int i = 0; i < 10; i++) {
            float middle = (least + most) * 0.5F;
            if (endHidden(new Vector3f(at).mul(middle))) {
                least = middle;
            } else {
                most = middle;
            }
        }
        at.mul(least);
    }

    private boolean endHidden(Vector3f at) {
        Vector3f end = armTo(at).mul(-ARM_BEHIND).add(at);
        return end.y + ARM_HALF < -PICTURE_ENDS * end.z;
    }

    /** Draws the own arm, its fist where {@link #moveFist} put it. */
    void drawArm(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderer<?> renderer) {
        if (fist == null || player().isInvisible()) {
            return;
        }
        float side = side();
        Vector3f shoulder = shoulder();
        Vector3f down = new Vector3f(fist.x, fist.y, -fist.z).sub(shoulder).normalize();
        // The front of the model's arm, which faces forward as it hangs, faces up as it reaches.
        Vector3f back = new Vector3f(down).mul(down.y).sub(0.0F, 1.0F, 0.0F).normalize();
        Vector3f across = new Vector3f(down).cross(back);
        Vector3f place = new Vector3f(fist.x, fist.y, -fist.z);
        Quaternionf turn = new Quaternionf().setFromNormalized(new Matrix3f(across, down, back))
                .rotateY(at("hand.roll") * side * Mth.DEG_TO_RAD);
        Matrix4f toModel = fistToModel(side);
        float away = away();
        if (away < 1.0F) {
            // Out of the bare hand the game draws, and back into it.
            Matrix4f game = bareHand(side).mul(new Matrix4f(toModel).invert());
            place = game.getTranslation(new Vector3f()).lerp(place, away);
            turn = game.getNormalizedRotation(new Quaternionf()).slerp(turn, away);
        }
        pose.pushPose();
        pose.translate(place.x, place.y, place.z);
        pose.rotate(turn);
        pose.mulPose(toModel);
        Identifier skin = player().getSkin().body().texturePath();
        if (side > 0.0F) {
            renderer.submitRightHand(pose, collector, light, skin, player().isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        } else {
            renderer.submitLeftHand(pose, collector, light, skin, player().isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        }
        pose.popPose();
    }

    /** From the middle of the fist back to where the model's own arm starts from. */
    private Matrix4f fistToModel(float side) {
        boolean slim = player().getSkin().model() == PlayerModelType.SLIM;
        return new Matrix4f().translate((slim ? 0.5F : 1.0F) * side / 16.0F, -FIST / 16.0F, 0.0F)
                .rotateZ(-ARM_TILT * side)
                .translate(5.0F * side / 16.0F, -(slim ? 2.5F : 2.0F) / 16.0F, 0.0F);
    }

    /** How the game draws the bare hand at rest ({@code ItemInHandRenderer.renderPlayerArm}). */
    private static Matrix4f bareHand(float side) {
        return new Matrix4f().translate(0.64F * side, -0.6F, -0.72F)
                .rotateY(45.0F * side * Mth.DEG_TO_RAD)
                .translate(-side, 3.6F, 3.5F)
                .rotateZ(120.0F * side * Mth.DEG_TO_RAD)
                .rotateX(200.0F * Mth.DEG_TO_RAD)
                .rotateY(-135.0F * side * Mth.DEG_TO_RAD)
                .translate(5.6F * side, 0.0F, 0.0F);
    }

    // ------------------------------------------------------------------------------------------------ the camera

    /** Adds what the clip asks of the camera: pitch, yaw, roll, forward, up. */
    void addCamera(float[] sum, float yaw, float pitch, Vec3 eye) {
        float share = motion.camera() * (taken < 0.0F ? 1.0F : 1.0F - BodyMath.smoothstep(0.0F, CAMERA_GOES, taken));
        if (share <= 0.0F || time > clip.seconds()) {
            return;
        }
        float side = side();
        Vec3 to = motion.target().subtract(eye);
        float look = at("camera.look");
        float toYaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - yaw);
        float toPitch = (float) Math.toDegrees(Math.atan2(-to.y, to.horizontalDistance())) - pitch;
        sum[0] += (at("camera.pitch") + toPitch * look) * share;
        sum[1] += (at("camera.yaw") * side + toYaw * look) * share;
        sum[2] += at("camera.roll") * side * share;
        // Never into what is worked on.
        sum[3] += Math.min(at("camera.forward"), Math.max(0.0F, (float) to.length() - 0.6F)) * share;
        sum[4] += at("camera.up") * share;
    }

    // ------------------------------------------------------------------------------------------------ the body

    // ------------------------------------------------------------------------------------------------ the thing

    /** Where the thing is now. */
    private Vec3 thingAt(MotionView view, boolean own, MotionBody body, float way, float partialTick) {
        if (way >= 1.0F && (own || body == null || !hasHand() || clip.at("thing.reach", clip.seconds()) > 0.5F)) {
            return goal();
        }
        if (own) {
            return view.fromHand(grip().add(path)).lerp(goal(), way);
        }
        Vec3 palm = body.palm(partialTick);
        Vec3 off = goal().subtract(palm).scale(way);
        if (clip.at("thing.reach", clip.seconds()) > 0.5F) {
            return palm.add(off);
        }
        // What it brings back never leaves a hand that does not get there.
        double most = HOLDS_WITHIN + (1.0F - at("hand.hold")) * LET_FLY;
        return palm.add(hasHand() && off.length() > most ? off.normalize().scale(most) : off);
    }

    /** Draws the thing where it is now. {@code pose}: the level's, with the camera at its origin. */
    void drawThing(PoseStack pose, SceneBuffers buffers, MotionView view, boolean own, MotionBody body, float partialTick) {
        MotionThing thing = motion.thing();
        float way = Clamp.clamp(at("thing.reach"), 0.0F, 1.0F);
        float size = at("thing.size") / 16.0F;
        if (!own) {
            // With the body's hand, which comes softer than the clip; it grows there while what the hand held goes.
            if (body == null || !body.isPosed()) {
                // Nothing of the game's model to be in the hand of (another mod draws its own): only where it is put.
                if (way < 1.0F) {
                    return;
                }
            } else if (hasHand()) {
                // What it has put in its place stays there as it draws back.
                float there = body.reach() * body.reach();
                arrived = way < 1.0F ? there : Math.max(arrived, there);
                left = way *= arrived;
                size *= Mth.lerp(way, 1.0F - body.held(), 1.0F);
            } else {
                way = Mth.lerp(Clamp.clamp(taken / LEAVES, 0.0F, 1.0F), left, 1.0F);
            }
        }
        if (thing == null || size <= 0.001F || at("thing.shown") < 0.5F) {
            return;
        }
        Quaternionf turn = goalTurn();
        if (own && path == null) {
            moveFist(view);
        }
        Vec3 at = thingAt(view, own, body, way, partialTick);
        if (way < 1.0F) {
            // In the hand it is turned to the player.
            Quaternionf held = own ? view.turn() : new Quaternionf().rotationY((float) Math.PI - MotionBody.yaw(player(), partialTick));
            turn = held.slerp(turn, way);
        }
        turn.rotateY(at("thing.yaw") * side() * Mth.DEG_TO_RAD).rotateX(at("thing.pitch") * Mth.DEG_TO_RAD)
                .rotateZ(at("thing.roll") * side() * Mth.DEG_TO_RAD);
        Vector3f lightFrom = new Vector3f(0.0F, 1.0F, 0.0F).mul(pose.last().normal());
        int light = LightCoordsUtil.getLightCoords(player().level(), BlockPos.containing(motion.target().add(outwards().scale(0.1))));
        pose.pushPose();
        pose.translate(at.x - view.eye().x, at.y - view.eye().y, at.z - view.eye().z);
        pose.rotate(turn);
        pose.scale(size, size, size);
        thing.draw(pose, buffers, new View(light, time, turn, lightFrom, ShaderShadows.isPackInUse()));
        pose.popPose();
    }

    /**
     * @param turn      the thing's axes in the world
     * @param lightFrom straight up, as the level's normals are: a face turned there gets the game's full entity light, so the shade
     *                  is the one put into its colour
     */
    private record View(int light, float time, Quaternionf turn, Vector3f lightFrom, boolean packed) implements MotionThing.View {
        @Override
        public void vertex(VertexConsumer to, PoseStack.Pose pose, float x, float y, float z, float u, float v, float nx, float ny,
                float nz, int rgb) {
            float shade = 1.0F;
            Vector3f normal;
            if (packed) {
                normal = new Vector3f(nx, ny, nz).mul(pose.normal()).normalize();
            } else {
                // The game's shades of a block's faces: 0.6 east and west, 0.8 north and south, 1 up, 0.5 down.
                Vector3f world = turn.transform(new Vector3f(nx, ny, nz));
                shade = Math.min(1.0F, world.x * world.x * 0.6F + world.y * world.y * (3.0F + world.y) / 4.0F + world.z * world.z * 0.8F);
                normal = lightFrom;
            }
            Vector3f at = pose.pose().transformPosition(new Vector3f(x, y, z));
int color = ARGB.colorFromFloat(1.0F, (rgb >> 16 & 255) / 255.0F * shade, (rgb >> 8 & 255) / 255.0F * shade,
                    (rgb & 255) / 255.0F * shade);
            to.addVertex(at.x, at.y, at.z, color, u, v, OverlayTexture.NO_OVERLAY, light, normal.x, normal.y, normal.z);
        }
    }

    /** Whether the player sees out of these eyes. */
    static boolean firstPerson(AbstractClientPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        return player == minecraft.player && minecraft.getCameraEntity() == player && minecraft.options.getCameraType().isFirstPerson();
    }
}
