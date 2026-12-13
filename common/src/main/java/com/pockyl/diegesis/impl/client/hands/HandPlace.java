package com.pockyl.diegesis.impl.client.hands;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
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
import com.pockyl.diegesis.impl.client.scene.PlacedPhysics;
import com.pockyl.diegesis.impl.client.scene.PlacedShape;
import com.pockyl.diegesis.impl.client.scene.Placing;
import com.pockyl.diegesis.impl.client.scene.SceneInstance;

/**
 * Free placing by a tracked hand: a thing let go of (or thrown) into the room over a surface of a station's {@code placing}
 * is put down right under where it is, turned about the vertical as the hand held it, and falls from there as the scene's
 * physics has it, sliding on a little with the hand's way; over another thing it lands on it where it fits, pushed into one
 * from the side it stands beside it. Nothing snaps to a grid but the scene's own {@code snap}. Taking it back is the hand's
 * grip at it, as at any slot.
 */
final class HandPlace {
    /** Pixels past a surface's edges a thing is still over it (it is put down within them). */
    private static final float EDGE = 1.0F;
    /** Pixels under a surface a thing still counts as on it (the hand's thing reaches down through the floor's skin). */
    private static final float UNDER = 1.0F;
    /** Ticks a second: the hands' speeds are a tick's way. */
    private static final float TICKS = 20.0F;

    private HandPlace() {
    }

    /** Where a thing at a station point would go: the surface under it and the point in that surface's own frame. */
    private record Spot(PlaceSurface surface, int index, Vector3f local) {
    }

    /** Whether a thing at {@code point} (world) is in the room over a surface of an open station's placing, to be put there. */
    static boolean isOver(Vec3 point) {
        ClientStation station = HandsSession.stationAt(point);
        return station != null && HandsSession.isAt(station) && spot(station, point) != null;
    }

    /**
     * Puts {@code count} of the stack in inventory slot {@code slot} down at {@code point} (world) of the open station there,
     * turned as {@code facing} (world, the way the hand pointed) and moving at {@code velocity} (blocks a tick). True when it
     * is placed; false when the point is over no surface or the station takes none of it (it stays in its stack).
     */
    static boolean put(LocalPlayer player, int slot, int count, Vec3 point, Vec3 facing, Vec3 velocity) {
        ClientStation station = HandsSession.stationAt(point);
        if (station == null || !HandsSession.isAt(station)) {
            return false;
        }
        Spot spot = spot(station, point);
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
        ItemPose pose = pose(station, options, spot, stack, facing);
        if (!station.perform(new StationAction.Click(new Target.Inventory(slot), 0, ClickKind.PICKUP))) {
            return false;
        }
        boolean placed = station.perform(new StationAction.Place(into, pose, Math.max(1, count)));
        if (!player.containerMenu.getCarried().isEmpty()) {
            station.perform(new StationAction.Click(new Target.Inventory(slot), 0, ClickKind.PICKUP));
        }
        PlacedPhysics physics = scene.physics();
        if (placed && physics != null) {
            // Let go of on the move, it slides on a little where it lands (station pixels a tick, made a second).
            Vector3f speed = toSurface(station, spot.index(), new Vector3f((float) velocity.x, 0.0F, (float) velocity.z), true)
                    .mul(TICKS);
            physics.toss(into.index(), speed.x, speed.z);
        }
        return placed;
    }

    /** The surface under the point, nearest under it, whose room the point is in; null when it is in none. */
    private static Spot spot(ClientStation station, Vec3 point) {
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
            boolean over = local.x >= surface.from().x() - EDGE && local.x <= surface.to().x() + EDGE
                    && local.z >= surface.from().y() - EDGE && local.z <= surface.to().y() + EDGE;
            boolean within = local.y >= surface.height() - UNDER && local.y <= surface.height() + surface.liftRoom();
            if (over && within && (best == null || surface.height() > best.surface().height())) {
                best = new Spot(surface, i, local);
            }
        }
        return best;
    }

    /** Where it goes: under the point, on what is there where it fits, else beside it; as high as it was let go. */
    private static ItemPose pose(ClientStation station, PlacingOptions options, Spot spot, ItemStack stack, Vec3 facing) {
        PlaceSurface surface = spot.surface();
        PlacedShape shape = PlacedShape.of(stack, Minecraft.getInstance().level, options.blockModels(), options.framePose());
        // Turned about the vertical as the hand pointed, from straight into the station; on the scene's detents when near one.
        Vector3f way = toSurface(station, spot.index(), new Vector3f((float) facing.x, 0.0F, (float) facing.z), true);
        float yaw = way.lengthSquared() > 1.0e-6F ? (float) Math.atan2(way.x, way.z) : 0.0F;
        Quaternionf turn = Placing.detent(new Quaternionf().rotationY(yaw), options.handling().turnDetents(), options.handling().turnDetent())
                .mul(Placing.baseTurn(surface, shape)).normalize();
        float scale = net.minecraft.util.Mth.clamp(1.0F, options.scaleRange()[0], options.scaleRange()[1]);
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

    /** A world direction in the frame a surface is written in (a door's bin turns with the door); y dropped with {@code flat}. */
    private static Vector3f toSurface(ClientStation station, int index, Vector3f world, boolean flat) {
        Vector3f way = station.stationToWorld(new Matrix4f()).invert().transformDirection(world);
        Matrix4f move = station.scene().surfaceMove(index);
        if (move != null) {
            new Matrix4f(move).invert().transformDirection(way);
        }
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
