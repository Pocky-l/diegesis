package com.pockyl.diegesis.impl.client.motion;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.impl.body.BodyMath;

/**
 * The body of a player whose hands do motions, as others see it. It follows what the clips have it do through soft springs, so it
 * neither starts, stops nor goes from one motion to the next with a jerk, whatever the clips and the game's own pose do.
 */
final class MotionBody {
    private static final float MOST_LEAN = (float) Math.toRadians(18.0);
    private static final float MOST_TWIST = (float) Math.toRadians(30.0);
    private static final float SHORTEST = 0.85F;
    private static final float LONGEST = 1.12F;
    /** How far (blocks) a body steps up to a thing out of its arm's reach, and how far (radians) its legs part for that. */
    private static final float MOST_STEP = 0.3F;
    private static final float STEP_LEG = 0.26F;
    /** How far a body leans and its arm lengthens for a thing it does not step up to. */
    private static final float SOME_LEAN = (float) Math.toRadians(5.0);
    private static final float OWN_LENGTH = 1.0F;
    /** How far (radians) out to the side the arm swings on its way. */
    private static final float ARM_ARC = 0.22F;
    /** How slowly (seconds) it follows a motion, comes back to itself, and what it holds comes and goes. */
    private static final float FOLLOWS = 0.13F;
    private static final float RETURNS = 0.34F;
    private static final float HELD_FOLLOWS = 0.05F;
    private static final float STILL = 0.004F;

    private static final int WEIGHT = 0;
    private static final int REACH = 1;
    private static final int LEAN = 2;
    private static final int TWIST = 3;
    private static final int STEP = 4;
    private static final int HEAD = 5;
    private static final int UP = 6;
    /** How far what the hand held is put away. */
    private static final int AWAY = 7;
    private static final int X = 8;
    private static final int Y = 9;
    private static final int Z = 10;
    /** How far the other arm is drawn back. */
    private static final int OTHER = 11;
    private static final int VALUES = 12;

    private final AbstractClientPlayer player;
    private final BodyMath.Reach solved = new BodyMath.Reach();
    private final float[] now = new float[VALUES];
    private final float[] speed = new float[VALUES];
    private final float[] wanted = new float[VALUES];
    /** What the place of the hand's target is counted from: a float is too coarse far out in the world. */
    private final Vec3 origin;
    private HumanoidArm arm;
    /** The frame the model was last posed in, and the one this began in. */
    private int posed;
    private final int begun = Motions.get().frameNo();
    /** The palm of the hand as the model was last drawn, body space; null before. */
    private Vector3f palm;

    MotionBody(AbstractClientPlayer player, PlayingMotion motion) {
        this.player = player;
        origin = motion.motion().target();
        arm = motion.arm();
        want(motion);
        aim();
    }

    AbstractClientPlayer player() {
        return player;
    }

    /** Whether it is the game's model that is drawn, as far as is known: other mods draw players in their own ways. */
    boolean isPosed() {
        int now = Motions.get().frameNo();
        return now - posed <= 2 || now - begun <= 2;
    }

    float reach() {
        return Mth.clamp(now[REACH], 0.0F, 1.0F);
    }

    /** How much of what the hand holds is seen in it, 0 to 1. */
    float held() {
        return Mth.clamp(1.0F - now[AWAY], 0.0F, 1.0F);
    }

    HumanoidArm arm() {
        return arm;
    }

    private void aim() {
        for (int i = X; i <= Z; i++) {
            now[i] = wanted[i];
            speed[i] = 0.0F;
        }
    }

    private void want(PlayingMotion motion) {
        wanted[WEIGHT] = motion.at("body.weight");
        wanted[REACH] = motion.at("body.reach");
        wanted[LEAN] = motion.at("body.lean");
        wanted[TWIST] = motion.at("body.twist");
        wanted[STEP] = motion.at("body.step");
        wanted[HEAD] = motion.at("body.head");
        wanted[UP] = motion.at("body.up");
        wanted[AWAY] = 1.0F - motion.at("body.held");
        wanted[OTHER] = motion.at("body.other");
        Vec3 goal = motion.goal().subtract(origin);
        wanted[X] = (float) goal.x;
        wanted[Y] = (float) goal.y + motion.at("body.aim") / 16.0F;
        wanted[Z] = (float) goal.z;
    }

