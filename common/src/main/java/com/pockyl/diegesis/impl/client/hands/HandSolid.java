package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Solid hands: the hand drawn in VR stops on the surface of a block (a table's top, a furnace's front, a wall) instead of
 * sinking into it, and slides along it as the real hand moves under it; the real hand, deeper in, is drawn as a see-through
 * ghost where it really is ({@link HandGhost}), and meeting the surface is felt. Only the drawing moves: taking and laying go
 * by the real palm as before, so nothing inside a station gets harder to reach. At a station always; elsewhere only an empty
 * hand, so a tool swung at a block is drawn where it is, as Vivecraft's mining needs.
 *
 * <p>A vessel of the station worked at (a node with a tank, the cooking pot) is open at the top: a hand that comes down into
 * its opening goes in, its walls and floor hold it from inside, and the liquid in it is felt (and heard) as the palm goes
 * under and drawn through it.
 */
public final class HandSolid {
    /** How far off a surface the drawn palm stays, in blocks: the hand's own thickness. */
    private static final double MARGIN = 0.04;
    /** Deeper than this under the surface it rests on, the drawn hand gives up and goes with the real one (through a wall). */
    private static final double LET_GO_BEYOND = 0.6;
    /** A frame's answer is kept this long, in nanoseconds: the two eyes of a frame and every part drawn at the hand share it. */
    private static final long KEPT_FOR = 2_000_000L;
    /** Speed (blocks a tick) at which meeting a surface is felt in full. */
    private static final double BUMP_FULL = 0.15;
    /** How far over a vessel's opening the hand is still in it, in blocks: the rim. */
    private static final double RIM = 0.02;
    /** Speed (blocks a tick) at which a palm drawn through a liquid is felt in full; slower than this it is felt less. */
    private static final double THICK_FULL = 0.08;

    private static final Vec3[] DRAWN = new Vec3[InteractionHand.values().length];
    private static final Vec3[] REAL = new Vec3[InteractionHand.values().length];
    /** The face the drawn hand rests on while the real one is under it: its outward axis (0 x, 1 y, 2 z), side and plane. */
    private static final int[] AXIS = {-1, -1};
    private static final double[] SIDE = new double[InteractionHand.values().length];
    private static final double[] PLANE = new double[InteractionHand.values().length];
    /** Per hand: whether it went into a vessel's opening from above and is still in it, and whether the palm is under its liquid. */
    private static final boolean[] INSIDE = new boolean[InteractionHand.values().length];
    private static final boolean[] WET = new boolean[InteractionHand.values().length];
    /** Per hand: whether it is drawn off its real place by a display it is through, not by a block's surface. */
    private static final boolean[] ON_SCREEN = new boolean[InteractionHand.values().length];
    /** Where a mod put the drawn hand ({@code WorldHands.placeHand}), and in which frame. */
    private static final Vec3[] PLACED = new Vec3[InteractionHand.values().length];
    private static final long[] PLACED_IN = new long[InteractionHand.values().length];
    private static long frame;
    private static long computedAt;

    /** The inside of a vessel of the station, in the world, and the height of the liquid in it (its floor when empty). */
    private record Opening(AABB inner, double surface) {
    }

    private HandSolid() {
    }

    /** A new frame is drawn: once, before its first eye. */
    public static void nextFrame() {
        frame++;
    }

    /** The hand is drawn at {@code at} (world) in this frame, whatever is in its way. */
    public static void place(InteractionHand hand, Vec3 at) {
        PLACED[hand.ordinal()] = at;
        PLACED_IN[hand.ordinal()] = frame;
    }

    /** Where a mod put the hand for this frame, or null: it may have said so before the frame was counted. */
    private static Vec3 placed(InteractionHand hand) {
        return PLACED[hand.ordinal()] != null && frame - PLACED_IN[hand.ordinal()] <= 1 ? PLACED[hand.ordinal()] : null;
    }

    /** Where the hand is drawn minus where it really is, in blocks; zero when nothing is in its way. */
    public static Vec3 offset(InteractionHand hand) {
        Vec3 placed = placed(hand);
        HandPose pose = placed == null ? null : Hands.trackedPose(hand);
        if (pose != null) {
            return placed.subtract(pose.position());
        }
        return ownOffset(hand);
    }

