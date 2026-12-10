package com.pockyl.diegesis.impl.body;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The way the model of a player walks to its place at a station: over ground it could stand on, with room for its body,
 * straight where that is free and round a corner of the station's block where it is not (a player who stands beside or
 * behind the block, a post in the way). Read from the blocks alone, so every client finds the same way in the same world.
 */
public final class StandWay {
    /**
     * Half of what the model needs to pass and to stand, and its height. Narrower than the player's own box: only a drawing
     * walks here, and it stands as near to the station as its torso allows, nearer than a player could.
     */
    public static final double HALF_WIDTH = 0.2;
    public static final double HEIGHT = 1.8;
    /** How far the ground may step up or down between two samples of the way, as the player's own step. */
    private static final double STEP_UP = 0.6;
    private static final double STEP_DOWN = 1.0;
    private static final double SAMPLE = 0.4;
    /** How far (blocks) out from the block's sides the model passes its corners. */
    private static final double ROUND = 0.45;
    private static final int[][] CORNERS = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

    private StandWay() {
    }

    /**
     * A way: the points after its start, the last of them the place to stand at, each with the height of the ground there;
     * and how long it is, level.
     */
    public record Way(List<Vec3> points, double length) {
        public Vec3 end() {
            return points.get(points.size() - 1);
        }

        /** The corners on the way, without its end. */
        public List<Vec3> corners() {
            return points.subList(0, points.size() - 1);
        }
    }

    /**
     * The shortest way from {@code from} to the place at {@code toX, toZ} that is no longer than {@code most} blocks:
     * straight, else round one or two corners of the block whose middle is {@code centre}. Null when there is none.
     */
    @Nullable
    public static Way find(Level level, @Nullable Entity walker, Vec3 from, double toX, double toZ, Vec3 centre, double most) {
        List<double[][]> routes = new ArrayList<>();
        routes.add(new double[0][]);
        double out = 0.5 + ROUND;
        for (int i = 0; i < CORNERS.length; i++) {
            double[] corner = {centre.x + CORNERS[i][0] * out, centre.z + CORNERS[i][1] * out};
            routes.add(new double[][] {corner});
            for (int step = -1; step <= 1; step += 2) {
                int[] next = CORNERS[(i + step + CORNERS.length) % CORNERS.length];
                routes.add(new double[][] {corner, {centre.x + next[0] * out, centre.z + next[1] * out}});
            }
        }
        routes.sort(Comparator.comparingDouble(route -> length(from, route, toX, toZ)));
        for (double[][] route : routes) {
            double length = length(from, route, toX, toZ);
            if (length > most) {
                return null;
            }
            List<Vec3> points = new ArrayList<>(route.length + 1);
            Vec3 at = from;
            for (int leg = 0; leg <= route.length && at != null; leg++) {
                at = leg < route.length ? straight(level, walker, at, route[leg][0], route[leg][1]) : straight(level, walker, at, toX, toZ);
                if (at != null) {
                    points.add(at);
                }
            }
            if (at != null) {
                return new Way(List.copyOf(points), length);
            }
        }
        return null;
    }

    private static double length(Vec3 from, double[][] route, double toX, double toZ) {
        double length = 0.0;
        double x = from.x;
        double z = from.z;
        for (double[] corner : route) {
            length += Math.hypot(corner[0] - x, corner[1] - z);
            x = corner[0];
            z = corner[1];
        }
        return length + Math.hypot(toX - x, toZ - z);
    }

    /**
     * The straight way from {@code from} to {@code toX, toZ}, sample by sample: ground under every step, room for the body
     * over it. Returns its end with the height of the ground there, or null when it cannot be walked.
     */
    @Nullable
    public static Vec3 straight(Level level, @Nullable Entity walker, Vec3 from, double toX, double toZ) {
        double dx = toX - from.x;
        double dz = toZ - from.z;
        double y = from.y;
        int steps = Math.max(1, (int) Math.ceil(Math.sqrt(dx * dx + dz * dz) / SAMPLE));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            double x = from.x + dx * t;
            double z = from.z + dz * t;
            double ground = groundAt(level, walker, x, z, y);
            if (Double.isNaN(ground) || !level.noCollision(walker, body(x, ground, z))) {
                return null;
            }
            y = ground;
        }
        return new Vec3(toX, y, toZ);
    }

    /**
     * {@code from} set down on the ground under it, no further than {@code most} blocks down: where a player who is in
     * the air (a jump, a flight just over the floor) would stand. {@code from} itself where nothing is under it.
     */
    public static Vec3 onGround(Level level, @Nullable Entity walker, Vec3 from, double most) {
        AABB under = new AABB(from.x - HALF_WIDTH, from.y - most, from.z - HALF_WIDTH, from.x + HALF_WIDTH, from.y + 1.0e-3, from.z + HALF_WIDTH);
        double top = Double.NaN;
        for (VoxelShape shape : level.getBlockCollisions(walker, under)) {
            double max = shape.max(Direction.Axis.Y);
            if (max <= from.y + 1.0e-3 && (Double.isNaN(top) || max > top)) {
                top = max;
            }
        }
        return Double.isNaN(top) ? from : new Vec3(from.x, top, from.z);
    }

    /** The room the model takes standing at {@code x, y, z}. */
    public static AABB body(double x, double y, double z) {
        return new AABB(x - HALF_WIDTH, y + 0.01, z - HALF_WIDTH, x + HALF_WIDTH, y + HEIGHT, z + HALF_WIDTH);
    }

    /** The top of what the model would stand on at {@code x, z} coming from the height {@code y}, or NaN for nothing there. */
    private static double groundAt(Level level, @Nullable Entity walker, double x, double z, double y) {
        AABB under = new AABB(x - HALF_WIDTH, y - STEP_DOWN, z - HALF_WIDTH, x + HALF_WIDTH, y + STEP_UP, z + HALF_WIDTH);
        double top = Double.NaN;
        for (VoxelShape shape : level.getBlockCollisions(walker, under)) {
            double max = shape.max(Direction.Axis.Y);
            if (max <= y + STEP_UP + 1.0e-6 && (Double.isNaN(top) || max > top)) {
                top = max;
            }
        }
        return top;
    }
}
