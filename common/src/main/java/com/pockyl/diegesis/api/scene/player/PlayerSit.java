package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * Round a round station, the model that {@code stays} and {@code rests} sits down at its rest place after its work, until
 * more work comes: in one of the scene's poses, chosen by chance each time; it sways a little, breathes and glances about while
 * it sits, plays no idle gestures, and gets up with a little effort before it walks to the next piece.
 *
 * @param poses the scene's {@code poses} it sits in, one chosen by chance each time, in the {@code on.idle} list form
 *              ({@code "sit_spread*2,sit_cross,sit_back"}); a sitting pose lowers the body with {@code offset} and bends the legs
 * @param getUp the scene's gesture played to get up when work comes (keys from the sitting pose up), before it sets off; empty:
 *              it stands up over {@link #DEFAULT_GET_UP} seconds
 * @param out   pixels further from the station's middle than its circle that its rest place is, so legs stretched out keep
 *              out of the station
 * @param face  degrees it turns from facing the station's middle towards the camera while it sits, at most
 * @param beside degrees round the station from the side the camera looks from where it sits, either way, whichever is
 *              nearer; 0: as far round as it stands ({@code walk.beside}). Further round keeps a model sitting out wide in
 *              the picture, beside the station
 */
public record PlayerSit(String poses, String getUp, float out, float face, float beside) {
    /** Seconds a model with no get-up gesture takes to stand up. */
    public static final float DEFAULT_GET_UP = 0.8F;

    public static final Codec<PlayerSit> CODEC = StrictCodecs.record(instance -> instance.group(
            Codec.STRING.fieldOf("poses").forGetter(PlayerSit::poses),
            StrictCodecs.optional(Codec.STRING, "get_up", "").forGetter(PlayerSit::getUp),
            StrictCodecs.optional(Codec.floatRange(0.0F, 32.0F), "out", 0.0F).forGetter(PlayerSit::out),
            StrictCodecs.optional(Codec.floatRange(0.0F, 180.0F), "face", 0.0F).forGetter(PlayerSit::face),
            StrictCodecs.optional(Codec.floatRange(0.0F, 180.0F), "beside", 0.0F).forGetter(PlayerSit::beside)
    ).apply(instance, PlayerSit::new));
}
