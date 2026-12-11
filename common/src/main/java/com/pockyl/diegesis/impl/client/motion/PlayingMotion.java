package com.pockyl.diegesis.impl.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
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
    /** How long a hand takes from where the motion before left it into this one. */
    private static final float TAKES_OVER = 0.28F;
    /** How much quicker a thing the hand has left for another one goes the rest of its way. */
    private static final float LEFT_PACE = 1.6F;
    /** How long a thing the body's hand has left takes to be where the clip has it, seconds. */
    private static final float LEAVES = 0.2F;
    /** How long the camera of a motion that lost its hand takes to be gone. */
    private static final float CAMERA_GOES = 0.4F;
    // Blocks, from the eye: where the fist rests (about where a held item is), where the arm comes from.
    private static final Vector3f REST = new Vector3f(0.5F, -0.45F, 0.8F);
    private static final Vector3f SHOULDER = new Vector3f(0.66F, -0.85F, 0.0F);
    /** How far down the fist of an arm that is not raised is. */
    private static final float LOWERED = 0.75F;
    /** The share of the way back to the shoulder the arm is drawn for: its end never comes into the picture. */
    private static final float ARM_SHARE = 0.5F;
    /** How far the own hand goes: this share of the way to the target, between these. Nearer the eye, it is never in it. */
    private static final float HAND_SHARE = 0.6F;
    private static final float NEAREST = 0.55F;
    private static final float FARTHEST = 1.12F;
    /** The turn (radians) and the middle of the fist (pixels from the shoulder) of the arm as the game draws it for the hand. */
    private static final float ARM_TILT = 0.1F;
    private static final float FIST = 8.0F;

    private final HandMotion motion;
    private final MotionClip clip;
    private final boolean waits;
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
    private float time;
    /** Seconds since it began, whatever its speed. */
    private float age;
    /** Seconds since another motion took the hand over; negative while this one has it. */
    private float taken = -1.0F;
    boolean soundTaken;

    /** @param waits whether the world waits for the hand: not for one that is not seen */
    PlayingMotion(HandMotion motion, MotionClip clip, boolean waits) {
        this.motion = motion;
        this.clip = clip;
        this.waits = waits;
        if (waits) {
            for (HandMotion.Look wanted : motion.looks()) {
                BlockState now = motion.player().level().getBlockState(wanted.pos());
                UnaryOperator<BlockState> look = state -> state.is(now.getBlock()) ? wanted.as().apply(state) : state;
                held.put(wanted, look);
                BlockLooks.hold(wanted.pos(), look);
            }
        }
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

    // ------------------------------------------------------------------------------------------------ the target

    private Vec3 outwards() {
        return Vec3.atLowerCornerOf(motion.face().getUnitVec3i());
    }

    /** Where the thing is with its way behind it: on the target, as far out of its face as the clip has it. */
    Vec3 goal() {
        return motion.target().add(outwards().scale(at("thing.out") / 16.0));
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

    /** Where the own fist is in the hand's picture: right, up, forward. */
    Vector3f moveFist(MotionView view) {
        float side = side();
        Vector3f goal = view.toView(goal());
        Vector3f target = view.toHand(goal, Mth.clamp(goal.z * HAND_SHARE, NEAREST, FARTHEST));
        float way = goal.z < 0.2F ? 0.0F : at("hand.reach");
        Vector3f at = new Vector3f(REST.x * side, REST.y, REST.z).lerp(target, way);
        at.y -= (1.0F - at("hand.raise")) * LOWERED;
        path = new Vector3f(at);
        float hold = at("hand.hold");
        if (hold > 0.0F && goal.z >= 0.2F) {
            // On the thing, wherever it is on its way: as far off its middle as it was taken in the hand.
            Vector3f thing = view.toView(thingAt(view, true, null, Mth.clamp(at("thing.reach"), 0.0F, 1.0F), 0.0F));
            Vector3f on = view.toHand(thing, Mth.lerp(way, REST.z, target.z)).sub(grip());
            at.x = Mth.lerp(hold, at.x, on.x);
            at.y = Mth.lerp(hold, at.y, on.y);
        }
        at.add(at("hand.x") * side, at("hand.y"), at("hand.z"));
        if (from != null && time < TAKES_OVER) {
            at.set(new Vector3f(from).lerp(at, BodyMath.smoothstep(0.0F, TAKES_OVER, time)));
        }
        fist = at;
        return at;
    }

    /** The thing's place off the fist that holds it: right, up, forward. */
    private Vector3f grip() {
        return new Vector3f(at("grip.x") * side(), at("grip.y"), at("grip.z"));
    }

    /** How far what the hand held is put away, 0 to 1; the arm comes with the thing once it is. */
    float stowed() {
        return from != null ? 1.0F : Mth.clamp(at("hand.stow"), 0.0F, 1.0F);
    }

    /** Draws the own arm, its fist where {@link #moveFist} put it. */
    void drawArm(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderer<AbstractClientPlayer> renderer) {
        if (fist == null || player().isInvisible()) {
            return;
        }
        float side = side();
        Vector3f down = new Vector3f(fist.x, fist.y, -fist.z).sub(SHOULDER.x * side, SHOULDER.y, SHOULDER.z).normalize();
        // The front of the model's arm, which faces forward as it hangs, faces up as it reaches.
        Vector3f back = new Vector3f(down).mul(down.y).sub(0.0F, 1.0F, 0.0F).normalize();
        Vector3f across = new Vector3f(down).cross(back);
        pose.pushPose();
        pose.translate(fist.x, fist.y, -fist.z);
        pose.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(across, down, back)));
        pose.mulPose(Axis.YP.rotationDegrees(at("hand.roll") * side));
        float length = new Vector3f(fist.x, fist.y, -fist.z).distance(SHOULDER.x * side, SHOULDER.y, SHOULDER.z);
        pose.scale(1.0F, Mth.clamp(length * ARM_SHARE * 16.0F / (FIST + 2.0F), 1.0F, 1.4F), 1.0F);
        // From the middle of the fist back to where the model's own arm starts from.
        boolean slim = player().getSkin().model() == PlayerModelType.SLIM;
        pose.translate((slim ? 0.5F : 1.0F) * side / 16.0F, -FIST / 16.0F, 0.0F);
        pose.mulPose(Axis.ZP.rotation(-ARM_TILT * side));
        pose.translate(5.0F * side / 16.0F, -(slim ? 2.5F : 2.0F) / 16.0F, 0.0F);
        Identifier skin = player().getSkin().body().texturePath();
        if (side > 0.0F) {
            renderer.renderRightHand(pose, collector, light, skin, player().isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        } else {
            renderer.renderLeftHand(pose, collector, light, skin, player().isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        }
        pose.popPose();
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
        if (way >= 1.0F) {
            return goal();
        }
        Vec3 held = own ? view.fromHand(grip().add(path)) : body.palm(partialTick);
        return held.lerp(goal(), way);
    }

    /** Draws the thing where it is now. {@code pose}: the level's, with the camera at its origin. */
    void drawThing(PoseStack pose, SceneBuffers buffers, MotionView view, boolean own, MotionBody body, float partialTick) {
        MotionThing thing = motion.thing();
        float way = Mth.clamp(at("thing.reach"), 0.0F, 1.0F);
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
                way = Mth.lerp(Mth.clamp(taken / LEAVES, 0.0F, 1.0F), left, 1.0F);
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
        int light = LevelRenderer.getLightCoords(player().level(), BlockPos.containing(motion.target().add(outwards().scale(0.1))));
        pose.pushPose();
        pose.translate(at.x - view.eye().x, at.y - view.eye().y, at.z - view.eye().z);
        pose.mulPose(turn);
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
