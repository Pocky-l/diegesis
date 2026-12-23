package com.pockyl.diegesis.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/**
 * A thing of a mod's own that stands in the world by itself and is worked by tracked hands (VR): a tablet left hanging in the air. It
 * is no block and no entity, only a picture on this client; the hands work it through a {@link HandUse}. Registered once with
 * {@link WorldHands#registerThing}. Experimental, see {@link TrackedHand}.
 */
public interface AirThing {
    /** Whether there is anything to draw in this frame. Asked once a frame. */
    boolean isShown();

    /** Once a frame while it is shown, before any eye is drawn: the place to step a motion and to place the drawn hands. */
    default void frame(float partialTick) {
    }

    /**
     * Draws it in the level, once per eye, with the things in the hands: after the whole level and hidden by what stands before it.
     *
     * @param pose    the level's: the camera at the origin, turned as the world is. A copy of its own
     * @param camera  where the camera is in the world
     */
    void draw(PoseStack pose, Vec3 camera, MultiBufferSource buffers, float partialTick);
}
