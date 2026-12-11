package com.pockyl.diegesis.impl.body;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The geometry of the player model at a station, free of the game: where the shoulders are for a lean of the torso, how far the
 * torso must lean for a hand to get somewhere, which way the arm points and how long it gets.
 *
 * <p>Body space: pixels of the model, origin at the feet, {@code x} to the model's left, {@code y} up, {@code z} forward. The
 * game's model space is the same turned half round about {@code x} ({@code y} down from 24 pixels up, {@code z} back).
 */
public final class BodyMath {
    /** One model pixel in blocks: the player's model is drawn at 15/16 of its size. */
    public static final float PIXEL = 0.9375F / 16.0F;
    /** The hips, pixels above the feet: the torso leans about them. */
    public static final float HIP_HEIGHT = 12.0F;
    /** The shoulder joints above the hips, and the neck. */
    public static final float SHOULDER_RISE = 10.0F;
    public static final float NECK_RISE = 12.0F;
    /** The shoulder joints out from the spine. */
    public static final float SHOULDER_SIDE = 5.0F;
    /** The arm's middle line out from its joint. */
    public static final float ARM_AXIS = 1.0F;
    /** From the shoulder joint down to the palm. */
    public static final float ARM_LENGTH = 9.5F;
    /** The eyes above the neck. */
    public static final float EYE_RISE = 4.0F;
    /** The most the torso leans back from a thing too near. */
    private static final float LEAN_BACK = (float) Math.toRadians(8.0);
    private static final Vector3fc DOWN = new Vector3f(0.0F, 1.0F, 0.0F);
    /** How many heights off the ground and how many leans forward a reach is tried at. */
    private static final int RISE_STEPS = 8;
    private static final int LEAN_STEPS = 6;
    /**
     * What a reach costs, per pixel: of arm through a solid thing, of arm stretched past its own length, of arm asked past its
     * longest or under its shortest, of height off the ground. Rising and a longer arm are cheap, a bent back is dear: the
     * body stays upright and goes up to its work before it stoops into it.
     */
    private static final float COST_INSIDE = 3.0F;
    private static final float COST_STRETCH = 0.5F;
    private static final float COST_OUT_OF_REACH = 4.0F;
    private static final float COST_SHORT = 0.5F;
    private static final float COST_RISE = 0.25F;
    /**
     * And per pixel the hand is held above its shoulder, and per pixel the arm comes nearer to the middle of the head than
     * {@link #HEAD_CLEAR}: an arm held up covers the face from most sides, so the body goes up to a high thing instead.
     */
    private static final float COST_RAISED = 0.6F;
    private static final float COST_HEAD = 3.0F;
    /** The middle of the head above the neck, and how near to it (pixels) the middle line of an arm may pass. */
    public static final float HEAD_RISE = 4.0F;
    public static final float HEAD_CLEAR = 7.0F;
    /** And per radian the torso leans from its pose. */
    private static final float COST_LEAN = 16.0F;
    /**
     * The end of the arm that may be inside a solid thing: what is within this many pixels of the hand, measured level. An arm
     * coming down steeply into a pot has only that end below the rim; one coming in level has much more, through the wall.
     */
    private static final float HAND_ROOM = 3.5F;
    /** A reach that needs the body less high than it stands brings it down only after this long (seconds). */
    public static final float RISE_HOLDS = 1.5F;
    /** How far (pixels) from its work a body may stand and still get its hand to it by leaning, with no place of its own there. */
    public static final float NEAR = 22.0F;
    /** How much of the arm's length the work may be above the risen shoulders, and how far (pixels) a bow brings them down. */
    private static final float REACH_ABOVE = 0.5F;
    private static final float REACH_BELOW = 8.0F;
    /** Work no lower than this (pixels under the feet) is on the ground the body stands on: it gets down to that. */
    private static final float ON_THE_GROUND = 2.0F;
    /** A reach that asks for less height than this (pixels) leaves the body on the ground: nobody fetches a stool for it. */
    public static final float RISE_LEAST = 2.6F;
    /** Work lower than this (pixels above the ground the body stands on, its hips) never brings the body up. */
    public static final float RISE_OVER = HIP_HEIGHT;

    private BodyMath() {
    }

    /**
     * The torso's turn in body space for a lean forward, a turn to the right and a tilt to the right (radians), in the order
     * the model's parts turn: lean, then turn, then tilt.
     */
    public static Matrix3f torso(float lean, float twist, float tilt, Matrix3f dest) {
        return dest.identity().rotateZ(tilt).rotateY(-twist).rotateX(lean);
    }