    /** As {@link #offset}, wherever a mod places the hand. */
    static Vec3 ownOffset(InteractionHand hand) {
        update();
        Vec3 drawn = DRAWN[hand.ordinal()];
        Vec3 real = REAL[hand.ordinal()];
        return drawn == null || real == null ? Vec3.ZERO : drawn.subtract(real);
    }

    /**
     * How far the real hand is under the surface its drawn hand rests on, in blocks; 0 when it is not. Nor when it is through a
     * display or a mod put the drawn one elsewhere: its ghost would only stand before the picture.
     */
    public static double depth(InteractionHand hand) {
        update();
        if (ON_SCREEN[hand.ordinal()] || placed(hand) != null) {
            return 0.0;
        }
        Vec3 drawn = DRAWN[hand.ordinal()];
        Vec3 real = REAL[hand.ordinal()];
        return drawn == null || real == null ? 0.0 : drawn.distanceTo(real);
    }

    /** Where the hand is drawn, or null when it is not tracked. */
    public static Vec3 drawn(InteractionHand hand) {
        update();
        return DRAWN[hand.ordinal()];
    }

    private static void update() {
        long now = System.nanoTime();
        if (now - computedAt < KEPT_FOR) {
            return;
        }
        computedAt = now;
        Minecraft minecraft = Minecraft.getInstance();
        for (InteractionHand hand : InteractionHand.values()) {
            HandPose pose = Hands.pose(hand);
            if (pose == null || minecraft.level == null || minecraft.player == null || !applies(minecraft.player, hand)) {
                free(hand, pose == null ? null : pose.position());
                continue;
            }
            Vec3 atScreen = HandScreens.drawn(pose);
            if (atScreen != null) {
                free(hand, pose.position());
                DRAWN[hand.ordinal()] = atScreen;
                ON_SCREEN[hand.ordinal()] = true;
                continue;
            }
            follow(minecraft.level, hand, pose);
        }
    }

    /** At a station always; elsewhere only a hand that holds nothing (a tool goes into the block it mines). */
    private static boolean applies(LocalPlayer player, InteractionHand hand) {
        return HandsSession.station() != null || player.getItemInHand(hand).isEmpty();
    }

    private static void free(InteractionHand hand, Vec3 real) {
        int i = hand.ordinal();
        REAL[i] = real;
        DRAWN[i] = real;
        AXIS[i] = -1;
        INSIDE[i] = false;
        WET[i] = false;
        ON_SCREEN[i] = false;
    }

    private static void follow(Level level, InteractionHand hand, HandPose pose) {
        int i = hand.ordinal();
        ON_SCREEN[i] = false;
        Vec3 real = pose.position();
        Vec3 before = DRAWN[i];
        if (inVessel(hand, pose, before)) {
            return;
        }
        List<AABB> boxes = boxesAround(level, real);
        AABB in = containing(boxes, real);
        if (in == null || before == null) {
            free(hand, real);
            return;
        }
        boolean fresh = AXIS[i] < 0;
        if (fresh || (PLANE[i] - coordinate(real, AXIS[i])) * SIDE[i] < 0.0) {
            // Just come in, or gone over the face it rested on into another block: the face it came in through, from where
            // it was drawn last.
            AXIS[i] = -1;
            enteredFace(in, before, real, i);
            if (AXIS[i] < 0) {
                free(hand, real);
                return;
            }
            if (fresh) {
                Hands.feel(hand, HandFeel.BUMP, (float) Math.min(1.0, pose.velocity().length() / BUMP_FULL));
            }
        }
        double under = (PLANE[i] - coordinate(real, AXIS[i])) * SIDE[i];
        if (under > LET_GO_BEYOND) {
            free(hand, real);
            return;
        }
        Vec3 drawn = onPlane(real, AXIS[i], PLANE[i]);
        AABB still = containing(boxes, drawn);
        if (still != null) {
            // A corner or a step: out of that box too, the shortest way.
            drawn = shortestOut(still, drawn);
            if (containing(boxes, drawn) != null) {
                drawn = before;
            }
        }
        REAL[i] = real;
        DRAWN[i] = drawn;
    }

