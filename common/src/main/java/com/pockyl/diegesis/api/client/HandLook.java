package com.pockyl.diegesis.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * How a mod draws a stack held in a tracked hand (VR) by itself: a fishing rod with its reel, a device with a screen. The game
 * and the VR mod draw a bare hand then, and the thing lies in that hand exactly, the same for both eyes. Registered once with
 * {@link WorldHands#registerLook}; without VR nothing here is ever asked. Experimental, see {@link TrackedHand}.
 *
 * <p>At a station a hand that is not a {@link HandUse}'s whole holds nothing of the hotbar, so its stack is not drawn there;
 * one that is ({@link HandUse#takesHand}) keeps it. While the held station of this very stack is open for the hands its scene
 * stands in for the item, and no look draws in that hand: give {@link StationBehavior#onHand} the same place, turn and size.
 */
public interface HandLook {
    /**
     * Whether this look draws the stack in this hand now. Asked once a frame while the hands are tracked, never for an empty
     * hand ({@link #drawsEmpty}). The first registered look that says yes has it.
     */
    boolean draws(InteractionHand hand, ItemStack stack);

    /**
     * Whether something is drawn here in a hand that holds nothing any more: the last berry of a stack is spent at the first bite
     * and still seen until it is eaten. Asked only for an empty hand; {@link #frame} and {@link #draw} then get an empty stack.
     */
    default boolean drawsEmpty(InteractionHand hand) {
        return false;
    }

    /**
     * Once a frame, before any eye is drawn: the place to step a motion, and to put the other hand on a part of the thing
     * ({@link WorldHands#placeHand}), a reel's knob.
     *
     * @param hand the hand as it is drawn this frame if nobody places it
     */
    default void frame(WorldHand hand, ItemStack stack, float partialTick) {
    }

    /**
     * Draws the stack in the level, once per eye, also while a screen of the game or the VR mod's keyboard is open.
     *
     * @param hand  the hand as it is drawn
     * @param pose  at the drawn palm, turned with the hand and in its size: a unit is a block to the player, whatever the VR mod's
     *              world scale. The hand points along -Z, its back is up (+Y); Vivecraft's arm ends at the palm and reaches 0.3
     *              back along +Z, 0.1 wide and high. A copy of its own: what is left pushed on it does no harm
     * @param light the light at the hand
     */
    void draw(WorldHand hand, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float partialTick);
}
