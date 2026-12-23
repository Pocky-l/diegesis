package com.pockyl.diegesis.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.impl.client.hands.HandBeams;

/**
 * The thin beam from a tracked hand (VR) to where it points on a display, with a dot at its end: the library draws it for displays
 * in a scene ({@code touch_screen}), and a mod draws the same one for a device of its own ({@link AirThing}). Experimental, see
 * {@link TrackedHand}.
 */
public final class HandBeam {
    private HandBeam() {
    }

    /**
     * Whether nothing stands between two points of the world: no block the player would bump into, no creature.
     */
    public static boolean isClear(Vec3 from, Vec3 to) {
        return HandBeams.isClear(from, to, pos -> false);
    }

    /**
     * Draws the beam for one eye, in the player's own size.
     *
     * @param pose    the level's: the camera at the origin, turned as the world is
     * @param camera  where the camera is in the world
     * @param from    where the hand is
     * @param to      where the hand points on the display
     * @param pressed whether the hand presses there now
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, Vec3 camera, Vec3 from, Vec3 to, boolean pressed) {
        HandBeams.draw(pose, buffers, camera, from, to, pressed);
    }
}
