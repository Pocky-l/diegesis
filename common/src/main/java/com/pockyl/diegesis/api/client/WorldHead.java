package com.pockyl.diegesis.api.client;

import net.minecraft.world.phys.Vec3;

/**
 * The local player's headset (VR) in the world, as last drawn ({@link WorldHands#head}). Experimental, see
 * {@link TrackedHand}.
 *
 * @param position where it is, in world coordinates
 * @param forward  the way it looks, unit length
 * @param up       its top, unit length
 */
public record WorldHead(Vec3 position, Vec3 forward, Vec3 up) {
}
