package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * The camera leans round the shot's target after the cursor ({@link CameraRig#parallax()}), as a head does to look at something from
 * the side it is reached for: the cursor at the left edge shows more of the left of things, at the top more of what lies on them. It
 * glides, and keeps still while a gesture holds something in the scene, so that nothing moves under the hand. With an
 * {@link CameraOrbit orbit} it is laid over the turn and stays within the orbit's pitch.
 *
 * @param yaw   degrees the camera goes round the target with the cursor at the left or right edge of the window
 * @param pitch degrees it goes up or down with the cursor at the top or bottom edge
 * @param glide how quickly it follows the cursor, per second; higher is stiffer
 * @since 1.0.0-beta.31
 */
public record CameraParallax(float yaw, float pitch, float glide) {
    /** Seen by the eye as depth, not as a camera that moves. */
    public static final CameraParallax DEFAULT = new CameraParallax(5.0F, 3.0F, 5.0F);

    public static final Codec<CameraParallax> CODEC = StrictCodecs.<CameraParallax>record(instance -> instance.group(
            StrictCodecs.optional(Codec.floatRange(0.0F, 45.0F), "yaw", DEFAULT.yaw).forGetter(CameraParallax::yaw),
            StrictCodecs.optional(Codec.floatRange(0.0F, 45.0F), "pitch", DEFAULT.pitch).forGetter(CameraParallax::pitch),
            StrictCodecs.optional(Codec.floatRange(0.5F, 100.0F), "glide", DEFAULT.glide).forGetter(CameraParallax::glide)
    ).apply(instance, CameraParallax::new));
}
