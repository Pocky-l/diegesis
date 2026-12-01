package com.pockyl.diegesis.api.scene;

import com.mojang.serialization.Codec;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * The world behind the shot darkened while the player works ({@link CameraRig#backdrop()}), so the scene stands out even at
 * night: everything further from the camera than the target and {@code behind} is shaded, the middle by {@code middle}, the
 * corners of the screen by {@code edge}, in between softly. Water, particles and weather behind the scene are shaded too; the
 * scene in front of that depth is not. It comes and goes with the camera's flight.
 *
 * @param color  the shade, {@code #RRGGBB} (its alpha is ignored)
 * @param middle how dark the middle of the screen gets, 0..1
 * @param edge   how dark the corners get, 0..1
 * @param behind pixels past the target's distance where the shade begins: enough for the whole scene to stay in front
 */
public record CameraBackdrop(int color, float middle, float edge, float behind) {
    public static final CameraBackdrop DEFAULT = new CameraBackdrop(0xFF05070A, 0.55F, 0.92F, 8.0F);

    public static final Codec<CameraBackdrop> CODEC = StrictCodecs.<CameraBackdrop>record(instance -> instance.group(
            StrictCodecs.optional(Visual.COLOR, "color", DEFAULT.color).forGetter(CameraBackdrop::color),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "middle", DEFAULT.middle).forGetter(CameraBackdrop::middle),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "edge", DEFAULT.edge).forGetter(CameraBackdrop::edge),
            StrictCodecs.optional(Codec.floatRange(0.0F, 256.0F), "behind", DEFAULT.behind).forGetter(CameraBackdrop::behind)
    ).apply(instance, CameraBackdrop::new));
}
