package com.pockyl.diegesis.api.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;

/**
 * Draws the thing a {@link HandMotion} moves between the hand and the world: a book going into a shelf. The pose is the thing's
 * own, in pixels (1/16 of a block): the origin is the point that ends up on the target, {@code x} to the right and {@code y} up
 * as seen by somebody before the target's face, {@code z} out of it. What goes into the block is at negative {@code z}.
 */
@FunctionalInterface
public interface MotionThing {
    void draw(PoseStack pose, MultiBufferSource buffers, View view);

    /** The motion the thing is drawn for, in this frame. */
    interface View {
        /** The light where the thing is, packed. */
        int light();

        /** Seconds since the motion began. */
        float time();

        /**
         * One vertex of a block atlas entity type, shaded as the game shades a block's face that looks the way
         * {@code (nx, ny, nz)} does (in the thing's own axes), so that a thing that ends as part of a block does not change its
         * shade there. Under a shader pack it is an ordinary vertex: the pack shades it.
         *
         * @param rgb the colour it is multiplied with, {@code 0xRRGGBB}
         */
        void vertex(VertexConsumer to, PoseStack.Pose pose, float x, float y, float z, float u, float v, float nx, float ny, float nz,
                int rgb);
    }
}
