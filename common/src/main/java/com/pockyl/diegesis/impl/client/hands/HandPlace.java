package com.pockyl.diegesis.impl.client.hands;

import com.pockyl.diegesis.impl.Clamp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.scene.PlaceSurface;
import com.pockyl.diegesis.api.scene.PlacingOptions;
import com.pockyl.diegesis.api.state.ItemPose;
import com.pockyl.diegesis.api.state.StationSchema.SlotGroup;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.action.StationAction.ClickKind;
import com.pockyl.diegesis.impl.action.StationAction.Target;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import com.pockyl.diegesis.impl.client.scene.PlacedItem;
import com.pockyl.diegesis.impl.client.scene.PlacedPhysics;
import com.pockyl.diegesis.impl.client.scene.PlacedShape;
import com.pockyl.diegesis.impl.client.scene.Placing;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;

/**
 * Free placing by a tracked hand: what the hand holds is what it puts down. Near the room over a surface of a station's
 * {@code placing} the thing in the fist takes the size and look the station gives it there ({@link #look}); let go of (or
 * thrown) into that room it is put down right where it is, turned as the hand held it, on its side, standing or at a lean, and
 * the scene's physics takes it from there: what cannot rest so falls or tips from that pose. Within {@code hand_snap} degrees of
 * a square pose it settles onto it. Over another thing it lands on it where it fits, pushed into one from the side it stands
 * beside it. Nothing snaps to a grid but the scene's own {@code snap}. Taken back by a grip ({@link #taken}), it comes into the
 * fist as it lies.
 */
final class HandPlace {
    /** Pixels past a surface's edges a thing is still over it (it is put down within them). */
    private static final float EDGE = 1.0F;
    /** Pixels under a surface a thing still counts as on it (the hand's thing reaches down through the floor's skin). */
    private static final float UNDER = 1.0F;
    /**
     * Station pixels out of the room over a surface within which a thing in the hand goes from its own size to the size it will
     * have there: it is that size by the time it is in, and let go of anywhere in the room it does not change.
     */
    static final float NEAR = 5.0F;
    /** Ticks a second: the hands' speeds are a tick's way. */
    private static final float TICKS = 20.0F;

    private HandPlace() {
    }

    /** The surface a thing at a station point is in or near, the point in that surface's own frame, and how far out it is (0: in). */
    private record Spot(PlaceSurface surface, int index, Vector3f local, float distance) {
    }

    /**
     * What a thing in the hand would be if let go of now, near or in the room over a surface of an open station's placing.
     *
     * @param shape   how the station draws it
     * @param surface the surface's index
     * @param pose    where and how it would stand there, in the surface's frame
     * @param toWorld from the surface's pixels to the world, from the corner of the station's block
     * @param inside  1 in the room, down to 0 at {@link #NEAR} pixels out of it
     */
    record Look(ClientStation station, PlacingOptions options, PlacedShape shape, int surface, ItemPose pose, Matrix4f toWorld, float inside) {
        /** Blocks a unit of the shape's model is drawn at, standing so. */
        float scale() {
            return toWorld.getScale(new Vector3f()).x * shape.modelScale(pose.scale() * options.itemSize());
        }
    }

    /** Where a placed thing is drawn now, in the world (its middle and its turn), and the size the player gave it. */
    record Taken(Vec3 center, Quaternionf turn, float wanted) {
    }

    /** Whether a thing at {@code point} (world) is in the room over a surface of an open station's placing, to be put there. */
    static boolean isOver(Vec3 point) {
        ClientStation station = HandsSession.stationAt(point);
        return station != null && HandsSession.isAt(station) && spot(station, point, 0.0F) != null;
    }

    /**
     * What {@code stack} with its middle at {@code center} (world), turned {@code turn} (world), would be let go of now: the
     * station's look and pose for it, or null when it is near no open station's placing. {@code wanted}: the size the player
     * gave it there, as a share of the scene's {@code item_size}.
     */
    static Look look(Vec3 center, Quaternionfc turn, ItemStack stack, float wanted) {
        ClientStation station = HandsSession.stationAt(center);
        if (station == null || stack.isEmpty() || !HandsSession.isAt(station)) {
            return null;
        }
        Spot spot = spot(station, center, NEAR);
        if (spot == null) {
            return null;
        }
        PlacingOptions options = station.scene().definition().placing().orElseThrow();
        PlacedShape shape = PlacedShape.of(stack, Minecraft.getInstance().level, options.blockModels(), options.framePose());
        ItemPose pose = pose(station, options, spot, shape, turn, wanted);
        float out = Clamp.clamp(spot.distance() / NEAR, 0.0F, 1.0F);
        float inside = 1.0F - out * out * (3.0F - 2.0F * out);
        return new Look(station, options, shape, spot.index(), pose, surfaceToWorld(station, spot.index()), inside);
    }

