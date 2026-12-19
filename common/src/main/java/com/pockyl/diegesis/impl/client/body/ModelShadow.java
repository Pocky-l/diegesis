package com.pockyl.diegesis.impl.client.body;

import com.pockyl.diegesis.impl.Clamp;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The shadow of a player's model drawn away from its player, on the ground under the model: the game reads it for the blocks
 * under the player, and it would go up and down with every hop and dip of the model, so it floated or sank into the ground.
 */
final class ModelShadow {
    private static final float FALLOFF = 0.5F;

    private ModelShadow() {
    }

    /**
     * Reads the shadow again, while {@code state} is still where the player is.
     *
     * @param offset how far from its player the model is drawn
     * @param ground the same without the model's own ups and downs: where the ground under its feet is
     * @param air    how high (blocks) it is off that ground: the shadow stays where the ground is and only fades
     */
    static void cast(Entity entity, EntityRenderState state, Vec3 offset, Vec3 ground, float air) {
        if (offset.lengthSqr() < 1.0e-8 || state.shadowRadius <= 0.0F) {
            return;
        }
        state.shadowPieces.clear();
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.mainCamera();
        double feetX = state.x + ground.x;
        double feetY = state.y + ground.y;
        double feetZ = state.z + ground.z;
        float weight = (float) (1.0 - camera.position().distanceToSqr(feetX, feetY, feetZ) / 256.0);
        if (weight <= 0.0F) {
            return;
        }
        Level level = entity.level();
        float size = state.shadowRadius;
        float depth = Math.min(weight / FALLOFF - 1.0F, size);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int z = Mth.floor(feetZ - size); z <= Mth.floor(feetZ + size); z++) {
            for (int x = Mth.floor(feetX - size); x <= Mth.floor(feetX + size); x++) {
                at.set(x, 0, z);
                ChunkAccess chunk = level.getChunk(at);
                for (int y = Mth.floor(feetY - depth); y <= Mth.floor(feetY); y++) {
                    at.setY(y);
                    float strength = weight - (float) (feetY + air - y) * FALLOFF;
                    piece(state, level, chunk, at, strength, state.x + offset.x, state.y + offset.y, state.z + offset.z);
                }
            }
        }
    }

    /** As the game's own: a block's whole top, lit, takes a piece of the shadow. */
    private static void piece(EntityRenderState state, Level level, ChunkAccess chunk, BlockPos pos, float strength, double x, double y,
            double z) {
        BlockPos below = pos.below();
        BlockState block = chunk.getBlockState(below);
        int light = level.getMaxLocalRawBrightness(pos);
        if (block.getRenderShape() == RenderShape.INVISIBLE || light <= 3 || !block.isCollisionShapeFullBlock(chunk, below)) {
            return;
        }
        VoxelShape shape = block.getShape(chunk, below);
        if (!shape.isEmpty()) {
            float alpha = Clamp.clamp(strength * 0.5F * Lightmap.getBrightness(level.dimensionType(), light), 0.0F, 1.0F);
            state.shadowPieces.add(new EntityRenderState.ShadowPiece((float) (pos.getX() - x), (float) (pos.getY() - y),
                    (float) (pos.getZ() - z), shape, alpha));
        }
    }
}
