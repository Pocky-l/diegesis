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
 * @param holdItems whatever else the cursor carries over the scene is in the fist too, as it is (not tipped as a tool), and
 *                not drawn over the scene where the cursor is: the player sees it in their own model's hand ({@code self: body})
 *                and those around in theirs. The preview a station draws itself still shows where it goes
 */
public record PlayerTool(boolean enabled, float tilt, float swing, float scale, boolean holdItems) {
    public static final PlayerTool DEFAULT = new PlayerTool(true, 15.0F, 5.0F, 1.0F, false);
    /** A tool is carried as any other thing. */
    public static final PlayerTool OFF = new PlayerTool(false, DEFAULT.tilt, DEFAULT.swing, DEFAULT.scale, false);

    public static final Codec<PlayerTool> CODEC = StrictCodecs.record(instance -> instance.group(
            StrictCodecs.optional(Codec.BOOL, "enabled", DEFAULT.enabled).forGetter(PlayerTool::enabled),
            StrictCodecs.optional(Codec.floatRange(-180.0F, 180.0F), "tilt", DEFAULT.tilt).forGetter(PlayerTool::tilt),
            StrictCodecs.optional(Codec.floatRange(0.0F, 45.0F), "swing", DEFAULT.swing).forGetter(PlayerTool::swing),
            StrictCodecs.optional(Codec.floatRange(0.25F, 4.0F), "scale", DEFAULT.scale).forGetter(PlayerTool::scale),
            StrictCodecs.optional(Codec.BOOL, "hold_items", DEFAULT.holdItems).forGetter(PlayerTool::holdItems)
    ).apply(instance, PlayerTool::new));

    /** A tool held as {@code enabled}, {@code tilt}, {@code swing} and {@code scale} say; other carried things over the scene. */
    public PlayerTool(boolean enabled, float tilt, float swing, float scale) {
        this(enabled, tilt, swing, scale, false);
    }

    /** This tool tipped down by {@code degrees}, and by {@code perPixel} more for each pixel a gesture brings the hand down. */
    public PlayerTool withTilt(float degrees, float perPixel) {
        return new PlayerTool(enabled, degrees, perPixel, scale, holdItems);
    }

    /** This tool {@code size} times the game's own size. */
    public PlayerTool withScale(float size) {
        return new PlayerTool(enabled, tilt, swing, size, holdItems);
    }

    /** This tool, and every other thing the cursor carries held in the fist too ({@code hold_items}). */
    public PlayerTool holdingItems() {
        return new PlayerTool(enabled, tilt, swing, scale, true);
    }
}
