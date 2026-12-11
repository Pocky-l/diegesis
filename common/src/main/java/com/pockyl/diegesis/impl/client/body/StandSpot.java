package com.pockyl.diegesis.impl.client.body;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.player.PlayerGrip;
import com.pockyl.diegesis.api.scene.player.PlayerOptions;
import com.pockyl.diegesis.api.scene.player.PlayerWalk;
import com.pockyl.diegesis.api.station.Seat;
import com.pockyl.diegesis.impl.body.StandWay;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where the model of a player working at a station stands, and whether it can walk there ({@link StandWay}). Looked up once as the work starts, from the blocks as this client knows them, so every client finds
 * the same spot for the same world.
 */
final class StandSpot {
    /** From the model's middle to the front of its torso. */
    private static final double HALF_DEPTH = 0.14;
    /** How far (blocks) over the ground a player may be and still have their model walk from under them. */
    private static final double IN_THE_AIR = 3.0;
    /** How much longer (blocks) than {@code walk.max_distance} a way round a corner may be. */
    private static final double ROUND_MORE = 2.5;
    /** A side of the block this near (cosine) to the one already tried is no other side. */
    private static final double SAME_SIDE = 0.85;
    /** A camera this near to straight above the block (blocks, level distance) has no side of its own. */
    private static final double OVERHEAD = 0.35;
    /** The most (blocks) the model stands back from the block's side for what the scene has beyond it. */
    private static final double MOST_CLEAR = 12.0 / 16.0;
    /** How far (blocks) before the torso a thing held by a grip is: a hand's breadth, not against the belly. */
    private static final double BEFORE_BODY = 3.0 / 16.0;
    /** What is that far (blocks) to either side of the model's middle is in its way; and the heights of it that count. */
    private static final double LANE = 5.0 / 16.0;
    private static final double KNEE = 5.0 / 16.0;
    private static final double HEAD = 30.0 / 16.0;
    /** Half the way (blocks) between the shoulders: a thing that points at the model comes to its working hand. */
    private static final double TO_THE_HAND = 3.0 / 16.0;

    private StandSpot() {
    }