    /** Goes on to what {@code motion} has the body do, or back to itself without one. True when it is back. */
    boolean step(PlayingMotion motion, float dt) {
        if (motion != null) {
            want(motion);
            if (motion.arm() != arm || now[REACH] < 0.02F && speed[REACH] <= 0.0F) {
                if (motion.arm() != arm) {
                    now[REACH] = speed[REACH] = now[AWAY] = speed[AWAY] = 0.0F;
                }
                arm = motion.arm();
                aim();
            }
        } else {
            java.util.Arrays.fill(wanted, 0, X, 0.0F);
            wanted[OTHER] = 0.0F;
        }
        float most = 0.0F;
        for (int i = 0; i < VALUES; i++) {
            float slow = i == AWAY ? HELD_FOLLOWS : motion != null ? FOLLOWS : RETURNS;
            // A critically damped spring.
            float rate = 2.0F / slow;
            float off = now[i] - wanted[i];
            float pull = (speed[i] + rate * off) * dt;
            float fade = (float) Math.exp(-rate * dt);
            speed[i] = (speed[i] - rate * pull) * fade;
            now[i] = wanted[i] + (off + pull) * fade;
            if (i < X) {
                most = Math.max(most, Math.abs(now[i]) + Math.abs(speed[i]) * 0.1F);
            }
        }
        return motion == null && most < STILL;
    }

    private Vec3 target() {
        return origin.add(now[X], now[Y], now[Z]);
    }

    /** How far the arm can be on what is there, 0 to 1: it lets go of what the player turns from or walks past. */
    private static float reachable(Vector3f target) {
        float flat = (float) Math.sqrt(target.x * target.x + target.z * target.z);
        return flat < 2.0F ? 1.0F : BodyMath.smoothstep(-0.45F, 0.1F, target.z / flat);
    }

    /** Where the palm is in the world. */
    Vec3 palm(float partialTick) {
        return fromBody(palm != null ? palm : new Vector3f(arm == HumanoidArm.RIGHT ? -6.0F : 6.0F, 11.0F, 4.0F), partialTick);
    }

    /** How far (blocks) the body's model is drawn from its player: a step up to a thing the arm does not get to. */
    Vec3 step(float partialTick) {
        if (player.isPassenger() || player.isFallFlying() || player.getSwimAmount(partialTick) > 0.0F) {
            return Vec3.ZERO;
        }
        // From a shoulder leant forward to the thing on its target.
        Vec3 to = target().subtract(player.getPosition(partialTick));
        Vec3 flat = new Vec3(to.x, 0.0, to.z);
        double up = to.y / BodyMath.PIXEL - BodyMath.HIP_HEIGHT - BodyMath.SHOULDER_RISE;
        double length = BodyMath.ARM_LENGTH * LONGEST;
        double gets = (Math.sqrt(Math.max(0.0, length * length - up * up)) + BodyMath.SHOULDER_RISE * Mth.sin(MOST_LEAN)) * BodyMath.PIXEL;
        double gap = Mth.clamp(flat.length() - gets, 0.0, MOST_STEP);
        return flat.normalize().scale(gap * now[STEP]).add(0.0, now[UP] * BodyMath.PIXEL, 0.0);
    }