    /**
     * Puts {@code count} of the stack in inventory slot {@code slot} down with its middle at {@code center} (world) of the open
     * station there, turned {@code turn} (world, as it is drawn) and moving at {@code velocity} (blocks a tick), at {@code wanted}
     * of the scene's item size. True when it is placed; false when the point is over no surface or the station takes none of it
     * (it stays in its stack).
     */
    static boolean put(LocalPlayer player, int slot, int count, Vec3 center, Quaternionfc turn, Vec3 velocity, float wanted) {
        ClientStation station = HandsSession.stationAt(center);
        if (station == null || !HandsSession.isAt(station)) {
            return false;
        }
        Spot spot = spot(station, center, 0.0F);
        ItemStack stack = player.getInventory().getItem(slot);
        if (spot == null || stack.isEmpty() || slot == station.lockedSlot() || !player.containerMenu.getCarried().isEmpty()) {
            return false;
        }
        SceneInstance scene = station.scene();
        PlacingOptions options = scene.definition().placing().orElseThrow();
        SlotRef into = freeSlot(station, options, stack);
        if (into == null) {
            return false;
        }
        PlacedShape shape = PlacedShape.of(stack, Minecraft.getInstance().level, options.blockModels(), options.framePose());
        ItemPose pose = pose(station, options, spot, shape, turn, wanted);
        if (!station.perform(new StationAction.Click(new Target.Inventory(slot), 0, ClickKind.PICKUP))) {
            return false;
        }
        boolean placed = station.perform(new StationAction.Place(into, pose, Math.max(1, count)));
        if (!player.containerMenu.getCarried().isEmpty()) {
            station.perform(new StationAction.Click(new Target.Inventory(slot), 0, ClickKind.PICKUP));
        }
        if (!placed) {
            return false;
        }
        Quaternionf held = localTurn(station, spot.index(), turn);
        if (Placing.angleBetween(held, pose.rotation()) > 0.05F) {
            // Settled onto a square pose near the one it was let go with: seen turning onto it, not jumping.
            for (NodeInstance node : scene.placedNodes()) {
                PlacedItem item = node.placed();
                if (item != null && item.slot().equals(into)) {
                    item.arriveTurned(held);
                }
            }
        }
        PlacedPhysics physics = scene.physics();
        if (physics != null) {
            // Let go of on the move, it slides on a little where it lands (station pixels a tick, made a second).
            Vector3f speed = toSurface(station, spot.index(), new Vector3f((float) velocity.x, 0.0F, (float) velocity.z), true)
                    .mul(TICKS);
            physics.toss(into.index(), speed.x, speed.z);
        }
        return true;
    }

    /** Where the placed thing of {@code node} is drawn now, in the world; null when it is no placed thing. */
    static Taken taken(ClientStation station, NodeInstance node) {
        PlacedItem placed = node.placed();
        if (placed == null || placed.pose() == null) {
            return null;
        }
        Matrix4f world = station.stationToWorld(new Matrix4f()).mul(node.matrix());
        Vector3f middle = world.transformPosition(new Vector3f());
        BlockPos pos = station.pos();
        return new Taken(new Vec3(pos.getX() + middle.x, pos.getY() + middle.y, pos.getZ() + middle.z),
                world.getUnnormalizedRotation(new Quaternionf()).normalize(), placed.pose().wanted());
    }

