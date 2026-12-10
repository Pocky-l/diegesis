package com.pockyl.diegesis.api.client;

import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;

/**
 * The player's own hand at a station while it is tracked (VR): where it is and what it holds, for a station whose work is
 * a movement of the hand itself, such as a knife coming down. Experimental while working stations by tracked hands is
 * behind its switch; it may still change.
 *
 * @param position  the palm, in the station's pixels
 * @param direction the way the hand points, unit length, in the station's space: a held tool lies along it
 * @param stack     what the player holds in that hand (the selected hotbar stack for the main hand); empty for none
 * @param closed    whether the hand's grip is shut
 */
public record TrackedHand(Vector3fc position, Vector3fc direction, ItemStack stack, boolean closed) {
}