    /** A point of the torso, given from the hips ({@code x} left, {@code y} up), in body space. */
    public static Vector3f onTorso(Matrix3f torso, Vector3fc hip, float x, float y, Vector3f dest) {
        return torso.transform(dest.set(x, y, 0.0F)).add(hip);
    }

    /** The middle line of the arm at the shoulder: {@code side} 1 for the left arm, -1 for the right. */
    public static Vector3f shoulder(Matrix3f torso, Vector3fc hip, int side, Vector3f dest) {
        return onTorso(torso, hip, side * (SHOULDER_SIDE + ARM_AXIS), SHOULDER_RISE, dest);
    }

    /**
     * How the torso and one arm get a hand to {@code hand}: the torso leans from {@code baseLean} only as far as the arm, at its
     * own length, needs, and turns part of the way towards a thing to the side; the arm makes up the rest by its length.
     *
     * @param hand       where the palm should be, body space
     * @param side       1 for the left arm, -1 for the right
     * @param hip        the hips, body space
     * @param baseLean   the lean of the pose, radians
     * @param baseTwist  the turn of the pose, radians
     * @param tilt       the tilt of the pose, radians
     * @param maxLean    the most the torso leans forward, radians
     * @param maxTwist   the most it turns, radians
     * @param minStretch the shortest the arm gets, 1 being its own length
     * @param maxStretch the longest it gets
     */
    public static Reach solve(Vector3fc hand, int side, Vector3fc hip, float baseLean, float baseTwist, float tilt, float maxLean,
            float maxTwist, float minStretch, float maxStretch, Reach out) {
        Matrix3f torso = new Matrix3f();
        Vector3f shoulder = new Vector3f();
        // Upright first: how much the reach asks of the torso at all.
        shoulder(torso(baseLean, baseTwist, tilt, torso), hip, side, shoulder);
        float upright = shoulder.distance(hand);
        float need = smoothstep(0.7F * ARM_LENGTH, 1.3F * ARM_LENGTH, upright);
        float azimuth = (float) Math.atan2(-(hand.x() - shoulder.x), Math.max(hand.z() - hip.z(), 1.0F));
        float twist = baseTwist + clamp(azimuth * 0.5F * need, -maxTwist, maxTwist);
        float lean = baseLean;
        float far = Math.max(maxLean, baseLean);
        if (upright > ARM_LENGTH) {
            float atFar = shoulder(torso(far, twist, tilt, torso), hip, side, shoulder).distance(hand);
            float atBase = shoulder(torso(baseLean, twist, tilt, torso), hip, side, shoulder).distance(hand);
            if (atFar >= atBase) {
                // Leaning takes the shoulder no nearer (a thing overhead or behind): the arm does it alone.
                lean = baseLean;
            } else if (atFar > ARM_LENGTH) {
                lean = far;
            } else {
                float low = baseLean;
                float high = far;
                for (int i = 0; i < 16; i++) {
                    float mid = (low + high) * 0.5F;
                    if (shoulder(torso(mid, twist, tilt, torso), hip, side, shoulder).distance(hand) > ARM_LENGTH) {
                        low = mid;
                    } else {
                        high = mid;
                    }
                }
                lean = high;
            }
        } else if (upright < minStretch * ARM_LENGTH) {
            // Too near for the shortest arm: back a little, so the hand does not go through the thing.
            lean = baseLean - Math.min(LEAN_BACK, (minStretch * ARM_LENGTH - upright) / ARM_LENGTH);
        }
        out.lean = lean;
        out.twist = twist;
        aim(hand, side, hip, lean, twist, tilt, minStretch, maxStretch, out);
        return out;
    }