    /**
     * The way of {@code player}, standing at {@code from}, to the place its model works from, or null when the model stays
     * where the player is. The place is the scene's own (a seat, {@code walk.stand}), else before the side of the block the
     * camera looks at it from; where the model cannot get there, before another side, the one nearest to the player first.
     *
     * @param workingSide 1 when the model works with its left hand, -1 with its right
     */
    static StandWay.Way find(ClientStation station, CameraRig rig, PlayerOptions options, Player player, Vec3 at, int workingSide) {
        PlayerWalk walk = options.walk();
        Level level = station.level();
        // A player who is off the ground (still in a jump, hovering over the floor) walks from the ground under them.
        Vec3 from = StandWay.onGround(level, player, at, IN_THE_AIR);
        Vec3 centre = station.toWorldSteady(8.0F, 0.0F, 8.0F);
        Seat seat = seatOf(station, player, from);
        if (seat != null) {
            // A station with places gives each player theirs: two at a board stand on their own sides.
            return seat.sit() ? null : way(level, player, from, seat.worldPosition(station.pos(), station.facing()), centre, walk);
        }
        if (walk.stand().isPresent()) {
            Vector3fc stand = walk.stand().get();
            return way(level, player, from, station.toWorldSteady(stand.x(), 0.0F, stand.z()), centre, walk);
        }
        Vec3 camera = station.toWorldSteady(rig.position().x(), rig.position().y(), rig.position().z());
        Vec3 side = new Vec3(camera.x - centre.x, 0.0, camera.z - centre.z);
        Vec3 towards = new Vec3(from.x - centre.x, 0.0, from.z - centre.z);
        if (side.lengthSqr() < OVERHEAD * OVERHEAD) {
            side = towards;
        }
        if (side.lengthSqr() < 1.0e-4) {
            return null;
        }
        side = side.normalize();
        if (walk.beside() != 0.0F) {
            // Turned round the station from the camera's side (positive: to the camera's left): beside what the camera sees.
            double turn = Math.toRadians(walk.beside());
            side = new Vec3(side.x * Math.cos(turn) - side.z * Math.sin(turn), 0.0, side.x * Math.sin(turn) + side.z * Math.cos(turn));
        }
        if (walk.round() > 0.0F) {
            // A round station: on its circle, whatever the block's square.
            StandWay.Way round = way(level, player, from, centre.add(side.scale(walk.round() / 16.0)), centre, walk);
            if (round != null) {
                return round;
            }
        }
        // Out of a full block's square along that line, then the model's own half and the gap.
        double edge = 0.5 / Math.max(Math.abs(side.x), Math.abs(side.z));
        // And clear of what the scene has beyond the block on that side (a pan's handle): the model does not stand in it.
        Clear clear = clear(station, options, centre, side, from.y);
        Vec3 spot = centre.add(side.scale(Math.max(edge, clear.out) + HALF_DEPTH + walk.gap() / 16.0));
        if (clear.held) {
            // A thing held that points at the model: a step to the side brings it to the working hand, not to the belly.
            spot = spot.add(new Vec3(side.z, 0.0, -side.x).scale(TO_THE_HAND * workingSide));
        }
        StandWay.Way found = way(level, player, from, spot, centre, walk);
        if (found != null) {
            return found;
        }
        // No way to that side, or no room there: the model works from another, as a player who came from there would.
        List<Vec3> others = new ArrayList<>(List.of(new Vec3(1.0, 0.0, 0.0), new Vec3(-1.0, 0.0, 0.0), new Vec3(0.0, 0.0, 1.0),
                new Vec3(0.0, 0.0, -1.0)));
        others.sort(Comparator.comparingDouble(other -> -other.dot(towards)));
        for (Vec3 other : others) {
            if (other.dot(side) > SAME_SIDE) {
                continue;
            }
            found = way(level, player, from, centre.add(other.scale(0.5 + HALF_DEPTH + walk.gap() / 16.0)), centre, walk);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static StandWay.Way way(Level level, Player player, Vec3 from, Vec3 spot, Vec3 centre, PlayerWalk walk) {
        if (Math.hypot(spot.x - from.x, spot.z - from.z) > walk.maxDistance()) {
            return null;
        }
        return StandWay.find(level, player, from, spot.x, spot.z, centre, walk.maxDistance() + ROUND_MORE);
    }

    /** How far out from the block's middle the model stands clear on one side, and whether a thing held is what it clears. */
    private record Clear(double out, boolean held) {
    }

    /**
     * What of the scene the model must stand clear of on the side {@code side} of the block (a unit vector from its
     * {@code centre}): the points its hand holds things by ({@code player.grips}) that lie beyond the block on that side, in
     * the model's own way and at its own height: a pan's handle that points at the cook. It stands a hand's breadth behind
     * the farthest of them, and no further out than {@link #MOST_CLEAR} beyond the block. Only what the scene says is held
     * counts: what else it has out there may hang in the air for the eye (a dial, a book).
     */
    private static Clear clear(ClientStation station, PlayerOptions options, Vec3 centre, Vec3 side, double ground) {
        double edge = 0.5 / Math.max(Math.abs(side.x), Math.abs(side.z));
        double out = 0.0;
        for (Map.Entry<String, PlayerGrip> grip : options.grips().entrySet()) {
            NodeInstance node = station.scene().node(grip.getKey());
            if (node == null) {
                continue;
            }
            Vector3fc at = grip.getValue().at();
            double reach = along(station, node.toScene(at.x(), at.y(), at.z()), centre, side, ground);
            if (reach > edge) {
                out = Math.max(out, reach + BEFORE_BODY);
            }
        }
        return new Clear(Math.min(out, edge + MOST_CLEAR), out > 0.0);
    }

    /**
     * How far along {@code side} from {@code centre} the scene point {@code point} is, blocks; 0 for one that is not in the
     * model's way (beside its lane, under its knees or over its head).
     */
    private static double along(ClientStation station, Vector3f point, Vec3 centre, Vec3 side, double ground) {
        Vec3 world = station.toWorldSteady(point.x, point.y, point.z);
        double dx = world.x - centre.x;
        double dz = world.z - centre.z;
        double across = dx * side.z - dz * side.x;
        if (Math.abs(across) > LANE || world.y < ground + KNEE || world.y > ground + HEAD) {
            return 0.0;
        }
        return dx * side.x + dz * side.z;
    }

    /**
     * The player's place at a station that has places: the local player's own as the server gave it, another player's the one
     * nearest to where they stand (the server gives the nearest free one). Null at a station without places.
     */
    private static Seat seatOf(ClientStation station, Player player, Vec3 from) {
        if (station.type().seats().isEmpty()) {
            return null;
        }
        Optional<String> own = station.seatOf(player);
        if (own.isPresent()) {
            for (Seat seat : station.type().seats()) {
                if (seat.id().equals(own.get())) {
                    return seat;
                }
            }
        }
        return station.type().nearestSeat(station.pos(), station.facing(), from, seat -> true).orElse(null);
    }

    /** Whether the model has room to stand at {@code x, y, z}. */
    static boolean hasRoom(Level level, Player player, double x, double y, double z) {
        return level.noCollision(player, StandWay.body(x, y, z));
    }
}