    /**
     * The surface whose room the point is in, or within {@code margin} pixels of: the nearest, and of rooms it is in, the one of
     * the highest surface. Null for none.
     */
    private static Spot spot(ClientStation station, Vec3 point, float margin) {
        SceneInstance scene = station.scene();
        PlacingOptions options = scene == null ? null : scene.definition().placing().orElse(null);
        if (options == null || !scene.isPlacingReachable() || !scene.isPlacingVisible()) {
            return null;
        }
        Vector3f at = stationPoint(station, point);
        Spot best = null;
        for (int i = 0; i < options.surfaces().size(); i++) {
            PlaceSurface surface = options.surfaces().get(i);
            if (!scene.isSurfaceVisible(i)) {
                continue;
            }
            Vector3f local = new Vector3f(at);
            Matrix4f move = scene.surfaceMove(i);
            if (move != null) {
                new Matrix4f(move).invert().transformPosition(local);
            }
            float dx = Math.max(0.0F, Math.max(surface.from().x() - EDGE - local.x, local.x - surface.to().x() - EDGE));
            float dz = Math.max(0.0F, Math.max(surface.from().y() - EDGE - local.z, local.z - surface.to().y() - EDGE));
            float dy = Math.max(0.0F, Math.max(surface.height() - UNDER - local.y, local.y - surface.height() - surface.liftRoom()));
            float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > margin) {
                continue;
            }
            boolean nearer = best == null || distance < best.distance() - 1.0e-4F
                    || distance <= best.distance() + 1.0e-4F && surface.height() > best.surface().height();
            if (nearer) {
                best = new Spot(surface, i, local, distance);
            }
        }
        return best;
    }

    /**
     * Where it goes: right where it is, turned as it is (onto a square pose within {@code hand_snap}); on what is under it where
     * it fits, else beside it; never into the surface, and as high as it was let go under the room's top.
     */
    private static ItemPose pose(ClientStation station, PlacingOptions options, Spot spot, PlacedShape shape, Quaternionfc worldTurn,
            float wanted) {
        PlaceSurface surface = spot.surface();
        PlacingOptions.Handling handling = options.handling();
        Quaternionf turn = Placing.square(localTurn(station, spot.index(), worldTurn), handling.turnDetents(), handling.handSnap());
        float scale = Clamp.clamp(wanted, options.scaleRange()[0], options.scaleRange()[1]);
        float x = spot.local().x;
        float z = spot.local().z;
        ItemPose pose = Placing.standing(options, shape, surface, x, surface.height(), z, turn, scale, -1);
        PlacedPhysics physics = station.scene().physics();
        if (physics != null) {
            Vector3f extents = shape.extents(turn, options.itemSize() * pose.scale());
            float half = Math.max(extents.x, Placing.leastHalf(options, shape));
            float deep = Math.max(extents.z, Placing.leastHalf(options, shape));
            PlacedPhysics.Ground ground = physics.groundUnder(surface, pose.x() - half, pose.x() + half, pose.z() - deep, pose.z() + deep);
            float bottom = spot.local().y - extents.y;
            boolean fitsOn = ground.index() >= 0 && options.stacking() && bottom >= ground.top() - UNDER
                    && ground.top() + extents.y * 2.0F <= surface.height() + surface.liftRoom();
            if (fitsOn) {
                // Let go over a thing with room above it: it comes down onto it.
                pose = Placing.standing(options, shape, surface, x, ground.top(), z, turn, scale, ground.index());
            } else if (ground.index() >= 0) {
                // Pushed into a thing from the side, or no room on it: beside it, where it is seen to land.
                Vector3f clear = physics.clearSpot(surface, new Vector3f(pose.x(), 0.0F, pose.z()), half, deep, surface.height(),
                        surface.height() + extents.y * 2.0F);
                pose = Placing.standing(options, shape, surface, clear.x, surface.height(), clear.z, turn, scale, -1);
            }
        }
        // As high as the hand let it go, under the room's top: from there it falls.
        float top = surface.height() + surface.liftRoom() - pose.lift();
        float lift = Math.max(pose.lift(), Math.min(spot.local().y - pose.y(), top - pose.y()));
        return new ItemPose(pose.x(), pose.y(), pose.z(), lift, pose.rotation(), pose.scale(), pose.on(), pose.wanted());
    }

    /** The first slot of the placing's group that is free and takes {@code stack}, or null; as the mouse's put down finds one. */
    private static SlotRef freeSlot(ClientStation station, PlacingOptions options, ItemStack stack) {
        SlotGroup group = station.type().schema().slotGroups().get(options.group());
        if (group == null || !group.rules().accepts().test(stack)) {
            return null;
        }
        for (int i = 0; i < group.size(); i++) {
            if (station.state().getItem(group.ref(i)).isEmpty() && station.state().storageAccepts(group.ref(i), stack)) {
                return group.ref(i);
            }
        }
        return null;
    }

    /** From a surface's pixels (with its move: a door's bin turns with the door) to the world, from the station block's corner. */
    private static Matrix4f surfaceToWorld(ClientStation station, int index) {
        Matrix4f matrix = station.stationToWorld(new Matrix4f());
        Matrix4f move = station.scene().surfaceMove(index);
        if (move != null) {
            matrix.mul(move);
        }
        return matrix;
    }

    /** A world turn in a surface's frame. */
    private static Quaternionf localTurn(ClientStation station, int index, Quaternionfc world) {
        return surfaceToWorld(station, index).getUnnormalizedRotation(new Quaternionf()).normalize().conjugate().mul(world).normalize();
    }

    /** A world direction in the frame a surface is written in; y dropped with {@code flat}. */
    private static Vector3f toSurface(ClientStation station, int index, Vector3f world, boolean flat) {
        Vector3f way = surfaceToWorld(station, index).invert().transformDirection(world);
        if (flat) {
            way.y = 0.0F;
        }
        return way;
    }

    /** A world point in the station's pixels. */
    private static Vector3f stationPoint(ClientStation station, Vec3 point) {
        BlockPos pos = station.pos();
        return station.stationToWorld(new Matrix4f()).invert().transformPosition(
                new Vector3f((float) (point.x - pos.getX()), (float) (point.y - pos.getY()), (float) (point.z - pos.getZ())));
    }
}
