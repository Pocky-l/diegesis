package com.pockyl.diegesis.api.scene.player;

import com.mojang.serialization.Codec;

import com.pockyl.diegesis.impl.codec.StrictCodecs;

/**
 * How the model holds a tool the player works with at the station (a knife, an axe, shears): in its fist by the handle, for
 * the players around, instead of as a small thing floating over the scene where the cursor is. A tool is what the game
 * knows as one, or whatever the station's code puts into the hand ({@code StationView.setHandItem}).
 *
 * @param enabled tools are held in the fist; false: a tool is carried as any other thing
 * @param tilt    how far (degrees) the tool's tip is tipped down from the way a hanging arm holds it, whatever the arm does:
 *                the blade points at the work, not along the arm
 * @param swing   how far (degrees) the tip goes down for each pixel a gesture brings the hand down (a chop), and up as it
 *                lifts
 * @param scale   how big the tool in the hand is, 1 being the game's own size
 */
public record PlayerTool(boolean enabled, float tilt, float swing, float scale) {
    public static final PlayerTool DEFAULT = new PlayerTool(true, 15.0F, 5.0F, 1.0F);
    /** A tool is carried as any other thing. */
    public static final PlayerTool OFF = new PlayerTool(false, DEFAULT.tilt, DEFAULT.swing, DEFAULT.scale);

    public static final Codec<PlayerTool> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.BOOL, "enabled", DEFAULT.enabled).forGetter(PlayerTool::enabled),
            StrictCodecs.optional(Codec.floatRange(-180.0F, 180.0F), "tilt", DEFAULT.tilt).forGetter(PlayerTool::tilt),
            StrictCodecs.optional(Codec.floatRange(0.0F, 45.0F), "swing", DEFAULT.swing).forGetter(PlayerTool::swing),
            StrictCodecs.optional(Codec.floatRange(0.25F, 4.0F), "scale", DEFAULT.scale).forGetter(PlayerTool::scale)
    ).apply(instance, PlayerTool::new));

    /** This tool tipped down by {@code degrees}, and by {@code perPixel} more for each pixel a gesture brings the hand down. */
    public PlayerTool withTilt(float degrees, float perPixel) {
        return new PlayerTool(enabled, degrees, perPixel, scale);
    }

    /** This tool {@code size} times the game's own size. */
    public PlayerTool withScale(float size) {
        return new PlayerTool(enabled, tilt, swing, size);
    }
}