    /**
     * A reach for a body that may also rise off the ground, as on tiptoe, and that keeps its arm out of solid things: of the
     * heights up to {@code maxRise} and the leans up to {@code maxLean} it takes the pair that costs least in arm through
     * {@code obstacle}, arm longer or shorter than its own, height risen and back bent. It rises and lengthens the arm before
     * it stoops. Only the hand's end of the arm may be in a solid thing (a hand in a pot): the arm then comes down into it
     * from above instead of through its wall.
     *
     * @param hip      the hips with the feet on the ground, body space
     * @param maxRise  the most (pixels) the whole body rises
     * @param obstacle the solid things around, or null for none
     */
    public static Reach solve(Vector3fc hand, int side, Vector3fc hip, float baseLean, float baseTwist, float tilt, float maxLean,
            float maxTwist, float minStretch, float maxStretch, float maxRise, Obstacle obstacle, Reach out) {
        Vector3f lifted = new Vector3f();
        Reach trial = new Reach();
        Vector3f wrist = new Vector3f();
        Matrix3f torso = new Matrix3f();
        Vector3f head = new Vector3f();
        // The turn towards a thing to the side, as the plain reach has it.
        shoulder(torso(baseLean, baseTwist, tilt, new Matrix3f()), hip, side, trial.shoulder);
        float need = smoothstep(0.7F * ARM_LENGTH, 1.3F * ARM_LENGTH, trial.shoulder.distance(hand));
        float azimuth = (float) Math.atan2(-(hand.x() - trial.shoulder.x), Math.max(hand.z() - hip.z(), 1.0F));
        float twist = baseTwist + clamp(azimuth * 0.5F * need, -maxTwist, maxTwist);
        float far = Math.max(maxLean, baseLean);
        int rises = maxRise > 0.01F ? RISE_STEPS : 0;
        int leans = far - baseLean > 1.0e-3F ? LEAN_STEPS : 0;
        float best = Float.MAX_VALUE;
        for (int r = 0; r <= rises; r++) {
            float rise = rises == 0 ? 0.0F : maxRise * r / rises;
            lifted.set(hip).add(0.0F, rise, 0.0F);
            // The pose's own lean first, then forward step by step, then back a little from a thing too near.
            for (int l = 0; l <= leans + 2; l++) {
                float lean = l <= leans ? (leans == 0 ? baseLean : baseLean + (far - baseLean) * l / leans)
                        : baseLean - LEAN_BACK * (l - leans) * 0.5F;
                aim(hand, side, lifted, lean, twist, tilt, minStretch, maxStretch, trial);
                float cost = COST_RISE * rise + COST_LEAN * Math.abs(lean - baseLean)
                        + COST_STRETCH * Math.max(0.0F, Math.min(trial.raw, maxStretch) - 1.0F) * ARM_LENGTH
                        + COST_OUT_OF_REACH * Math.max(0.0F, trial.raw - maxStretch) * ARM_LENGTH
                        + COST_SHORT * Math.max(0.0F, minStretch - trial.raw) * ARM_LENGTH;
                onTorso(torso(lean, twist, tilt, torso), lifted, 0.0F, NECK_RISE + HEAD_RISE, head);
                cost += COST_RAISED * Math.max(0.0F, hand.y() - trial.shoulder.y)
                        + COST_HEAD * Math.max(0.0F, HEAD_CLEAR - fromLine(head, trial.shoulder, hand));
                if (obstacle != null) {
                    cost += COST_INSIDE * obstacle.inside(trial.shoulder, wrist(trial.shoulder, hand, wrist));
                }
                if (cost < best - 1.0e-3F) {
                    best = cost;
                    out.lean = lean;
                    out.twist = twist;
                    out.rise = rise;
                    out.shoulder.set(trial.shoulder);
                    out.direction.set(trial.direction);
                    out.stretch = trial.stretch;
                    out.raw = trial.raw;
                    out.reached = trial.reached;
                }
            }
        }
        return out;
    }

    /** How far (pixels) a tool held in the fist reaches before the hand, at the game's own size. */
    public static final float TOOL_LENGTH = 11.0F;
    private static final float TOOL_STEP = 4.0F;
    /** How far (degrees) below level a tool points as a hanging arm holds it, before any tilt (seen in a client). */
    public static final float TOOL_HANGS = 20.0F;


    /**
     * How far (degrees) the tip of a tool in the hand at {@code palm} is tipped down: as far as {@code wanted}, or as much
     * less as keeps the tool, {@code length} pixels long before the hand, out of the solid things round it; never up past
     * level for that: a blade whose hand is down on the board lies on it.
     */
    public static float toolPitch(float wanted, Vector3fc palm, float length, Obstacle obstacle) {
        if (obstacle == null) {
            return wanted;
        }
        Vector3f tip = new Vector3f();
        for (float pitch = wanted; pitch > -TOOL_HANGS; pitch -= TOOL_STEP) {
            float radians = (float) Math.toRadians(pitch + TOOL_HANGS);
            tip.set(palm).add(0.0F, -(float) Math.sin(radians) * length, (float) Math.cos(radians) * length);
            if (obstacle.inside(palm, tip) < 0.25F) {
                return pitch;
            }
        }
        return Math.min(wanted, -TOOL_HANGS);
    }

