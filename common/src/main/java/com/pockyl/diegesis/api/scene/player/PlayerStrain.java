package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * With {@code reach.tiptoe}: a reach for a thing the arm does not get to standing reads as straining for it. Timed from the
 * touch of the work's gesture: the model looks up flat-footed, goes up onto the toes of both feet {@code toes} seconds before
 * the touch, lifts the other leg back and puts the free arm out {@code lift} seconds before it, stretches once and falls
 * short, sinks a little and gets there on a second, higher stretch at the touch, its body in a line to the reaching hand; it
 * holds there a moment, comes down off its toes and settles with a small bow, feet a little apart.
 *
 * @param gesture the scene's gesture played instead of the work's when the thing is out of reach standing, to give all that
 *                time (keys with the head up, the hand ready); empty: the work's own gesture
 * @param toes    seconds before the touch it goes up onto the toes of both feet
 * @param lift    seconds before the touch it lifts the other leg back, standing on one toe
 * @param first   how much (0 to 1) of the hop its first stretch gets, between the lift and the touch; 0: one stretch
 * @param tilt    degrees the body leans towards the reaching hand while it stretches, in a line with the arm
 * @param settle  degrees the body bows as it comes down off its toes
 */
public record PlayerStrain(String gesture, float toes, float lift, float first, float tilt, float settle) {
    public static final PlayerStrain DEFAULT = new PlayerStrain("", 0.9F, 0.5F, 0.55F, 8.0F, 5.0F);

    public static final Codec<PlayerStrain> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.STRING, "gesture", DEFAULT.gesture).forGetter(PlayerStrain::gesture),
            StrictCodecs.optional(Codec.floatRange(0.1F, 3.0F), "toes", DEFAULT.toes).forGetter(PlayerStrain::toes),
            StrictCodecs.optional(Codec.floatRange(0.1F, 3.0F), "lift", DEFAULT.lift).forGetter(PlayerStrain::lift),
            StrictCodecs.optional(Codec.floatRange(0.0F, 1.0F), "first", DEFAULT.first).forGetter(PlayerStrain::first),
            StrictCodecs.optional(Codec.floatRange(0.0F, 30.0F), "tilt", DEFAULT.tilt).forGetter(PlayerStrain::tilt),
            StrictCodecs.optional(Codec.floatRange(0.0F, 20.0F), "settle", DEFAULT.settle).forGetter(PlayerStrain::settle)
    ).apply(instance, PlayerStrain::new));
}
