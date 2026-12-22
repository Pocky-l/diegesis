package com.pockyl.diegesis.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * How a mod draws what a tracked hand (VR) holds, in place of the game's own item: a rod with its line, a device with a live
 * display. Registered once with {@link WorldHands#registerLook}. Nothing of it is used without tracked hands. Experimental, see
 * {@link TrackedHand}.
 */
public interface HandLook {
    /**
     * Whether this stack in this hand is drawn here while the hands are tracked: the game and the VR mod then draw a bare hand.
     * Asked several times a frame, answer only. The first registered look that says yes has it.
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
     * Once a frame, before the hands are drawn: the place to step a motion, and to put the other hand on a part of the thing
     * ({@link WorldHands#placeHand}), a reel's knob.
     *
     * @param hand where the hand is drawn if nobody places it
     */
    default void frame(WorldHand hand, ItemStack stack, float partialTick) {
    }

    /**
     * Draws it, after the whole level, once for each eye: what moves by itself steps in {@link #frame}. Called also while a
     * screen of the game or the VR mod's keyboard is open, when the VR mod draws a grey stick for the hand.
     * Not at a station, where hands hold nothing of the hotbar, unless the hand is a use's whole ({@link HandUse#takesHand}).
     *
     * @param hand        where the hand is drawn
     * @param pose        at the drawn palm, turned with the hand (it points along -Z, its back up), one unit a metre of the
     *                    player's: the VR mod's world scale is in it
     * @param buffers     drawn out right after; any render type
     * @param light       the world's light at the hand
     * @param partialTick between the last tick and the next
     */
    void draw(WorldHand hand, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float partialTick);
}