    /** How far {@code point} is from the stretch between {@code from} and {@code to}. */
    public static float fromLine(Vector3fc point, Vector3fc from, Vector3fc to) {
        float dx = to.x() - from.x();
        float dy = to.y() - from.y();
        float dz = to.z() - from.z();
        float length = dx * dx + dy * dy + dz * dz;
        float t = length < 1.0e-6F ? 0.0F
                : clamp(((point.x() - from.x()) * dx + (point.y() - from.y()) * dy + (point.z() - from.z()) * dz) / length, 0.0F, 1.0F);
        float x = from.x() + dx * t - point.x();
        float y = from.y() + dy * t - point.y();
        float z = from.z() + dz * t - point.z();
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /**
     * {@code hand} moved out of the room round the head at {@code head}: no nearer to its middle than {@code room} pixels,
     * pushed the way it already lies from it, forward and down where it is in the very middle.
     */
    public static Vector3f clearOfHead(Vector3f hand, Vector3fc head, float room) {
        float dx = hand.x - head.x();
        float dy = hand.y - head.y();
        float dz = hand.z - head.z();
        float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance >= room) {
            return hand;
        }
        if (distance < 0.5F) {
            return hand.set(head.x(), head.y() - room * 0.6F, head.z() + room * 0.8F);
        }
        float out = room / distance;
        return hand.set(head.x() + dx * out, head.y() + dy * out, head.z() + dz * out);
    }

    /**
     * The point of the arm from {@code shoulder} to {@code hand} that is {@link #HAND_ROOM} pixels from the hand, measured
     * level: from the shoulder to there the arm should be clear of solid things.
     */
    public static Vector3f wrist(Vector3fc shoulder, Vector3fc hand, Vector3f dest) {
        float dx = shoulder.x() - hand.x();
        float dz = shoulder.z() - hand.z();
        float level = (float) Math.sqrt(dx * dx + dz * dz);
        float share = level <= HAND_ROOM ? 1.0F : HAND_ROOM / level;
        return dest.set(hand).lerp(shoulder, share);
    }

