package com.pockyl.diegesis.impl;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where a held station's scene is in the world: the corner of its 16-pixel cell, as an offset in blocks from the block
 * position that keys the station, and its turn (degrees, north to east positive, any angle). The scene is placed and turned
 * from that corner exactly as a block station's scene is from its block. Also names who holds it, and in which hand.
 */
public record HeldFrame(int holder, InteractionHand hand, float x, float y, float z, float yaw) {
    /** Farthest (blocks) a held scene's cell may be from the holder's eyes. */
    public static final double MAX_DISTANCE = 3.0;
    /**
     * How much farther (blocks) it may be for a rider: their client shows the vehicle where the server had it some ticks ago, so the
     * place it opens the scene at trails behind a minecart or a boat somebody else steers.
     */
    public static final double VEHICLE_LAG = 16.0;

    /** The side the scene's front faces, nearest to its turn. */
    public Direction facing() {
        return Direction.fromYRot(yaw + 180.0F);
    }

    /** Degrees past {@link #facing()}, within -45 to 45. */
    public float turn() {
        return Mth.wrapDegrees(yaw - facingYaw(facing()));
    }

    /** The turn a side gives a scene, north to east positive. */
    public static float facingYaw(Direction facing) {
        return switch (facing) {
            case EAST -> 90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    /** Station pixels to key-relative world blocks, as a block station turns its scene, from the frame's corner. */
    public Matrix4f stationToKey(Matrix4f dest) {
        return dest.identity().translate(x, y, z).translate(0.5F, 0.0F, 0.5F).rotateY((float) Math.toRadians(-yaw))
                .translate(-0.5F, 0.0F, -0.5F).scale(1.0F / 16.0F);
    }

    /** As {@link #stationToKey}, for a scene keyed at {@code key} and carried {@code moved} from there, from the corner of {@code block}. */
    public Matrix4f stationToBlock(BlockPos key, Vec3 moved, BlockPos block, Matrix4f dest) {
        // Subtracted in doubles: carried thousands of blocks from its key, a scene would shake in floats.
        return stationToKey(dest).translateLocal((float) (key.getX() - block.getX() + moved.x), (float) (key.getY() - block.getY() + moved.y),
                (float) (key.getZ() - block.getZ() + moved.z));
    }

    /** The same scene carried {@code by} blocks, keyed where it was. */
    public HeldFrame moved(Vec3 by) {
        return new HeldFrame(holder, hand, (float) (x + by.x), (float) (y + by.y), (float) (z + by.z), yaw);
    }

    /**
     * The frame that puts the station point {@code eyePoint} (pixels: the camera rig's position) at {@code eye}, turned to
     * {@code yaw}, keyed at {@code key}.
     */
    public static HeldFrame placing(int holder, InteractionHand hand, Vec3 eye, float yaw, Vector3f eyePoint, BlockPos key) {
        HeldFrame unplaced = new HeldFrame(holder, hand, 0.0F, 0.0F, 0.0F, yaw);
        Vector3f at = unplaced.stationToKey(new Matrix4f()).transformPosition(new Vector3f(eyePoint));
        return new HeldFrame(holder, hand, (float) (eye.x - key.getX() - at.x), (float) (eye.y - key.getY() - at.y),
                (float) (eye.z - key.getZ() - at.z), yaw);
    }

    /**
     * The turn (as a player's yaw) of a head that looks along {@code forward} with its top along {@code up}: looking almost
     * straight down or up it is read off the top of the head, which then points ahead or back.
     */
    public static float yawOf(Vec3 forward, Vec3 up) {
        Vec3 ahead = Math.abs(forward.y) < 0.9 ? forward : up.scale(-Math.signum(forward.y));
        return (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
    }

    /** The same place, keyed at another block position. */
    public HeldFrame rekeyed(BlockPos from, BlockPos to) {
        return new HeldFrame(holder, hand, x + from.getX() - to.getX(), y + from.getY() - to.getY(), z + from.getZ() - to.getZ(), yaw);
    }

    /** A station point (pixels) in the world, for the station keyed at {@code key}. */
    public Vec3 toWorld(BlockPos key, Vector3f point) {
        Vector3f at = stationToKey(new Matrix4f()).transformPosition(new Vector3f(point));
        return new Vec3(key.getX() + at.x, key.getY() + at.y, key.getZ() + at.z);
    }

    /** The inventory slot (0..35) that holds the station's item, or -1 for the off hand (outside the slots a station reaches). */
    public static int inventorySlot(Player player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : -1;
    }

    /** The holder's stack in the frame's hand. */
    public ItemStack stackOf(Player player) {
        return player.getItemInHand(hand);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(holder);
        buf.writeBoolean(hand == InteractionHand.OFF_HAND);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeFloat(z);
        buf.writeFloat(yaw);
    }

    public static HeldFrame read(FriendlyByteBuf buf) {
        return new HeldFrame(buf.readVarInt(), buf.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    /** Whether the numbers are usable at all (a client may send anything). */
    public boolean isFinite() {
        return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z) && Float.isFinite(yaw);
    }
}