    /** Lays the reach over the body's model, as the game and other mods posed it. */
    void apply(PlayerModel<?> model, float partialTick) {
        posed = Motions.get().frameNo();
        float weight = Mth.clamp(now[WEIGHT], 0.0F, 1.0F);
        float reaching = reach();
        int left = arm == HumanoidArm.RIGHT ? -1 : 1;
        Vector3f target = toBody(target(), partialTick);
        float front = reachable(target);
        weight *= front;
        reaching *= front;
        Vector3f hip = new Vector3f(0.0F, BodyMath.HIP_HEIGHT, 0.0F);
        boolean upright = !model.crouching && player.getSwimAmount(partialTick) <= 0.0F && !player.isFallFlying() && !player.isSleeping();
        if (upright && weight > 0.001F) {
            BodyMath.solve(target, left, hip, now[LEAN] * Mth.DEG_TO_RAD, left * now[TWIST] * Mth.DEG_TO_RAD, 0.0F,
                    Mth.lerp(Mth.clamp(now[STEP], 0.0F, 1.0F), SOME_LEAN, MOST_LEAN), MOST_TWIST, SHORTEST, LONGEST, solved);
            float lean = solved.lean * weight;
            float twist = solved.twist * weight;
            Matrix3f torso = BodyMath.torso(lean, twist, 0.0F, new Matrix3f());
            Vector3f neck = BodyMath.toModel(BodyMath.onTorso(torso, hip, 0.0F, BodyMath.NECK_RISE, new Vector3f()), new Vector3f());
            float stride = (float) step(partialTick).horizontalDistance() / MOST_STEP * STEP_LEG;
            // A step with the leg across from the working arm, the other one left behind.
            ModelPart ahead = left < 0 ? model.leftLeg : model.rightLeg;
            ModelPart behind = left < 0 ? model.rightLeg : model.leftLeg;
            ahead.xRot -= stride;
            behind.xRot += stride;
            model.rightPants.copyFrom(model.rightLeg);
            model.leftPants.copyFrom(model.leftLeg);
            shift(model.body, neck, 0.0F, 0.0F);
            shift(model.head, neck, 0.0F, 0.0F);
            model.head.zRot += now[HEAD] * -left * Mth.DEG_TO_RAD;
            model.body.xRot += lean;
            model.body.yRot += twist;
            for (int side = -1; side <= 1; side += 2) {
                Vector3f joint = BodyMath.onTorso(torso, hip, side * BodyMath.SHOULDER_SIDE, BodyMath.SHOULDER_RISE, new Vector3f());
                shift(side < 0 ? model.rightArm : model.leftArm, BodyMath.toModel(joint, new Vector3f()), side * BodyMath.SHOULDER_SIDE, 2.0F);
            }
        }
        // The other arm goes back as this one goes out.
        (left < 0 ? model.leftArm : model.rightArm).xRot += now[OTHER] * weight * Mth.DEG_TO_RAD;
        ModelPart part = left < 0 ? model.rightArm : model.leftArm;
        Vector3f joint = new Vector3f(part.x, 24.0F - part.y, -part.z);
        Vector3f way = new Vector3f(target).sub(joint);
        float far = Math.max(way.length(), 1.0e-3F);
        way.div(far);
        Quaternionf turn = BodyMath.modelRotation(part.xRot, part.yRot, part.zRot, new Quaternionf());
        turn.slerp(BodyMath.armRotation(way, new Quaternionf()), reaching);
        Vector3f angles = BodyMath.modelAngles(turn, new Vector3f());
        part.xRot = angles.x;
        part.yRot = angles.y;
        part.zRot = angles.z - left * ARM_ARC * Mth.sin(reaching * Mth.PI);
        float longest = Mth.lerp(Mth.clamp(now[STEP], 0.0F, 1.0F), OWN_LENGTH, LONGEST);
        part.yScale = Mth.lerp(reaching, 1.0F, BodyMath.softStretch(far / BodyMath.ARM_LENGTH, SHORTEST, longest));
        palm = BodyMath.armDirection(part.xRot, part.yRot, part.zRot, new Vector3f()).mul(BodyMath.ARM_LENGTH * part.yScale).add(joint);
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    /** Moves a part as far as its place on the torso moved from its own, {@code (restX, restY, 0)}. */
    private static void shift(ModelPart part, Vector3f place, float restX, float restY) {
        part.x += place.x - restX;
        part.y += place.y - restY;
        part.z += place.z;
    }

    static float yaw(AbstractClientPlayer player, float partialTick) {
        return Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
    }

    private Vector3f toBody(Vec3 world, float partialTick) {
        Vec3 from = world.subtract(player.getPosition(partialTick)).subtract(step(partialTick));
        float yaw = yaw(player, partialTick);
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        return new Vector3f((float) (from.x * cos + from.z * sin), (float) from.y, (float) (-from.x * sin + from.z * cos))
                .div(BodyMath.PIXEL);
    }

    private Vec3 fromBody(Vector3f body, float partialTick) {
        float yaw = yaw(player, partialTick);
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        return player.getPosition(partialTick).add(step(partialTick)).add((body.x * cos - body.z * sin) * BodyMath.PIXEL, body.y * BodyMath.PIXEL,
                (body.x * sin + body.z * cos) * BodyMath.PIXEL);
    }
}