    /**
     * How much (same units as the points) of the way from {@code from} to {@code to} is inside the box
     * {@code [minX, maxX] x [minY, maxY] x [minZ, maxZ]}.
     */
    public static float insideBox(double fromX, double fromY, double fromZ, double toX, double toY, double toZ, double minX,
            double minY, double minZ, double maxX, double maxY, double maxZ) {
        double enter = 0.0;
        double leave = 1.0;
        double[] from = {fromX, fromY, fromZ};
        double[] step = {toX - fromX, toY - fromY, toZ - fromZ};
        double[] min = {minX, minY, minZ};
        double[] max = {maxX, maxY, maxZ};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(step[axis]) < 1.0e-9) {
                if (from[axis] < min[axis] || from[axis] > max[axis]) {
                    return 0.0F;
                }
                continue;
            }
            double a = (min[axis] - from[axis]) / step[axis];
            double b = (max[axis] - from[axis]) / step[axis];
            enter = Math.max(enter, Math.min(a, b));
            leave = Math.min(leave, Math.max(a, b));
            if (leave <= enter) {
                return 0.0F;
            }
        }
        return (float) ((leave - enter) * Math.sqrt(step[0] * step[0] + step[1] * step[1] + step[2] * step[2]));
    }

    /** The arm of {@code side} from a torso already leant and turned: its shoulder, its direction and its length. */
    public static Reach aim(Vector3fc hand, int side, Vector3fc hip, float lean, float twist, float tilt, float minStretch,
            float maxStretch, Reach out) {
        shoulder(torso(lean, twist, tilt, new Matrix3f()), hip, side, out.shoulder);
        out.direction.set(hand).sub(out.shoulder);
        float distance = out.direction.length();
        if (distance < 1.0e-4F) {
            out.direction.set(0.0F, -1.0F, 0.0F);
            distance = 0.0F;
        } else {
            out.direction.div(distance);
        }
        float raw = distance / ARM_LENGTH;
        out.raw = raw;
        out.stretch = softStretch(raw, minStretch, maxStretch);
        out.reached = raw <= maxStretch + 0.02F;
        return out;
    }

    /**
     * The arm's length for a wanted one: its own near 1, and towards the ends less and less of what is asked, so it never snaps
     * onto its limit.
     */
    public static float softStretch(float raw, float min, float max) {
        if (raw >= 1.0F) {
            float room = max - 1.0F;
            return room <= 1.0e-4F ? 1.0F : 1.0F + room * (float) Math.tanh((raw - 1.0F) / room);
        }
        float room = 1.0F - min;
        return room <= 1.0e-4F ? 1.0F : 1.0F - room * (float) Math.tanh((1.0F - raw) / room);
    }

    /**
     * The model's own angles (radians, as the game's model parts take them) for a part turned by {@code rotation} in model
     * space.
     */
    public static Vector3f modelAngles(Quaternionf rotation, Vector3f dest) {
        float x = rotation.x;
        float y = rotation.y;
        float z = rotation.z;
        float w = rotation.w;
        float sinY = clamp(2.0F * (w * y - z * x), -1.0F, 1.0F);
        return dest.set((float) Math.atan2(2.0F * (w * x + y * z), 1.0F - 2.0F * (x * x + y * y)), (float) Math.asin(sinY),
                (float) Math.atan2(2.0F * (w * z + x * y), 1.0F - 2.0F * (y * y + z * z)));
    }

    /** The turn in model space of a part with the model's own angles (radians). */
    public static Quaternionf modelRotation(float xRot, float yRot, float zRot, Quaternionf dest) {
        return dest.rotationZYX(zRot, yRot, xRot);
    }

    /** The turn in model space of an arm that points along {@code direction} (body space), with no turn about itself. */
    public static Quaternionf armRotation(Vector3fc direction, Quaternionf dest) {
        return dest.rotationTo(DOWN.x(), DOWN.y(), DOWN.z(), direction.x(), -direction.y(), -direction.z());
    }

    /** Which way (body space) an arm with the model's own angles points. */
    public static Vector3f armDirection(float xRot, float yRot, float zRot, Vector3f dest) {
        modelRotation(xRot, yRot, zRot, new Quaternionf()).transform(dest.set(DOWN));
        return dest.set(dest.x, -dest.y, -dest.z);
    }

    /**
     * The model's own angles of an arm held at a pose's {@code [raise, out, twist]} degrees: raised forward, spread away from
     * the body, turned about itself. {@code side} 1 for the left arm, -1 for the right.
     */
    public static Vector3f poseArm(Vector3fc degrees, int side, Vector3f dest) {
        return dest.set((float) -Math.toRadians(degrees.x()), (float) (-side * Math.toRadians(degrees.z())),
                (float) (-side * Math.toRadians(degrees.y())));
    }

    /**
     * How near (pixels) the middle line of an arm may come to the torso and the head: half its thickness, less what reads as a
     * touch (hands behind the back, a sleeve against the side).
     */
    public static final float ARM_ROOM = 1.5F;
    /** From how far down the arm (pixels from its pivot) it is kept clear: above, it is the shoulder, which always touches. */
    private static final float CLEAR_FROM = 4.0F;
    private static final int CLEAR_POINTS = 5;
    /** How far (radians) an arm turns at a time to come clear, and how many times at most. */
    private static final float CLEAR_STEP = (float) Math.toRadians(3.0);
    private static final int CLEAR_STEPS = 40;
    /** Halvings of the last step that find the edge of the body (3 degrees down to about a tenth of one). */
    private static final int CLEAR_REFINE = 5;
    /** The torso's and the head's boxes about their pivots, model space (pixels, {@code y} down, {@code z} back). */
    private static final float[] TORSO_BOX = {-4.0F, 0.0F, -2.0F, 4.0F, 12.0F, 2.0F};
    private static final float[] HEAD_BOX = {-4.0F, -8.0F, -4.0F, 4.0F, 0.0F, 4.0F};

    /**
     * Turns an arm out of the torso and the head, where a pose, a reach or a swing would put it through them. The model's parts
     * as the game places them (model space): the arm turned by {@code arm} at {@code pivot}, the torso by {@code torso} at
     * {@code torsoAt}, the head by {@code head} at {@code headAt}. The middle line of the arm, from below the shoulder to
     * {@code length} pixels down it, is kept {@link #ARM_ROOM} out of both boxes: the arm turns about its shoulder a little at a
     * time, the deepest point of it moved out the shortest way round (forward or back, out to its own side, up over the head),
     * never through to the other side. Hands together before the chest stay together, a little further forward; arms over
     * the head go up beside it.
     *
     * @param side 1 for the left arm, -1 for the right
     * @return whether the arm had to turn
     */
    public static boolean clearArm(Quaternionf arm, Vector3fc pivot, int side, float length, Quaternionf torso, Vector3fc torsoAt,
            Quaternionf head, Vector3fc headAt) {
        Quaternionf torsoBack = new Quaternionf(torso).conjugate();
        Quaternionf headBack = new Quaternionf(head).conjugate();
        Vector3f deepestPoint = new Vector3f();
        Vector3f deepestOut = new Vector3f();
        Vector3f axis = new Vector3f();
        Quaternionf step = new Quaternionf();
        Quaternionf before = new Quaternionf();
        Quaternionf trial = new Quaternionf();
        boolean moved = false;
        for (int turn = 0; turn < CLEAR_STEPS; turn++) {
            if (depth(arm, pivot, side, length, torso, torsoAt, torsoBack, head, headAt, headBack, deepestPoint, deepestOut) <= 0.0F) {
                if (moved) {
                    // Back from the whole last step to just out of the body: the arm ends on the edge wherever it came in, not
                    // up to a step further out, so a slowly moving arm slides along the body instead of jumping step by step.
                    float in = 0.0F;
                    float out = CLEAR_STEP;
                    for (int i = 0; i < CLEAR_REFINE; i++) {
                        float middle = (in + out) * 0.5F;
                        trial.set(before).premul(step.fromAxisAngleRad(axis, middle));
                        if (depth(trial, pivot, side, length, torso, torsoAt, torsoBack, head, headAt, headBack, deepestPoint,
                                deepestOut) > 0.0F) {
                            in = middle;
                        } else {
                            out = middle;
                        }
                    }
                    arm.set(before).premul(step.fromAxisAngleRad(axis, out));
                }
                return moved;
            }
            // Turn about the shoulder so that the deepest point goes the way out.
            deepestPoint.sub(pivot).cross(deepestOut, axis);
            if (axis.lengthSquared() < 1.0e-8F) {
                arm.transform(axis.set(0.0F, 1.0F, 0.0F)).cross(side, 0.0F, 0.0F);
                if (axis.lengthSquared() < 1.0e-8F) {
                    return moved;
                }
            }
            axis.normalize();
            before.set(arm);
            arm.premul(step.fromAxisAngleRad(axis, CLEAR_STEP));
            moved = true;
        }
        return moved;
    }

    /**
     * How deep (pixels) the deepest of the arm's points is in the torso or the head, 0 when it is clear; {@code deepestPoint}
     * gets that point (model space) and {@code deepestOut} the way out of it.
     */
    private static float depth(Quaternionf arm, Vector3fc pivot, int side, float length, Quaternionf torso, Vector3fc torsoAt,
            Quaternionf torsoBack, Quaternionf head, Vector3fc headAt, Quaternionf headBack, Vector3f deepestPoint,
            Vector3f deepestOut) {
        Vector3f point = new Vector3f();
        Vector3f local = new Vector3f();
        Vector3f out = new Vector3f();
        float deepest = 0.0F;
        for (int i = 0; i < CLEAR_POINTS; i++) {
            float along = CLEAR_FROM + (length - CLEAR_FROM) * i / (CLEAR_POINTS - 1);
            arm.transform(point.set(side * ARM_AXIS, along, 0.0F)).add(pivot);
            float depth = exit(torsoBack.transform(local.set(point).sub(torsoAt)), TORSO_BOX, side, false, out);
            if (depth > deepest) {
                deepest = depth;
                deepestPoint.set(point);
                torso.transform(deepestOut.set(out));
            }
            depth = exit(headBack.transform(local.set(point).sub(headAt)), HEAD_BOX, side, true, out);
            if (depth > deepest) {
                deepest = depth;
                deepestPoint.set(point);
                head.transform(deepestOut.set(out));
            }
        }
        return deepest;
    }

    /**
     * How deep (pixels) {@code local}, a point of the arm's middle line about a box's pivot, is in that box grown by
     * {@link #ARM_ROOM}, 0 when it is out; {@code way} gets the way out the arm may take: out to its own {@code side}, forward,
     * back, and for the head up (not down, into the torso; never across to the other side). The nearest of them, blended with
     * any other about as near ({@link #EXIT_BLEND}): where two are near alike the way turns from one to the other, so an arm
     * sweeping past the corner goes round it instead of jumping from one face to the other.
     */
    private static float exit(Vector3fc local, float[] box, int side, boolean up, Vector3f way) {
        float minX = box[0] - ARM_ROOM;
        float minY = box[1] - ARM_ROOM;
        float minZ = box[2] - ARM_ROOM;
        float maxX = box[3] + ARM_ROOM;
        float maxY = box[4] + ARM_ROOM;
        float maxZ = box[5] + ARM_ROOM;
        if (local.x() <= minX || local.x() >= maxX || local.y() <= minY || local.y() >= maxY || local.z() <= minZ
                || local.z() >= maxZ) {
            return 0.0F;
        }
        float out = side > 0 ? maxX - local.x() : local.x() - minX;
        float forward = local.z() - minZ;
        float back = maxZ - local.z();
        float over = up ? local.y() - minY : Float.MAX_VALUE;
        float best = Math.min(Math.min(out, forward), Math.min(back, over));
        float z = share(back, best) - share(forward, best);
        way.set(side * share(out, best), -share(over, best), z);
        if (way.lengthSquared() < 1.0e-6F) {
            // Forward and back alike, in the middle of a thin box: out to its side.
            way.set(side, 0.0F, 0.0F);
        }
        way.normalize();
        return Math.max(best, 1.0e-4F);
    }

    /** Pixels within which a farther way out of a box still shares in the way taken, more the nearer it is to the nearest. */
    private static final float EXIT_BLEND = 0.75F;

    private static float share(float distance, float best) {
        return Math.max(0.0F, 1.0F - (distance - best) / EXIT_BLEND);
    }

    /** A point of body space as the model's parts are placed: {@code y} down from 24 pixels up, {@code z} back. */
    public static Vector3f toModel(Vector3fc body, Vector3f dest) {
        return dest.set(body.x(), 24.0F - body.y(), -body.z());
    }

    /** Where the head must turn (radians: to the right, down) to look from {@code eyes} at {@code point}, both in body space. */
    public static float[] lookAt(Vector3fc eyes, Vector3fc point, float maxYaw, float maxPitch) {
        float dx = point.x() - eyes.x();
        float dy = point.y() - eyes.y();
        float dz = point.z() - eyes.z();
        float flat = (float) Math.sqrt(dx * dx + dz * dz);
        float yaw = flat < 1.0e-3F ? 0.0F : (float) Math.atan2(-dx, dz);
        float pitch = (float) Math.atan2(-dy, Math.max(flat, 1.0e-3F));
        return new float[] {clamp(yaw, -maxYaw, maxYaw), clamp(pitch, -maxPitch, maxPitch)};
    }

    public static float smoothstep(float from, float to, float value) {
        float t = clamp((value - from) / (to - from), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    public static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    /** The quickest (blocks a second each second) a walking model picks up and loses its pace. */
    public static final float WALK_ACCELERATION = 4.0F;
    /** How much quicker than its mean pace a walk eased by {@link #walkEase} is at its quickest. */
    public static final float WALK_PEAK = 1.875F;
    /** No walk, however short, is quicker than this (seconds): a step aside is still a step, not a jump. */
    public static final float WALK_LEAST = 0.45F;

    /**
     * How long (seconds) a walk of {@code length} blocks takes: it picks up its pace and loses it again no quicker than
     * {@link #WALK_ACCELERATION}, so a short way is walked slowly, and never goes quicker than {@code speed} blocks a
     * second on a long one.
     */
    public static float walkSeconds(float length, float speed) {
        float gentle = 2.0F * (float) Math.sqrt(Math.max(length, 0.0F) / WALK_ACCELERATION);
        return Math.max(WALK_LEAST, Math.max(gentle, WALK_PEAK * length / Math.max(speed, 0.1F)));
    }

    /** How far along a walk is at {@code t} of its time, 0 to 1: it sets off and arrives with no pace and no jolt. */
    public static float walkEase(float t) {
        float c = clamp(t, 0.0F, 1.0F);
        return c * c * c * (c * (c * 6.0F - 15.0F) + 10.0F);
    }

    /**
     * A number that follows its goal softly, as a critically damped spring: it sets off gently, however far the goal has
     * jumped, and settles without going past it or stopping short. Everything of a model that changes over time goes through
     * one of these, or through a spring of its own: nothing starts or stops at once.
     */
    public static final class Soft {
        private float value;
        private float velocity;
        private boolean set;

        /** Puts it at {@code to}, at rest. */
        public void snap(float to) {
            value = to;
            velocity = 0.0F;
            set = true;
        }

        public boolean isSet() {
            return set;
        }

        public float value() {
            return value;
        }

        /**
         * {@code dt} seconds on towards {@code goal}.
         *
         * @param frequency how quick it is: it has gone nine tenths of the way after about {@code 0.62 / frequency} seconds
         */
        public float update(float goal, float dt, float frequency) {
            if (!set) {
                snap(goal);
                return value;
            }
            float omega = (float) (2.0 * Math.PI) * frequency;
            float from = value - goal;
            float decay = (float) Math.exp(-omega * dt);
            float drift = (velocity + omega * from) * dt;
            value = goal + (from + drift) * decay;
            velocity = (velocity - omega * drift) * decay;
            return value;
        }

        /** As {@link #update} for an angle in degrees: the short way round. */
        public float updateDegrees(float goal, float dt, float frequency) {
            if (!set) {
                snap(goal);
                return value;
            }
            float turn = (goal - value) % 360.0F;
            if (turn >= 180.0F) {
                turn -= 360.0F;
            } else if (turn < -180.0F) {
                turn += 360.0F;
            }
            return update(value + turn, dt, frequency);
        }
    }

    /** One play of a gesture, 0 to 1 in time: out softly, a moment there, and back more slowly; no jolt at either end. */
    public static float strokeEnvelope(float t) {
        if (t <= 0.0F || t >= 1.0F) {
            return 0.0F;
        }
        return smoothstep(0.0F, 0.42F, t) * (1.0F - smoothstep(0.5F, 1.0F, t));
    }

    /**
     * Whether work at {@code height} (pixels above the body's feet) is neither too high nor too low for its arm: up to half an
     * arm over the shoulders of the body risen as far as it may, down to an arm under the shoulders of the body bowed, and
     * always down to the ground it stands on (a board laid on the floor).
     *
     * @param shoulder   the shoulders' height above the feet as the body holds itself (lower for one that sits)
     * @param maxStretch the longest the arm gets, 1 being its own length
     * @param maxRise    the most the body rises off the ground
     */
    public static boolean inReach(float height, float shoulder, float maxStretch, float maxRise) {
        float arm = ARM_LENGTH * maxStretch;
        return height <= shoulder + maxRise + arm * REACH_ABOVE && height >= Math.min(shoulder - arm - REACH_BELOW, -ON_THE_GROUND);
    }

    /**
     * How high a body that rose to its work stands. It goes up at once for a reach that asks for more and stays there: a
     * reach that asks for less brings it down only after it has asked so for {@link #RISE_HOLDS} seconds on end, and never
     * while the hand is {@code busy} with one action (a thing held, a gesture that lasts). A resting hand asks nothing, so
     * the body stays where its work put it instead of going down and up between two things. A height under
     * {@link #RISE_LEAST} is not taken at all.
     */
    public static final class Standing {
        private float height;
        private float lowerFor;

        /** One frame of a reach that asks for {@code need} pixels off the ground; returns the height to stand at. */
        public float reach(float need, boolean busy, float dt) {
            if (need < RISE_LEAST) {
                // Too little to stand on anything for: the arm makes it up.
                need = 0.0F;
            }
            if (need >= height) {
                height = need;
                lowerFor = 0.0F;
            } else if (busy) {
                lowerFor = 0.0F;
            } else {
                lowerFor += dt;
                if (lowerFor > RISE_HOLDS) {
                    height = need;
                    lowerFor = 0.0F;
                }
            }
            return height;
        }

        public float height() {
            return height;
        }

        /** Back on the ground: for a body that may not rise at all. */
        public void reset() {
            height = 0.0F;
            lowerFor = 0.0F;
        }
    }

    /** The solid things round a body: what a reach keeps the arm out of. */
    @FunctionalInterface
    public interface Obstacle {
        /** How many pixels of the straight way from {@code from} to {@code to} (body space) are inside solid things. */
        float inside(Vector3fc from, Vector3fc to);
    }

    /** How the torso and an arm reach: filled by {@link #solve} and {@link #aim}. */
    public static final class Reach {
        public float lean;
        public float twist;
        /** How far (pixels) the whole body rises off the ground. */
        public float rise;
        /** The middle line of the arm at the shoulder, body space. */
        public final Vector3f shoulder = new Vector3f();
        /** Which way the arm points, body space, length 1. */
        public final Vector3f direction = new Vector3f();
        /** The arm's length, 1 being its own. */
        public float stretch = 1.0F;
        /** The length the hand asks of the arm, before the limits. */
        public float raw = 1.0F;
        /** Whether the hand gets there, or only points. */
        public boolean reached;
    }
}
