package com.pockyl.diegesis.impl;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where an entity station's scene is in the world: the corner of its 16-pixel cell, as an offset in blocks from the block
 * position that keys the station, and its turn (degrees, north to east positive, any angle). The cell's middle at the bottom
 * (8, 0, 8 in pixels) is where the entity's feet were as it opened, and the scene's front (-Z) is where its body faced. Also
 * names the entity, by its network id.
 */
public record EntityFrame(int entity, float x, float y, float z, float yaw) {
    /** Blocks the entity may be moved from where its scene opened before the station ends. */
    public static final double MAX_DRIFT = 1.0;
    /** Blocks a followed entity ({@code StationType.followsEntity()}) may be moved before the station ends. */
    public static final double MAX_FOLLOW = 8.0;

    /** The frame of {@code entity} as it stands now, keyed at {@code key}. */
    public static EntityFrame of(Entity entity, BlockPos key) {
        float body = entity instanceof LivingEntity living ? living.yBodyRot : entity.getYRot();
        // An entity's yaw 180 faces north (-Z): the scene authored facing north has no turn then.
        return new EntityFrame(entity.getId(), (float) (entity.getX() - key.getX() - 0.5), (float) (entity.getY() - key.getY()),
                (float) (entity.getZ() - key.getZ() - 0.5), Mth.wrapDegrees(body + 180.0F));
    }

    /** The cell an entity's station is keyed at first: the one it stands in. */
    public static BlockPos cellOf(Entity entity) {
        return entity.blockPosition();
    }

    /** The side the scene's front faces, nearest to its turn. */
    public Direction facing() {
        return Direction.fromYRot(yaw + 180.0F);
    }

    /** Degrees past {@link #facing()}, within -45 to 45. */
    public float turn() {
        return Mth.wrapDegrees(yaw - HeldFrame.facingYaw(facing()));
    }

    /** Station pixels to key-relative world blocks, as a block station turns its scene, from the frame's corner. */
    public Matrix4f stationToKey(Matrix4f dest) {
        return dest.identity().translate(x, y, z).translate(0.5F, 0.0F, 0.5F).rotateY((float) Math.toRadians(-yaw))
                .translate(-0.5F, 0.0F, -0.5F).scale(1.0F / 16.0F);
    }

    /** A station point (pixels) in the world, for the station keyed at {@code key}. */
    public Vec3 toWorld(BlockPos key, Vector3f point) {
        Vector3f at = stationToKey(new Matrix4f()).transformPosition(new Vector3f(point));
        return new Vec3(key.getX() + at.x, key.getY() + at.y, key.getZ() + at.z);
    }

    /** Where the entity's feet were as the scene opened, for the station keyed at {@code key}. */
    public Vec3 feet(BlockPos key) {
        return new Vec3(key.getX() + x + 0.5, key.getY() + y, key.getZ() + z + 0.5);
    }

    /** Whether {@code entity} is still where its scene is: alive, and moved no more than {@link #MAX_DRIFT}. */
    public boolean holds(Entity entity, BlockPos key) {
        return entity != null && entity.isAlive() && !entity.isRemoved() && entity.position().distanceToSqr(feet(key)) <= MAX_DRIFT * MAX_DRIFT;
    }

    /** {@link #holds}, for a station that follows the entity: it may be up to {@link #MAX_FOLLOW} away. */
    public boolean holds(Entity entity, BlockPos key, boolean follows) {
        if (!follows) {
            return holds(entity, key);
        }
        return entity != null && entity.isAlive() && !entity.isRemoved()
                && entity.position().distanceToSqr(feet(key)) <= MAX_FOLLOW * MAX_FOLLOW;
    }

    /**
     * This frame moved to where {@code entity} is at {@code partialTick} (and turned with its body when {@code turns}), for the
     * station keyed at {@code key}: a followed entity's scene.
     */
    public EntityFrame following(Entity entity, BlockPos key, float partialTick, boolean turns) {
        net.minecraft.world.phys.Vec3 at = entity.getPosition(partialTick);
        float turn = yaw;
        if (turns && entity instanceof LivingEntity living) {
            turn = Mth.wrapDegrees(Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot) + 180.0F);
        }
        return new EntityFrame(this.entity, (float) (at.x - key.getX() - 0.5), (float) (at.y - key.getY()),
                (float) (at.z - key.getZ() - 0.5), turn);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(entity);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeFloat(z);
        buf.writeFloat(yaw);
    }

    public static EntityFrame read(FriendlyByteBuf buf) {
        return new EntityFrame(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }
}