    /**
     * A hand in a vessel's opening: come down into it from over it (the drawn hand was over the opening, resting on the vessel's
     * top or in the air), the block's own boxes are not in its way; its walls keep the drawn hand in and its floor under it.
     * Out once the real hand is over the rim again, or far through a wall. False when the hand is not in one.
     */
    private static boolean inVessel(InteractionHand hand, HandPose pose, Vec3 before) {
        int i = hand.ordinal();
        Vec3 real = pose.position();
        Opening opening = opening(real, INSIDE[i] ? LET_GO_BEYOND : 0.0);
        boolean entering = !INSIDE[i] && opening != null && before != null && before.y > opening.inner().minY
                && within(opening.inner(), before, 0.0) && real.y < opening.inner().maxY + RIM;
        if (opening == null || real.y >= opening.inner().maxY + RIM || !INSIDE[i] && !entering) {
            if (INSIDE[i]) {
                free(hand, real);
            }
            return false;
        }
        AABB inner = opening.inner();
        double x = inner.getXsize() > 2.0 * MARGIN ? Math.max(inner.minX + MARGIN, Math.min(inner.maxX - MARGIN, real.x)) : inner.getCenter().x;
        double z = inner.getZsize() > 2.0 * MARGIN ? Math.max(inner.minZ + MARGIN, Math.min(inner.maxZ - MARGIN, real.z)) : inner.getCenter().z;
        Vec3 drawn = new Vec3(x, Math.max(real.y, inner.minY + MARGIN), z);
        INSIDE[i] = true;
        AXIS[i] = -1;
        REAL[i] = real;
        DRAWN[i] = drawn;
        // The liquid: going under is felt and heard once, drawn through it is felt the harder the faster.
        boolean wet = drawn.y < opening.surface() && opening.surface() > inner.minY + 0.01;
        double speed = pose.velocity().length();
        if (wet && !WET[i]) {
            Hands.feel(hand, HandFeel.THICK, (float) Math.max(0.5, Math.min(1.0, speed / BUMP_FULL)));
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level != null) {
                minecraft.level.playLocalSound(drawn.x, opening.surface(), drawn.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS,
                        (float) Math.max(0.08, Math.min(0.3, speed * 2.0)), 1.6F, false);
            }
        } else if (wet && speed > 0.01) {
            Hands.feel(hand, HandFeel.THICK, (float) Math.min(1.0, speed / THICK_FULL));
        }
        WET[i] = wet;
        return true;
    }

    /** The vessel of the station worked at whose inside the point is in (grown by {@code grown} round its walls), or null. */
    private static Opening opening(Vec3 point, double grown) {
        ClientStation station = HandsSession.stationAt(point);
        SceneInstance scene = station == null || !HandsSession.isAt(station) ? null : station.scene();
        if (scene == null) {
            return null;
        }
        for (NodeInstance node : scene.nodes()) {
            if (node.definition().tank().isEmpty() || !node.isVisible()) {
                continue;
            }
            Box box = node.definition().tank().get().inner();
            Vector3f a = node.matrix().transformPosition(new Vector3f(box.from()));
            Vector3f b = node.matrix().transformPosition(new Vector3f(box.to()));
            AABB inner = new AABB(station.toWorld(a.x, a.y, a.z), station.toWorld(b.x, b.y, b.z));
            // A tank's inside is where its liquid may stand; the opening goes up to the vessel's rim, the top of its block.
            double rim = rimOf(station, inner);
            double liquidTop = inner.maxY;
            inner = new AABB(inner.minX, inner.minY, inner.minZ, inner.maxX, Math.max(inner.maxY, rim), inner.maxZ);
            if (within(inner, point, grown) && point.y > inner.minY - LET_GO_BEYOND && point.y < inner.maxY + RIM + LET_GO_BEYOND) {
                double fraction = node.liquid() == null ? 0.0 : node.liquid().fraction();
                return new Opening(inner, inner.minY + (liquidTop - inner.minY) * fraction);
            }
        }
        return null;
    }

    /** The top of the station's block over the inside (its collision shape's), or the inside's own top when it has none. */
    private static double rimOf(ClientStation station, AABB inner) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return inner.maxY;
        }
        BlockPos pos = station.pos();
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos, CollisionContext.empty());
        double top = inner.maxY;
        for (AABB box : shape.toAabbs()) {
            AABB at = box.move(pos);
            if (at.maxX > inner.minX && at.minX < inner.maxX && at.maxZ > inner.minZ && at.minZ < inner.maxZ) {
                top = Math.max(top, at.maxY);
            }
        }
        return Math.min(top, inner.maxY + 0.5);
    }

    /** Whether the point is over or under the box, within {@code grown} round its sides. */
    private static boolean within(AABB box, Vec3 point, double grown) {
        return point.x > box.minX - grown && point.x < box.maxX + grown && point.z > box.minZ - grown && point.z < box.maxZ + grown;
    }

    /** The collision boxes of the blocks around a point, grown by the hand's thickness. */
    private static List<AABB> boxesAround(Level level, Vec3 point) {
        List<AABB> boxes = new ArrayList<>();
        BlockPos centre = BlockPos.containing(point);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    pos.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos, CollisionContext.empty());
                    if (shape.isEmpty()) {
                        continue;
                    }
                    for (AABB box : shape.toAabbs()) {
                        boxes.add(box.move(pos).inflate(MARGIN));
                    }
                }
            }
        }
        return boxes;
    }

    private static AABB containing(List<AABB> boxes, Vec3 point) {
        for (AABB box : boxes) {
            if (box.contains(point)) {
                return box;
            }
        }
        return null;
    }

    /** Sets the face of {@code box} the hand came in through on its way from {@code from} to {@code to}. */
    private static void enteredFace(AABB box, Vec3 from, Vec3 to, int i) {
        double[] min = {box.minX, box.minY, box.minZ};
        double[] max = {box.maxX, box.maxY, box.maxZ};
        double latest = -1.0;
        for (int axis = 0; axis < 3; axis++) {
            double a = coordinate(from, axis);
            double b = coordinate(to, axis);
            double way = b - a;
            if (Math.abs(way) < 1.0e-9) {
                continue;
            }
            // The slab method: the face crossed last is the one it came in through.
            if (a >= max[axis] && way < 0.0 || a <= min[axis] && way > 0.0) {
                double plane = way < 0.0 ? max[axis] : min[axis];
                double t = (plane - a) / way;
                if (t > latest) {
                    latest = t;
                    AXIS[i] = axis;
                    SIDE[i] = way < 0.0 ? 1.0 : -1.0;
                    PLANE[i] = plane;
                }
            }
        }
        if (latest < 0.0) {
            // It was in already (the block came onto it): out the shortest way.
            Vec3 out = shortestOut(box, to);
            for (int axis = 0; axis < 3; axis++) {
                double moved = coordinate(out, axis) - coordinate(to, axis);
                if (Math.abs(moved) > 1.0e-9) {
                    AXIS[i] = axis;
                    SIDE[i] = Math.signum(moved);
                    PLANE[i] = coordinate(out, axis);
                }
            }
        }
    }

    /** The point moved out of the box through its nearest face. */
    private static Vec3 shortestOut(AABB box, Vec3 point) {
        double[] out = {box.maxX - point.x, point.x - box.minX, box.maxY - point.y, point.y - box.minY, box.maxZ - point.z, point.z - box.minZ};
        int best = 0;
        for (int face = 1; face < out.length; face++) {
            if (out[face] < out[best]) {
                best = face;
            }
        }
        int axis = best / 2;
        double plane = best % 2 == 0 ? (axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ)
                : (axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ);
        return onPlane(point, axis, plane);
    }

    private static double coordinate(Vec3 point, int axis) {
        return axis == 0 ? point.x : axis == 1 ? point.y : point.z;
    }

    private static Vec3 onPlane(Vec3 point, int axis, double plane) {
        return new Vec3(axis == 0 ? plane : point.x, axis == 1 ? plane : point.y, axis == 2 ? plane : point.z);
    }
}
