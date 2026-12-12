package com.pockyl.diegesis.api.client.motion;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

import com.pockyl.diegesis.impl.client.motion.Beds;

/**
 * How a player goes to bed and gets up, in place of the game's jump from one pose to the other: the body sits down on the bed and
 * lies back, the player's own view goes down to the pillow. It begins once the player sleeps, and is only drawn: the game's sleep
 * and its screen go on as ever.
 *
 * @param model     whether the player's model moves, for others and in third person
 * @param view      whether the player's own view moves
 * @param speed     how fast, 1 as usual
 * @param givesWay  whether it gives way to other mods that animate the player ({@link OtherAnimationMods}): the model while one has
 *                  it, the view while one moves it with the head (Real Camera)
 */
@ApiStatus.Experimental
public record BedMotion(boolean model, boolean view, float speed, boolean givesWay) {
    /** Asks {@code rule} how a player goes to the bed of that state, or gets up from it; null for the game's way. At client start. */
    public static void register(BiFunction<AbstractClientPlayer, BlockState, @Nullable BedMotion> rule) {
        Beds.get().add(rule);
    }
}
